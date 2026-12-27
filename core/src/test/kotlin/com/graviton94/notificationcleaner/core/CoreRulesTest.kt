package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO
import java.math.BigInteger.valueOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Pins the examples in docs/core-rules-v3.md. If a number here changes, the document changes too. */
class CoreRulesTest {
    private val e = Engine(RuleSet(firstRunFreeSwipes = 0))
    private val now = 1_000_000L

    @Test
    fun levelThresholdsUseRunPAndMatchThePublishedCurve() {
        val r = e.rules
        assertEquals(listOf(30L, 71L, 168L).map(::valueOf), (2..4).map(r::levelP))
        val originalSyncGate = r.copy(syncGatePermille = 1_000)
        assertEquals(originalSyncGate.levelP(74), r.levelP(74))
        assertTrue(r.levelP(75) in (r.levelP(74) + BigInteger.ONE)..originalSyncGate.levelP(75))
        assertEquals(originalSyncGate.levelP(75) * valueOf(580) / valueOf(1_000), r.levelP(75))
        assertEquals(originalSyncGate.levelP(76), r.levelP(76))
        val withoutLateAdjustment = r.copy(lateGrowthPermille = 1_000)
        assertEquals(withoutLateAdjustment.levelP(r.lateGrowthFrom), r.levelP(r.lateGrowthFrom))
        assertTrue(withoutLateAdjustment.levelP(r.lateGrowthFrom + 1) > r.levelP(r.lateGrowthFrom + 1))
        for (level in listOf(2, 24, 25, 26, 74, 75, 124)) {
            for (fastBoot in listOf(0, 1, 5)) {
                val threshold = r.levelCeil(level, fastBoot)
                assertEquals(level - 1, r.levelFor(threshold - BigInteger.ONE, fastBoot))
                assertEquals(level, r.levelFor(threshold, fastBoot))
            }
        }
    }

    @Test
    fun sharedDeckValuationMatchesIndividualRoundedPayouts() {
        val apps = listOf("alarm", "calc", "duo", "contacts", "photo", "career", "portal", "jobs", "papago", "why")
        val base = e.newGame(now, 11L).copy(
            appLevels = apps.withIndex().associate { (index, app) -> app to index * 11 + 1 },
            whyStacks = 3, trend = Category.Social, pro = setOf("photo"),
        ).withAccount { it.copy(premium = mapOf("duo" to 2), streak = 10) }
        val count = valueOf(1_000)
        val rates = e.deckValuation(base, count)
        val random = kotlin.random.Random(42)
        repeat(100) {
            val deck = apps.shuffled(random).take(2 + it % 8)
            val state = base.copy(active = deck)
            val expected = deck.fold(ZERO) { sum, id -> sum + e.earn(state, id, count, 0) }
            assertEquals(expected, rates(deck))
        }
    }

    @Test
    fun reusedDeckScaleMatchesTheUnreducedFormulaAtAndBelowTheCap() {
        val apps = listOf("alarm", "memo", "weather", "contacts", "game_arena", "game_royale", "game_jelly", "game_dash")
        val random = kotlin.random.Random(77)
        for (cap in listOf(1_200, 10_000)) {
            val rules = RuleSet.live().copy(synergyCapPermille = cap)
            val engine = Engine(rules)
            val base = engine.newGame(now, 12).copy(appLevels = apps.associateWith { 13 })
            repeat(80) { trial ->
                val state = base.copy(active = apps.shuffled(random).take(2 + trial % 7))
                val id = state.active.first()
                val app = Catalog.app(id)
                val (region, category) = engine.synergy(state, id)
                val sets = (engine.activeSets(state) - 1).coerceAtLeast(0)
                var num = valueOf((100L + region) * (100L + category)) * valueOf(rules.diversityPermille.toLong()).pow(sets)
                var den = valueOf(10_000) * valueOf(1_000).pow(sets)
                if (num * valueOf(1_000) > valueOf(cap.toLong()) * den) {
                    num = valueOf(cap.toLong())
                    den = valueOf(1_000)
                }
                val chain = if (trial == 79) Int.MAX_VALUE else trial % 11
                val count = if (trial % 2 == 0) valueOf(3) else BigInteger.TEN.pow(340) + valueOf(17)
                val ctx = EarnCtx()
                val effect = engine.effectPermille(state, app, count, chain, ctx)
                val (baseNum, baseDen) = rules.baseValue(app, 13, state.backup, taper = false)
                val expected = count * baseNum * num * valueOf(10L + 10L * chain) * valueOf(effect) * valueOf(1_000_000) /
                    (baseDen * den * valueOf(10_000_000_000L))
                assertEquals(expected, engine.earn(state, id, count, chain, ctx))
            }
        }
    }

    @Test
    fun targetPreviewMatchesFullSwipesWithNoHiddenArrivals() {
        val e = Engine(RuleSet(fallingChains = false))
        val apps = listOf("alarm", "memo", "weather", "ctaxi", "maps", "chat", "reddit", "match", "music")
        val events = listOf(EventCard.GroupText, EventCard.Update, EventCard.Firmware)
        val random = kotlin.random.Random(124)
        repeat(400) { sample ->
            val rows = (1L..11).map { id ->
                when (random.nextInt(8)) {
                    0 -> Row(id, RowKind.Event, event = events.random(random))
                    1 -> Row(id, RowKind.Wild, count = 2, threshold = e.rules.threshold)
                    2 -> Row(id, RowKind.Spam)
                    else -> Row(id, RowKind.App, app = apps.random(random), count = random.nextInt(1, 6), threshold = e.rules.threshold)
                }
            }
            val state = e.newGame(now, sample.toLong() + 1).copy(rows = rows, active = apps,
                appLevels = apps.associateWith { random.nextInt(1, 10) }, feverGaugeBp = random.nextInt(10_001), nextId = 12)
            val reference = rows.withIndex().mapNotNull { (index, row) ->
                e.swipe(state, row.id, now)?.let { Triple(index, row, it) }
            }.maxWithOrNull(compareBy({ it.third.chain },
                { it.third.beats.count { beat -> beat is Beat.Merged } }, { it.second.kind == RowKind.Event },
                { it.second.kind == RowKind.Spam }, { it.first }))?.second?.id
            assertEquals(reference, e.bestTarget(state, now), "board $sample")
        }
    }

    @Test
    fun firstSwipeIsOneSmallBurst() {
        val e = Engine(RuleSet(fallingChains = false))
        val o = e.swipe(e.newGame(now, 7), 4L, now)!!
        assertEquals(1, o.chain)
        assertEquals(valueOf(77), o.earned)
        assertEquals(195, o.state.feverGaugeBp)
        assertEquals(7, o.state.rows.size)
    }

    @Test
    fun touchingRowsUnzipOutward() {
        val state = doubleChain().first
        val swipe = Engine(RuleSet(fallingChains = false)).swipe(state, state.rows[3].id, now)!!
        assertEquals(valueOf(182), swipe.earned)
    }

    @Test
    fun feverDoublesTheUncappedOfferWithoutRaisingTheCap() {
        val engine = Engine()
        val base = engine.newGame(now, 17).copy(
            level = 120, runEarned = engine.rules.levelP(120), feverGaugeBp = 10_000,
            rows = listOf(Row(1, RowKind.App, "alarm"), Row(2, RowKind.Event, event = EventCard.Otp), Row(3, RowKind.App, "alarm")),
            lastEarned = engine.rules.levelP(160), backup = Backup(bestLevel = 124, items = mapOf(BackupItem.Value to 1_000)),
        )
        val regular = engine.swipe(base, 2, now)!!
        val fever = engine.swipe(engine.startFever(base, now), 2, now)!!
        assertEquals(regular.earned, fever.earned)
        assertTrue(regular.capped.signum() > 0)
        assertEquals((regular.earned + regular.capped) * BigInteger.TWO, fever.earned + fever.capped)
    }

    @Test
    fun feverPaysTwiceWithoutAddingBurstsOrUsingEnergy() {
        val base = doubleChain().first
        val engine = Engine(RuleSet(fallingChains = false))
        val regular = engine.swipe(base, 103, now)!!
        val fever = engine.swipe(engine.startFever(base.copy(feverGaugeBp = 10_000), now), 103, now)!!
        assertTrue(fever.fever)
        assertEquals(regular.earned * BigInteger.TWO, fever.earned)
        assertEquals(regular.chain, fever.chain)
        assertEquals(base.energy, fever.state.energy)
        assertEquals(base.earnRate, fever.state.earnRate)
    }

    @Test
    fun upgradesMultiplyTheSameSwipe() {
        assertTrue(upgraded().second.earned > doubleChain().second.earned)
    }

    @Test
    fun lowTiersIgniteHighTiers() {
        val (s, o) = igniter()
        val bursts = o.beats.filterIsInstance<Beat.Burst>()
        assertEquals(listOf("alarm", "agoda"), bursts.map { it.row.app })
        assertEquals(e.manualP(s, valueOf(93_312)), bursts[1].earned)
        assertEquals(0, s.feverGaugeBp)
        assertEquals(216, o.state.feverGaugeBp)
        assertTrue(!o.fever)
    }

