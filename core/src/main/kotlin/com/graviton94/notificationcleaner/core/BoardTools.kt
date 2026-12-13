package com.graviton94.notificationcleaner.core

internal object BoardTools {
    const val shieldDurationMs = 180_000L
    const val shieldRecommendedMoves = 6L

    fun enabled(rules: RuleSet): Boolean = rules.notificationSwapPilot || rules.spamFilterStepsPilot || rules.spamShieldPilot

    fun canSwap(rules: RuleSet, s: GameState): Boolean =
        rules.notificationSwapPilot && rules.fallingChains && !s.challengeBoard && s.account.notificationSwapUnlocked &&
            s.account.notificationSwapChargeCycle == s.backup.cloud.syncs

    fun spamChainPermille(rules: RuleSet, rank: Int): Int =
        if (!rules.spamFilterStepsPilot) 1_000 else when (rank.coerceAtLeast(0)) {
            in 0..9 -> 1_000
            in 10..19 -> 700
            in 20..29 -> 450
            else -> 250
        }

    fun shieldActive(rules: RuleSet, s: GameState, now: Long): Boolean =
        !s.challengeBoard && ((rules.spamShieldPilot && now < s.account.spamShieldUntil) ||
            (rules.commerceTrial && now < s.runShieldUntil))

    fun autoClear(rules: RuleSet, s: GameState, now: Long): Boolean =
        rules.commerceTrial && rules.runSpamTreatment != SpamTreatment.Suppress &&
            !s.challengeBoard && now < s.runShieldUntil

    fun shieldAvailable(rules: RuleSet, s: GameState, now: Long): Boolean =
        rules.spamShieldPilot && !s.challengeBoard && s.backup.cloud.syncs >= 1 &&
            (s.account.recoveryPaidCycle != null || s.account.notificationSwapUnlocked) &&
            (s.account.spamShieldCycle ?: -1) < s.backup.cloud.syncs && !shieldActive(rules, s, now)

    fun shieldMoveEstimate(engine: Engine, s: GameState, now: Long): Long {
        val feverMs = when {
            engine.feverActive(s, now) -> s.feverUntil - now
            s.feverGaugeBp >= 10_000 -> engine.feverDurationMs(s)
            else -> 0L
        }
        return s.energy.toLong() + s.freeSwipes + feverMs / 3_000L
    }

    fun startShield(rules: RuleSet, s: GameState, now: Long): GameState? {
        if (!shieldAvailable(rules, s, now)) return null
        return s.withAccount { it.copy(spamShieldUntil = now + shieldDurationMs, spamShieldCycle = s.backup.cloud.syncs) }
    }
}
