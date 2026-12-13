package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

data class PrestigeExchangeSelection(
    val generation: Long,
    val stars: Set<String> = emptySet(),
    val mutation: Boolean = false,
)

@Serializable
data class StarExchangeVoucher(val id: String, val tier: Int, val stars: Int)

@Serializable
data class MutationResearchRight(val app: String? = null, val grade: Int = 1)

@Serializable
data class PrestigeExchangeInventory(
    val generation: Long = 0,
    val nextStarId: Long = 1,
    val assignedStarIds: Map<String, String> = emptyMap(),
    val starVouchers: List<StarExchangeVoucher> = emptyList(),
    val mutation: MutationResearchRight? = null,
)

internal object PrestigeExchange {
    const val researchCost = 2_000L

    /** Release recorded rights within the same transition that creates the next run. */
    fun afterPrestige(rules: RuleSet, account: Account, selection: PrestigeExchangeSelection?, factory: Boolean, paid: Boolean): Account? {
        if (!rules.prestigeExchangePilot) return account.takeIf { selection == null }
        val current = account.prestigeExchange ?: PrestigeExchangeInventory()
        if (selection == null) return account.copy(prestigeExchange = current.copy(generation = current.generation + 1))
        val count = selection.stars.size + if (selection.mutation) 1 else 0
        if (!paid || selection.generation != current.generation || count == 0 || (factory && count > 1)) return null
        if (selection.stars.any { !Catalog.hasApp(it) || account.stars(it) !in 1..rules.premiumMaxStars }) return null
        if (selection.mutation && current.mutation?.app == null) return null

        var nextId = current.nextStarId
        val released = selection.stars.sorted().map { app ->
            StarExchangeVoucher(
                current.assignedStarIds[app] ?: "star-${nextId++}",
                Catalog.app(app).tier,
                account.stars(app),
            )
        }
        return account.copy(
            premium = account.premium - selection.stars,
            prestigeExchange = current.copy(
                generation = current.generation + 1,
                nextStarId = nextId,
                assignedStarIds = current.assignedStarIds - selection.stars,
                starVouchers = current.starVouchers + released,
                mutation = if (selection.mutation) current.mutation?.copy(app = null) else current.mutation,
            ),
        )
    }

    private fun targetOpen(engine: Engine, s: GameState, app: String): Boolean =
        Catalog.hasApp(app) && (app in s.appLevels || engine.unlocked(s, app))

    fun starTargets(engine: Engine, s: GameState, voucher: StarExchangeVoucher): List<String> =
        Catalog.forRules(engine.rules).filter { it.tier == voucher.tier && s.account.stars(it.id) == 0 &&
            targetOpen(engine, s, it.id) && (!engine.rules.starMode.path || GrowthPath.qualified(s,it.id,voucher.stars)) }.map { it.id }

    fun assignStar(engine: Engine, s: GameState, generation: Long, id: String, app: String): GameState? {
        if (!engine.rules.prestigeExchangePilot || s.challengeBoard) return null
        val inventory = s.account.prestigeExchange?.takeIf { it.generation == generation } ?: return null
        val voucher = inventory.starVouchers.find { it.id == id } ?: return null
        if (app !in starTargets(engine, s, voucher)) return null
        return s.withAccount { account ->
            account.copy(premium = account.premium + (app to voucher.stars), prestigeExchange = inventory.copy(
                assignedStarIds = inventory.assignedStarIds + (app to id),
                starVouchers = inventory.starVouchers - voucher,
            ))
        }
    }

    fun mutationTargets(engine: Engine, s: GameState, grade: Int): List<String> {
        if (grade != 1 || s.backup.cloud.syncs < 2) return emptyList()
        return MutationTrials.choices.keys.filter { s.account.stars(it) >= engine.rules.premiumMaxStars && targetOpen(engine, s, it) &&
            (!engine.rules.starMode.path || GrowthPath.peak(s,it) >= GrowthPath.mutationRank && it in s.appLevels) }
    }

    fun researchOffers(engine: Engine, s: GameState): List<String> {
        if (!engine.rules.prestigeExchangePilot || s.challengeBoard || s.account.prestigeExchange?.mutation != null) return emptyList()
        if (s.account.mutationTrial?.let { it.remaining > 0 && !it.endedByPrestige } == true) return emptyList()
        return mutationTargets(engine, s, 1).filter {
            it in s.appLevels && (engine.rules.growthEdition == 0 || (it in s.active && MutationTrials.hasPartner(s,it)))
        }
    }

    fun assignMutation(engine: Engine, s: GameState, generation: Long, grade: Int, app: String): GameState? {
        if (!engine.rules.prestigeExchangePilot || s.challengeBoard) return null
        val inventory = s.account.prestigeExchange?.takeIf { it.generation == generation } ?: return null
        val right = inventory.mutation?.takeIf { it.app == null && it.grade == grade } ?: return null
        if (app !in mutationTargets(engine, s, grade)) return null
        return s.withAccount { it.copy(prestigeExchange = inventory.copy(mutation = right.copy(app = app))) }
    }

    fun activeMutation(rules: RuleSet, s: GameState): DeckMutationPilot? {
        if (!rules.prestigeExchangePilot || s.challengeBoard) return null
        val app = s.account.prestigeExchange?.mutation?.takeIf { it.grade == 1 }?.app ?: return null
        if (s.backup.cloud.syncs < 2 || app !in s.active || app !in s.appLevels || s.account.stars(app) < rules.premiumMaxStars) return null
        if (rules.growthEdition > 0 && (GrowthPath.peak(s,app) < GrowthPath.mutationRank || !MutationTrials.hasPartner(s,app))) return null
        return MutationTrials.choices[app]?.let { DeckMutationPilot(app, it) }
    }
}