    @Test
    fun synergyStepsByDeckCount() {
        assertEquals(listOf(144L, 263L, 421L, 571L, 576L).map(::valueOf), synergyTable().map { it.second })
    }

    @Test
    fun wildMergesWithAnyApp() {
        val o = wildMerge().second
        val merged = o.beats.filterIsInstance<Beat.Merged>().first().into
        assertEquals("memo", merged.app)
        assertEquals(RowKind.App, merged.kind)
        assertEquals(4, merged.count)
    }

    @Test
    fun allHandsQueuesADoubleSandwich() {
        val o = allHands().second
        val arrived = o.beats.filterIsInstance<Beat.Spawned>().map { it.row.app }
        assertEquals(listOf("memo"), arrived)
        assertEquals(listOf("alarm", "memo", "alarm", "memo"), o.state.pattern)
    }

    @Test
    fun updateCardUpgradesForFree() {
        val s = e.newGame(now, 3).let { it.copy(rows = it.rows.toMutableList().also { r -> r[3] = Row(50, RowKind.Event, event = EventCard.Update) }) }
        val o = e.swipe(s, 50, now)!!
        val up = o.beats.filterIsInstance<Beat.FreeUpgrade>().single()
        assertEquals(2, o.state.appLevels[up.app])
    }

    @Test
    fun otpPaysTenTimesTheLastSwipeThenExpires() {
        val s = e.newGame(now, 3).let { it.copy(lastEarned = valueOf(500), rows = it.rows.toMutableList().also { r -> r[0] = Row(50, RowKind.Event, event = EventCard.Otp, expireAt = 2) }) }
        assertEquals(valueOf(5_000), e.swipe(s, 50, now)!!.earned)
        val later = e.swipe(s.copy(swipes = 1), 7, now)!!.state
        assertTrue(later.rows.none { it.event == EventCard.Otp })
    }

    @Test
    fun deckSlotsFollowLevel() {
        val s = e.newGame(now, 1)
        assertEquals(3, e.maxSlots(s))
        assertEquals(5 to 6, e.rules.minSlots(20) to e.rules.maxSlots(20, Backup()))
        assertEquals(7 to 8, e.rules.minSlots(40) to e.rules.maxSlots(40, Backup()))
        val owned = s.copy(level = 20, appLevels = listOf("alarm", "memo", "weather", "recorder", "feed", "calendar").associateWith { 1 })
        assertNull(e.setDeck(owned, listOf("alarm", "memo", "weather", "recorder")), "below the minimum of 5")
        assertNotNull(e.setDeck(owned, listOf("alarm", "memo", "weather", "recorder", "feed")))
        assertNull(e.setDeck(owned, listOf("alarm", "memo", "weather", "recorder", "feed", "calendar", "pay")), "not owned / above max")
    }

    @Test
    fun aRisingMinimumPullsOwnedAppsIn() {
        // One P short of level 10, where the minimum deck grows from 3 to 4.
        val s = e.newGame(now, 1).copy(level = 9, runEarned = e.rules.levelP(10) - BigInteger.ONE,
            appLevels = listOf("alarm", "memo", "weather", "feed").associateWith { 1 })
        val next = e.swipe(s, 4, now)!!.state
        assertEquals(10, next.level)
        assertEquals(listOf("alarm", "memo", "weather", "feed"), next.active)
    }

    @Test
    fun levelIsExponentialInRunP() {
        val r = e.rules
        assertEquals(1, r.levelFor(BigInteger.ZERO, 0))
        assertEquals(2, r.levelFor(valueOf(30), 0))
        // A fixed ratio per level until 25, then the ratio rises a little every level.
        val expected = r.levelP(10) * valueOf(r.levelRatioPermille.toLong()) / valueOf(1_000)
        assertTrue((expected - r.levelP(11)).abs() <= valueOf(1), "ratio per level")
        assertTrue(r.levelP(40) * r.levelP(19) > r.levelP(39) * r.levelP(20))
        // FastBoot 1 lowers every threshold by 10%.
        assertEquals(10, r.levelFor(r.levelP(10) * valueOf(9) / valueOf(10) + valueOf(1), 1))
    }

    @Test
    fun upgradeQuoteRetainsRoundingAndAllDeckMultipliers() {
        val base = e.newGame(now, 11)
        val apps = listOf("ai", "jobs", "contacts", "green", "photo")
        val count = valueOf(1_000)
        for (rank in listOf(1, 9, 24, 149, 499, 2_000)) {
            val state = base.copy(active = apps, appLevels = apps.associateWith { rank }, pro = apps.toSet(),
                backup = Backup(lifetime = 100_000, items = mapOf(BackupItem.Value to 10)))
            for (app in apps) {
                val upgraded = state.copy(appLevels = state.appLevels + (app to rank + 1))
                val gain = e.earn(upgraded, app, count, 0) - e.earn(state, app, count, 0)
                assertEquals(gain, e.upgradeEarnGain(state, app, count))
            }
        }
    }

    @Test
    fun offlinePaysTheRecentRateAtLowEfficiency() {
        val s = e.newGame(now, 1).copy(earnRate = valueOf(1_000))
        val (_, p) = e.settleOffline(s, 3 * 3_600_000L, now + 3 * 3_600_000L)
        assertEquals(valueOf(1_004L), p) // 180 min × 1,000 P/min × 6.2% × 9%
        val withItem = s.copy(backup = Backup(items = mapOf(BackupItem.Offline to 2)))
        assertEquals(valueOf(1_450L), e.settleOffline(withItem, 3 * 3_600_000L, now).second)
    }

    @Test
    fun boughtAppsWaitInStorageOnceTheDeckHasItsMinimum() {
        val rich = e.newGame(now, 1).copy(wallet = valueOf(1_000_000), level = 8)
        val start = rich.active
        val bought = e.buy(rich, "phone")
        assertEquals(start, bought.active, "five slots are open, but the player decides")
        assertEquals(1, bought.appLevels["phone"])
        assertEquals(valueOf(1_000_000 - 6_000), bought.wallet)
        val short = rich.copy(active = start.take(2), appLevels = start.take(2).associateWith { 1 })
        assertEquals(start.take(2) + "phone", e.buy(short, "phone").active, "a deck below its minimum is filled")
    }

    @Test
    fun theBestDeckIsNeverWeakerThanAnySingleSwapAndEndsQuiet() {
        val g = Engine(RuleSet.growthV1())
        val ids = Catalog.apps.filter { it.unlockLevel <= 24 }.map { it.id }
        val s = g.newGame(now, 1).copy(level = 24, appLevels = ids.withIndex().associate { (i, id) -> id to 5 + i * 7 % 40 },
            active = ids.take(g.maxSlots(g.newGame(now, 1).copy(level = 24))), backup = Backup(bestLevel = 24, resets = 2))
        val best = assertNotNull(g.bestDeck(s))
        assertTrue(g.canSetDeck(s, best.apps))
        assertEquals(g.deckPower(s.copy(active = best.apps)), best.after)
        for (id in ids - s.active.toSet()) assertTrue(best.after >= g.deckOffer(s, id)!!.after, id)
        assertNull(g.bestDeck(s.copy(active = best.apps)), "nothing left to improve")
    }

    @Test
    fun aDeckOfferNamesTheStrongestPlaceForAStoredApp() {
        val s = e.newGame(now, 1).copy(level = 8, appLevels = mapOf("alarm" to 30, "weather" to 30, "memo" to 1, "phone" to 30),
            active = listOf("alarm", "weather", "memo"))
        val offer = assertNotNull(e.deckOffer(s, "phone"))
        assertEquals("memo", offer.replaces)
        assertEquals(listOf("alarm", "weather", "phone"), offer.apps)
        assertTrue(offer.permille > 0)
        assertEquals(e.deckPower(s.copy(active = offer.apps)), offer.after)
        val weak = assertNotNull(e.deckOffer(s.copy(appLevels = s.appLevels + mapOf("memo" to 30, "phone" to 1)), "phone"))
        assertTrue(weak.permille < 0, "a new app at level 1 lowers a grown deck")
        val grown = s.copy(wallet = valueOf(10).pow(30), appLevels = s.appLevels + mapOf("memo" to 30, "phone" to 1))
        val (level, cost) = assertNotNull(e.joinLevel(grown, "phone", weak))
        assertEquals(cost, grown.wallet - e.upgradeMany(grown, "phone", level - 1).first.wallet)
        fun at(l: Int) = e.deckPower(grown.copy(active = weak.apps, appLevels = grown.appLevels + ("phone" to l)))
        assertTrue(at(level) > weak.before && at(level - 1) <= weak.before, "the first level that makes the deck stronger")
        assertNull(e.joinLevel(s, "phone", offer), "already stronger")
        assertNull(e.deckOffer(s, "memo"), "already in the deck")
        assertNull(e.deckOffer(s, "sms"), "not owned")
    }

