package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ONE
import java.math.BigInteger.ZERO
import kotlinx.serialization.Serializable

@Serializable
data class GoalPeriod(
    val key: Long,
    val goals: Map<String, Long>,
    val progress: Map<String, Long> = emptyMap(),
    val claimed: Boolean = false,
)

data class IncomeReward(val rate: BigInteger, val milliMinutes: Int, val paid: BigInteger)

data class AchievementRank(
    val id: String, val rank: Int, val progress: BigInteger, val nextGoal: BigInteger, val pieces: Int,
)

/** Values a reward from the current run's recent rate. The caller decides whether to sample its payout. */
object IncomeRewards {
    fun amount(s: GameState, milliMinutes: Int): BigInteger =
        s.earnRate * BigInteger.valueOf(milliMinutes.toLong()) / BigInteger.valueOf(1_000)

    fun quote(engine: Engine, s: GameState, milliMinutes: Int, levelCap: Int): IncomeReward =
        IncomeReward(s.earnRate, milliMinutes, amount(s, milliMinutes).min(engine.jackpotRoom(s, levelCap)))

    fun contextual(engine: Engine, s: GameState, amount: BigInteger, levelCap: Int): IncomeReward {
        val paid = amount.min(engine.jackpotRoom(s, levelCap)).max(ZERO)
        val rate = s.earnRate
        val minutes = if (rate.signum() <= 0) 0 else
            (paid * BigInteger.valueOf(1_000) / rate).min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt()
        return IncomeReward(rate, minutes, paid)
    }
}

/** The original launch path remains available for a player's first 84 days. */
object GrowthProgress {
    const val LEGACY_DAYS = 84L
    const val DAILY_MINUTES = 5_000
    const val WEEKLY_MINUTES = 15_000
    const val ACHIEVEMENT_MINUTES = 8_000

    fun begin(s: GameState, now: Long): GameState =
        if (s.account.growthEpochDay >= 0) s else s.withAccount {
            it.copy(growthEpochDay = it.installDay.takeIf { day -> day >= 0 } ?: dayOf(now))
        }

    fun active(s: GameState, now: Long, rules: RuleSet? = null): Boolean {
        if (s.account.growthEpochDay < 0) return false
        if (dayOf(now) - s.account.growthEpochDay >= LEGACY_DAYS) return true
        return rules?.progressionV3 == true && rules.v3GrowthUnlockLevel > 0 && s.backup.cloud.syncs > 0 &&
            maxOf(s.level, s.backup.bestLevel) >= rules.v3GrowthUnlockLevel
    }

    private fun stat(s: GameState, k: Stat) = s.account.stats[k.name] ?: 0L

    internal fun wasHighMark(s: GameState, achievement: Achievement): Boolean = achievement.title in s.account.titles

    private fun counter(s: GameState, a: Achievement): BigInteger =
        s.account.achievementWideCounts[a.name] ?: BigInteger.valueOf(when (a) {
            Achievement.Spam1000 -> stat(s, Stat.SpamCleared)
            Achievement.Crash100 -> stat(s, Stat.CrashRestarts)
            else -> s.account.achievementCounts[a.name] ?: 0
        })

    fun achievement(s: GameState, a: Achievement): AchievementRank {
        val rank = maxOf(s.account.achievementRanks[a.name] ?: 0, if (wasHighMark(s, a)) 1 else 0)
        val base = when (a) {
            Achievement.FirstReset, Achievement.FirstSync -> 1L
            Achievement.LastApp -> 2L
            Achievement.Chain10, Achievement.Wave9 -> 10L
            Achievement.Spam1000 -> 1_000L
            Achievement.Crash100 -> 100L
            Achievement.Pro10 -> 10L
            Achievement.Streak30 -> 30L
        }
        val goal = BigInteger.valueOf(base).shiftLeft(rank)
        return AchievementRank(a.name, rank, counter(s, a), goal,
            if (rank in 1..3) 1 else 0)
    }

    fun claimAchievement(shop: Shop, s: GameState, a: Achievement, now: Long): GameState? {
        if (!active(s, now, shop.rules)) return null
        val next = achievement(s, a)
        if (next.rank == 0 || next.progress < next.nextGoal) return null
        val paid = shop.grantP(s, IncomeRewards.amount(s, ACHIEVEMENT_MINUTES), shop.rules.adLevelCap)
        if (paid.runEarned == s.runEarned) return null
        return paid.withAccount {
            it.copy(achievementRanks = it.achievementRanks + (a.name to next.rank + 1), pieces = it.pieces + next.pieces)
        }
    }

