package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

@Serializable
data class MutationTrialProgress(val appId: String, val remaining: Int = 30, val endedByPrestige: Boolean = false)

/** Opt-in, account-bound free trial. A saved progress record is also the one-time claim receipt. */
internal object MutationTrials {
    internal val choices = mapOf("game_blocks" to Category.Media, "game_monster" to Category.Daily)

    fun hasPartner(s: GameState, appId: String): Boolean =
        s.active.any { it != appId && Catalog.app(it).category == choices[appId] }

    private fun ready(rules: RuleSet, s: GameState, appId: String): Boolean =
        rules.mutationTrialPilot && (rules.growthEdition == 0 || hasPartner(s,appId)) && (!rules.starMode.path || GrowthPath.peak(s, appId) >= GrowthPath.mutationRank) && !s.challengeBoard && s.deckMutationPilot == null &&
            !(rules.prestigeExchangePilot && s.account.prestigeExchange?.mutation != null) &&
            s.backup.cloud.syncs >= 2 && appId in s.active && appId in s.appLevels && s.account.stars(appId) >= rules.premiumMaxStars

    fun offers(rules: RuleSet, s: GameState): List<DeckMutationPilot> = if (s.account.mutationTrial != null) emptyList()
        else choices.mapNotNull { (app, category) -> if (ready(rules, s, app)) DeckMutationPilot(app, category) else null }

    fun start(rules: RuleSet, s: GameState, appId: String): GameState? {
        if (appId !in choices || s.account.mutationTrial != null || !ready(rules, s, appId)) return null
        return s.withAccount { it.copy(mutationTrial = MutationTrialProgress(appId)) }
    }

    fun active(rules: RuleSet, s: GameState): DeckMutationPilot? {
        if (!rules.mutationTrialPilot) return null
        val trial = s.account.mutationTrial ?: return null
        if (trial.remaining !in 1..30 || trial.endedByPrestige || !ready(rules, s, trial.appId)) return null
        return choices[trial.appId]?.let { DeckMutationPilot(trial.appId, it) }
    }

    fun settle(rules: RuleSet, input: GameState, paid: GameState): GameState {
        if (active(rules, input) == null) return paid
        return paid.withAccount { account ->
            val trial = checkNotNull(input.account.mutationTrial)
            account.copy(mutationTrial = trial.copy(remaining = trial.remaining - 1))
        }
    }

    fun onPrestige(account: Account): Account {
        val trial = account.mutationTrial ?: return account
        return if (trial.remaining > 0 && !trial.endedByPrestige) account.copy(mutationTrial = trial.copy(endedByPrestige = true)) else account
    }
}