    @Test
    fun eventCardsAndAssistsRespectLevelAndSlots() {
        val s = e.newGame(now, 1).copy(wallet = valueOf(10_000_000), level = 14)
        val one = e.buyEvent(e.buyEvent(s, EventCard.Update), EventCard.AllHands)
        assertEquals(listOf(EventCard.Update, EventCard.AllHands), one.equipped)
        assertEquals(one, e.buyEvent(one, EventCard.Otp), "인증번호 opens at level 16")
        val a = e.buyAssist(e.buyAssist(one, Assist.Overload), Assist.Overload)
        assertEquals(2, a.assist(Assist.Overload))
        assertEquals(a, e.buyAssist(a, Assist.Wild), "wild opens at level 20")
    }

    @Test
    fun biggerDecksAreHarderAndAssistsHelp() {
        val lowSupport = RuleSet(sandwichPercent = 35, majorEventCooldownMs = 0, chargeMs = 3_000)
        val three = (1L..3L).sumOf { deckRun(it, 3, false, lowSupport).bursts }
        val six = (1L..3L).sumOf { deckRun(it, 6, false, lowSupport).bursts }
        val sixHelped = (1L..3L).sumOf { deckRun(it, 6, true, lowSupport).bursts }
        // Under the low-support reference, additional app kinds break the same sandwiches more often.
        assertTrue(six < three * 4 / 5, "6 apps $six vs 3 apps $three")
        assertTrue(sixHelped > six * 5 / 4, "assists $sixHelped vs $six")
    }

    @Test
    fun factoryResetTurnsTheRunIntoBackupFiles() {
        val (run, next) = firstReset()
        assertEquals(10, e.backupFilesNow(run))
        assertEquals(1, next.level)
        assertEquals(Catalog.starter.toSet(), next.appLevels.keys)
        assertEquals(1, next.backup.resets)
        assertEquals(4, next.backup.files)
        assertEquals(10, next.backup.lifetime)
        assertNull(e.factoryReset(e.newGame(now, 1).copy(level = e.rules.resetLevel - 1), now))
        assertEquals(valueOf(10), RuleSet.cubeRoot(valueOf(1_000)))
        assertEquals(valueOf(9), RuleSet.cubeRoot(valueOf(999)))
        val anchor = e.rules.levelP(e.rules.resetLevel)
        assertEquals(10L, e.rules.backupTotal(anchor))
        assertEquals(402L, e.rules.backupTotal(anchor * BigInteger.TEN.pow(3)))
        assertEquals(2_238_721L, e.rules.backupTotal(anchor * BigInteger.TEN.pow(12)))
        assertEquals(653L, e.rules.backupTotal(anchor * BigInteger.TEN.pow(3), firstCycle = true))
    }

    @Test
    fun onlyBeatingTheBestRunPaysAndCounts() {
        val (_, after) = firstReset()
        // A second run that stops below the first run's P pays nothing and does not count as a reset.
        val weak = after.copy(level = e.rules.resetLevel, runEarned = e.rules.levelP(e.rules.resetLevel) / BigInteger.TEN)
        val again = e.factoryReset(weak, now)!!
        assertEquals(after.backup.lifetime, again.backup.lifetime)
        assertEquals(after.backup.resets, again.backup.resets)
        // Beating it pays only the difference.
        val strong = after.copy(level = 30, runEarned = e.rules.levelP(e.rules.resetLevel) * BigInteger.TEN.pow(3))
        assertEquals(653L - 10L, e.backupFilesNow(strong))
    }

    @Test
    fun unlocksArePermanentAndPriceSetsTheOrder() {
        // A fresh run after a Lv40 best: 카메라켜요 is unlocked but its price keeps it out of reach.
        val veteran = e.newGame(now, 1, Backup(bestLevel = Catalog.app("meet").unlockLevel + 4, resets = 5))
        assertTrue(e.unlocked(veteran, "meet"))
        assertEquals(veteran, e.buy(veteran, "meet"))
        val price = e.rules.appPrice(Catalog.app("meet"))
        assertTrue(price >= e.rules.levelP(Catalog.app("meet").unlockLevel) / valueOf(10))
        assertTrue("meet" in e.buy(veteran.copy(wallet = price), "meet").appLevels)
        // Each tier's first app is costlier than previous entry points; adjacent tier ladders may overlap.
        val byTier = Catalog.apps.filter { it.id !in Catalog.starter }.groupBy { it.tier }
        val firstPrices = byTier.values.map { e.rules.appPrice(it.first()) }
        assertTrue(firstPrices.zipWithNext().all { (lower, higher) -> lower < higher })
        byTier.values.forEach { tier ->
            val prices = tier.map(e.rules::appPrice)
            assertEquals(prices.sorted(), prices)
        }
    }

    @Test
    fun backupItemsShapeTheNextRun() {
        val b = Backup(items = mapOf(BackupItem.RememberedApps to 2, BackupItem.StartFunds to 3, BackupItem.Battery to 1, BackupItem.DeepOverload to 1))
        val s = e.newGame(now, 1, b)
        assertTrue(s.appLevels.keys.containsAll(listOf("flash", "calc")))
        assertEquals(valueOf(3_750), s.wallet)
        assertEquals(30, s.energy)
        assertEquals(2, e.alertBatteryGain(s))
        assertEquals(1, s.backup.lv(BackupItem.DeepOverload))
    }

    @Test
    fun sameSeedSameGame() {
        assertEquals(deckRun(5, 5, true), deckRun(5, 5, true))
    }

    @Test
    fun emptyBatteryBlocksAndRecharges() {
        val s = e.newGame(now, 1).copy(energy = 0, nextChargeAt = now + 60_000)
        assertNull(e.swipe(s, 4, now))
        assertEquals(1, e.tick(s, now + 60_000).energy)
    }

    @Test
    fun proVersionDoublesAnAppForItsLevelPrice() {
        val at = Catalog.proLevel.getValue("alarm")
        val s = e.newGame(now, 1).copy(level = at, wallet = e.rules.levelP(at))
        val before = e.earn(s, "alarm", valueOf(1_000), 0)
        val pro = e.buyPro(s, "alarm")
        assertTrue("alarm" in pro.pro)
        assertEquals(BigInteger.ZERO, pro.wallet)
        assertTrue((before * valueOf(2) - e.earn(pro, "alarm", valueOf(1_000), 0)).abs() <= BigInteger.ONE, "×2 up to rounding")
        val early = s.copy(level = at - 1)
        assertEquals(early, e.buyPro(early, "alarm"), "opens at its pro level")
    }

    @Test
    fun lateAppsOpenByBestLevelEver() {
        val late = Catalog.app("agoda")
        val rich = e.newGame(now, 1).copy(level = late.unlockLevel - 1, wallet = BigInteger.TEN.pow(60))
        assertEquals(rich, e.buy(rich, "agoda"), "아고다다 opens at its level")
        val veteran = rich.copy(backup = Backup(bestLevel = late.unlockLevel))
        assertTrue("agoda" in e.buy(veteran, "agoda").appLevels)
    }

    @Test
    fun newCardsChangeTheBoardAndTheShop() {
        fun withCard(c: EventCard) = e.newGame(now, 2).let { it.copy(level = 70, dailyBonusDay = mapOf("weather" to now / 86_400_000L), rows = it.rows.toMutableList().also { r -> r[0] = Row(50, RowKind.Event, event = c) }) }
        // 앱스토어 세일: the next app costs half.
        val sale = e.swipe(withCard(EventCard.Sale), 50, now)!!.state.copy(wallet = valueOf(3_000))
        assertTrue("phone" in e.buy(sale, "phone").appLevels)
        // 단체 문자: every app row on the board +1 (rows below the swiped one are untouched by refill).
        val group = withCard(EventCard.GroupText)
        val after = e.swipe(group, 50, now)!!.state
        assertEquals(group.rows.drop(1).map { it.count + 1 }, after.rows.takeLast(6).map { it.count })
        // 펌웨어 업데이트: every deck app +1 level.
        val fw = e.swipe(withCard(EventCard.Firmware), 50, now)!!.state
        assertEquals(mapOf("alarm" to 2, "memo" to 2, "weather" to 2), fw.appLevels)
    }

    @Test
    fun assistCapsAndSlotsGrowWithLevel() {
        assertEquals(6, Assist.Overload.max(8))
        assertEquals(8, Assist.Overload.max(82))
        assertEquals(9, Assist.Overload.max(83))
        assertEquals(listOf(6, 7, 8), (69..71).map(Assist.Wild::max))
        assertEquals(9, e.rules.maxSlots(73, Backup()))
        assertEquals(10, e.rules.maxSlots(74, Backup()))
        assertEquals(4, e.rules.eventSlots(63, Backup()))
    }

