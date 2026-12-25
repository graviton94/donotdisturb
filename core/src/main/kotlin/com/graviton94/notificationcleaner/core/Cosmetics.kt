package com.graviton94.notificationcleaner.core

enum class CosmeticKind(val id: String) {
    Theme("theme"), Card("card"), Title("title"), Chain("chain"),
    Burst("burst"), Trail("trail"), Sound("sound"), Backdrop("backdrop"),
    TitleBackground("title_bg"), MiruOutfit("miru_outfit")
}

enum class CosmeticRarity(val id: String) { Common("common"), Rare("rare"), Legendary("legendary") }

data class Cosmetic(
    val id: String, val kind: CosmeticKind, val cost: Int,
    val rarity: CosmeticRarity = CosmeticRarity.Common, val season: Int = 0,
)

data class CosmeticOffer(val item: Cosmetic, val cost: Int, val available: Boolean, val archive: Boolean, val endsAt: Long?, val featured: Boolean, val rotation: Long, val revealed: Boolean, val revealAt: Long?)

/** Piece exchange has no gameplay effects. The original eight slots remain the first collection. */
object Cosmetics {
    private val starts = java.time.LocalDate.of(2026, 12, 7).toEpochDay()
    private const val DAYS = 28L
    private const val ARCHIVE_EXTRA = 2
    private val classic = listOf(
        Cosmetic("mint_shade", CosmeticKind.Theme, 8),
        Cosmetic("paper_card", CosmeticKind.Card, 10),
        Cosmetic("quiet_keeper", CosmeticKind.Title, 12),
        Cosmetic("lime_chain", CosmeticKind.Chain, 14),
        Cosmetic("midnight_shade", CosmeticKind.Theme, 18),
        Cosmetic("glass_card", CosmeticKind.Card, 22),
        Cosmetic("night_curator", CosmeticKind.Title, 28),
        Cosmetic("violet_chain", CosmeticKind.Chain, 36),
    )
    private val seasons = listOf(
        Cosmetic("pixel_burst", CosmeticKind.Burst, 10, season = 1),
        Cosmetic("type_keys", CosmeticKind.Sound, 12, season = 1),
        Cosmetic("office_desk", CosmeticKind.Backdrop, 14, CosmeticRarity.Rare, 1),
        Cosmetic("firework_burst", CosmeticKind.Burst, 16, CosmeticRarity.Legendary, 1),
        Cosmetic("pixel_tones", CosmeticKind.Sound, 10, season = 2),
        Cosmetic("starlight_trail", CosmeticKind.Trail, 12, season = 2),
        Cosmetic("space_station", CosmeticKind.Backdrop, 14, CosmeticRarity.Rare, 2),
        Cosmetic("lightning_burst", CosmeticKind.Burst, 16, CosmeticRarity.Legendary, 2),
        Cosmetic("bubble_wrap", CosmeticKind.Sound, 10, season = 3),
        Cosmetic("prism_trail", CosmeticKind.Trail, 12, season = 3),
        Cosmetic("deep_sea", CosmeticKind.Backdrop, 14, CosmeticRarity.Rare, 3),
        Cosmetic("heart_burst", CosmeticKind.Burst, 16, CosmeticRarity.Legendary, 3),
    )
    /** Given by the Ultra pass, never sold for pieces: listed only for those who have it. */
    const val ULTRA_BURST = "ultra_burst"
    private val ultra = Cosmetic(ULTRA_BURST, CosmeticKind.Burst, 0, CosmeticRarity.Legendary)
    val items = classic + seasons
    // Art and release timing are pending; test saves can exercise the slots before the examples go on sale.
    internal val expansionExamples = listOf(
        Cosmetic("title_bg_spring_window", CosmeticKind.TitleBackground, 18, CosmeticRarity.Rare, season = 1),
        Cosmetic("miru_outfit_raincoat", CosmeticKind.MiruOutfit, 24, CosmeticRarity.Rare, season = 2),
    )
    private val byId = (items + ultra + expansionExamples).associateBy(Cosmetic::id)
    private val seasonOne = seasons.filter { it.season == 1 }
    private val seasonOnePremiere = setOf("firework_burst", "office_desk", "type_keys")

    fun seasonOneReveals(account: Account, now: Long) =
        seasonOne.filter { dayOf(now) >= starts || it.id in account.ownedCosmetics }

    fun revealAt(item: Cosmetic): Long? {
        if (item.season != 1 || item.id in seasonOnePremiere) return null
        return (starts + 7) * DAY_MS
    }

    fun revealed(item: Cosmetic, account: Account, now: Long): Boolean =
        item.id in account.ownedCosmetics || revealAt(item)?.let { now >= it } != false

    internal fun rotation(now: Long): Long = dayOf(now).let { if (it < starts) 0 else 1 + (it - starts) / DAYS }

    fun offer(s: GameState, now: Long): List<CosmeticOffer> {
        val day = dayOf(now)
        val rotation = rotation(now)
        val featuredSet = if (rotation == 0L) 0 else (1 + (rotation - 1) % 3).toInt()
        val unlock = classic.all { it.id in s.account.ownedCosmetics }
        return (if (ULTRA_BURST in s.account.ownedCosmetics) items + ultra else items).mapNotNull { item ->
            val from = starts + (item.season - 1) * DAYS
            if (item.season != 0 && day < from && item.id !in s.account.ownedCosmetics) return@mapNotNull null
            val ends = if (item.season == 0) null else from + DAYS
            val archive = ends != null && day >= ends
            val revealed = revealed(item, s.account, now)
            val featured = item.season > 0 && item.season == featuredSet && revealed
            val deadline = if (featured) starts + rotation * DAYS else ends
            CosmeticOffer(item, item.cost + if (archive) ARCHIVE_EXTRA else 0, revealed && (item.season == 0 || unlock),
                archive, deadline?.times(DAY_MS), featured, rotation, revealed, revealAt(item))
        }
    }

    fun buy(s: GameState, id: String, now: Long = System.currentTimeMillis()): GameState? {
        val quote = offer(s, now).firstOrNull { it.item.id == id && it.available } ?: return null
        val account = s.account
        if (id in account.ownedCosmetics || account.pieces < quote.cost) return null
        return s.withAccount { it.copy(pieces = it.pieces - quote.cost, ownedCosmetics = it.ownedCosmetics + id) }
    }

    fun equip(s: GameState, id: String): GameState? {
        val item = byId[id] ?: return null
        val account = s.account
        if (id !in account.ownedCosmetics || account.equippedCosmetics[item.kind.id] == id) return null
        return s.withAccount { it.copy(equippedCosmetics = it.equippedCosmetics + (item.kind.id to id)) }
    }
}
