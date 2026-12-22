package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO

/** Opt-in league. Existing clients continue to play and post L0 until the host supports L1. */
enum class ChallengeRule(val id: String, val swipeLimit: Int, private val weight: Long = 1) {
    Classic("classic", 40),
    Physical("physical", 40),
    Burst("burst", 40),
    Direct("direct", 40),
    Budget("budget", 12),
    LongChain("long_chain", 40, 10),
    Relay("relay", 40, 3);

    val descriptionKey get() = "#challenge_rule_$id"
    val rawUnit get() = when (this) {
        Classic, Burst, Direct, Budget -> "P"
        Physical, LongChain, Relay -> "count"
    }

    /** What the day's rule counts, in its own unit. */
    fun raw(outcome: SwipeOutcome): BigInteger {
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

    /** Growth counts under every rule: a counted day pays each count at the strength of the player's own deck. */
    fun points(raw: BigInteger, strength: BigInteger): Int =
        RankedBuild.points(strength + if (rawUnit == "P") raw else raw * BigInteger.valueOf(weight) * strength)

    companion object {
        // Transport guard. Seven days must fit an Int.
        const val MAX_WEEKLY_POINTS = 1_000_000
        fun today(now: Long) = entries[Math.floorMod(dayOf(now) + 3, 7).toInt()]
    }
}

/** One 60-second run of the day's rule on the player's own deck. */
class DailyPlay(val day: Long, build: GameState, edition: Int, val rule: ChallengeRule = ChallengeRule.today(day * DAY_MS)) :
    RankedPlay(RankedBuild.engine(edition), build, RankedBuild.board(RankedBuild.engine(edition), build, day * DAY_MS, 0x5EED0000L + day),
        day * DAY_MS, rule.swipeLimit, RANK_RUN_MS, hasFever = false) {
    var raw: BigInteger = ZERO
        private set
    override val points get() = rule.points(raw, strength)
    override fun score(o: SwipeOutcome) { raw += rule.raw(o) }
}

/** UTC Monday shared with the Functions cutoff. Old boards keep their existing scores and rewards. */
object ChallengeLeague {
    private val l1From = java.time.LocalDate.of(2026, 12, 14).toEpochDay()
    fun at(now: Long): String = if (dayOf(now) >= l1From) "L1" else "L0"
}