    @Test
    fun batteryClockChargesFromEmptyInThirtyMinutes() {
        val s = e.newGame(now, 1).copy(energy = 0)
        val first = e.tick(s, now)
        assertEquals(now + 60_000, first.nextChargeAt)
        assertEquals(0, e.tick(first, now + 59_999).energy)
        assertEquals(1, e.tick(first, now + 60_000).energy)
        assertEquals(29, e.tick(first, now + 29 * 60_000).energy)
        assertEquals(30, e.tick(first, now + 30 * 60_000).energy)
        assertEquals(0L, e.tick(first, now + 30 * 60_000).nextChargeAt)
    }

    @Test
    fun powerBankReserveIsSpentOneCellAtATime() {
        val s = e.newGame(now, 1)
        val bank = Shop(e).useTicket(s.withAccount { it.copy(tickets = mapOf(CreditItem.Battery to 1)) }, CreditItem.Battery, now)!!
        assertEquals(e.energyCap() + e.rules.powerBankCells, bank.energy)
        val stacked = Shop(e).useTicket(bank.withAccount { it.copy(tickets = mapOf(CreditItem.Battery to 1)) }, CreditItem.Battery, now)!!
        assertEquals(60, stacked.energy)
        assertEquals(30, stacked.powerBankReserve)
        var next = stacked
        repeat(30) { i ->
            next = e.swipe(next, next.rows.last().id, now + 100 * (i + 1))!!.state
            assertEquals(stacked.energy - i - 1, next.energy)
        }
        assertEquals(e.energyCap(), next.energy)
    }

    @Test
    fun callsCanBeClearedByAPlayer() {
        val s = e.newGame(now, 1)
        val outcome = e.swipe(s.copy(rows = s.rows + Row(99, RowKind.Call)), 99, now)!!
        assertTrue(outcome.state.rows.none { it.id == 99L })
    }

    @Test
    fun aJackpotJumpsAFewLevelsNotTheWholeRun() {
        // A 로또-sized swipe at Lv30: the level rises by at most swipeLevelCap and the rest is reported as lost.
        val s = e.newGame(now, 1).copy(level = 30, runEarned = e.rules.levelP(30), lastEarned = e.rules.levelP(60))
        val room = e.jackpotRoom(s, e.rules.swipeLevelCap)
        assertEquals(30 + e.rules.swipeLevelCap, e.rules.levelFor(s.runEarned + room, 0))
        assertEquals(30 + e.rules.swipeLevelCap, e.rules.levelFor(s.runEarned + room + valueOf(1), 0) - 1)
        // Offline settlement obeys the same kind of cap.
        val away = s.copy(earnRate = e.rules.levelP(80))
        val (back, _) = e.settleOffline(away, 8 * 3_600_000L, now + 8 * 3_600_000L)
        assertEquals(30 + e.rules.offlineLevelCap, back.level)
    }

    @Test
    fun luckySynergyStaysBelowOneTierStep() {
        // Six 생활 apps from two regions cannot out-earn the same app one tier up with no synergy at all.
        val ids = listOf("weather", "flash", "food", "ctaxi", "travel", "agoda")
        val base = e.newGame(now, 1).copy(appLevels = ids.associateWith { 1 }, active = listOf("weather"))
        val alone = e.earn(base, "weather", valueOf(1_000_000), 0)
        val stacked = e.earn(base.copy(active = ids), "weather", valueOf(1_000_000), 0)
        assertTrue(stacked > alone, "synergy still pays")
        assertTrue(stacked <= alone * valueOf(e.rules.synergyCapPermille.toLong()) / valueOf(1_000), "capped at ×4")
        assertTrue(stacked < alone * valueOf(e.rules.tierBase), "below one tier step")
    }

    @Test
    fun cloudSyncRestartsTheBackupLayerButKeepsUnlocksAndGb() {
        val r = e.rules
        assertNull(e.sync(e.newGame(now, 1).copy(level = r.syncLevel - 1), now))
        val anchorP = r.levelP(r.cloudAnchorLevel)
        assertEquals(10L, r.cloudTotal(r.backupTotal(anchorP)))
        assertEquals(10L, r.copy(syncLevel = 80).cloudTotal(r.backupTotal(anchorP)))
        val backup = Backup(files = 500, lifetime = r.backupTotal(anchorP) * 4, resets = 30, bestLevel = 75,
            bestRunP = anchorP, items = mapOf(BackupItem.Value to 10), cloud = Cloud(syncs = 1))
        val run = e.newGame(now, 1, backup).copy(level = r.syncLevel, runEarned = anchorP)
        // Four times the anchor's files → ⌊10 × 4^0.5⌋ = 20 GB.
        assertEquals(20L, e.cloudGbNow(run))
        val after = e.sync(run, now)!!
        assertEquals(0L, after.backup.files)
        assertEquals(0, after.backup.resets)
        assertEquals(0, after.backup.lv(BackupItem.Value))
        assertEquals(75, after.backup.bestLevel)
        assertTrue(e.unlocked(after, "portal"), "app unlocks survive")
        assertEquals(20L, after.backup.cloud.gb)
        assertEquals(2, after.backup.cloud.syncs)
        // GB buy cloud items; 압축 백업 multiplies the files the next resets pay.
        val bought = e.buyCloud(after, CloudItem.Compression)
        assertEquals(1, bought.backup.cloud.lv(CloudItem.Compression))
        val firstReset = bought.copy(level = r.resetLevel, runEarned = r.levelP(r.resetLevel))
        assertEquals(Math.floor(10 * 1.5 * Math.sqrt(3.0)).toLong(), e.backupFilesNow(firstReset)) // ×1.5 compression × √(1 + 10% × 20 GB)
    }

    @Test
    fun rosterIsTenTiersOfSixBalancedAcrossRegionsAndCategories() {
        val apps = Catalog.apps
        assertEquals(60, apps.size)
        assertEquals(60, apps.map { it.name }.toSet().size)
        for (t in 1..10) assertEquals((0..5).toList(), apps.filter { it.tier == t }.map { it.order }, "tier $t")
        Region.entries.forEach { r -> assertEquals(12, apps.count { it.region == r }, r.label) }
        Catalog.categories(gameExpansion = false).forEach { c -> assertEquals(12, apps.count { it.category == c }, c.label) }
        // The first app of each tier opens in sequence; the tail of a tier may overlap.
        val firstUnlocks = apps.groupBy { it.tier }.values.map { it.first().unlockLevel }
        assertTrue(firstUnlocks.zipWithNext().all { (lower, higher) -> lower < higher })
        apps.groupBy { it.tier }.values.forEach { tier ->
            val unlocks = tier.map { it.unlockLevel }
            assertEquals(unlocks.sorted(), unlocks)
        }
        apps.forEach { assertTrue(Catalog.proLevel.getValue(it.id) > it.unlockLevel, it.id) }
        assertTrue(Catalog.starter.all { Catalog.app(it).tier == 1 })
    }

    @Test
    fun contentPacksAddTiersOnTopWithoutTouchingLaunchContent() {
        val launch = Catalog.apps
        try {
            Catalog.packs = setOf(ContentPack.AiTier)
            assertEquals(66, Catalog.apps.size)
            assertEquals(launch, Catalog.apps.take(60))
            val ai = Catalog.apps.drop(60)
            assertTrue(ai.all { it.tier == 11 && it.unlockLevel > launch.maxOf { a -> a.unlockLevel } })
            assertTrue(e.rules.appPrice(ai.first()) > launch.maxOf { e.rules.appPrice(it) })
            assertEquals(ai.first().unlockLevel + 25, Catalog.proLevel.getValue(ai.first().id))
        } finally {
            Catalog.packs = emptySet()
        }
        assertEquals(60, Catalog.apps.size)
    }

    // Unique effects (docs/bible/15-unique-effects.md) -------------------------------------------

    private fun deckOf(vararg ids: String) = e.newGame(now, 1).copy(appLevels = ids.associateWith { 1 }, active = ids.toList(), level = 60)

    @Test
    fun candyDashChecksTheFourthCompletedSwipeWithLowBattery() {
        val live = Engine(RuleSet.live())
        val apps = listOf("game_dash", "memo")
        val state = live.newGame(now, 5).copy(level = 80, runEarned = live.rules.levelP(80),
            active = apps, appLevels = apps.associateWith { 1 }, swipes = 63, energy = 8, nextChargeAt = now + 60_000,
            rows = listOf(Row(1, RowKind.App, "game_dash", count = 1), Row(2, RowKind.App, "memo", count = 1),
                Row(3, RowKind.App, "game_dash", count = 1)), nextId = 4)
        val fourth = assertNotNull(live.swipe(state, 2, now))
        val fifth = assertNotNull(live.swipe(state.copy(swipes = 64), 2, now))
        val tooFull = assertNotNull(live.swipe(state.copy(energy = 9), 2, now))
        assertEquals(8, fourth.state.energy)
        assertEquals(7, fifth.state.energy)
        assertEquals(8, tooFull.state.energy)
    }

