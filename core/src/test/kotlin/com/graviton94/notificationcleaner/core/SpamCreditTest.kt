package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*

class SpamCreditTest {
    private val rules = RuleSet.live().copy(firstRunFreeSwipes = 0)
    private val engine = Engine(rules)
    private val control = Engine(rules.copy(spamDirectPermille = 0))
    private val now = 1_700_000_000_000L

    private fun board(pair: Boolean = false, seed: Long = 1) = engine.newGame(now, seed).copy(
        active = listOf("alarm", "memo", "weather"), swipes = 5, energy = 10, nextId = 11,
        rows = listOf(Row(1, RowKind.App, "alarm", count = 1, threshold = rules.threshold),
            Row(2, RowKind.Spam, copyAt = 8),
            Row(3, RowKind.App, if (pair) "alarm" else "memo", count = 1, threshold = rules.threshold))
    )

    private fun SwipeOutcome.direct() = (beats.first() as Beat.Swiped).earned

    @Test fun quarterOfCheapestSingleNeverBecomesAReplayOrIncomeSource() {
        for (seed in 1L..32L) {
            val s = board(seed = seed).copy(appLevels = mapOf("alarm" to 1, "memo" to 30, "weather" to 1))
            val unit = listOf(1L, 3L).minOf { engine.swipe(s, it, now)!!.direct() }
            val o = engine.swipe(s, 2, now)!!
            val old = control.swipe(s, 2, now)!!
            assertTrue(o.direct().signum() > 0)
            assertEquals(unit / BigInteger.valueOf(4), o.direct())
            assertEquals(old.state.wallet + o.direct(), o.state.wallet)
            assertEquals(old.state.runEarned + o.direct(), o.state.runEarned)
            assertEquals(old.state.earnRate, o.state.earnRate)
            assertEquals(old.state.lastEarned, o.state.lastEarned)
            assertEquals(old.state.bestSwipe, o.state.bestSwipe)
            assertEquals(old.catchUpPaid, o.catchUpPaid)
            assertEquals(s.energy - 1, o.state.energy)
            assertNull(engine.swipe(o.state, 2, now))
        }
    }

    @Test fun naturalBurstAndFeverAreNotPaidTwice() {
        val s = board(pair = true)
        val o = engine.swipe(s, 2, now)!!
        val old = control.swipe(s, 2, now)!!
        assertTrue(o.beats.any { it is Beat.Burst })
        assertEquals(old.beats.filterIsInstance<Beat.Burst>(), o.beats.filterIsInstance<Beat.Burst>())
        assertEquals(old.earned + o.direct(), o.earned)
        assertTrue(o.earned <= engine.swipePayoutRoom(s))
        val hot = engine.startFever(s.copy(feverGaugeBp = 10_000), now)
        assertTrue(engine.swipe(hot, 2, now)!!.fever)
        for (unchanged in listOf(hot, s.copy(challengeBoard = true)))
            assertEquals(control.swipe(unchanged, 2, now), engine.swipe(unchanged, 2, now))
    }

    @Test fun replicationDoesNotCreditTheWalletUntilTheCopyIsSwiped() {
        val s = board().copy(level = 12, runEarned = rules.levelP(12), swipes = 7)
        val spawn = engine.swipe(s, 1, now)!!
        assertEquals(control.swipe(s, 1, now), spawn)
        val copy = spawn.state.rows.single { it.kind == RowKind.Spam && it.id != 2L }
        val clear = engine.swipe(spawn.state, copy.id, now + 1000)!!
        assertTrue(clear.direct().signum() > 0)
        assertEquals(spawn.state.energy - 1, clear.state.energy)
        assertNull(engine.swipe(clear.state, copy.id, now + 2000))
    }

    @Test fun capReservesTheLastPointForAnActualBurst() {
        val limited = Engine(rules.copy(swipeLevelCap = 0))
        val s = board(pair = true).copy(level = 12, runEarned = rules.levelCeil(13, 0) - BigInteger.TWO)
        assertEquals(BigInteger.ONE, limited.swipePayoutRoom(s))
        val swipe = limited.swipe(s, 2, now)!!
        assertTrue(swipe.beats.any { it is Beat.Burst })
        assertEquals(BigInteger.ZERO, swipe.direct())
        assertEquals(BigInteger.ONE, swipe.earned)
    }
}
