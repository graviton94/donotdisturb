package com.graviton94.notificationcleaner.core

enum class CosmeticKind(val id: String) {
    Theme("theme"), Card("card"), Title("title"), Chain("chain")
}

data class Cosmetic(val id: String, val kind: CosmeticKind, val cost: Int)

/** Collection cosmetics share the account's piece balance and never enter the income formulas. */
object Cosmetics {
    val items = listOf(
        Cosmetic("mint_shade", CosmeticKind.Theme, 8),
        Cosmetic("paper_card", CosmeticKind.Card, 10),
        Cosmetic("quiet_keeper", CosmeticKind.Title, 12),
        Cosmetic("lime_chain", CosmeticKind.Chain, 14),
        Cosmetic("midnight_shade", CosmeticKind.Theme, 18),
        Cosmetic("glass_card", CosmeticKind.Card, 22),
        Cosmetic("night_curator", CosmeticKind.Title, 28),
        Cosmetic("violet_chain", CosmeticKind.Chain, 36),
    )
    private val byId = items.associateBy(Cosmetic::id)

    fun buy(s: GameState, id: String): GameState? {
        val item = byId[id] ?: return null
        val account = s.account
        if (id in account.ownedCosmetics || account.pieces < item.cost) return null
        return s.withAccount { it.copy(pieces = it.pieces - item.cost, ownedCosmetics = it.ownedCosmetics + id) }
    }

    fun equip(s: GameState, id: String): GameState? {
        val item = byId[id] ?: return null
        val account = s.account
        if (id !in account.ownedCosmetics || account.equippedCosmetics[item.kind.id] == id) return null
        return s.withAccount { it.copy(equippedCosmetics = it.equippedCosmetics + (item.kind.id to id)) }
    }
}
