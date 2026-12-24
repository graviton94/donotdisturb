package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ONE
import java.math.BigInteger.TEN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class InfiniteGrowthTest {
    private val engine = Engine()
    private val shop = Shop(engine)
    private val now = 200L * DAY_MS + 600_000
    private fun veteran() = GrowthProgress.begin(engine.newGame(1, 12), 1)
        .copy(earnRate = BigInteger.valueOf(1_000))

    @Test fun paidFactoryResetOffersNewlyOpenedSyncWithoutTakingIt() {
        val rules = RuleSet.live()
        val live = Engine(rules)
        val s = SaveCodec.decode(SaveCodec.encode(syncOfferFixture(live, now)))
        fun json(value: String) = Json.parseToJsonElement(value).jsonObject

        val session = WebSession(live, s, now)
        assertEquals("false", json(session.syncPlan(now)).getValue("ok").jsonPrimitive.content)
        val reset = json(session.reset(now))
        assertEquals("true", reset.getValue("ok").jsonPrimitive.content)
        val offer = reset.getValue("syncOffer").jsonObject
        assertEquals("3200", offer.getValue("gb").jsonPrimitive.content)
        assertEquals(rules.syncMinResets, session.state.backup.resets)
        assertEquals(4, session.state.backup.cloud.syncs)
        assertEquals(s.backup.cloud.gbExact, session.state.backup.cloud.gbExact)
        assertNull(json(session.snapshot(now))["syncOffer"])
        val terms = json(session.syncPlan(now))
        assertEquals("true", terms.getValue("ok").jsonPrimitive.content)
        assertEquals(offer.getValue("gb"), terms.getValue("paidGb"))
        assertEquals(s.backup.cloud.gbExact, session.state.backup.cloud.gbExact)
        val quoteId = terms.getValue("quoteId").jsonPrimitive.content
        val confirmed = json(session.sync(now, quoteId = quoteId))
        assertEquals("true", confirmed.getValue("ok").jsonPrimitive.content)
        assertEquals(offer.getValue("gb"), confirmed.getValue("prestigeReceipt").jsonObject.getValue("paid"))
        assertEquals(offer.getValue("gbShort"), confirmed.getValue("prestigeReceipt").jsonObject.getValue("paidShort"))
        assertEquals(5, session.state.backup.cloud.syncs)
        assertEquals(0, session.state.backup.resets)
        assertEquals("false", json(session.sync(now, quoteId = quoteId)).getValue("ok").jsonPrimitive.content)

        val blocked = s.copy(prestigeRhythm = s.prestigeRhythm.copy(cycleStartedAt = now))
        assertNull(json(WebSession(live, blocked, now).reset(now))["syncOffer"])
        val tooFewResets = s.copy(backup = s.backup.copy(resets = rules.syncMinResets - 2))
        assertNull(json(WebSession(live, tooFewResets, now).reset(now))["syncOffer"])
    }

    @Test fun prestigePreviewMatchesSpendablePayoutWithBoostPassAndExpiry() {
        val rules = engine.rules
        val base = veteran().copy(level = rules.syncLevel, runEarned = rules.levelP(rules.syncLevel),
            backup = Backup(files = 30, resets = rules.syncMinResets, cloud = Cloud(gb = 75)))
        val plain = base.withAccount { it.copy(backupBoost = true) }
        fun quote(state: GameState, at: Long) = Json.parseToJsonElement(WebSession(engine, state, at).snapshot(at))
            .jsonObject.getValue("prestigePayout").jsonObject
        fun amount(offer: kotlinx.serialization.json.JsonObject, key: String) = offer.getValue(key).jsonPrimitive.content.toBigInteger()

        val locked = quote(veteran(), now)
        assertEquals(BigInteger.ZERO, amount(locked, "files"))
        assertEquals(BigInteger.ZERO, amount(locked, "gb"))
        for (pass in SpeedPass.entries) {
            val entitled = shop.buySpeedPass(plain, now, pass)
            val offer = quote(entitled, now)
            val reset = assertNotNull(engine.factoryReset(entitled, now))
            val synced = assertNotNull(engine.sync(entitled, now))
            assertTrue(amount(offer, "files") > engine.backupFilesExact(entitled))
            assertTrue(amount(offer, "gb") > engine.cloudGbExact(entitled, now))
            assertEquals(reset.backup.filesExact - entitled.backup.filesExact, amount(offer, "files"))
            assertEquals(synced.backup.cloud.gbExact - entitled.backup.cloud.gbExact, amount(offer, "gb"))
            assertEquals(engine.cloudGbExact(entitled, now), synced.backup.cloud.lifetimeExact - entitled.backup.cloud.lifetimeExact)
            val expiry = entitled.account.speedPassUntil
            assertEquals(quote(plain, expiry), quote(entitled, expiry))
        }
    }

    @Test fun levelAndRankAreMonotoneAtTheSeamsAndAtLargeValues() {
        val rules = engine.rules
        for (level in listOf(125, 399, 400, 401, 402, 9_999, 10_000)) {
            val target = rules.levelP(level)
            assertTrue(target > rules.levelP(level - 1))
            assertEquals(level - 1, rules.levelFor(target - ONE, 0))
            assertEquals(level, rules.levelFor(target, 0))
        }
        assertEquals("aaa", suffix(5 + 26 * 26))
        val app = Catalog.app("memo")
        val state = veteran().copy(appLevels = mapOf(app.id to 5_000), wallet = rules.upgradePrice(app, 5_000))
        val next = engine.upgrade(state, app.id)
        assertEquals(5_001, next.appLevels[app.id])
        assertEquals(BigInteger.ZERO, next.wallet)
        assertTrue(rules.upgradePrice(app, 5_001) > rules.upgradePrice(app, 5_000))
        val (a, b) = rules.baseValue(app, 5_000, Backup())
        val (c, d) = rules.baseValue(app, 5_001, Backup())
        assertTrue(c * b > a * d)
        assertEquals(next, SaveCodec.decode(SaveCodec.encode(next)))
    }

    @Test fun largeFilesGbAndTheirShopSpendPersistAcross500Resets() {
        var s = veteran()
        for (n in 1..500) {
            val level = 401 + n * 2
            val ready = s.copy(level = level, runEarned = engine.rules.levelP(level))
            val delta = engine.backupFilesExact(ready)
            assertTrue(delta.signum() > 0, "reset $n")
            val next = assertNotNull(engine.factoryReset(ready, now + n))
            assertEquals(s.backup.filesExact + delta, next.backup.filesExact, "reset $n")
            s = next
        }
        assertEquals(500, s.backup.resets)
        assertTrue(s.backup.lifetimeExact > BigInteger.valueOf(Long.MAX_VALUE))
        val ready = s.copy(level = 1_500, runEarned = engine.rules.levelP(1_500))
        val firstGb = engine.cloudGbExact(ready)
        assertTrue(firstGb > BigInteger.valueOf(Long.MAX_VALUE))
        val synced = assertNotNull(engine.sync(ready, now))
        assertEquals(firstGb, synced.backup.cloud.gbExact)
        val price = engine.cloudPriceExact(synced, CloudItem.SyncValue)
        assertEquals(firstGb - price, engine.buyCloud(synced, CloudItem.SyncValue).backup.cloud.gbExact)
        val loaded = SaveCodec.decode(SaveCodec.encode(synced))
        assertEquals(synced, loaded)
        assertTrue(engine.rules.prestigePriceExact(2, 2_600, 5_000) > TEN.pow(1_000))
    }

    @Test fun adaptiveGoalsLockAndClaimsUseRecentIncomeOnce() {
        val old = veteran()
        assertFalse(GrowthProgress.active(old, 83 * DAY_MS))
        val state = GrowthProgress.lockPeriodAtEntry(old, now)
        val p = GrowthProgress.period(state, now, false)
        val w = GrowthProgress.period(state, now, true)
        assertEquals(p, GrowthProgress.period(state.copy(level = 10_000, earnRate = TEN.pow(200)), now, false))
        assertTrue(w.goals.values.sum() > p.goals.values.sum())
        val complete = state.withAccount { it.copy(dailyGoals = p.copy(progress = p.goals)) }
        val reward = assertNotNull(GrowthProgress.claimMission(shop, complete, now, false))
        assertEquals(BigInteger.valueOf(5_000), reward.runEarned - complete.runEarned)
        assertNull(GrowthProgress.claimMission(shop, reward, now, false))
        assertFalse(GrowthProgress.period(reward, now + DAY_MS, false).claimed)
        assertEquals(BigInteger.valueOf(10_000), IncomeRewards.amount(complete, 10_000))
    }

    @Test fun rankLegacyTitleMigratesAndOnlyTheNextRankPays() {
        val a = Achievement.FirstReset
        val old = veteran().withAccount { it.copy(titles = setOf(a.title),
            achievementCounts = mapOf(a.name to 2)) }
        assertEquals(1, GrowthProgress.achievement(old, a).rank)
        val granted = assertNotNull(GrowthProgress.claimAchievement(shop, old, a, now))
        assertEquals(2, GrowthProgress.achievement(granted, a).rank)
        assertEquals(BigInteger.valueOf(4), GrowthProgress.achievement(granted, a).nextGoal)
        assertEquals(1, granted.account.pieces)
        assertNull(GrowthProgress.claimAchievement(shop, granted, a, now))
    }

    @Test fun achievementTargetsRemainClaimablePastLong() {
        val achievement = Achievement.Pro10
        val s = veteran().withAccount {
            it.copy(titles = setOf(achievement.title), achievementRanks = mapOf(achievement.name to 1_000),
                achievementCounts = mapOf(achievement.name to Long.MAX_VALUE),
                achievementWideCounts = mapOf(achievement.name to BigInteger.TEN.shiftLeft(1_000)))
        }
        val loaded = SaveCodec.decode(SaveCodec.encode(s))
        val next = assertNotNull(GrowthProgress.claimAchievement(shop, loaded, achievement, now))
        assertEquals(1_001, GrowthProgress.achievement(next, achievement).rank)
        assertEquals(0, next.account.pieces)
        assertEquals(BigInteger.valueOf(8_000), next.runEarned)
    }

    @Test fun cadenceRequiresManualPlayAndUsesOneClockPerPrestigeLayer() {
        val cultivated = GrowthProgress.lockPeriodAtEntry(veteran(), now)
        val prep = cultivated.copy(level = 75, runActiveMs = 60 * 60_000L,
            cycleActiveMs = 30 * 60_000L,
            prestigeRhythm = PrestigeRhythm(windows = 3, latestRate = .02, peakRate = .2, previousRun = PrestigeRun(75, BigInteger.TEN),
                latestRun = PrestigeRun(76, BigInteger.TEN)), backup = cultivated.backup.copy(
                resets = engine.rules.syncMinResets, lifetime = 10_000_000, cloud = cultivated.backup.cloud.copy(lifetime = 500)))
        assertTrue(engine.resetCadenceReady(prep))
        assertTrue(engine.syncCadenceReady(prep))
        assertEquals(BigInteger.valueOf(2_000_000), engine.backupFilesExact(prep))
        assertEquals(BigInteger.valueOf(250), engine.cloudGbExact(prep))
        val fresh = assertNotNull(engine.factoryReset(prep, now))
        assertEquals(0L, fresh.runActiveMs)
        assertEquals(prep.cycleActiveMs, fresh.cycleActiveMs)
        val synced = assertNotNull(engine.sync(prep, now))
        assertEquals(0L, synced.cycleActiveMs)
        assertEquals(0L, synced.runActiveMs)
        val first = assertNotNull(engine.swipe(fresh, fresh.rows.first().id, now + 3000)).state
        val second = assertNotNull(engine.swipe(first, first.rows.first().id, now + 6000)).state
        assertEquals(3_000L, second.runActiveMs)
        val third = assertNotNull(engine.swipe(second, second.rows.first().id, now + DAY_MS)).state
        assertEquals(3_000L, third.runActiveMs)
        assertEquals(3_000L, SaveCodec.decode(SaveCodec.encode(third)).runActiveMs)
    }

    @Test fun eventQueueRejectsOverlapAndDoesNotAffectNewUsers() {
        val json = """{"schedule":[{"id":"clean_relay","startAt":${now - 1},"endAt":${now + 2}},
              {"id":"burst_workshop","startAt":${now + 2},"endAt":${now + DAY_MS}}]}"""
        val tuning = LiveTuning.parse(json)
        assertEquals(LiveEvent.CleanRelay, tuning.eventAt(now)?.event)
        assertEquals(LiveEvent.BurstWorkshop, tuning.eventAt(now + 2)?.event)
        assertEquals(null, tuning.eventAt(now + DAY_MS))
        val overlap = json.replaceAfter("burst_workshop", json.substringAfter("burst_workshop")
            .replace((now + 2).toString(), now.toString()))
        assertTrue(LiveTuning.parse(overlap).schedule.isEmpty())
        val base = GrowthProgress.begin(engine.newGame(now, 56).copy(level = 124, earnRate = TEN.pow(14)), now)
        val event = Engine(tuning = tuning)
        for (row in base.rows) {
            assertEquals(engine.swipe(base, row.id, now)?.earned, event.swipe(base, row.id, now)?.earned)
        }
    }

    @Test fun rotatingRankedRulesAreSharedAndPlayTheOwnDeck() {
        val rules = (0..6).map { ChallengeRule.today(now + it * DAY_MS) }
        assertEquals(7, rules.distinct().size)
        val s = veteran().withAccount { it.copy(premium = mapOf("memo" to 5), credits = 9_000) }
        val a = WebSession(state = s, now = now)
        val b = WebSession(state = engine.newGame(now, 497), now = now)
        fun payload(response: String) = Json.parseToJsonElement(response).jsonObject
        assertEquals(payload(a.challengeStartV2(now))["rule"], payload(b.challengeStartV2(now))["rule"])
        assertEquals(s.active, a.state.active)
        assertEquals(5, a.state.account.stars("memo"))
        assertEquals(0, a.state.account.credits)
        fun power(w: WebSession) = payload(w.snapshot(now))["challengeV2"]!!.jsonObject["power"]!!.jsonPrimitive.content.toInt()
        assertTrue(power(a) > power(b))
        val first = a.state.rows.first().id
        assertEquals("false", payload(a.fever(now + 1))["ok"]!!.jsonPrimitive.content)
        assertEquals("true", payload(a.swipe(first, now + 1))["ok"]!!.jsonPrimitive.content)
        assertEquals("false", payload(a.swipe(a.state.rows.first().id, now + 60_000))["ok"]!!.jsonPrimitive.content)
        assertNotNull(payload(a.challengeEnd(now + 61_000))["weeklyPoints"])
        assertEquals(9_000, a.state.account.credits)
        val next = WebSession(state = s, now = now)
        assertEquals("false", payload(next.challengeStartV2((dayOf(now) + 1) * DAY_MS - 5))["ok"]!!.jsonPrimitive.content)
    }

    @Test fun growthReserveReleasesOncePerUtcDayAndCarriesAcrossPrestige() {
        val reserve = BigInteger.valueOf(10_000)
        val s = veteran().copy(level = 124).withAccount { it.copy(growthReserve = reserve) }

        val first = assertNotNull(engine.swipe(s, s.rows.first().id, now))
        assertEquals(BigInteger.valueOf(2_000), first.reserveReleased)
        assertEquals(s.wallet + first.walletPaid, first.state.wallet)
        assertEquals(s.wallet + reserve + first.earned, first.state.wallet + first.state.account.growthReserve)
        val second = assertNotNull(engine.swipe(first.state, first.state.rows.first().id, now + 20_000))
        assertEquals(BigInteger.ZERO, second.reserveReleased)
        val nextDay = assertNotNull(engine.swipe(second.state, second.state.rows.first().id, now + DAY_MS))
        assertEquals(second.state.account.growthReserve / BigInteger.valueOf(5), nextDay.reserveReleased)

        val ready = nextDay.state.copy(level = 124, runEarned = engine.rules.levelP(124),
            backup = nextDay.state.backup.copy(resets = engine.rules.syncMinResets))
        val loaded = SaveCodec.decode(SaveCodec.encode(ready))
        assertEquals(ready.account.growthReserve, loaded.account.growthReserve)
        assertEquals(ready.account.growthReserveDay, loaded.account.growthReserveDay)
        for (reset in listOf(engine.factoryReset(loaded, now + DAY_MS), engine.sync(loaded, now + DAY_MS))) {
            assertEquals(loaded.account.growthReserve, assertNotNull(reset).account.growthReserve)
        }
        val novice = engine.newGame(now, 12).copy(level = 124)
        val opening = assertNotNull(engine.swipe(novice, novice.rows.first().id, now))
        assertEquals(BigInteger.ZERO, opening.reserveAdded)
        assertEquals(opening.earned, opening.walletPaid)
    }

    @Test fun megaPilotBindsOnlyTheAdaptiveBonusToItsOwnPhysicalBurst() {
        val pilot = Engine(engine.rules.copy(megaBurstBonusPilot = true))
        val state = veteran().copy(level = 94, runEarned = engine.rules.levelP(94), earnRate = TEN.pow(28),
            appLevels = mapOf("alarm" to 1, "mega" to 100), active = listOf("alarm", "mega"),
            rows = listOf(Row(1, RowKind.App, "mega", count = engine.rules.threshold - 1),
                Row(2, RowKind.App, "alarm", count = 1), Row(3, RowKind.App, "mega", count = 1)), nextId = 4)
            .withAccount { it.copy(growthEpochDay = dayOf(now)) }
        val active = state.withAccount { it.copy(growthEpochDay = 0) }
        val normal = assertNotNull(engine.swipe(active, 2, now))
        val bounded = assertNotNull(pilot.swipe(active, 2, now))
        val megaBursts = normal.beats.filterIsInstance<Beat.Burst>().filter { it.valueApp == "mega" }
        assertTrue(megaBursts.isNotEmpty())
        assertEquals(IncomeRewards.amount(active, 2_000) * BigInteger.valueOf(megaBursts.size.toLong()), normal.megaBonusOffered)
        assertEquals(megaBursts.fold(BigInteger.ZERO) { sum, burst ->
            sum + (burst.earned * BigInteger.TWO / BigInteger.valueOf(5)).min(IncomeRewards.amount(active, 2_000))
        }, bounded.megaBonusOffered)
        assertTrue(bounded.megaBonusOffered < normal.megaBonusOffered)
        assertTrue(bounded.state.earnRate < normal.state.earnRate)
        assertEquals(megaBursts, bounded.beats.filterIsInstance<Beat.Burst>().filter { it.valueApp == "mega" })
        val lowRate = active.copy(earnRate = ONE)
        assertEquals(engine.swipe(lowRate, 2, now), pilot.swipe(lowRate, 2, now))
        assertEquals(engine.swipe(state, 2, now), pilot.swipe(state, 2, now))
    }

    @Test fun growthRulesCapOnlyTheAdaptiveMegaBonusAndLeaveEverythingElseAlone() {
        val rules = RuleSet.growthV1()
        val capped = Engine(rules)
        val open = Engine(rules.copy(megaBurstBonusPilot = false))
        val rows = listOf(Row(1, RowKind.App, "mega", count = rules.threshold - 1),
            Row(2, RowKind.App, "alarm", count = 1), Row(3, RowKind.App, "mega", count = 1))
        val late = veteran().copy(level = 94, runEarned = rules.levelP(94), earnRate = TEN.pow(12),
            appLevels = mapOf("alarm" to 1, "mega" to 100), active = listOf("alarm", "mega"), rows = rows, nextId = 4)
            .withAccount { it.copy(growthEpochDay = 0) }
        val before = assertNotNull(open.swipe(late, 2, now))
        val after = assertNotNull(capped.swipe(late, 2, now))
        val mega = after.beats.filterIsInstance<Beat.Burst>().filter { it.valueApp == "mega" }
        assertTrue(mega.isNotEmpty())
        val cap = mega.fold(BigInteger.ZERO) { sum, b ->
            sum + b.earned * BigInteger.valueOf(rules.megaBurstBonusPermille.toLong()) / BigInteger.valueOf(1_000) }
        assertTrue(before.megaBonusOffered > cap)
        assertEquals(cap, after.megaBonusOffered)
        assertEquals(before.beats, after.beats)
        assertEquals(before.state.earnRate, after.state.earnRate)
        assertEquals(before.state.lastBurstP, after.state.lastBurstP)
        assertTrue(after.earned < before.earned)
        assertTrue(after.earned.signum() > 0)
        // Before late growth the bonus is a fixed amount from the app's price, so the cap does not apply.
        val early = late.copy(level = 93, runEarned = rules.levelP(93)).withAccount { it.copy(growthEpochDay = dayOf(now)) }
        assertEquals(open.swipe(early, 2, now), capped.swipe(early, 2, now))
    }

    @Test fun adaptiveMegaCashCanBeIsolatedFromRateEchoAndTheNextOtp() {
        val pilot = Engine(engine.rules.copy(megaIncomeIsolationPilot = true))
        val ids = listOf("alarm", "mega", "momo")
        val state = veteran().copy(level = 94, runEarned = engine.rules.levelP(94), earnRate = TEN.pow(25),
            appLevels = ids.associateWith { 1 }, active = ids, drillUntil = now + 30_000, drillTaps = 27,
            rows = listOf(Row(1, RowKind.App, "mega", count = engine.rules.threshold - 1),
                Row(2, RowKind.App, "alarm", count = 1), Row(3, RowKind.App, "mega", count = 1)), nextId = 4)
        val live = assertNotNull(engine.swipe(state, 2, now))
        val isolated = assertNotNull(pilot.swipe(state, 2, now))
        assertTrue(live.megaBonusOffered.signum() > 0)
        assertEquals(live.megaBonusOffered, isolated.megaBonusOffered)
        assertEquals(live.beats, isolated.beats)
        assertEquals(live.state.wallet, isolated.state.wallet)
        assertEquals(live.state.runEarned, isolated.state.runEarned)
        assertTrue(isolated.state.lastBurstP < live.state.lastBurstP)
        assertTrue(isolated.state.earnRate < live.state.earnRate)
        assertTrue(isolated.state.lastEarned < live.state.lastEarned)
        assertEquals(isolated.state.lastEarned, isolated.state.bestSwipe)

        fun otp(model: Engine, after: GameState): BigInteger {
            val restored = SaveCodec.decode(SaveCodec.encode(after))
            val fixture = restored.copy(rows = listOf(Row(99, RowKind.Event, event = EventCard.Otp)), nextId = 100)
            val swipe = assertNotNull(model.swipe(fixture, 99, now + 3_000))
            return swipe.beats.filterIsInstance<Beat.Swiped>().first().earned
        }
        assertEquals(isolated.state.lastEarned * TEN, otp(pilot, isolated.state))
        assertTrue(otp(pilot, isolated.state) < otp(engine, live.state))
    }

    @Test fun partialMegaFeedbackChangesOnlyTheRecentIncomeSampleOnTheSameSwipe() {
        val rules = RuleSet.live()
        val live = Engine(rules)
        val partial = Engine(rules.copy(megaRateFeedbackPermille = 500))
        val rateOnlyZero = Engine(rules.copy(megaRateFeedbackPermille = 0))
        val oldIsolation = Engine(rules.copy(megaIncomeIsolationPilot = true))
        val ids = listOf("alarm", "mega", "momo")
        val state = GrowthProgress.begin(live.newGame(1, 5), 1).copy(level = 94, runEarned = rules.levelP(94),
            earnRate = TEN.pow(25), drillUntil = now + 30_000, drillTaps = 27,
            active = ids, appLevels = ids.associateWith { 1 }, rows = listOf(
                Row(1, RowKind.App, "mega", count = 1), Row(2, RowKind.App, "alarm", count = 1),
                Row(3, RowKind.App, "mega", count = 1)), nextId = 4)
        val normal = assertNotNull(live.swipe(state, 2, now, visuals = true))
        val half = assertNotNull(partial.swipe(state, 2, now, visuals = true))
        val zero = assertNotNull(rateOnlyZero.swipe(state, 2, now, visuals = true))
        val isolated = assertNotNull(oldIsolation.swipe(state, 2, now, visuals = true))
        assertTrue(normal.megaBonusOffered.signum() > 0)
        for (damped in listOf(half, zero)) {
            assertEquals(normal, damped.copy(state = damped.state.copy(earnRate = normal.state.earnRate)))
        }
        assertEquals(isolated.state.earnRate, zero.state.earnRate)
        assertTrue(zero.state.earnRate < half.state.earnRate && half.state.earnRate < normal.state.earnRate)
        assertTrue((half.state.earnRate * BigInteger.TWO - normal.state.earnRate - zero.state.earnRate).abs() <= BigInteger.TWO)
        assertEquals(isolated, Engine(rules.copy(megaRateFeedbackPermille = 500, megaIncomeIsolationPilot = true))
            .swipe(state, 2, now, visuals = true))
        val restored = SaveCodec.decode(SaveCodec.encode(half.state))
        val otp = restored.copy(rows = listOf(Row(99, RowKind.Event, event = EventCard.Otp)), nextId = 100)
        val next = assertNotNull(partial.swipe(otp, 99, now + 3_000))
        assertEquals(normal.state.lastEarned * TEN, next.beats.filterIsInstance<Beat.Swiped>().first().earned)
    }

    @Test fun repeatedMegaFeedbackLeavesTheOrdinarySingleBurstSampleIntact() {
        val rules = RuleSet.live().copy(fallingChains = false)
        val live = Engine(rules)
        val peak = Engine(rules.copy(megaRateFeedbackPermille = 500, megaRateFeedbackFromBursts = 2))
        val base = GrowthProgress.begin(live.newGame(1, 19), 1).copy(level = 94, runEarned = rules.levelP(94),
            earnRate = TEN.pow(24), active = listOf("mega", "alarm", "memo"), appLevels = mapOf("mega" to 1, "alarm" to 1, "memo" to 1))
        fun withRows(vararg apps: String) = base.copy(rows = apps.mapIndexed { i, app ->
            Row(i + 1L, RowKind.App, app, count = 1)
        }, nextId = apps.size + 1L)
        val one = withRows("mega", "alarm", "mega")
        assertEquals(assertNotNull(live.swipe(one, 2, now)), peak.swipe(one, 2, now))

        val multiple = withRows("mega", "memo", "mega", "alarm", "mega", "memo", "mega")
        val normal = assertNotNull(live.swipe(multiple, 4, now))
        val damped = assertNotNull(peak.swipe(multiple, 4, now))
        assertEquals(2, normal.beats.filterIsInstance<Beat.Burst>().count { it.valueApp == "mega" })
        assertTrue(damped.state.earnRate < normal.state.earnRate)
        assertEquals(normal, damped.copy(state = damped.state.copy(earnRate = normal.state.earnRate)))
    }
}
