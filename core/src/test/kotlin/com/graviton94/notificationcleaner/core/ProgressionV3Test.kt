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
    fun repeatSyncUsesChargeWaitsButFirstSyncAndDefaultRetainTheirGate() {
        val base = engine.newGame(1, 17, Backup(cloud = Cloud(syncs = 1, lifetime = 20)))
        val target = base.copy(level = rules.resetLevel, cycleActiveMs = engine.syncGoalMs(base) - 60_000,
            lastActiveSwipeAt = 1)
        val swipe = assertNotNull(engine.swipe(target, target.rows.first().id, 60_001)).state
        assertTrue(engine.canSync(swipe))
        assertTrue(engine.cloudGbExact(swipe).signum() > 0)
        val synced = assertNotNull(engine.sync(swipe, 60_002))
        assertEquals(0L, synced.cycleActiveMs)
        assertFalse(engine.canSync(synced))

        val withoutSync = target.copy(backup = Backup())
        assertFalse(engine.canSync(withoutSync))
        assertFalse(Engine().canSync(swipe))
        val returned = engine.settleOffline(target, 300_000, 600_000).first
        assertEquals(-1L, returned.lastActiveSwipeAt)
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
