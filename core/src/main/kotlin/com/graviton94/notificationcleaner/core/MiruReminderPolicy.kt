package com.graviton94.notificationcleaner.core

enum class MiruReminderKind(val id: String) { Energy("energy"), Gift("gift"), Return("return"), Contest("contest") }

/** The host supplies its local opt-ins and timestamps. No rewards are settled here. */
object MiruReminderPolicy {
    data class Departure(
        val at: Long,
        val fullAt: Long?,
        val enabled: Set<MiruReminderKind>,
        val lastNotificationAt: Long = 0,
        val alreadyNotifiedThisDeparture: Set<MiruReminderKind> = emptySet(),
        /** Set by the host only for a player with a rank in this week's contest: see [contestCallAt]. */
        val contestAt: Long? = null,
    )

    /**
     * The one call before the weekly contest closes (Monday 00:00 UTC): four hours before the end, three before entries close,
     * moved back to fall between 10:00 and 21:00 on the player's own clock. Null when that moment has passed.
     */
    fun contestCallAt(now: Long, zoneOffsetMs: Long): Long? {
        var local = contestEnd(now) - 4 * HOUR_MS + zoneOffsetMs
        val hour = Math.floorMod(local, DAY_MS)
        if (hour > 21 * HOUR_MS) local += 21 * HOUR_MS - hour
        if (hour < 10 * HOUR_MS) local -= hour + 3 * HOUR_MS
        return (local - zoneOffsetMs).takeIf { it > now }
    }

    fun contestEnd(at: Long): Long = dayOf(at).let { day -> (day + 7 - Math.floorMod(day + 3, 7L)) * DAY_MS }

    private const val HOUR_MS = 3_600_000L

    data class Candidate(val kind: MiruReminderKind, val at: Long)
    data class DeliveryPlan(val due: Candidate?, val nextAt: Long?)

    fun plan(state: GameState, departure: Departure, now: Long): DeliveryPlan {
        val eligible = candidates(state, departure, now)
        // the contest call cannot wait for another day, the others can
        val due = eligible.filter { it.at <= now }.minByOrNull { if (it.kind == MiruReminderKind.Contest) -1 else it.kind.ordinal }
        return DeliveryPlan(due, eligible.firstOrNull { it != due }?.at)
    }

    fun candidates(state: GameState, departure: Departure, now: Long): List<Candidate> {
        if (departure.at <= 0 || now < departure.at) return emptyList()
        val account = state.account
        val ready = buildList {
            val battery = Engine(RuleSet.growthV1()).batteryStatus(state, now)
            departure.fullAt?.takeIf { it > departure.at }?.let { expected ->
                if (battery.energy >= battery.cap || battery.fullAtMs != null)
                    add(Candidate(MiruReminderKind.Energy, maxOf(expected, battery.fullAtMs ?: expected)))
            }
            if ((account.stats[Stat.Swipes.name] ?: 0L) > 0L || state.swipes > 0) {
                val giftDay = maxOf(dayOf(departure.at) + 1, dayOf(now), account.attendDay + 1)
                add(Candidate(MiruReminderKind.Gift, giftDay * DAY_MS))
            }
            if (account.rankedBestDay >= 0 || account.challengeBest != "0") {
                val readyAt = maxOf(departure.at + 2 * DAY_MS, now)
                val day = dayOf(readyAt)
                val ranked = ChallengeLeague.at(readyAt) == "L1"
                val hasTime = !ranked || dayOf(readyAt + 60_000) == day
                val keys = if (!ranked && maxOf(state.backup.bestLevel, state.level) >= 52) 3 else 2
                val exhausted = account.challengeDay > day || (account.challengeDay == day && account.challengeKeys >= keys)
                val at = if (exhausted || !hasTime) (maxOf(account.challengeDay, day) + 1) * DAY_MS else readyAt
                add(Candidate(MiruReminderKind.Return, at))
            }
            departure.contestAt?.takeIf { it > departure.at && now < contestEnd(it) }?.let { add(Candidate(MiruReminderKind.Contest, it)) }
        }
        val last = departure.lastNotificationAt
        // one call a day; the contest call comes once a week and only keeps three hours of distance
        fun allowedAt(kind: MiruReminderKind) = if (last <= 0) 0L else last + if (kind == MiruReminderKind.Contest) 3 * HOUR_MS else DAY_MS
        return ready.asSequence()
            .filter { it.kind in departure.enabled && it.kind !in departure.alreadyNotifiedThisDeparture }
            .map { it.copy(at = maxOf(it.at, allowedAt(it.kind))) }
            .filter { it.kind != MiruReminderKind.Contest || it.at < contestEnd(requireNotNull(departure.contestAt)) }
            .sortedWith(compareBy<Candidate> { it.at }.thenBy { it.kind.ordinal })
            .toList()
    }
}
