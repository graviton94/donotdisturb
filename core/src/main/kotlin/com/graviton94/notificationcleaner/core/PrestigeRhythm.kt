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
    val cycleStartedAt: Long? = null,
    val paidResets: Int = 0,
    val resetSuggested: Boolean = false,
    val resetReady: Boolean = resetSuggested,
    val frontierEarnedP: BigInteger = BigInteger.ZERO,
    val replayCarryP: BigInteger = BigInteger.ZERO,
)

/** Carry is a quote based on paid frontier chains. Ordinary earnings and prior carry never fund it. */
internal fun PrestigeRhythm.carryAfterPrestige(oldLevel: Int): BigInteger {
    val retained = replayCarryP.takeIf { oldLevel < wallLevel } ?: BigInteger.ZERO
    return retained.max(frontierEarnedP / BigInteger.valueOf(4))
}

@Serializable
data class PrestigeRun(
    val level: Int,
    val paidFiles: BigInteger,
    val activeMs: Long = 0,
    val cycleFilesBefore: BigInteger? = null,
)

internal fun PrestigeRhythm.afterSwipe(elapsed: Long, income: BigInteger, level: Int, windowMs: Long,
    skipOpeningPeak: Boolean): PrestigeRhythm {
    val time = activeMs + elapsed
    val work = activeP + income
    val reached = if (wallLevel > 0 && wallReachedMs == 0L && level >= wallLevel) time.coerceAtLeast(1) else wallReachedMs
    if (time - windowAtMs < windowMs) return copy(activeMs = time, activeP = work, wallReachedMs = reached)
    val log = RuleSet.log10(work + BigInteger.ONE)
    val rate = (log - windowStartLog) * 60_000.0 / (time - windowAtMs)
    val peak = if (skipOpeningPeak && windows == 0) peakRate else maxOf(peakRate, rate)
    return copy(activeMs = time, activeP = work, wallReachedMs = reached, windowAtMs = time, windowStartLog = log,
        latestRate = rate, peakRate = peak, windows = windows + 1)
}

fun PrestigeRhythm.rateRatioPermille(): Int? =
    if (peakRate > 0.0) (latestRate * 1_000 / peakRate).roundToInt() else null

fun PrestigeRhythm.fileImprovementPermille(): Int? {
    val prior = previousRun?.paidFiles ?: return null
    val current = latestRun?.paidFiles ?: return null
    if (prior.signum() <= 0) return null
    return improvementPermille(RuleSet.log10(current.max(BigInteger.ONE)) - RuleSet.log10(prior))
}

/** The run's share of all cycle files after its payout, per minute of active play. */
fun PrestigeRhythm.fileYieldImprovementPermille(): Int? {
    fun rate(run: PrestigeRun): Double? {
        val base = run.cycleFilesBefore ?: return null
        if (run.activeMs <= 0 || run.paidFiles.signum() <= 0) return null
        return RuleSet.log10(run.paidFiles) - RuleSet.log10(base + run.paidFiles) - kotlin.math.log10(run.activeMs.toDouble())
    }
    val prior = previousRun?.let(::rate)
    val current = latestRun?.let(::rate)
    return if (prior == null || current == null) fileImprovementPermille()
        else improvementPermille(current - prior)
}

private fun improvementPermille(logRatio: Double): Int =
    ((10.0.pow(logRatio.coerceIn(-10.0, 6.0)) - 1.0) * 1_000).roundToInt()

fun PrestigeRhythm.levelImprovement(): Int? = latestRun?.level?.let { level -> previousRun?.level?.let { level - it } }
