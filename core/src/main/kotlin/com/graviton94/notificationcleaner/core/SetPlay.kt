package com.graviton94.notificationcleaner.core

/** Extra actions belong to the run. Switching decks cannot clear a spent guard. */
internal data class SetPlay(
    val guardRecovery: Int = 0,
    val feverExtraMs: Long = 0,
    val forecastSteps: Int = 0,
    val followPermille: Int = 0,
) {
    companion object {
        private val none = SetPlay()

        fun read(r: RuleSet, s: GameState): SetPlay {
            if (!r.setPlay || !r.choiceBoard || s.challengeBoard || !r.starMode.hasSets || s.account.premium.isEmpty()) return none
            fun tier(set: StarSet) = if (r.excludedSetForAudit == set.id || r.mutePlayForAudit == set.id) 0 else set.tier(s)
            val guard = if (r.phoneGuard) tier(StarEvolution.phoneGuard) else 0
            return SetPlay(
                guardRecovery = when (guard) { 2 -> 3; 1 -> 5; else -> 0 },
                feverExtraMs = 3000L * tier(StarEvolution.fever),
                forecastSteps = r.relay?.let(::tier) ?: 0,
                followPermille = 150 * tier(StarEvolution.chain),
            )
        }
    }
}