    @Test
    fun valueEffectsFollowTheirConditions() {
        val s = deckOf("memo", "calc", "contacts", "phone", "sms")
        val n = valueOf(4)
        assertEquals(e.earn(s, "memo", n, 0) * valueOf(2), e.earn(s, "memo", n, 0, EarnCtx(direct = true)), "메모 direct ×2")
        val calc = Catalog.app("calc")
        assertEquals(1_000L, e.effectPermille(s, calc, n, 0, EarnCtx()))
        assertEquals(1_000L, e.effectPermille(s, calc, valueOf(2), 1, EarnCtx()))
        assertEquals(1_500L, e.effectPermille(s, calc, valueOf(2), 2, EarnCtx()))
        assertEquals(1_500L, e.effectPermille(s, calc, valueOf(2), 2, EarnCtx(fever = true)))
        // 연락처: two other social apps in the deck -> +30%.
        val alone = deckOf("contacts", "memo", "calc")
        assertEquals(e.earn(alone, "contacts", n, 0).toDouble() * 1.3 * (e.earn(s, "contacts", n, 0).toDouble() / (e.earn(alone, "contacts", n, 0).toDouble() * 1.3)),
            e.earn(s, "contacts", n, 0).toDouble(), 1.0)
        assertEquals(1_300L, e.effectPermille(s, Catalog.app("contacts"), n, 0, EarnCtx()))
    }

    @Test
    fun effectsOnlyWorkInTheDeck() {
        val s = deckOf("alarm", "memo", "weather")
        assertEquals(1_000L, e.effectPermille(s, Catalog.app("photo"), valueOf(4), 0, EarnCtx()))
        assertEquals(e.alertBatteryGain(s), e.alertBatteryGain(deckOf("alarm", "memo", "weather")))
        assertEquals(e.alertBatteryGain(s) + 1, e.alertBatteryGain(deckOf("alarm", "memo", "grab")))
    }

    @Test
    fun touchingPairsIgniteAndCountBonusesUnderRuleB() {
        val match = deckOf("match", "memo", "alarm")
            .copy(rows = rows("memo" to 1, "match" to 1, "alarm" to 1, "match" to 1, "memo" to 1))
        val bursts = e.swipe(match, 102, now)!!.beats.filterIsInstance<Beat.Burst>()
        assertEquals(listOf(3, 4), bursts.map { it.chain })
        assertEquals(listOf(2, 2), bursts.map { it.row.count })

        val green = deckOf("green", "memo", "alarm").copy(rows = rows("green" to 1, "memo" to 1, "green" to 1))
        val result = e.swipe(green, 101, now)!!
        assertEquals(2, result.beats.filterIsInstance<Beat.Burst>().first().row.threshold)
        assertTrue(result.state.feverGaugeBp >= 210)
    }

    @Test
    fun balanceUpdateKeepsPreviouslyUnlockedAppsThroughBothResets() {
        val e = Engine()
        val old = e.newGame(now, 21).copy(rulesVersion = 4, level = 60,
            runEarned = e.rules.levelP(60))
        val loaded = SaveCodec.decode(SaveCodec.encode(old))
        assertTrue(e.unlocked(loaded, "mall"))
        assertTrue(e.unlocked(loaded, "superapp"))
        assertFalse(e.unlocked(loaded, "dance"))
        val migrated = e.tick(loaded, now)
        assertEquals(60, migrated.backup.legacyAppUnlockLevel)
        val reset = e.factoryReset(migrated, now)!!
        assertTrue(e.unlocked(reset, "mall"))
        val syncLevel = e.rules.syncLevel
        val synced = e.sync(reset.copy(level = syncLevel, runEarned = e.rules.levelP(syncLevel),
            backup = reset.backup.copy(resets = e.rules.syncMinResets)), now)!!
        val reloaded = SaveCodec.decode(SaveCodec.encode(synced))
        assertEquals(60, reloaded.backup.legacyAppUnlockLevel)
        assertFalse(e.unlocked(e.newGame(now, 21).copy(level = 60), "mall"))
    }

    @Test
    fun olderSavedRowsAdoptRuleBWithoutChangingCountsOrWallet() {
        val active = e.newGame(now, 11)
        val old = active.copy(rulesVersion = 3, wallet = valueOf(22), rows = active.rows.map { it.copy(threshold = 4) })
        val loaded = e.tick(SaveCodec.decode(SaveCodec.encode(old)), now)
        assertEquals(active.rulesVersion, loaded.rulesVersion)
        assertEquals(active.rows, loaded.rows)
        assertEquals(old.wallet, loaded.wallet)
    }

    @Test
    fun economyEffectsChangePrices() {
        val plain = deckOf("alarm", "memo", "weather").copy(level = 130, wallet = BigInteger.TEN.pow(60))
        val shop = plain.copy(active = plain.active + "shopee", appLevels = plain.appLevels + ("shopee" to 1))
        assertEquals(e.appPrice(plain, "pin") * valueOf(9) / valueOf(10), e.appPrice(shop, "pin"), "쇼피피 −10% on cheaper apps")
        val work = plain.copy(active = plain.active + "glints", appLevels = plain.appLevels + ("glints" to 1))
        assertEquals(e.upgradePrice(plain, "memo") * valueOf(9) / valueOf(10), e.upgradePrice(work, "memo"), "글린츠츠 −10% on work upgrades")
        val store = plain.copy(active = plain.active + "store", appLevels = plain.appLevels + ("store" to 1))
        assertEquals(2, e.buy(store, "pin").appLevels["pin"], "큐글플레이: bought apps start upgraded")
        assertTrue(e.buy(plain.copy(active = plain.active + "travel", appLevels = plain.appLevels + ("travel" to 1)), "pin").boostNext, "트래블로까 arms the next burst")
    }

    @Test
    fun timeEffectsPayOncePerDayAndAfterReturning() {
        val s = deckOf("momo", "memo", "alarm")
        val (back, _) = e.settleOffline(s, 3_600_000L, now + 3_600_000L)
        assertTrue(back.returnBurst)
        assertEquals(3, back.returnSwipes)
        // 모모모: the first burst of a day pays ×3, the second does not.
        val board = s.copy(rows = rows("momo" to 1, "memo" to 2, "alarm" to 1, "memo" to 2, "alarm" to 1, "memo" to 2, "alarm" to 1))
        val first = e.swipe(board, 102, now)!!
        assertEquals(now / 86_400_000L, first.state.dailyBonusDay["momo"])
        val again = e.swipe(board.copy(dailyBonusDay = first.state.dailyBonusDay), 102, now)!!
        assertEquals(first.earned, again.earned * valueOf(3))
    }

    @Test
    fun defenceEffectsHandleInterruptions() {
        val base = deckOf("phone", "memo", "alarm").copy(energy = 5, rows = rows("memo" to 1, "alarm" to 1, "memo" to 1, "alarm" to 1, "memo" to 1, "alarm" to 1, "memo" to 1)
            .toMutableList().also { it[0] = Row(90, RowKind.Call) })
        val o = e.swipe(base, 90, now)!!
        assertEquals(5 - 1 + 2, o.state.energy, "전화: answering a spam call recharges 2")
    }

    @Test
    fun packCloudItemsOpenOneLevelPerThreeResetsAfterTheUpdate() {
        val rich = e.newGame(now, 1, Backup(cloud = Cloud(gb = 1_000_000, syncs = 20)))
        assertEquals(rich, e.buyCloud(rich, CloudItem.AiBoost), "no pack, no item")
        try {
            Catalog.packs = setOf(ContentPack.AiTier)
            assertEquals(rich, e.buyCloud(rich, CloudItem.AiBoost), "banked GB alone does not open it")
            val oneSync = rich.copy(backup = rich.backup.copy(cloud = rich.backup.cloud.copy(packResets = 3)))
            val bought = e.buyCloud(oneSync, CloudItem.AiBoost)
            assertEquals(1, bought.backup.cloud.lv(CloudItem.AiBoost))
            assertEquals(bought, e.buyCloud(bought, CloudItem.AiBoost), "one level per 3 resets")
        } finally {
            Catalog.packs = emptySet()
        }
    }

    @Test
    fun bulkUpgradesSpendLikeSingleOnes() {
        val s = e.newGame(now, 1).copy(wallet = valueOf(10_000))
        val cost = e.upgradeCost(s, "memo", 10)
        val (ten, n) = e.upgradeMany(s.copy(wallet = cost), "memo", 10)
        assertEquals(10, n)
        assertEquals(ZERO, ten.wallet)
        assertEquals(11, ten.appLevels["memo"])
        val (max, m) = e.upgradeMax(s, "memo")
        assertTrue(m > 0 && e.upgradePrice(max, "memo") > max.wallet, "Max stops only when the next level is unaffordable")
        // 모두 강화 buys the lowest affordable level first, regardless of the app's base price.
        val (all, k) = e.upgradeAll(s)
        assertTrue(k > 0)
        val levels = s.active.map { all.appLevels.getValue(it) }
        assertTrue(levels.max() - levels.min() <= 3, "even levels $levels")
    }

