@file:UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable
data class PrestigeRhythm(
    val activeMs: Long = 0,
    val windowAtMs: Long = 0,
    val windowStartLog: Double = 0.0,
    val activeP: BigInteger = BigInteger.ZERO,
    val latestRate: Double = 0.0,
    val peakRate: Double = 0.0,
    val windows: Int = 0,
    val wallLevel: Int = 0,
    val wallActiveMs: Long = 0,
    val wallReachedMs: Long = 0,
    val previousRun: PrestigeRun? = null,
    val latestRun: PrestigeRun? = null,
    val bigWallLevel: Int = 0,
)

@Serializable
data class PrestigeRun(val level: Int, val paidFiles: BigInteger, val activeMs: Long = 0)

internal fun PrestigeRhythm.afterSwipe(elapsed: Long, income: BigInteger, level: Int, windowMs: Long): PrestigeRhythm {
    val time = activeMs + elapsed
    val work = activeP + income
    val reached = if (wallLevel > 0 && wallReachedMs == 0L && level >= wallLevel) time.coerceAtLeast(1) else wallReachedMs
    if (time - windowAtMs < windowMs) return copy(activeMs = time, activeP = work, wallReachedMs = reached)
    val log = RuleSet.log10(work + BigInteger.ONE)
    val rate = (log - windowStartLog) * 60_000.0 / (time - windowAtMs)
    return copy(activeMs = time, activeP = work, wallReachedMs = reached, windowAtMs = time, windowStartLog = log,
        latestRate = rate, peakRate = maxOf(peakRate, rate), windows = windows + 1)
}

fun PrestigeRhythm.rateRatioPermille(): Int? =
    if (peakRate > 0.0) (latestRate * 1_000 / peakRate).roundToInt() else null

fun PrestigeRhythm.fileImprovementPermille(): Int? {
    val prior = previousRun?.paidFiles ?: return null
    val current = latestRun?.paidFiles ?: return null
    if (prior.signum() <= 0) return null
    val logRatio = RuleSet.log10(current.max(BigInteger.ONE)) - RuleSet.log10(prior)
    return ((10.0.pow(logRatio.coerceIn(-10.0, 6.0)) - 1.0) * 1_000).roundToInt()
}

fun PrestigeRhythm.levelImprovement(): Int? = latestRun?.level?.let { level -> previousRun?.level?.let { level - it } }
