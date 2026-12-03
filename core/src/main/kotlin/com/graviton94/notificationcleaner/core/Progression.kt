package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** Exact rational quotes. A band is a geometric series; later bands have a steeper marginal ratio. */
internal object Progression {
    const val APP_CONTINUATION = 500
    const val APP_REPEAT = 100
    private const val APP_PRICE_BAND_STEP = 40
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

    /** Floor of a cumulative exact geometric quote. Differences settle bulk and single purchases identically. */
    fun cumulativePrice(base: BigInteger, startRatio: Int, count: Int, discountPermille: Int): BigInteger {
        var priceNum = base * BigInteger.valueOf(discountPermille.toLong())
        var priceDen = thousand
        var sumNum = BigInteger.ZERO
        var sumDen = BigInteger.ONE
        var left = count
        var ratio = startRatio.toLong()
        while (left > 0) {
            val size = minOf(left, APP_REPEAT)
            val growth = BigInteger.valueOf(ratio)
            val divisor = growth.gcd(thousand)
            val major = growth / divisor
            val minor = thousand / divisor
            val num = major.pow(size)
            val den = minor.pow(size)
            val seriesNum = if (major == minor) BigInteger.valueOf(size.toLong()) else (num - den) * minor
            val seriesDen = if (major == minor) BigInteger.ONE else den * (major - minor)
            val bandDen = priceDen * seriesDen
            val bandNum = priceNum * seriesNum
            val shared = sumDen.gcd(bandDen)
            sumNum = sumNum * (bandDen / shared) + bandNum * (sumDen / shared)
            sumDen *= bandDen / shared
            priceNum *= num
            priceDen *= den
            left -= size
            ratio += APP_PRICE_BAND_STEP
        }
        return sumNum / sumDen
    }

    fun repeatPrice(base: Long, currentRank: Int, shippedGrowth: Int, pivot: Int, tailGrowth: Int = 1_100): BigInteger {
        val before = minOf(pivot, currentRank)
        val initial = rankedPrice(BigInteger.valueOf(base), shippedGrowth, before, maxOf(before, 1), 0)
        return rankedPrice(initial, tailGrowth, currentRank - before, 10, 35)
    }

    fun next(rank: Int, steps: List<Int>, repeat: Int = 0): Int? =
        steps.firstOrNull { it > rank } ?: if (repeat > 0 && rank <= Int.MAX_VALUE - repeat)
            rank + repeat - rank % repeat else null

    fun appStepPercent(app: AppDef): Int = 195 + 5 * ((app.tier + app.order) % 4)
}
