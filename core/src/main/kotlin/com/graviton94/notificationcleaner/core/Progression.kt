package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** Exact rational quotes. A band is a geometric series; later bands have a steeper marginal ratio. */
internal object Progression {
    const val APP_CONTINUATION = 500
    const val APP_REPEAT = 100
    private val thousand = BigInteger.valueOf(1_000)

    fun rankedPrice(base: BigInteger, startRatio: Int, count: Int, band: Int, ratioStep: Int): BigInteger {
        var numerator = base
        var denominator = BigInteger.ONE
        var remaining = count
        var ratio = startRatio.toLong()
        while (remaining > 0) {
            val steps = minOf(remaining, band)
            val growth = BigInteger.valueOf(ratio)
            val divisor = growth.gcd(thousand)
            numerator *= (growth / divisor).pow(steps)
            denominator *= (thousand / divisor).pow(steps)
            remaining -= steps
            ratio += ratioStep
        }
        return (numerator / denominator).max(BigInteger.ONE)
    }

    fun repeatPrice(base: Long, currentRank: Int, shippedGrowth: Int, pivot: Int): BigInteger {
        val before = minOf(pivot, currentRank)
        val initial = rankedPrice(BigInteger.valueOf(base), shippedGrowth, before, maxOf(before, 1), 0)
        return rankedPrice(initial, 1_100, currentRank - before, 10, 35)
    }

    fun next(rank: Int, steps: List<Int>, repeat: Int = 0): Int? =
        steps.firstOrNull { it > rank } ?: if (repeat > 0 && rank <= Int.MAX_VALUE - repeat)
            rank + repeat - rank % repeat else null

    fun appStepPercent(app: AppDef): Int = 195 + 5 * ((app.tier + app.order) % 4)
}