    private fun key(now: Long, weekly: Boolean): Long = if (!weekly) dayOf(now) else Math.floorDiv(dayOf(now) + 3, 7)

    fun period(s: GameState, now: Long, weekly: Boolean): GoalPeriod {
        val key = key(now, weekly)
        val existing = if (weekly) s.account.weeklyGoals else s.account.dailyGoals
        if (existing != null && existing.key >= key) return existing   // a period already started never starts over
        val highest = maxOf(s.backup.bestLevel, s.level)
        val res = stat(s, Stat.Resets)
        val incomeDigits = s.earnRate.toString().length
        val scale = 1 + highest.toLong() / 100 + incomeDigits / 100 + res / 60
        val weight = (64 - java.lang.Long.numberOfLeadingZeros(scale)).toLong()
        val n = weight * if (weekly) 4 else 1
        return GoalPeriod(key, mapOf(Stat.Swipes.name to 60 * n, Stat.Bursts.name to 55 * n, Stat.Upgrades.name to 12 * n))
    }

    fun lockPeriodAtEntry(s: GameState, now: Long, rules: RuleSet? = null): GameState = rollPeriods(s, now, rules)

    internal fun rollPeriods(s: GameState, now: Long, rules: RuleSet? = null): GameState {
        if (!active(s, now, rules)) return s
        val daily = period(s, now, false)
        val weekly = period(s, now, true)
        if (daily === s.account.dailyGoals && weekly === s.account.weeklyGoals) return s
        return s.withAccount { it.copy(dailyGoals = daily, weeklyGoals = weekly) }
    }

    fun claimMission(shop: Shop, s: GameState, now: Long, weekly: Boolean): GameState? {
        if (!active(s, now, shop.rules)) return null
        val period = period(s, now, weekly)
        if (period.claimed || period.goals.any { (k, goal) -> (period.progress[k] ?: 0) < goal }) return null
        val paid = shop.grantP(s, IncomeRewards.amount(s, if (weekly) WEEKLY_MINUTES else DAILY_MINUTES), shop.rules.adLevelCap)
        if (paid.runEarned == s.runEarned) return null
        // Use the existing day ledger. Completing both daily paths can never double the data award.
        val rewarded = if (weekly) paid else shop.claimMissions(paid, now)
        return rewarded.withAccount {
            if (weekly) it.copy(weeklyGoals = period.copy(claimed = true))
            else it.copy(dailyGoals = period.copy(claimed = true))
        }
    }

    /** Completes today's swipe and burst goals; the same state when there is nothing left to complete. */
    internal fun fillToday(s: GameState, now: Long, rules: RuleSet? = null): GameState {
        if (!active(s, now, rules)) return s
        val today = period(s, now, false)
        val next = today.add(mapOf(Stat.Swipes to (today.goals[Stat.Swipes.name] ?: 0), Stat.Bursts to (today.goals[Stat.Bursts.name] ?: 0)))
        return if (next === today) s else s.withAccount { it.copy(dailyGoals = next) }
    }

    internal fun GoalPeriod.add(adds: Map<Stat, Long>): GoalPeriod {
        val next = progress.toMutableMap()
        for ((stat, value) in adds) {
            val cap = goals[stat.name] ?: continue
            next[stat.name] = minOf(cap, (next[stat.name] ?: 0L) + value)
        }
        return if (next == progress) this else copy(progress = next)
    }

    internal fun recordCounter(s: GameState, a: Achievement): GameState {
        val current = s.account.achievementCounts[a.name] ?: 0
        if (current < Long.MAX_VALUE) return s.withAccount {
            it.copy(achievementCounts = it.achievementCounts + (a.name to current + 1))
        }
        return s.withAccount { it.copy(achievementWideCounts = it.achievementWideCounts + (a.name to (counter(s, a) + ONE))) }
    }

    internal fun keepStatOverflow(before: GameState, after: GameState, a: Achievement, stat: Stat, add: Long): GameState {
        val previous = stat(before, stat)
        if (add == 0L || Long.MAX_VALUE - previous >= add) return after
        val wide = counter(before, a) + BigInteger.valueOf(add)
        return after.withAccount { it.copy(achievementWideCounts = it.achievementWideCounts + (a.name to wide)) }
    }

    fun progressPermille(progress: BigInteger, goal: BigInteger): Int =
        (progress.max(ZERO).min(goal.max(ONE)) * BigInteger.valueOf(1_000) / goal.max(ONE)).toInt()
}
