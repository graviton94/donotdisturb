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

    @Test
    fun contestCallComesOnceBeforeTheWeekClosesAtAnHourPeopleAreAwake() {
        val hour = 3_600_000L
        val monday = (0L..6L).map { dayOf(left) + it }.first { Math.floorMod(it + 3, 7L) == 0L } * DAY_MS
        assertEquals(monday + 7 * DAY_MS, MiruReminderPolicy.contestEnd(monday))
        assertEquals(monday, MiruReminderPolicy.contestEnd(monday - 1))
        val now = monday + 2 * DAY_MS
        val end = monday + 7 * DAY_MS
        // Seoul: Sunday 21:00; London: Sunday 20:00; Los Angeles: Sunday noon; Auckland: Sunday 21:00
        assertEquals(end - 12 * hour, MiruReminderPolicy.contestCallAt(now, 9 * hour))
        assertEquals(end - 4 * hour, MiruReminderPolicy.contestCallAt(now, 0))
        assertEquals(end - 4 * hour, MiruReminderPolicy.contestCallAt(now, -8 * hour))
        assertEquals(end - 16 * hour, MiruReminderPolicy.contestCallAt(now, 13 * hour))
        for (zone in -11L..14L) {
            val at = requireNotNull(MiruReminderPolicy.contestCallAt(now, zone * hour))
            assertTrue(at <= end - 4 * hour && Math.floorMod(at + zone * hour, DAY_MS) in 10 * hour..21 * hour)
        }
        assertNull(MiruReminderPolicy.contestCallAt(end - hour, 9 * hour))
    }

    @Test
    fun contestCallGoesFirstAndIsDroppedWhenTheWeekIsOver() {
        val contest = MiruReminderKind.Contest
        val at = requireNotNull(MiruReminderPolicy.contestCallAt(left, 0))
        val end = MiruReminderPolicy.contestEnd(at)
        val away = MiruReminderPolicy.Departure(left, null, setOf(gift, contest), contestAt = at)
        assertEquals(contest, MiruReminderPolicy.plan(initial, away, at).due?.kind)
        assertNull(MiruReminderPolicy.candidates(initial, away.copy(contestAt = null), at).firstOrNull { it.kind == contest })
        val justCalled = away.copy(lastNotificationAt = at - 3_600_000)
        assertEquals(at + 2 * 3_600_000, MiruReminderPolicy.candidates(initial, justCalled, at).first { it.kind == contest }.at)
        assertNull(MiruReminderPolicy.candidates(initial, away.copy(lastNotificationAt = end - 3_600_000), end - 1).firstOrNull { it.kind == contest })
        assertNull(MiruReminderPolicy.candidates(initial, away, end).firstOrNull { it.kind == contest })
    }
}
