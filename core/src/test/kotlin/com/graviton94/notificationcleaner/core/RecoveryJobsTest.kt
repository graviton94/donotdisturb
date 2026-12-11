package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RecoveryJobsTest {
    private val rules = RuleSet.live().copy(recoveryJobPilot = true, fallingChains = false)
    private val engine = Engine(rules)
    private val now = 60 * DAY_MS
    private val deck = listOf("dance", "game_blocks", "memo", "alarm")

    private fun wall(): GameState = engine.newGame(now, 6, Backup(resets = 5, cloud = Cloud(syncs = 2))).copy(
        active = deck, appLevels = deck.associateWith { 5 }, level = 90, runEarned = rules.levelP(90),
        prestigeRhythm = PrestigeRhythm(resetSuggested = true, resetReady = true, paidResets = 10),
    )

    private fun board(s: GameState, app: String) = s.copy(rows = listOf(
        Row(1, RowKind.App, app, count = 1, threshold = rules.threshold),
        Row(2, RowKind.App, "alarm", count = 1, threshold = rules.threshold),
        Row(3, RowKind.App, app, count = 1, threshold = rules.threshold),
    ), nextId = s.nextId.coerceAtLeast(4))

    private fun swipe(s: GameState, app: String, now: Long) =
        assertNotNull(engine.swipe(board(s, app), 2, now))

    @Test
    fun offerIsForEligibleMainBoardAndSupportsARealChoice() {
        val s = wall()
        assertNull(RecoveryJobs.offer(Engine(RuleSet.live()), s, now))
        assertNull(RecoveryJobs.offer(engine, s.copy(challengeBoard = true), now))
        assertNull(RecoveryJobs.offer(engine, s.copy(level = 89), now))
        assertNull(RecoveryJobs.offer(engine, s.copy(prestigeRhythm = PrestigeRhythm()), now))
        assertNull(RecoveryJobs.offer(engine, s.copy(backup = s.backup.copy(cloud = Cloud())), now))
        assertNull(RecoveryJobs.offer(engine, s.withAccount { it.copy(recoveryPaidCycle = 2) }, now))
        assertEquals(listOf(RecoveryJobKind.Mixed), RecoveryJobs.offer(engine, s, now)?.kinds)
        val ready = s.copy(feverGaugeBp = 10_000)
        assertEquals(listOf(RecoveryJobKind.Mixed, RecoveryJobKind.Fever), RecoveryJobs.offer(engine, ready, now)?.kinds)
        val picked = assertNotNull(RecoveryJobs.start(engine, ready, RecoveryJobKind.Mixed, now))
        assertNull(RecoveryJobs.start(engine, picked, RecoveryJobKind.Fever, now))
        assertSame(picked, RecoveryJobs.settle(engine, picked, emptyList(), false, BigInteger.TEN, BigInteger.TEN).state)
    }

    @Test
    fun mixedJobUsesPhysicalBurstsAndPaysOnlyOnceAcrossSaveAndReset() {
        val initial = assertNotNull(RecoveryJobs.start(engine, wall(), RecoveryJobKind.Mixed, now))
        val first = swipe(initial, "dance", now + 3_000)
        val restored = SaveCodec.decode(SaveCodec.encode(first.state, checked = true))
        assertEquals(1, restored.recoveryJob?.bursts)
        val second = swipe(restored, "game_blocks", now + 6_000)
        assertEquals(2, second.state.recoveryJob?.categories?.size)
        assertEquals(BigInteger.ZERO, second.recoveryPaid)
        val input = second.state
        val third = swipe(input, "dance", now + 9_000)
        val ordinary = swipe(input.copy(recoveryJob = null), "dance", now + 9_000)
        assertTrue(third.recoveryPaid.signum() > 0)
        assertEquals(ordinary.earned, third.earned)
        assertEquals(ordinary.state.bestSwipe, third.state.bestSwipe)
        assertEquals(ordinary.state.earnRate, third.state.earnRate)
        assertEquals(ordinary.state.rows, third.state.rows)
        assertEquals(ordinary.state.wallet + third.recoveryPaid, third.state.wallet)
        assertEquals(ordinary.state.runEarned + third.recoveryPaid, third.state.runEarned)
        assertEquals(ordinary.walletPaid + third.recoveryPaid, third.walletPaid)
        assertEquals(ordinary.state.level, third.state.level)
        assertEquals(2, third.state.account.recoveryPaidCycle)
        val finished = SaveCodec.decode(SaveCodec.encode(third.state, checked = true))
        assertEquals(BigInteger.ZERO, swipe(finished, "game_blocks", now + 12_000).recoveryPaid)
        assertEquals(third.recoveryPaid, finished.recoveryJob?.paid)
        val reset = assertNotNull(engine.factoryReset(finished, now + 13_000))
        assertNull(reset.recoveryJob)
        assertEquals(2, reset.account.recoveryPaidCycle)
        assertNull(RecoveryJobs.offer(engine, wall().withAccount { reset.account }, now))
        val unfinishedReset = assertNotNull(engine.factoryReset(restored, now + 13_000))
        assertNull(unfinishedReset.recoveryJob)
        assertNull(unfinishedReset.account.recoveryPaidCycle)
        assertNotNull(RecoveryJobs.offer(engine, wall().withAccount { unfinishedReset.account }, now))
    }

    @Test
    fun feverCompletionNeedsThreeDistinctAppsDuringOneFever() {
        val offered = wall().copy(feverGaugeBp = 10_000)
        val started = assertNotNull(RecoveryJobs.start(engine, offered, RecoveryJobKind.Fever, now))
        val fever = engine.startFever(started, now)
        val first = swipe(fever, "dance", now + 500)
        val repeated = swipe(first.state, "dance", now + 1_000)
        assertEquals(setOf("dance"), repeated.state.recoveryJob?.feverApps)
        val restartAt = repeated.state.feverUntil + 1
        val newFever = engine.startFever(repeated.state.copy(feverGaugeBp = 10_000), restartAt)
        val one = swipe(newFever, "game_blocks", restartAt + 500)
        assertEquals(setOf("game_blocks"), one.state.recoveryJob?.feverApps)
        val two = swipe(one.state, "memo", restartAt + 1_000)
        assertNull(two.state.recoveryJob?.paid)
        val finish = swipe(two.state, "dance", restartAt + 1_500)
        assertEquals(3, finish.state.recoveryJob?.feverApps?.size)
        assertTrue(finish.recoveryPaid.signum() > 0)
    }

    @Test
    fun rewardUsesRemainingSwipeRoomAndOrdinaryLevelGap() {
        val active = assertNotNull(RecoveryJobs.start(engine, wall(), RecoveryJobKind.Mixed, now))
        val job = active.recoveryJob!!.copy(bursts = 2, categories = setOf(Category.Media), sampledMoves = 1, sampledP = BigInteger.TEN)
        val atGap = active.copy(recoveryJob = job, runEarned = rules.levelCeil(91, 0) - BigInteger.valueOf(9))
        val beat = Beat.Burst(board(atGap, "memo").rows.first(), 1, BigInteger.TEN, "memo")
        val plenty = RecoveryJobs.settle(engine, atGap, listOf(beat), false, BigInteger.TEN, BigInteger.valueOf(100))
        assertEquals(BigInteger.valueOf(3), plenty.paid)
        val clipped = RecoveryJobs.settle(engine, atGap, listOf(beat), false, BigInteger.TEN, BigInteger.ONE)
        assertEquals(BigInteger.ONE, clipped.paid)
        val noRoom = RecoveryJobs.settle(engine, atGap, listOf(beat), false, BigInteger.TEN, BigInteger.ZERO)
        assertNull(noRoom.state.recoveryJob?.paid)
        assertNull(noRoom.state.account.recoveryPaidCycle)
        val roomLater = RecoveryJobs.settle(engine, noRoom.state, emptyList(), false, BigInteger.ZERO, BigInteger.TWO)
        assertEquals(BigInteger.TWO, roomLater.paid)
        assertEquals(2, roomLater.state.account.recoveryPaidCycle)
    }

    @Test
    fun webSessionChecksRunAndOnlyExposesPilotState() {
        fun json(text: String) = Json.parseToJsonElement(text).jsonObject
        val normal = WebSession(Engine(RuleSet.live()), wall(), now)
        assertNull(json(normal.snapshot(now))["recoveryJob"])
        val s = WebSession(engine, wall(), now)
        val offer = json(s.snapshot(now)).getValue("recoveryJob").jsonObject
        val run = offer.getValue("run").jsonPrimitive.content
        assertFalse(json(s.startRecoveryJob("mixed", "stale", now)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(json(s.startRecoveryJob("mixed", run, now)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(json(s.startRecoveryJob("mixed", run, now)).getValue("ok").jsonPrimitive.boolean)
    }
}
