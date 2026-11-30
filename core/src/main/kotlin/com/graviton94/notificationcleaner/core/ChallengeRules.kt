package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO

/** Opt-in league. Existing clients continue to play and post L0 until the host supports L1. */
enum class ChallengeRule(val id: String, val swipeLimit: Int, val target: Long) {
    Classic("classic", 40, 70_000_000_000),
    Physical("physical", 40, 180),
    Burst("burst", 40, 50_000_000_000),
    Direct("direct", 40, 4_000_000_000),
    Budget("budget", 12, 25_000_000_000),
    LongChain("long_chain", 40, 18),
    Relay("relay", 40, 65);

    val descriptionKey get() = "#challenge_rule_$id"
    val rawUnit get() = when (this) {
        Classic, Burst, Direct, Budget -> "P"
        Physical, LongChain, Relay -> "count"
    }

    fun points(outcome: SwipeOutcome): BigInteger {
        val bursts = outcome.beats.filterIsInstance<Beat.Burst>()
        return when (this) {
            Classic, Budget -> outcome.earned
            Physical -> BigInteger.valueOf(bursts.size.toLong() * bursts.size)
            Burst -> bursts.fold(ZERO) { sum, b -> sum + b.earned }
            Direct -> outcome.beats.filterIsInstance<Beat.Swiped>().fold(ZERO) { sum, b -> sum + b.earned }
            LongChain -> BigInteger.valueOf((bursts.size - 2).coerceAtLeast(0).toLong())
            Relay -> BigInteger.valueOf(bursts.mapNotNull { it.row.app }.distinct().size.toLong())
        }
    }

    /** Daily maximum is equal in the weekly total, with one fixed calibration published per rule. */
    fun normalized(raw: BigInteger): Int =
        (raw * BigInteger.valueOf(MAX_WEEKLY_POINTS.toLong()) / BigInteger.valueOf(target))
            .min(BigInteger.valueOf(MAX_WEEKLY_POINTS.toLong())).toInt()

    companion object {
        const val MAX_WEEKLY_POINTS = 1_000
        const val BATTERY_CAP = 12
        fun today(now: Long) = entries[Math.floorMod(dayOf(now) + 3, 7).toInt()]
    }
}


/** UTC Monday shared with the Functions cutoff. Old boards keep their existing scores and rewards. */
object ChallengeLeague {
    private val l1From = java.time.LocalDate.of(2026, 12, 14).toEpochDay()
    fun at(now: Long): String = if (dayOf(now) >= l1From) "L1" else "L0"
}
