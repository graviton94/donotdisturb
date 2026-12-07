package com.graviton94.notificationcleaner.core

internal object BoardTools {
    const val shieldDurationMs = 180_000L

    fun canSwap(rules: RuleSet, s: GameState): Boolean =
        rules.boardToolsPilot && rules.fallingChains && !s.challengeBoard && s.account.notificationSwapUnlocked &&
            s.account.notificationSwapChargeCycle == s.backup.cloud.syncs

    fun spamChainPermille(rules: RuleSet, rank: Int): Int =
        if (!rules.boardToolsPilot) 1_000 else when (rank.coerceAtLeast(0)) {
            in 0..9 -> 1_000
            in 10..19 -> 700
            in 20..29 -> 450
            else -> 250
        }

    fun shieldActive(rules: RuleSet, s: GameState, now: Long): Boolean =
        rules.boardToolsPilot && !s.challengeBoard && now < s.account.spamShieldUntil

    fun shieldAvailable(rules: RuleSet, s: GameState, now: Long): Boolean =
        rules.boardToolsPilot && !s.challengeBoard && s.account.notificationSwapUnlocked && s.backup.cloud.syncs >= 1 &&
            (s.account.spamShieldCycle ?: -1) < s.backup.cloud.syncs && !shieldActive(rules, s, now)

    fun startShield(rules: RuleSet, s: GameState, now: Long): GameState? {
        if (!shieldAvailable(rules, s, now)) return null
        return s.withAccount { it.copy(spamShieldUntil = now + shieldDurationMs, spamShieldCycle = s.backup.cloud.syncs) }
    }
}