    @Test
    fun upgradeAllRaisesTheLowestAffordableAppBeforeACheaperHigherLevel() {
        val low = Catalog.apps.maxBy { e.rules.upgradePrice(it, 1) }.id
        val high = "memo"
        val s = e.newGame(now, 1).copy(active = listOf(high, low), appLevels = mapOf(low to 1, high to 2))
        val price = e.upgradePrice(s, low)
        assertTrue(price > e.upgradePrice(s, high))
        val (one, count) = e.upgradeAll(s.copy(wallet = price))
        assertEquals(1, count)
        assertEquals(mapOf(low to 2, high to 2), one.appLevels)
        val (other, bought) = e.upgradeAll(s.copy(wallet = e.upgradePrice(s, high)))
        assertEquals(1, bought)
        assertEquals(mapOf(low to 1, high to 3), other.appLevels)
    }

    @Test
    fun buyingAllBackupUpgradesTakesOneOfEachThenTheCheapestUntilNothingIsAffordable() {
        val s = e.newGame(now, 1).let { it.copy(backup = it.backup.copy(files = 60, resets = 2)) }
        val all = e.buyBackupAll(s)
        val open = BackupItem.entries.filter { e.backupOpen(all, it) }
        assertTrue(all.backup.items.values.sum() > 4)
        assertTrue(open.all { e.backupPriceExact(all, it) > all.backup.filesExact }, "nothing affordable is left")
        assertTrue(all.backup.items.keys.all { e.backupOpen(s, it) }, "a locked upgrade is never bought")
        var again = s
        while (true) again = open.sortedWith(compareBy({ again.backup.lv(it) > 0 }, { e.backupPriceExact(again, it) })).firstOrNull { e.backupPriceExact(again, it) <= again.backup.filesExact }?.let { e.buyBackup(again, it) } ?: break
        assertEquals(again.backup.items, all.backup.items)
        assertEquals(all, e.buyBackupAll(all))
        val ten = e.buyBackupAll(e.newGame(now, 1, Backup(files = 10, resets = 1)))   // the usual first reset: one of each of the four, nothing left over
        for (item in listOf(BackupItem.Value, BackupItem.FastBoot, BackupItem.StartFunds, BackupItem.Offline)) assertEquals(1, ten.backup.lv(item))
        assertEquals(java.math.BigInteger.ZERO, ten.backup.filesExact)
    }

    @Test
    fun upgradeAllSpendsOnlyOnTheDeck() {
        val stored = "weather"
        val s = e.newGame(now, 1).copy(active = listOf("memo"), appLevels = mapOf("memo" to 5, stored to 1))
        val cheap = e.upgradeAll(s.copy(wallet = e.upgradePrice(s, stored)))
        assertEquals(0, cheap.second, "a stored app is cheaper, but it does not play")
        val (all, n) = e.upgradeAll(s.copy(wallet = e.upgradePrice(s, "memo")))
        assertEquals(1, n)
        assertEquals(mapOf("memo" to 6, stored to 1), all.appLevels)
    }

    @Test
    fun upgradeGrowthCanRiseByTier() {
        val steep = RuleSet(upgradeGrowthPerTierPermille = 20)
        assertEquals(1_300, steep.upgradeGrowth(Catalog.app("memo")))
        assertEquals(1_300 + 20 * 9, steep.upgradeGrowth(Catalog.app("tube")))
        assertEquals(e.rules.upgradeGrowth(Catalog.app("tube")), e.rules.upgradeGrowth(Catalog.app("memo")), "off by default")
    }

    @Test
    fun alertsCostWhileLeftAndHelpWhenSwiped() {
        val s = deckOf("memo", "alarm", "weather").copy(level = 60, energy = 2)
        val low = s.copy(rows = s.rows.toMutableList().also { it[0] = Row(90, RowKind.Alert, alert = Alert.LowBattery) })
        assertEquals(2 - 1 + 2, e.swipe(low, 90, now)!!.state.energy)
        val full = s.copy(rows = s.rows.toMutableList().also { it[0] = Row(91, RowKind.Alert, alert = Alert.Storage) })
        assertEquals(e.rowCount(s) - 1, e.rowCount(full), "저장공간 부족 left: one row less")
        val crash = s.copy(rows = s.rows.toMutableList().also { it[0] = Row(92, RowKind.Alert, app = "memo", alert = Alert.Crash) })
        assertEquals("memo", e.swipe(crash, 92, now)!!.state.crashBoost, "앱 충돌 swiped: memo's next burst ×2")
    }

    @Test
    fun timedCardsDrillAndDoNotDisturb() {
        val s = deckOf("memo", "alarm", "weather").copy(events = setOf(EventCard.Drill, EventCard.Dnd), equipped = listOf(EventCard.Drill, EventCard.Dnd))
        val drill = e.swipe(s.copy(rows = s.rows.toMutableList().also { it[0] = Row(93, RowKind.Event, event = EventCard.Drill) }), 93, now)!!.state
        assertEquals(now + e.rules.drillMs, drill.drillUntil)
        var tapped = drill
        repeat(150) { tapped = e.tapDrill(tapped, now + 1_000) }
        assertEquals(100, tapped.drillTaps, "capped at ×2")
        var d = s
        repeat(5) { d = e.activateDnd(d.copy(dndUntil = 0), now) }
        assertEquals(e.rules.dndPerDay, d.dndUses, "three times a day")
        val on = e.activateDnd(s, now)
        assertEquals(now + e.rules.dndMs, on.dndUntil)
    }

    @Test
    fun numbersUseGlobalShortNotation() {
        fun s(x: String) = short(BigInteger(x))
        assertEquals("999", s("999"))
        assertEquals("1K", s("1000"))
        assertEquals("1.23K", s("1234"))
        assertEquals("12.3K", s("12345"))
        assertEquals("123K", s("123456"))
        assertEquals("82M", s("82000000"))
        assertEquals("1.99B", s("1999999999"))
        assertEquals("4.5T", s("4500000000000"))
        assertEquals("1aa", s("1" + "0".repeat(15)))
        assertEquals("1az", s("1" + "0".repeat(15 + 25 * 3)))
        assertEquals("1ba", s("1" + "0".repeat(15 + 26 * 3)))
    }

    @Test
    fun premiumBudgetMatchesTwelveWeeksOfFreeCredits() {
        val r = RuleSet()
        fun full(tier: Int) = (1..5).sumOf { r.premiumCost(Catalog.apps.first { it.tier == tier }, it) }
        // 84 days of unbroken attendance (2 full boards + 24 days) + daily missions
        val board = r.attendanceBoard.map { it.data }
        val free = 2 * board.sum() + board.take(24).sum() + 84 * r.missionCredits
        // one top-tier app to ★5, or two mid-tier, or four tier-1 apps
        assertTrue(full(10) <= free, "top ${full(10)} vs $free")
        assertTrue(2 * full(5) <= free && 2 * full(6) <= free * 11 / 10, "mid ${full(5)} ${full(6)}")
        assertTrue(4 * full(1) <= free, "low ${full(1)}")
        assertEquals(32_000L, r.premiumPermille(5))
    }

    @Test
    fun accountSurvivesResetAndSyncAndPremiumRaisesValue() {
        val e = Engine(); val shop = Shop(e)
        var s = e.newGame(0, 1).copy(level = 30, runEarned = BigInteger.TEN.pow(14))
        s = shop.credit(s, 1_000)
        val before = e.earn(s, "memo", BigInteger.ONE, 0)
        s = shop.upgradePremium(s, "memo")!!
        assertEquals(1, s.account.stars("memo"))
        assertEquals(before * BigInteger.TWO, e.earn(s, "memo", BigInteger.ONE, 0))
        val after = e.factoryReset(s, 1)!!
        assertEquals(1, after.account.stars("memo"))
        assertEquals(s.account.credits, after.account.credits)
        val synced = e.sync(after.copy(level = e.rules.syncLevel, runEarned = e.rules.levelP(e.rules.syncLevel),
            backup = after.backup.copy(resets = e.rules.syncMinResets)), 2)!!
        assertEquals(1, synced.account.stars("memo"))
    }

