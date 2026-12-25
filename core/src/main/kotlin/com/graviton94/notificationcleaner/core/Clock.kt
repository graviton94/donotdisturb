package com.graviton94.notificationcleaner.core

import kotlin.math.abs

/** What the phone's clocks say at one moment. [elapsed] counts from the last restart ([boot]) and cannot be set by hand. */
data class PhoneTime(val wall: Long, val elapsed: Long, val boot: Int)

enum class ClockTrust {
    /** No server ever confirmed it: the phone's own date started it. */
    Phone,
    /** Confirmed once, then carried over a restart. */
    Carried,
    /** Confirmed since the last restart and carried by the time since then. */
    Server,
}

/** A correction the save has to follow. [whole]: no server had confirmed the old time, so every date in the save moves. */
data class ClockStep(val from: Long, val to: Long, val whole: Boolean)

/**
 * The one time every rule reads (18 meta-and-ops §시간 조작 방어). The phone's date only starts it: after that the time
 * since the restart carries it and a server's time corrects it. Dates are UTC, so a time zone never matters.
 *
 * - No restart: the time since the restart is the truth. A changed date does nothing and days without a network are real days.
 * - After a restart: the time since it is certain. How long the phone was off is only the word of its date, and that word is
 *   good for [UNPROVEN_MS] in total until a server confirms the time.
 * - A server's time wins both ways. When it steps back, whatever lies before [paidTo] was already paid ([awaySince]).
 */
data class TrustedClock(
    val now: Long, val wall: Long, val elapsed: Long, val boot: Int, val trust: ClockTrust,
    /** What restarts may still add on the word of the phone's date. */
    val unproven: Long = UNPROVEN_MS,
    /** The furthest this clock ran before a server set it back. */
    val paidTo: Long = 0,
) {
    fun at(phone: PhoneTime): TrustedClock {
        if (phone.boot == boot && phone.elapsed >= elapsed)
            return copy(now = now + (phone.elapsed - elapsed), wall = phone.wall, elapsed = phone.elapsed)
        val off = (phone.wall - wall - phone.elapsed).coerceIn(0, unproven)
        return copy(now = now + phone.elapsed + off, wall = phone.wall, elapsed = phone.elapsed, boot = phone.boot,
            trust = if (trust == ClockTrust.Server) ClockTrust.Carried else trust, unproven = unproven - off)
    }

    /** A server said it was [server] when the phone read [phone]. The step is null when the save has nothing to follow. */
    fun confirm(server: Long, phone: PhoneTime): Pair<TrustedClock, ClockStep?> {
        val here = at(phone)
        if (abs(server - here.now) <= SLACK_MS) return here.confirmed() to null
        val first = trust == ClockTrust.Phone
        val paid = if (first) 0 else if (server < here.now) maxOf(paidTo, here.now) else paidTo
        return here.copy(now = server, paidTo = paid).confirmed() to ClockStep(here.now, server, first)
    }

    /** The phone's word is good again only once real time has passed the point it once ran ahead to. */
    private fun confirmed() = copy(trust = ClockTrust.Server, unproven = if (now >= paidTo) UNPROVEN_MS else unproven)

    /** Time away that may still be paid, from the moment the player left. */
    fun awaySince(left: Long): Long = (now - maxOf(left, paidTo)).coerceAtLeast(0)

    fun encode(): String = listOf(now, wall, elapsed, boot, trust.name, unproven, paidTo).joinToString(",")

    companion object {
        /** One day: enough to land after a flight with a restart, never enough to run ahead of tomorrow's rewards. */
        const val UNPROVEN_MS = 24 * 3_600_000L
        /** A server's answer is rounded to the second and arrives late: closer than this is the same time. */
        const val SLACK_MS = 10_000L

        /** [known]: a save is already here (restored from a backup), and its dates came from some earlier clock. */
        fun start(phone: PhoneTime, known: Boolean = false) = TrustedClock(phone.wall, phone.wall, phone.elapsed, phone.boot,
            if (known) ClockTrust.Carried else ClockTrust.Phone)

        fun decode(text: String): TrustedClock? = runCatching {
            val p = text.split(",")
            TrustedClock(p[0].toLong(), p[1].toLong(), p[2].toLong(), p[3].toInt(), ClockTrust.valueOf(p[4]),
                p[5].toLong().coerceIn(0, UNPROVEN_MS), p[6].toLong())
        }.getOrNull()
    }
}

/** Challenge keys used on [day]. A later day on record was played while the clock ran ahead, so [day] has none left. */
internal fun Account.keysUsed(day: Long): Int = if (challengeDay < day) 0 else if (challengeDay == day) challengeKeys else Int.MAX_VALUE

