package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ProgressionV3Test {
    private val rules = RuleSet(progressionV3 = true)
    private val engine = Engine(rules)

    @Test
    fun scopePilotSoftKneeReducesOverlapWithoutIntroducingDeadEarlyRanks() {
        val terms = RunIncomePilot(categoryInIncomeBudget = true, regionPerRankBp = 55,
            categoryPerRankBp = 140, categoryThreeMembersBp = 80, incomeScalePermille = 400, incomeSoftKneeBp = 500)
        val all = terms.copy(all = 20).incomePartsPerMillion(Region.Asia, Category.Media, 3)
        val regional = terms.copy(regions = mapOf(Region.Asia to 20)).incomePartsPerMillion(Region.Asia, Category.Media, 3)
        val overlap = terms.copy(all = 20, regions = mapOf(Region.Asia to 20)).incomePartsPerMillion(Region.Asia, Category.Media, 3)
        assertTrue(overlap > maxOf(all, regional) && overlap < all + regional)
        for (level in 1..2_000) {
            val a = terms.copy(all = level - 1).incomePartsPerMillion(Region.Asia, Category.Media, 1)
            val b = terms.copy(all = level).incomePartsPerMillion(Region.Asia, Category.Media, 1)
            assertTrue(b > a, "rank $level")
        }
        val focus = terms.copy(categories = mapOf(Category.Media to 10))
        assertEquals(0L, focus.incomePartsPerMillion(Region.Asia, Category.Media, 1))
        assertTrue(focus.incomePartsPerMillion(Region.Asia, Category.Media, 3) >
            focus.incomePartsPerMillion(Region.Asia, Category.Media, 2))
    }

    @Test
    fun defaultMainSessionUsesTheVerifiedV3Rules() {
        val main = WebSession(now = 1)
        assertEquals(RuleSet.live(), main.engine.rules)
        assertTrue(main.engine.rules.progressionV3)
        assertFalse(RuleSet().progressionV3)
        assertEquals(58, main.engine.syncEntryLevel(main.state))
        assertEquals(7_048, main.engine.rules.copy(manualIncomePermille = 70_000).manualSourceAfterValve)
    }

    @Test
    fun decadePilotRaisesEveryRankAndKeepsLegacyReferenceValues() {
        val candidate = rules.copy(appDecadeJumpPermille = 350)
        val app = Catalog.app("game_blocks")
        val backup = Backup(items = mapOf(BackupItem.Milestone to 3))
        fun value(r: RuleSet, level: Int) = r.baseValue(app, level, backup).let { (n, d) -> n * BigInteger.TEN.pow(12) / d }
        for (anchor in listOf(1, 10, 30, 50, 100, 200, 500, 600)) {
            assertEquals(value(rules, anchor), value(candidate, anchor), "rank $anchor")
        }
        for (rank in 2..650) assertTrue(value(candidate, rank) > value(candidate, rank - 1), "rank $rank")
        assertEquals(20, candidate.nextAppMilestone(10, app))
        assertEquals(510, candidate.nextAppMilestone(503, app))
        assertTrue(value(candidate, 20) * value(candidate, 18) > value(candidate, 19).pow(2))
        assertEquals(0, RuleSet.live().appDecadeJumpPermille)
        val live = RuleSet.live()
        val tail = live.copy(appDecadeJumpPermille = 350, appDecadeTailOnly = true)
        for (anchor in listOf(1, 5, 10, 25, 50, 499, 500, 600)) {
            assertEquals(value(live, anchor), value(tail, anchor), "tail-only rank $anchor")
        }
        assertEquals(live.earlyAppSynergy(app, 20), tail.earlyAppSynergy(app, 20))
        assertEquals(510, tail.nextAppMilestone(500, app))
    }

    @Test
    fun localStepPilotKeepsLegacyMilestonesAndEveryRankIncreasesIncome() {
        val live = RuleSet.live()
        val pilot = live.copy(appLocalStepPermille = 200)
        val app = Catalog.app("game_blocks")
        val backup = Backup(items = mapOf(BackupItem.Milestone to 3))
        fun value(rule: RuleSet, rank: Int) = rule.baseValue(app, rank, backup).let { (n, d) -> n * BigInteger.TEN.pow(12) / d }
        for (rank in listOf(1, 5, 10, 16, 24, 25, 26, 34, 36, 44, 50, 100, 500, 600)) {
            assertEquals(value(live, rank), value(pilot, rank), "rank $rank")
        }
        for (rank in 2..50) assertTrue(value(pilot, rank) > value(pilot, rank - 1), "rank $rank")
        for (rank in listOf(20, 30, 40)) {
            assertTrue(value(pilot, rank) * value(live, rank - 1) > value(live, rank) * value(pilot, rank - 1))
        }
        assertEquals(20, pilot.nextAppMilestone(19, app))
        assertEquals(25, pilot.nextAppMilestone(20, app))
        assertEquals(0, live.appLocalStepPermille)
    }

    @Test
    fun pilotIncomeAndSecondaryTagUseTheirSeparateBudgets() {
        val live = Engine(RuleSet.live())
        val ids = listOf("game_blocks", "game_monster", "ott", "dance")
        val state = live.newGame(1, 17).copy(active = ids, appLevels = ids.associateWith { 2 })
            .withAccount { it.copy(premium = mapOf("game_blocks" to 5)) }
        val trial = state.copy(deckMutationPilot = DeckMutationPilot("game_blocks", Category.Media),
            runIncomePilot = RunIncomePilot(all = 10, regions = mapOf(Region.Global to 10), categories = mapOf(Category.Media to 10)))
        assertEquals(25, live.synergy(state, "ott").second)
        assertEquals(82, live.synergy(trial, "ott").second)
        assertEquals(60 + 22, live.synergy(trial, "game_blocks").second)
        assertEquals(live.activeSets(state), live.activeSets(trial))
        assertEquals(1_950L, trial.runIncomePilot?.incomeBp(Region.Global))
        assertEquals(live.effectPermille(state, Catalog.app("game_blocks"), BigInteger.ONE, 0, EarnCtx()),
            live.effectPermille(trial, Catalog.app("game_blocks"), BigInteger.ONE, 0, EarnCtx()))
        val categoryIncome = RunIncomePilot(categories = mapOf(Category.Media to 10), categoryInIncomeBudget = true)
        val configured = state.copy(runIncomePilot = categoryIncome)
        val volume = BigInteger.valueOf(1_000)
        assertEquals(live.synergy(state, "ott"), live.synergy(configured, "ott"))
        assertTrue(live.earn(configured, "ott", volume, 0) > live.earn(state, "ott", volume, 0))
        val alone = configured.copy(active = ids - "dance")
        assertEquals(live.earn(alone.copy(runIncomePilot = null), "ott", volume, 0), live.earn(alone, "ott", volume, 0))
    }

    @Test
    fun gameAppsKeepTheirUnlocksAfterSyncAndDoNotChangeTheV2Catalogue() {
        val live = Engine(RuleSet.live())
        val s = live.newGame(1, 17, Backup(bestLevel = 70))
        val games = Catalog.forRules(live.rules).filter { it.gameExpansion }
        assertEquals(8, games.size)
        assertTrue(Catalog.forRules(RuleSet()).none { it.gameExpansion })
        for (app in games) {
            val ready = s.copy(level = app.unlockLevel, backup = s.backup.copy(bestLevel = app.unlockLevel),
                prestigeRhythm = s.prestigeRhythm.copy(paidResets = app.minResets), wallet = live.rules.appPrice(app))
            assertTrue(live.unlocked(ready, app.id))
            assertTrue(app.id in live.buy(ready, app.id).appLevels)
            assertFalse(Engine().unlocked(ready, app.id))
            if (app.minResets > 0) assertFalse(live.unlocked(ready.copy(
                prestigeRhythm = ready.prestigeRhythm.copy(paidResets = app.minResets - 1)), app.id))
        }
        val deck = listOf("game_blocks", "game_match", "game_monster")
        val combo = s.copy(active = deck, appLevels = deck.associateWith { 10 })
            .withAccount { it.copy(collectedApps = Catalog.apps.take(16).map { app -> app.id }.toSet()) }
        assertEquals(1_456L, live.effectPermille(combo, Catalog.app("game_match"), BigInteger.valueOf(live.rules.threshold.toLong()), 1, EarnCtx()))
        assertEquals(1_400L, live.effectPermille(combo, Catalog.app("game_monster"), BigInteger.ONE, 0, EarnCtx()))
        val uncapped = Engine(live.rules.copy(v3ManualOverflowPermille = 0))
        val top = combo.copy(appLevels = deck.associateWith { 500 })
        for (state in listOf(combo, top)) {
            val score = live.earn(state, "game_match", BigInteger.valueOf(live.rules.threshold.toLong()), 1)
            assertEquals(uncapped.manualP(state, score), live.manualP(state, score))
        }
    }

    @Test
    fun enteringLongEconomyDoesNotCutAlreadyAvailablePrestigePrices() {
        val e = Engine(RuleSet.live())
        val before = e.newGame(1, 17, Backup(items = mapOf(BackupItem.Value to 80),
            cloud = Cloud(syncs = 6, items = mapOf(CloudItem.ValueCap to 4, CloudItem.Discount to 2, CloudItem.SyncValue to 35))))
        val after = before.withAccount { it.copy(dailyGoals = GoalPeriod(1, emptyMap())) }
        assertTrue(e.backupOpen(before.copy(backup = before.backup.copy(resets = 1)), BackupItem.Value))
        assertTrue(e.backupPriceExact(after, BackupItem.Value) >= e.backupPriceExact(before, BackupItem.Value))
        assertTrue(e.cloudPriceExact(after, CloudItem.SyncValue) >= e.cloudPriceExact(before, CloudItem.SyncValue))
        val previous = after.copy(backup = after.backup.copy(items = mapOf(BackupItem.Value to 79)))
        assertTrue(e.backupPriceExact(after, BackupItem.Value) > e.backupPriceExact(previous, BackupItem.Value))
    }

    @Test
    fun feverStepsAndEnergyUseTheBoughtRanks() {
        val backup = Backup(resets = 4, items = mapOf(BackupItem.Fever to 9, BackupItem.EnergyCap to 10),
            cloud = Cloud(syncs = 3, items = mapOf(CloudItem.Recharge to 10)))
        val s = engine.newGame(1L, 17, backup.copy(files = 20_000))
        val bought = engine.buyBackup(s, BackupItem.Fever)
        assertEquals(10, engine.feverLevel(bought))
        assertEquals(1_150L, engine.feverDurationMs(bought) - engine.feverDurationMs(s))
        assertEquals(130, engine.feverMultiplier(bought) - engine.feverMultiplier(s))
        assertEquals(42, s.energy)
        assertEquals(53_000L, engine.chargeMs(s))
        val empty = s.copy(energy = 0, nextChargeAt = 1L, feverGaugeBp = 10_000)
        assertEquals(2, engine.tick(empty, 53_001L).energy)
        assertTrue(engine.canSwipe(engine.startFever(empty, 2L), 2L))
    }

    @Test
    fun spamFilterSeparatesBeginnerAndVeteranBoardAndFeverCanPaySpam() {
        val new = engine.newGame(1L, 17)
        assertEquals(rules.spamEverySwipes * 2, engine.spamInterval(new))
        val state = engine.newGame(1L, 17, Backup(bestLevel = 20, resets = 2, items = mapOf(BackupItem.SpamFilter to 10)))
        assertEquals(2, engine.spamCap(state))
        assertTrue(engine.spamInterval(state) > rules.spamEverySwipes)
        val spam = Row(900, RowKind.Spam)
        val board = state.copy(rows = listOf(spam) + state.rows.drop(1), feverGaugeBp = 10_000)
        val before = assertNotNull(engine.swipe(board, spam.id, 2L))
        val during = assertNotNull(engine.swipe(engine.startFever(board, 2L), spam.id, 2L))
        assertEquals(BigInteger.ZERO, (before.beats.first() as Beat.Swiped).earned)
        assertTrue((during.beats.first() as Beat.Swiped).earned.signum() > 0)
    }

    @Test
    fun syncGateIsSharedByQuoteActionAndPanelAndResetsWithTheCycle() {
        val proportional = PrestigeRhythm(
            previousRun = PrestigeRun(76, BigInteger.valueOf(100), 120_000, BigInteger.valueOf(100)),
            latestRun = PrestigeRun(77, BigInteger.valueOf(200), 120_000, BigInteger.valueOf(200)),
        )
        assertEquals(1_000, proportional.fileImprovementPermille())
        assertEquals(0, proportional.fileYieldImprovementPermille())
        val rhythm = PrestigeRhythm(previousRun = PrestigeRun(76, BigInteger.valueOf(500)),
            latestRun = PrestigeRun(78, BigInteger.valueOf(600)), cycleStartedAt = 1)
        val unlockAt = 1 + rules.v3FirstSyncMinDays * 86_400_000L
        for (rule in listOf(rules, RuleSet())) {
            val e = Engine(rule)
            val s = e.newGame(1, 17, Backup(lifetime = 100_000, resets = rule.syncMinResets - 1))
                .copy(level = rule.syncLevel, runEarned = rule.levelP(rule.syncLevel), prestigeRhythm = rhythm)
            val session = WebSession(e, s, 1)
            val panel = Json.parseToJsonElement(session.panel(unlockAt)).jsonObject
            assertEquals(rule.syncMinResets.toString(), panel.getValue("syncMinResets").jsonPrimitive.content)
            assertFalse(panel.getValue("canSync").jsonPrimitive.boolean)
            assertEquals(BigInteger.ZERO, e.cloudGbExact(s))
            assertEquals(null, e.sync(s, 1))
            val ready = s.copy(backup = s.backup.copy(resets = rule.syncMinResets))
            if (rule.progressionV3) {
                assertFalse(e.canSync(ready, unlockAt - 1))
                assertEquals(null, e.sync(ready, unlockAt - 1))
                val improving = ready.copy(prestigeRhythm = rhythm.copy(latestRun = PrestigeRun(82, BigInteger.valueOf(600))))
                assertFalse(e.canSync(improving, unlockAt))
            }
            assertTrue(e.canSync(ready, unlockAt))
            assertTrue(e.syncWall(ready, unlockAt))
            val synced = assertNotNull(e.sync(ready, unlockAt))
            assertEquals(0, synced.backup.resets)
            assertFalse(e.canSync(synced, unlockAt))
            val repeated = ready.copy(backup = ready.backup.copy(cloud = synced.backup.cloud),
                prestigeRhythm = rhythm.copy(cycleStartedAt = unlockAt))
            if (rule.progressionV3) {
                val repeatAt = unlockAt + rules.v3RepeatSyncMinDays * 86_400_000L
                assertFalse(e.canSync(repeated, repeatAt - 1))
                assertTrue(e.canSync(repeated, repeatAt))
            }
        }
    }

    @Test
    fun wallUsesGrowthAndTheNextRunNeedsActiveSwipesForItsReplayFloor() {
        val rate = PrestigeRhythm(activeMs = 90 * 60_000L, windows = 4, latestRate = .02, peakRate = .15)
        val run = engine.newGame(1, 17).copy(level = 50, runEarned = rules.levelP(50), prestigeRhythm = rate)
        assertTrue(engine.resetWall(run))
        assertFalse(engine.resetWall(run.copy(prestigeRhythm = rate.copy(paidResets = 20))))
        assertEquals(420, engine.resetTimeRatio(run))
        assertEquals(null, engine.resetTimeRatio(run.copy(prestigeRhythm = rate.copy(wallLevel = 51))))
        assertFalse(engine.resetWall(run.copy(prestigeRhythm = rate.copy(latestRate = .15))))
        val tracking = run.copy(prestigeRhythm = rate.copy(windowAtMs = rate.activeMs))
        val lit = assertNotNull(engine.swipe(tracking, tracking.rows.first().id, 2)).state
        assertTrue(engine.resetSuggested(lit))
        assertTrue(engine.resetSuggested(lit.copy(prestigeRhythm = lit.prestigeRhythm.copy(latestRate = .15))))
        val fresh = assertNotNull(engine.factoryReset(lit, 2))
        assertFalse(engine.resetSuggested(fresh))
        assertEquals(50, fresh.prestigeRhythm.wallLevel)
        assertEquals(0L, fresh.prestigeRhythm.activeMs)
        val returned = engine.settleOffline(fresh.copy(lastActiveSwipeAt = 1), 60_000, 60_001).first
        assertEquals(-1L, returned.lastActiveSwipeAt)
        assertEquals(BigInteger.ZERO, returned.runEarned)
        val loaded = SaveCodec.decode(SaveCodec.encode(fresh))
        assertEquals(fresh.prestigeRhythm, loaded.prestigeRhythm)
    }

    @Test
    fun directSourceOverflowIsLogarithmicAndDoesNotChangeTheV2OrNominalSupply() {
        val ordinary = RuleSet(progressionV3 = true)
        assertEquals(7_000, ordinary.manualSourceAfterValve)
        assertEquals(70_000, RuleSet(manualIncomePermille = 70_000).manualSourceAfterValve)
        assertEquals(70_000, ordinary.copy(manualIncomePermille = 70_000).manualSourceAfterValve)
        val valve = ordinary.copy(v3ManualOverflowPermille = 3)
        val shock = valve.copy(manualIncomePermille = 70_000).manualSourceAfterValve
        assertEquals(7_048, shock)
        assertTrue(valve.copy(manualIncomePermille = 700_000).manualSourceAfterValve > shock)
    }

    @Test
    fun curvesRemainContinuousAndQuotableBeyondCampaign() {
        val anchor = rules.levelP(124)
        val prior = RuleSet()
        assertEquals(prior.backupTotalExact(anchor), rules.backupTotalExact(anchor))
        val after = anchor * BigInteger.TEN.pow(14)
        val slope = RuleSet.log10(rules.backupTotalExact(after * BigInteger.TEN)) - RuleSet.log10(rules.backupTotalExact(after))
        assertTrue(slope in 0.2474..0.2476)
        assertEquals(600, rules.nextAppMilestone(500))
        assertTrue(rules.upgradePrice(Catalog.app("memo"), 1_000) > rules.upgradePrice(Catalog.app("memo"), 999))
    }

    @Test
    fun bulkAndSingleQuotesAgreeAtBothBandBoundaries() {
        val start = engine.newGame(1, 17).let {
            it.copy(active = it.active + "glints", appLevels = it.appLevels + ("memo" to 497))
        }
        val quoted = engine.upgradeCost(start, "memo", 111)
        val funded = start.copy(wallet = quoted)
        val many = engine.upgradeMax(funded, "memo")
        var singles = funded
        repeat(111) { singles = engine.upgrade(singles, "memo") }
        assertEquals(111, many.second)
        assertEquals(singles, many.first)
        assertEquals(BigInteger.ZERO, many.first.wallet)
        assertEquals(110, engine.upgradeMax(funded.copy(wallet = quoted - BigInteger.ONE), "memo").second)
    }

    @Test
    fun productionValveStartsAfterFirstSyncAndDoesNotSetAPermanentCap() {
        val files = BigInteger.TEN.pow(30)
        val original = Engine()
        val base = engine.newGame(1, 17, Backup(lifetimeWide = files, cloud = Cloud(items = mapOf(CloudItem.SyncValue to 40))))
        assertEquals(original.appIncomePerMinute(base, "memo"), engine.appIncomePerMinute(base, "memo"))
        val after = base.copy(backup = base.backup.copy(cloud = base.backup.cloud.copy(syncs = 4)))
        val high = after.copy(backup = after.backup.copy(lifetimeWide = files.pow(2)))
        val limited = engine.appIncomePerMinute(after, "memo")
        assertTrue(limited < original.appIncomePerMinute(after, "memo"))
        assertTrue(engine.appIncomePerMinute(high, "memo") > limited)
    }

    @Test
    fun earlyStepAndItsCategoryBonusComeFromOneQuote() {
        val tuned = Engine(rules.copy(v3AppCurve = true))
        val base = tuned.newGame(1, 17)
        val app = Catalog.app("memo")
        val next = tuned.rules.earlyAppStep(app)
        val before = base.copy(appLevels = base.appLevels + ("memo" to next - 1))
        val size = BigInteger.valueOf(100)
        val gain = tuned.upgradeEarnGain(before, "memo", size)
        val after = before.copy(appLevels = before.appLevels + ("memo" to next))
        assertEquals(tuned.earn(after, "memo", size, 0) - tuned.earn(before, "memo", size, 0), gain)
        assertEquals(tuned.rules.earlyAppSynergy(app, next), tuned.synergy(after, "memo").second - tuned.synergy(before, "memo").second)
        assertEquals(next, tuned.rules.nextAppMilestone(next - 1, app))
    }

    @Test
    fun earlyGrowthClaimRequiresTheCandidateRulesAndAConfirmedSync() {
        val sandbox = Engine(rules.copy(v3GrowthUnlockLevel = 100))
        val initial = engine.newGame(1, 17, Backup(bestLevel = 100, cloud = Cloud(syncs = 1)))
        val ready = GrowthProgress.begin(initial, 1)
        assertTrue(GrowthProgress.active(ready, 2, sandbox.rules))
        assertFalse(GrowthProgress.active(ready, 2, RuleSet(v3GrowthUnlockLevel = 100)))
        assertFalse(GrowthProgress.active(ready.copy(backup = ready.backup.copy(cloud = Cloud())), 2, sandbox.rules))
    }

    @Test
    fun oldFeverTitleSurvivesWithoutClaimingPiecesAgain() {
        val old = engine.newGame(1L, 17).withAccount {
            it.copy(titles = setOf("알림 해일"), pieces = 7, stats = mapOf(Stat.BestWave.name to 9))
        }
        val state = SaveCodec.decode(SaveCodec.encode(old))
        assertEquals(setOf(Achievement.Wave9.title), state.account.titles)
        assertEquals(7, state.account.pieces)
        assertTrue(Achievement.Wave9 !in Meta(engine).earned(state))
    }

    @Test
    fun snapshotShowsSeasonOneRevealWithoutOpeningEarlyPurchases() {
        val now = LocalDate.of(2026, 12, 7).toEpochDay() * DAY_MS
        val web = WebSession(engine, engine.newGame(now, 17), now)
        val items = Json.parseToJsonElement(web.snapshot(now)).jsonObject.getValue("cosmeticReveal").jsonObject
        assertEquals(4, items.size)
        assertFalse(items.getValue("pixel_burst").jsonObject.getValue("revealed").jsonPrimitive.boolean)
        assertTrue(items.getValue("firework_burst").jsonObject.getValue("revealed").jsonPrimitive.boolean)
    }
}