    @Test
    fun attendanceAdsAndPassFollowTheirDailyLimits() {
        val e = Engine(); val shop = Shop(e); val day = 86_400_000L
        var s = e.newGame(0, 1)
        repeat(10) { d -> s = shop.claimAttendance(s, d * day); s = shop.claimAttendance(s, d * day + 1) }
        assertEquals(10, s.account.streak)
        assertEquals(RuleSet().attendanceBoard.take(10).sumOf { it.data }, s.account.credits)
        assertEquals(1, s.account.tickets[CreditItem.BackupBoost])
        assertEquals(2 + 1, s.account.tickets[CreditItem.Overclock])
        // one missed day in seven is let go, the next one restarts the board
        assertTrue(shop.attendanceGrace(s, 11 * day))
        s = shop.claimAttendance(s, 11 * day)
        s = SaveCodec.decode(SaveCodec.encode(s))
        assertEquals(11L, s.account.graceDay)
        assertSame(s, shop.claimAttendance(s, 10 * day))
        assertSame(s, shop.claimAttendance(s, 11 * day))
        assertEquals(11, s.account.streak)
        assertFalse(shop.attendanceGrace(s, 13 * day))
        assertEquals(1, shop.claimAttendance(s, 13 * day).account.streak)
        assertEquals(1, shop.claimAttendance(s, 14 * day).account.streak, "two missed days are never let go")
        var kept = s
        for (d in 12..16) kept = shop.claimAttendance(kept, d * day)
        assertEquals(17, shop.claimAttendance(kept, 18 * day).account.streak, "a week later there is one again")
        s = shop.claimAttendance(s, 12 * day + day / 2)
        assertNotNull(shop.useTicket(s, CreditItem.BackupBoost, 12 * day))
        repeat(AdSlot.CreditBox.daily) { s = shop.watchAd(s, AdSlot.CreditBox, 13 * day)!! }
        assertNull(shop.watchAd(s, AdSlot.CreditBox, 13 * day))
        assertNotNull(shop.watchAd(s, AdSlot.CreditBox, 14 * day))
        s = shop.buyPass(s, 10 * day)
        assertTrue(shop.passActive(s, 39 * day) && !shop.passActive(s, 40 * day))
        val boosted = shop.watchAd(s, AdSlot.Boost, 10 * day)!!
        assertTrue(shop.boostActive(boosted, 10 * day + 59 * 60_000) && !shop.boostActive(boosted, 10 * day + 61 * 60_000))
    }

    @Test
    fun spamNeverLocksTheBoard() {
        val e = Engine()
        // A long run that only ever clears spam must still see app rows come back.
        var s = e.newGame(0, 7).copy(level = 30)
        var t = 0L
        var maxSpam = 0
        repeat(400) {
            t += 3_000
            s = e.tick(s, t)
            val target = s.rows.lastOrNull { it.kind == RowKind.Spam }?.id ?: s.rows.last().id
            s = e.swipe(s, target, t)?.state ?: s
            maxSpam = maxOf(maxSpam, s.rows.count { it.kind == RowKind.Spam })
        }
        assertTrue(maxSpam <= RuleSet().spamMax + 1, "spam rows peaked at $maxSpam")
        assertTrue(s.rows.any { it.kind == RowKind.App })
    }

    @Test
    fun wildAndSpamCannotReplayRemovedRowsOrExceedTheWorkLimits() {
        val e = Engine()
        for (seed in 1L..8) {
            var s = e.newGame(0, seed).copy(level = 25, assists = mapOf(Assist.Wild to 5))
            repeat(600) { step ->
                val now = (step + 1) * 3_000L
                s = e.tick(s, now)
                val target = e.bestTarget(s, now) ?: return@repeat
                val move = e.swipe(s, target, now) ?: return@repeat
                val merges = move.beats.filterIsInstance<Beat.Merged>()
                val bursts = move.beats.filterIsInstance<Beat.Burst>()
                assertEquals(merges.size, merges.map { it.fromId }.toSet().size)
                val end = move.beats.filterIsInstance<Beat.ChainEnd>().singleOrNull()
                val arrivals = move.beats.filterIsInstance<Beat.Spawn>()
                assertEquals(arrivals.size, arrivals.map { it.row.id }.toSet().size)
                assertTrue(arrivals.none { new -> s.rows.any { it.id == new.row.id } })
                assertEquals(bursts.size, end?.bursts ?: 0)
                assertTrue(bursts.size <= e.rules.fallBurstLimit)
                assertTrue((end?.steps ?: 0) <= e.rules.fallWorkLimit)
                assertTrue(bursts.none { it.row.kind == RowKind.Spam })
                assertTrue(move.state.rows.size <= e.rules.maxRows)
                assertTrue(move.state.rows.count { it.kind == RowKind.Spam } <= e.rules.spamMax)
                s = move.state
            }
        }
    }

    @Test
    fun fallingRowsEndAtWorkBudgetEvenWhenFeverIsReady() {
        val e = Engine(RuleSet(fallMatchPermille = 1_000, fallSpamStepPermille = 0, fallBurstLimit = 4))
        val state = e.newGame(now, 41).copy(feverGaugeBp = 10_000)
        val move = e.swipe(state, 4, now)!!
        val end = move.beats.filterIsInstance<Beat.ChainEnd>().single()
        assertEquals(ChainEndReason.Cap, end.reason)
        assertEquals(4, end.bursts)
        assertEquals(4, end.chain)
        assertTrue(!move.fever)
        assertEquals(10_000, move.state.feverGaugeBp)
    }

    @Test
    fun fallingPairsOnlySpawnAppsThatAreActiveAndCanNotify() {
        val e = Engine(RuleSet(fallMatchPermille = 1_000, fallSpamStepPermille = 0))
        val state = e.newGame(now, 41)
        val disabled = state.copy(rows = state.rows.toMutableList().also {
            it[it.lastIndex] = Row(it.last().id, RowKind.Alert, app = "alarm", alert = Alert.Crash)
        })
        val unequipped = state.copy(active = listOf("memo", "weather", "calc"), appLevels = state.appLevels + ("calc" to 1))
        for (s in listOf(disabled, unequipped)) {
            val arrivals = e.swipe(s, 4, now)!!.beats.filterIsInstance<Beat.Spawn>()
            assertTrue(arrivals.isNotEmpty())
            assertTrue(arrivals.none { it.row.app == "alarm" })
        }
    }

    @Test
    fun fallingChainReportsSpamAndWorkBudgetSeparately() {
        val rules = RuleSet(fallMatchPermille = 1_000, fallSpamFrom = 1, fallSpamStepPermille = 1_000, fallSpamMaxPermille = 1_000)
        val state = Engine(rules).newGame(now, 41)
        fun outcome(r: RuleSet) = Engine(r).swipe(state, 4, now)!!
        val spam = outcome(rules)
        assertEquals(ChainEndReason.Spam, spam.beats.filterIsInstance<Beat.ChainEnd>().single().reason)
        assertTrue(spam.beats.filterIsInstance<Beat.Spawn>().any { it.row.kind == RowKind.Spam })
        val capped = outcome(rules.copy(fallSpamStepPermille = 0, fallWorkLimit = 3))
        val end = capped.beats.filterIsInstance<Beat.ChainEnd>().single()
        assertEquals(ChainEndReason.Cap, end.reason)
        assertEquals(3, end.steps)
        assertEquals(1, end.bursts)
        val burstCap = outcome(rules.copy(fallSpamStepPermille = 0, fallBurstLimit = 2))
            .beats.filterIsInstance<Beat.ChainEnd>().single()
        assertEquals(ChainEndReason.Cap, burstCap.reason)
        assertEquals(2, burstCap.bursts)
        assertEquals(4, burstCap.steps)
    }

    @Test
    fun feverCanRestartAsSoonAsItsGaugeRefills() {
        val board = e.newGame(now, 1).copy(feverGaugeBp = 10_000)
        val first = e.startFever(board, now)
        assertEquals(now + 10_000, first.feverUntil)
        val refilled = first.copy(feverGaugeBp = 10_000)
        assertEquals(refilled, e.startFever(refilled, now + 9_999))
        assertEquals(now + 20_000, e.startFever(refilled, now + 10_000).feverUntil)
    }

    @Test
    fun majorEventsShareCooldownAndAlternateTypes() {
        val e = Engine(RuleSet(majorEventCooldownMs = 450_000, callEverySwipes = 1))
        val board = e.newGame(0, 1).copy(level = 15, equipped = listOf(EventCard.Drill), swipes = 58)
        val call = e.swipe(board, 4, 10_000)!!.state
        assertEquals("call", call.previousMajorEvent)
        val drillReady = board.copy(swipes = 59, previousMajorEvent = call.previousMajorEvent, nextMajorEventAt = call.nextMajorEventAt)
        val tooSoon = e.swipe(drillReady, 4, 20_000)!!.state
        assertTrue(tooSoon.rows.none { it.event == EventCard.Drill })
        assertTrue(tooSoon.rows.none { it.kind == RowKind.Call })
        val drill = e.swipe(drillReady, 4, 460_000)!!.state
        assertEquals("Drill", drill.previousMajorEvent)
        assertTrue(drill.rows.any { it.event == EventCard.Drill })
        assertTrue(drill.rows.none { it.kind == RowKind.Call })
    }



    @Test
    fun legacyAutoUpgradeRanksRefundExactlyOnce() {
        val state = SaveCodec.encode(e.newGame(now, 11).copy(backup = Backup(
            files = 5, lifetime = 50, cloud = Cloud(gb = 7, lifetime = 20)
        )))
        val legacy = state.replace("\"economy\":2,", "").replace("\"files\":5", "\"files\":5,\"items\":{\"AutoClean\":3}")
            .replace("\"gb\":7", "\"gb\":7,\"items\":{\"CloudAuto\":2}")
        val migrated = SaveCodec.decode(legacy)
        assertEquals(24L, migrated.backup.files)
        assertEquals(31L, migrated.backup.cloud.gb)
        assertEquals(50L, migrated.backup.lifetime)
        assertEquals(20L, migrated.backup.cloud.lifetime)
        assertEquals(migrated, SaveCodec.decode(SaveCodec.encode(migrated)))
    }