/**
 * Moves a save onto the corrected time. Never confirmed before: all its dates move, so today stays today and what was
 * claimed today stays claimed. Set back later: whatever is still running keeps the time it had left, and days already
 * paid stay paid. Set forward: that time simply passed.
 */
fun GameState.follow(step: ClockStep): GameState {
    val by = step.to - step.from
    val today = dayOf(step.to)
    val days = today - dayOf(step.from)
    val week = Contest.week(step.to)
    val weeks = week - Contest.week(step.from)
    if (by >= 0 && !step.whole) return this
    /** A timer: running ones keep what was left, finished ones stay finished. */
    fun until(at: Long) = if (at <= 0) at else if (at > step.from) at + by else if (step.whole) at + by else minOf(at, step.to)
    /** Something that happened: never in the future. */
    fun past(at: Long) = if (at <= 0) at else minOf(if (step.whole) at + by else at, step.to)
    /** A day already used. No clock runs more than a day ahead, so a later day is damage and must not lock the player out. */
    fun day(at: Long) = if (at < 0) at else if (step.whole) (at + days).coerceIn(0, today + 1) else minOf(at, today + 1)
    fun start(at: Long) = if (at < 0) at else minOf(day(at), today)
    fun goals(p: GoalPeriod?, by: Long, last: Long) = p?.copy(key = minOf(if (step.whole) p.key + by else p.key, last))
    return copy(
        feverUntil = until(feverUntil), nextChargeAt = until(nextChargeAt), nextMajorEventAt = until(nextMajorEventAt),
        drillUntil = until(drillUntil), dndUntil = until(dndUntil), runShieldUntil = until(runShieldUntil),
        rhythm = if (rhythm.stageEnd == 0L) rhythm else rhythm.copy(stageEnd = until(rhythm.stageEnd)),
        recoveryJob = recoveryJob?.let { it.copy(feverUntil = until(it.feverUntil)) },
        dailyBonusDay = dailyBonusDay.mapValues { day(it.value) }, birthdayDay = day(birthdayDay), dndDay = day(dndDay),
        lastActiveSwipeAt = -1,
        prestigeRhythm = prestigeRhythm.copy(cycleStartedAt = prestigeRhythm.cycleStartedAt?.let(::past)),
    ).withAccount { a ->
        a.copy(
            boostUntil = until(a.boostUntil), overclockUntil = until(a.overclockUntil), spamShieldUntil = until(a.spamShieldUntil),
            // the end of a pass is Play's date; it only moves with a save whose dates were all wrong
            passUntil = if (step.whole) until(a.passUntil) else a.passUntil,
            speedPassUntil = if (step.whole) until(a.speedPassUntil) else a.speedPassUntil,
            attendDay = day(a.attendDay), graceDay = day(a.graceDay), missionDay = day(a.missionDay), missionProgressDay = day(a.missionProgressDay),
            challengeDay = day(a.challengeDay), rankedBestDay = day(a.rankedBestDay), runPayDay = day(a.runPayDay), growthReserveDay = day(a.growthReserveDay),
            adDay = day(a.adDay), shopDay = day(a.shopDay), passDay = day(a.passDay), rookieClaimDay = day(a.rookieClaimDay),
            rookieDay = start(a.rookieDay), growthEpochDay = start(a.growthEpochDay), installDay = start(a.installDay),
            installAt = past(a.installAt), openingFirstSwipeAt = past(a.openingFirstSwipeAt),
            firstBatteryDepletedAtMs = a.firstBatteryDepletedAtMs?.let(::past),
            // departedAt is compared with the host's own departure clock, so it moves exactly when that one does
            settledReturn = a.settledReturn?.let { it.copy(at = past(it.at), departedAt = if (step.whole && it.departedAt > 0) it.departedAt + by else it.departedAt) },
            dailyGoals = goals(a.dailyGoals, days, today + 1), weeklyGoals = goals(a.weeklyGoals, weeks, week + 1),
            processedAdClaims = a.processedAdClaims.mapKeys { day(it.key) },
            miruBond = a.miruBond.copy(memories = a.miruBond.memories.mapValues { past(it.value) }, lastAt = past(a.miruBond.lastAt),
                day = day(a.miruBond.day), activityDay = day(a.miruBond.activityDay)),
            miruSceneHistory = a.miruSceneHistory?.let { h ->
                h.copy(season = minOf(h.season, Cosmetics.rotation(step.to)), events = h.events.filterValues { it <= step.to })
            },
        )
    }
}
