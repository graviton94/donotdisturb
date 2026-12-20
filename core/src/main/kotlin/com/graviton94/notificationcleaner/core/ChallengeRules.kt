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

    /** Preserve the old slope up to par. Each additional decade adds another 1000 points. */
    fun normalized(raw: BigInteger): Int {
        val par = BigInteger.valueOf(target)
        if (raw <= par) return (raw.max(ZERO) * BigInteger.valueOf(1000) / par).toInt()
        val digits = raw.toString()
        val head = digits.take(15)
        val decades = StrictMath.log10(head.toDouble() / target) + (digits.length - head.length)
        return (1000 + StrictMath.floor(1000 * decades + 1e-9).toInt()).coerceAtMost(MAX_WEEKLY_POINTS)
    }

    companion object {
        // Transport guard. Seven days must fit an Int.
        const val MAX_WEEKLY_POINTS = 1_000_000
        fun today(now: Long) = entries[Math.floorMod(dayOf(now) + 3, 7).toInt()]
    }
}


/** UTC Monday shared with the Functions cutoff. Old boards keep their existing scores and rewards. */
object ChallengeLeague {
    private val l1From = java.time.LocalDate.of(2026, 12, 14).toEpochDay()
    fun at(now: Long): String = if (dayOf(now) >= l1From) "L1" else "L0"
}
