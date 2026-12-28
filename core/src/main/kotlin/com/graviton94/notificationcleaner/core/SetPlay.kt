package com.graviton94.notificationcleaner.core

/** One effect of a set: what happens, and how much of it at tier 1 and tier 2. */
data class SetPerk(val kind: String, val low: Int, val high: Int) {
    fun at(tier: Int) = when (tier) { 2 -> high; 1 -> low; else -> 0 }
    /** A share of income keeps growing with the set's mastery depth, like the numbers on its card. */
    internal fun at(tier: Int, depth: Int) = at(tier).let { if (tier == 2 && kind in shares) it + it * depth / 10 else it }
    private companion object { val shares = setOf("blaze","rate","media","clean") }
}

/**
 * The effect each set runs. Null keeps the older pair of effects (before 12-28) for that set; a perk replaces both with one.
 * firewall: battery, wild, clean. ignition: time, extend, carry. relay: paste, queue, stack. cascade: rate, climb, echo.
 */
data class SetBook(
    val guard: SetPerk? = null,
    val fever: SetPerk? = null,
    val relay: SetPerk? = null,
    val chain: SetPerk? = null,
    val firstResetLevel: Int? = null,
    val dungeon: DungeonRules? = null,
) {
    fun of(id: String) = when (id) { "firewall" -> guard; "ignition" -> fever; "relay" -> relay; "cascade" -> chain; else -> null }
}

/** Extra actions belong to the run. Switching decks cannot clear a spent guard. */
internal data class SetPlay(
    val guardRecovery: Int = 0,
    val feverExtraMs: Long = 0,
    val forecastSteps: Int = 0,
    val followPermille: Int = 0,
    val perks: Map<String,Int> = emptyMap(),
) {
    /** Strength of a replacement effect, 0 while its set is off. */
    fun perk(kind: String) = perks[kind] ?: 0

    companion object {
        private val none = SetPlay()

        fun read(r: RuleSet, s: GameState): SetPlay {
            val book = r.setPlay ?: return none
            if (!r.choiceBoard || s.challengeBoard || !r.starMode.hasSets || s.account.premium.isEmpty()) return none
            fun tier(set: StarSet) = if (r.excludedSetForAudit == set.id || r.mutePlayForAudit == set.id) 0 else set.tier(s)
            val perks = linkedMapOf<String,Int>()
            // Tier for the shipped effect. A replacement hands its own strength over instead.
            fun shipped(set: StarSet): Int {
                val tier = tier(set)
                val perk = book.of(set.id) ?: return tier
                if (tier > 0) perks[perk.kind] = perk.at(tier, if (tier == 2 && r.deepSteps) set.depth(s) else 0)
                return 0
            }
            val guard = if (r.phoneGuard) shipped(StarEvolution.phoneGuard) else 0
            val fever = shipped(StarEvolution.fever)
            val relay = r.relay?.let(::shipped) ?: 0
            val chain = shipped(StarEvolution.chain)
            return SetPlay(
                guardRecovery = when (guard) { 2 -> 3; 1 -> 5; else -> 0 },
                feverExtraMs = 3000L * fever + (perks["time"] ?: 0),
                forecastSteps = relay,
                followPermille = 150 * chain,
                perks = perks,
            )
        }
    }
}
