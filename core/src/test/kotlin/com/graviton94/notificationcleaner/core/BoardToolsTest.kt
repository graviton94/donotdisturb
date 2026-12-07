package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardToolsTest {
    private val rules = RuleSet.live().copy(notificationSwapPilot = true, spamFilterStepsPilot = true, spamShieldPilot = true,
        fallMatchPermille = 0, lateFallMatchBonusPermille = 0)
    private val engine = Engine(rules)
    private val now = 60 * DAY_MS

    private fun board(vararg input: String): GameState {
        val deck = listOf("memo", "alarm", "weather", "dance")
        return engine.newGame(now, 18, Backup(resets = 5, cloud = Cloud(syncs = 2))).copy(
            active = deck, appLevels = deck.associateWith { 5 }, level = 90, runEarned = rules.levelP(90),
            rows = input.mapIndexed { i, app ->
                if (app == "spam") Row(i + 1L, RowKind.Spam) else Row(i + 1L, RowKind.App, app, count = 1, threshold = rules.threshold)
            },
            nextId = input.size + 1L,
            prestigeRhythm = PrestigeRhythm(resetSuggested = true, paidResets = 8),
        ).withAccount { it.copy(notificationSwapUnlocked = true, notificationSwapChargeCycle = 2) }
    }

    @Test
    fun swappingStartsTwoPhysicalContactsAndConsumesTheChargeAcrossSave() {
        val start = board("memo", "alarm", "memo", "alarm").copy(energy = 0, freeSwipes = 1)
        assertTrue(engine.notificationSwapOptions(start).any { it.first == 2L && it.second == 3L && it.burstContacts == 2 })
        val swapped = assertNotNull(engine.swapNotifications(start, 3, 2, now))
        assertEquals(Beat.Swapped(2, 3), swapped.beats.first())
        assertTrue(swapped.beats.none { it is Beat.Swiped })
        assertTrue(swapped.beats.count { it is Beat.Burst } >= 2)
        assertTrue(swapped.earned.signum() > 0)
        assertEquals(0, swapped.state.energy)
        assertEquals(1, swapped.state.freeSwipes)
        assertEquals(start.swipes + 1, swapped.state.swipes)
        val loaded = SaveCodec.decode(SaveCodec.encode(swapped.state, checked = true))
        assertTrue(loaded.account.notificationSwapUnlocked)
        assertNull(loaded.account.notificationSwapChargeCycle)
        assertNull(engine.swapNotifications(loaded, 2, 3, now))
    }

    @Test
    fun invalidPairsAndChallengeCannotUseTheTools() {
        val start = board("memo", "alarm", "spam", "weather", "dance")
        assertTrue(engine.notificationSwapOptions(start).isEmpty())
        assertNull(engine.swapNotifications(start, 1, 2, now))
        assertNull(engine.swapNotifications(start, 2, 3, now))
        assertNull(engine.swapNotifications(start, 1, 5, now))
        assertTrue(BoardTools.canSwap(rules, start))
        val challenge = start.copy(challengeBoard = true)
        assertNull(engine.swapNotifications(challenge, 1, 2, now))
        assertNull(BoardTools.startShield(rules, challenge, now))
        assertFalse(BoardTools.canSwap(RuleSet.live(), start))
        assertNull(BoardTools.startShield(RuleSet.live(), start, now))
    }

    @Test
    fun spamShieldStopsIncomingSpamAndLetsAnExistingBlockerOpenTheNextContact() {
        val start = board("alarm", "memo", "weather", "memo", "spam", "alarm")
        val shield = assertNotNull(BoardTools.startShield(rules, start, now))
        assertNull(BoardTools.startShield(rules, shield, now))
        assertTrue(BoardTools.shieldActive(rules, shield, now + 179_999))
        assertFalse(BoardTools.shieldActive(rules, shield, now + 180_000))
        assertNull(BoardTools.startShield(rules, shield, now + 180_000))
        val result = assertNotNull(engine.swipe(shield, 3, now))
        assertTrue(result.beats.contains(Beat.SpamBlocked(5)))
        assertTrue(result.beats.count { it is Beat.Burst } >= 2)
        assertTrue(result.beats.none { it is Beat.Spawn && it.row.kind == RowKind.Spam ||
            it is Beat.Spawned && it.row.kind == RowKind.Spam })
        val ordinary = assertNotNull(engine.swipe(start, 3, now))
        assertTrue(ordinary.beats.none { it is Beat.SpamBlocked })
    }

    @Test
    fun recoveryJobGrantsOneSwapAndFiltersHaveFixedSteps() {
        val initial = board("memo", "alarm", "memo", "dance").withAccount {
            it.copy(notificationSwapUnlocked = false, notificationSwapChargeCycle = null)
        }
        val selected = assertNotNull(RecoveryJobs.start(engine, initial, RecoveryJobKind.Mixed, now))
        val near = selected.copy(recoveryJob = selected.recoveryJob!!.copy(bursts = 2, categories = setOf(Category.Media)))
        val burst = Beat.Burst(near.rows.first(), 1, BigInteger.TEN, "memo")
        val complete = RecoveryJobs.settle(engine, near, listOf(burst), false, BigInteger.TEN, BigInteger.ZERO)
        assertEquals(BigInteger.ZERO, complete.paid)
        assertEquals(true, complete.state.recoveryJob?.swapGranted)
        assertTrue(BoardTools.canSwap(rules, complete.state))
        assertEquals(2, complete.state.account.recoveryPaidCycle)
        assertEquals(listOf(1_000, 1_000, 700, 700, 450, 450, 250),
            listOf(0, 9, 10, 19, 20, 29, 30).map { BoardTools.spamChainPermille(rules, it) })
    }

    @Test
    fun rulesCanEnableOnlyOneToolAndTheRewardDoesNotChangeAfterRestore() {
        val s = board("memo", "alarm", "memo", "dance").withAccount {
            it.copy(notificationSwapUnlocked = false, notificationSwapChargeCycle = null)
        }
        val filter = Engine(RuleSet.live().copy(spamFilterStepsPilot = true))
        assertNull(RecoveryJobs.offer(filter, s, now))
        assertEquals(450, BoardTools.spamChainPermille(filter.rules, 20))
        val shield = Engine(RuleSet.live().copy(spamShieldPilot = true))
        assertFalse(BoardTools.shieldAvailable(shield.rules, s, now))
        val selected = assertNotNull(RecoveryJobs.start(shield, s, RecoveryJobKind.Mixed, now))
        assertEquals(RecoveryJobReward.Shield, selected.recoveryJob?.reward)
        val saved = SaveCodec.decode(SaveCodec.encode(selected, checked = true))
        val near = saved.copy(recoveryJob = saved.recoveryJob!!.copy(bursts = 2, categories = setOf(Category.Media)))
        val burst = Beat.Burst(near.rows.first(), 1, BigInteger.TEN, "memo")
        val completed = RecoveryJobs.settle(engine, near, listOf(burst), false, BigInteger.TEN, BigInteger.ZERO).state
        assertEquals(RecoveryJobReward.Shield, completed.recoveryJob?.reward)
        assertEquals(false, completed.recoveryJob?.swapGranted)
        assertFalse(BoardTools.canSwap(rules, completed))
        assertTrue(BoardTools.shieldAvailable(shield.rules, completed, now))
        assertEquals(1_000, BoardTools.spamChainPermille(shield.rules, 20))
        assertEquals(0L, BoardTools.shieldMoveEstimate(shield, completed.copy(energy = 0, freeSwipes = 0), now))
        assertEquals(6L, BoardTools.shieldMoveEstimate(shield, completed.copy(energy = 6), now))
    }
}