    @Test
    fun speedPassKeepsItsMultiplierAndUsesTheSameBatteryClock() {
        val shop = Shop(e)
        val state = shop.buySpeedPass(e.newGame(now, 1).copy(energy = 0), now, SpeedPass.Ultra)
        assertEquals(8_000L, e.speedPermille(state, now))
        assertEquals(now + 60_000, e.tick(state, now).nextChargeAt)
        assertEquals(1_000L, e.speedPermille(state, now + 31 * 86_400_000L))
    }

    @Test
    fun prestigeBonusDoesNotOverflowLateGameFiles() {
        val e = Engine(); val shop = Shop(e)
        var s = e.newGame(0, 1)
        s = shop.buySpeedPass(s, 0, SpeedPass.Ultra).copy(level = 401, runEarned = BigInteger.TEN.pow(180))
        val plain = e.backupFilesExact(s)
        assertTrue(plain > BigInteger.valueOf(Long.MAX_VALUE), "late game pays $plain files")
        val after = e.factoryReset(s, 1)!!
        assertEquals(plain * BigInteger.valueOf(4), after.backup.filesExact)
        assertEquals(after, SaveCodec.decode(SaveCodec.encode(after)))
    }

    @Test
    fun phaseTwoEffectsWork() {
        val e = Engine(); val day = 86_400_000L
        fun deck(vararg ids: String, rows: List<Row>) = e.newGame(0, 3).copy(level = 90, appLevels = ids.associateWith { 1 }, active = ids.toList(), rows = rows)
        fun app(id: Long, a: String, n: Int) = Row(id, RowKind.App, a, count = n, threshold = e.rules.threshold)
        // 날씨: first swipe of the day adds one to its rows (once).
        val w = deck("weather", "memo", "alarm", rows = listOf(app(1, "weather", 1), app(2, "memo", 1), app(3, "alarm", 1)))
        val w1 = e.swipe(w, 3, day)!!.state
        assertEquals(2, w1.rows.first { it.id == 1L }.count)
        assertEquals(2, e.swipe(w1, 2, day + 1)!!.state.rows.first { it.id == 1L }.count)
        // 큐글맵스: merges with a different app.
        val m = deck("maps", "memo", rows = listOf(app(1, "maps", 2), Row(2, RowKind.Event, event = EventCard.Otp), app(3, "memo", 2)))
        val mixed = assertNotNull(e.swipe(m, 2, day, visuals = true))
        assertTrue(mixed.beats.any { it is Beat.Merged && it.into.app == "maps" })
        assertTrue("maps" in mixed.beats.filterIsInstance<Beat.Burst>().first().effects)
        assertEquals(assertNotNull(e.swipe(m, 2, day)).state, mixed.state)
        val same = m.copy(rows = m.rows.take(2) + app(3, "maps", 2))
        assertTrue("maps" !in assertNotNull(e.swipe(same, 2, day, visuals = true)).beats.filterIsInstance<Beat.Burst>().first().effects)
        // 코코아T: two arrivals meet the taxi that was already at the top, so the merged row pulls a third taxi.
        val taxi = Engine(e.rules.copy(fallMatchPermille = 1_000, fallBurstLimit = 2))
        val c = deck("ctaxi", "memo", "alarm", rows = listOf(app(1, "ctaxi", 2), app(2, "memo", 1), app(3, "alarm", 1), app(4, "memo", 1)))
        val c1 = taxi.swipe(c, 3, day, visuals = true)!!
        val arrivals = c1.beats.filterIsInstance<Beat.Spawn>().map { it.row }
        assertEquals(2, arrivals.count { it.app == "ctaxi" })
        val joined = c1.beats.filterIsInstance<Beat.Merged>().filter { it.into.app == "ctaxi" }
        assertEquals(2, joined.size)
        assertEquals(2 + arrivals.sumOf { it.count }, c1.beats.filterIsInstance<Beat.Burst>().single { it.row.app == "ctaxi" }.row.count)
        // 와이: social apps grow with its bursts; 듀오링구 grows with the login streak.
        val y = deck("why", "chat", rows = listOf(app(1, "why", 2), app(2, "memo", 1), app(3, "why", 2)))
        assertEquals(1, e.swipe(y, 2, day)!!.state.whyStacks)
        val duo = e.newGame(0, 1)
        val streak = duo.withAccount { it.copy(streak = 10) }
        assertEquals(e.earn(duo, "duo", BigInteger.ONE, 0) * BigInteger.valueOf(12) / BigInteger.TEN, e.earn(streak, "duo", BigInteger.ONE, 0))
    }

    @Test
    fun saveRoundTripsAPlayedGameAndReadsOldSaves() {
        val e = Engine(); val shop = Shop(e)
        var s = e.newGame(0, 5)
        var t = 0L
        repeat(200) { t += 3_000; s = e.tick(s, t); e.bestTarget(s, t)?.let { id -> e.swipe(s, id, t)?.let { s = it.state } } }
        s = shop.claimAttendance(shop.credit(s, 500), t)
        s = shop.upgradePremium(s, "memo") ?: s
        s = shop.buySpeedPass(s, t, SpeedPass.Turbo)
        val text = SaveCodec.encode(s)
        assertEquals(s, SaveCodec.decode(text))
        // A save from before monetization existed: no account at all.
        val old = text.replace(Regex(""","account":\{.*?"speedPassUntil":\d+[^}]*}"""), "")
        assertEquals(0, SaveCodec.decode(old).let { it.backup.cloud.account.stars("zzz") })
        assertTrue(text.length < 20_000, "save is ${text.length} chars")
    }

    @Test
    fun missionsAndAchievementsTrackPlay() {
        val e = Engine(); val meta = Meta(e); val shop = Shop(e)
        var s = e.newGame(0, 9)
        var t = 0L
        repeat(400) { t += 60_000; s = e.tick(s, t); e.bestTarget(s, t)?.let { id -> e.swipe(s, id, t)?.let { o -> s = meta.record(o.state, o, t) } } }
        assertEquals(3, meta.missionsFor(t).size)
        assertTrue(s.account.stats["Swipes"]!! > 100 && s.account.stats["Bursts"]!! > 0)
        if (meta.missionsDone(s, t)) assertNotNull(meta.claimMissions(shop, s, t)) else assertNull(meta.claimMissions(shop, s, t))
        val reset = meta.reset(s.copy(level = 30), t)!!
        assertTrue("초기화 입문" in reset.account.titles)
        assertEquals(1, reset.account.pieces)
        // tomorrow's progress starts at zero
        assertEquals(0, meta.missionProgress(reset, Mission.Swipes, t + 86_400_000L))
    }

    @Test
    fun claimsArePaidOnce() {
        val e = Engine(); val shop = Shop(e)
        val s = e.newGame(0, 1)
        val once = shop.claimOnce(s, "gpa.1234") { shop.credit(it, 550, bought = true) }!!
        assertEquals(550, once.account.credits)
        assertNull(shop.claimOnce(once, "gpa.1234") { shop.credit(it, 550, bought = true) })
        assertEquals(once, SaveCodec.decode(SaveCodec.encode(once)))
    }

    @Test
    fun fxPlanFollowsTheLadderAndRespectsReducedMotion() {
        val e = Engine()
        var s = e.newGame(0, 4)
        var t = 0L
        var best: SwipeOutcome? = null
        repeat(300) { t += 3_000; s = e.tick(s, t); e.bestTarget(s, t)?.let { id -> e.swipe(s, id, t)?.let { o -> s = o.state; if (o.chain > (best?.chain ?: 0)) best = o } } }
        val o = best!!
        val plan = FxPlan.plan(o)
        assertEquals(o.beats.count { it is Beat.Burst }, plan.count { it.kind == CueKind.Shatter })
        assertTrue(plan.zipWithNext().all { (a, b) -> a.atMs <= b.atMs })
        assertTrue(plan.any { it.kind == CueKind.Payoff })
        assertTrue(plan.filter { it.kind == CueKind.Sound }.all { it.sound != null })
        val calm = FxPlan.plan(o, reducedMotion = true)
        assertTrue(calm.none { it.kind == CueKind.Shake || it.kind == CueKind.ScreenCrack || it.kind == CueKind.Flash })
        assertEquals(80, FxPlan.step(12).hitStopMs)
        // every sound id the planner can name exists as a file
        val ids = plan.mapNotNull { it.sound } + listOf("notify.spam", "phone.buzz.ring", "notify.event", "phone.buzz") +
            Catalog.forRules(RuleSet.live()).map { FxPlan.arrivalSound(Row(1, RowKind.App, it.id)) } + "ui.levelup"
        val dir = java.io.File("../assets-src/sfx")
        ids.distinct().forEach { id -> assertTrue(java.io.File(dir, "$id.ogg").exists() || java.io.File(dir, "cc0/$id.ogg").exists(), "missing sound $id") }
    }
}
