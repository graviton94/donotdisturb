package com.graviton94.notificationcleaner.core

enum class MiruReminderKind(val id: String) { Energy("energy"), Gift("gift"), Return("return") }

/** The host supplies its local opt-ins and timestamps. No rewards are settled here. */
object MiruReminderPolicy {
    data class Departure(
        val at: Long,
        val fullAt: Long?,
        val enabled: Set<MiruReminderKind>,
        val lastNotificationAt: Long = 0,
        val alreadyNotifiedThisDeparture: Set<MiruReminderKind> = emptySet(),
    )

    data class Candidate(val kind: MiruReminderKind, val at: Long)
    data class DeliveryPlan(val due: Candidate?, val nextAt: Long?)

    fun plan(state: GameState, departure: Departure, now: Long): DeliveryPlan {
        val eligible = candidates(state, departure, now)
        val due = eligible.filter { it.at <= now }.minByOrNull { it.kind.ordinal }
        return DeliveryPlan(due, eligible.firstOrNull { it != due }?.at)
    }

    fun candidates(state: GameState, departure: Departure, now: Long): List<Candidate> {
        if (departure.at <= 0 || now < departure.at) return emptyList()
        val account = state.account
        val ready = buildList {
            val battery = Engine(RuleSet.live()).batteryStatus(state, now)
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
        }
        val nextAllowed = departure.lastNotificationAt.takeIf { it > 0 }?.plus(DAY_MS) ?: 0L
        return ready.asSequence()
            .filter { it.kind in departure.enabled && it.kind !in departure.alreadyNotifiedThisDeparture }
            .map { it.copy(at = maxOf(it.at, nextAllowed)) }
            .sortedWith(compareBy<Candidate> { it.at }.thenBy { it.kind.ordinal })
            .toList()
    }
}
