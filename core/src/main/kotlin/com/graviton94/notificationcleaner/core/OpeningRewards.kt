package com.graviton94.notificationcleaner.core

/** One-time cosmetic rewards for playing the first ten minutes. */
object OpeningRewards {
    private const val checkpoints = 11
    private const val swipesPerCheckpoint = 3

    internal fun begin(s: GameState, now: Long, rules: RuleSet): GameState {
        if (rules.openingRewardStepMs <= 0 || s.challengeBoard || s.account.openingFirstSwipeAt >= 0 ||
            s.backup.resets > 0 || s.backup.cloud.syncs > 0) return s
        return s.withAccount { it.copy(openingFirstSwipeAt = now) }
    }

    private fun actionLimit(s: GameState): Int =
        ((s.account.stats[Stat.Swipes.name] ?: 0L) / swipesPerCheckpoint).coerceIn(0, checkpoints.toLong()).toInt()

    fun earned(s: GameState, now: Long, rules: RuleSet): Int {
        val start = s.account.openingFirstSwipeAt
        if (rules.openingRewardStepMs <= 0 || start < 0 || s.challengeBoard) return 0
        return ((now - start).coerceAtLeast(0) / rules.openingRewardStepMs).coerceAtMost(actionLimit(s).toLong()).toInt()
    }

    fun nextAt(s: GameState, now: Long, rules: RuleSet): Long? {
        val current = earned(s, now, rules)
        val start = s.account.openingFirstSwipeAt
        if (rules.openingRewardStepMs <= 0 || start < 0 || s.challengeBoard || current >= actionLimit(s)) return null
        return start + (current + 1) * rules.openingRewardStepMs
    }

    internal fun claim(s: GameState, now: Long, rules: RuleSet): GameState? {
        val earned = earned(s, now, rules)
        val unpaid = earned - s.account.openingRewardsClaimed
        if (unpaid <= 0) return null
        return s.withAccount { it.copy(openingRewardsClaimed = earned, pieces = it.pieces + unpaid) }
    }
}
