package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MiruReminderPolicyTest {
    private val left = 21_000L * DAY_MS + 1_000
    private val engine = Engine(RuleSet.live())
    private val initial = engine.newGame(2, left).copy(swipes = 1)
    private val energy = MiruReminderKind.Energy
    private val gift = MiruReminderKind.Gift
    private val comeback = MiruReminderKind.Return

    @Test
    fun energyUsesActualRechargeAndDoesNotRepeatDuringOneDeparture() {
        val drained = initial.copy(energy = 0, nextChargeAt = left + 60_000)
        val fullAt = requireNotNull(engine.batteryStatus(drained, left).fullAtMs)
        val departure = MiruReminderPolicy.Departure(left, fullAt, setOf(energy))
        assertEquals(fullAt, MiruReminderPolicy.candidates(drained, departure, fullAt - 1).single().at)
        assertEquals(energy, MiruReminderPolicy.candidates(drained, departure, fullAt).single().kind)
        assertTrue(MiruReminderPolicy.candidates(drained, departure.copy(alreadyNotifiedThisDeparture = setOf(energy)), fullAt).isEmpty())
        assertTrue(MiruReminderPolicy.candidates(initial, departure.copy(fullAt = null), fullAt).isEmpty())
    }

    @Test
    fun giftAndComebackRecheckTheSaveAndHonorTheDailyLimit() {
        val nextDay = (dayOf(left) + 1) * DAY_MS
        val departure = MiruReminderPolicy.Departure(left, null, setOf(gift, comeback))
        val candidates = MiruReminderPolicy.candidates(initial, departure, nextDay)
        assertEquals(MiruReminderPolicy.Candidate(gift, nextDay), candidates.single())
        val claimed = initial.withAccount { it.copy(attendDay = dayOf(nextDay), rankedBestDay = dayOf(left)) }
        val delayed = MiruReminderPolicy.candidates(claimed, departure.copy(lastNotificationAt = nextDay + 60_000), nextDay + 60_001)
        assertEquals(nextDay + DAY_MS + 60_000, delayed.first { it.kind == gift }.at)
        val twoDays = left + 2 * DAY_MS
        val outOfKeys = claimed.withAccount { it.copy(challengeDay = dayOf(twoDays), challengeKeys = 2) }
        val future = MiruReminderPolicy.candidates(outOfKeys, departure, twoDays)
        assertTrue(future.first { it.kind == comeback }.at > twoDays)
        assertNull(MiruReminderPolicy.candidates(claimed, departure.copy(enabled = emptySet()), twoDays).firstOrNull())
        assertTrue(MiruReminderPolicy.candidates(claimed, departure, left - 1).isEmpty())
    }

    @Test
    fun deliveryIsRankedByKindWhenSeveralAreDueAndLimiterIsReapplied() {
        val fullAt = left + 60_000
        val now = left + 3 * DAY_MS
        val returning = initial.withAccount { it.copy(rankedBestDay = dayOf(left)) }
        val departure = MiruReminderPolicy.Departure(left, fullAt, setOf(energy, gift, comeback))
        assertEquals(energy, MiruReminderPolicy.plan(returning, departure, now).due?.kind)
        val posted = departure.copy(lastNotificationAt = now, alreadyNotifiedThisDeparture = setOf(energy))
        assertNull(MiruReminderPolicy.plan(returning, posted, now).due)
        assertEquals(now + DAY_MS, MiruReminderPolicy.plan(returning, posted, now).nextAt)
        assertEquals(gift, MiruReminderPolicy.plan(returning, posted, now + DAY_MS).due?.kind)
        val disabled = departure.copy(enabled = emptySet())
        assertEquals(MiruReminderPolicy.DeliveryPlan(null, null), MiruReminderPolicy.plan(returning, disabled, now))
    }

    @Test
    fun spentKeyDoesNotHideRemainingAttempt() {
        val now = left + 2 * DAY_MS
        val oneKeyUsed = initial.withAccount { it.copy(rankedBestDay = dayOf(left), challengeDay = dayOf(now), challengeKeys = 1) }
        val departure = MiruReminderPolicy.Departure(left, null, setOf(comeback))
        assertEquals(comeback, MiruReminderPolicy.plan(oneKeyUsed, departure, now).due?.kind)
    }
}
