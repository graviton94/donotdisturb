package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import java.math.BigInteger
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class DeckUpgradeRanks(
    val all: Int = 0,
    val regions: Map<Region, Int> = emptyMap(),
    val categories: Map<Category, Int> = emptyMap(),
) {
    init {
        require(all >= 0 && regions.values.all { it >= 0 } && categories.values.all { it >= 0 })
    }
}

internal object DeckUpgrades {
    private enum class Scope(val level: Int, val priceBp: Long, val ratio: Int) {
        All(12, 220, 1_270), Region(16, 280, 1_240), Synergy(20, 330, 1_210),
    }

    private data class PriceKey(val anchor: BigInteger, val scope: Scope, val rank: Int)
    private val prices = ConcurrentHashMap<PriceKey, BigInteger>()
    private val tenThousand = BigInteger.valueOf(10_000)

    data class Line(
        val id: String, val unlockLevel: Int, val rank: Int,
        val active: Boolean, val members: List<String>,
    )

    data class Quote(val cost: BigInteger, val ranks: DeckUpgradeRanks)

    private val empty = DeckUpgradeRanks()

    fun lines(engine: Engine, s: GameState): List<Line> {
        if (!engine.rules.deckUpgradePilot || s.challengeBoard || engine.paidFactoryResets(s) == 0L) return emptyList()
        val ranks = s.deckUpgrades ?: empty
        val apps = s.active.map(Catalog::app)
        return buildList {
            add(Line("all", Scope.All.level, ranks.all, true, s.active))
            for (region in Region.entries) {
                if (region == Region.Stock) continue
                val members = apps.filter { it.region == region }.map { it.id }
                val rank = ranks.regions[region] ?: 0
                if (members.isNotEmpty() || rank > 0) add(Line("region:${region.id}", Scope.Region.level, rank, members.isNotEmpty(), members))
            }
            for (category in Category.entries) {
                val members = apps.filter { it.category == category }.map { it.id }
                val rank = ranks.categories[category] ?: 0
                if (members.size >= 2 || rank > 0) add(Line("synergy:${category.name}", Scope.Synergy.level, rank, members.size >= 2, members))
            }
        }
    }

    fun ranksToStep(rank: Int): Int = 10 - rank % 10

    fun quote(engine: Engine, s: GameState, line: Line, count: Int): Quote? {
        if (!line.active || s.level < line.unlockLevel || (count != 1 && count != ranksToStep(line.rank)) ||
            line.rank > Int.MAX_VALUE - count) return null
        val ranks = s.deckUpgrades ?: empty
        val next = line.rank + count
        val (scope, after) = when {
            line.id == "all" -> Scope.All to ranks.copy(all = next)
            line.id.startsWith("region:") -> {
                val region = Region.entries.first { it.id == line.id.substringAfter(':') }
                Scope.Region to ranks.copy(regions = ranks.regions + (region to next))
            }
            else -> {
                val category = Category.valueOf(line.id.substringAfter(':'))
                Scope.Synergy to ranks.copy(categories = ranks.categories + (category to next))
            }
        }
        val anchor = engine.rules.levelP(12)
        val initial = (anchor * BigInteger.valueOf(scope.priceBp) / tenThousand).max(BigInteger.ONE)
        val cost = (line.rank until next).fold(BigInteger.ZERO) { sum, rank ->
            sum + prices.computeIfAbsent(PriceKey(anchor, scope, rank)) {
                Progression.rankedPrice(initial, scope.ratio, rank, 10, 35)
            }
        }
        return Quote(cost, after)
    }

    fun buy(engine: Engine, s: GameState, id: String, rank: Int, count: Int): GameState {
        val line = lines(engine, s).find { it.id == id && it.rank == rank } ?: return s
        val quote = quote(engine, s, line, count) ?: return s
        if (quote.cost > s.wallet) return s
        return s.copy(wallet = s.wallet - quote.cost, deckUpgrades = quote.ranks)
    }

    fun incomePpm(s: GameState, ranks: DeckUpgradeRanks, app: AppDef): Long {
        val categoryRank = ranks.categories[app.category] ?: 0
        val members = if (categoryRank == 0) 0 else s.active.count { Catalog.app(it).category == app.category }
        val raw = deckUpgradeRawBp(ranks.all, 45) + deckUpgradeRawBp(ranks.regions[app.region] ?: 0, 55) +
            if (members >= 2) deckUpgradeRawBp(categoryRank, if (members >= 3) 220 else 140) else 0L
        return softDeckIncomePpm(raw, 500, 400)
    }
}

internal fun deckUpgradeRawBp(rank: Int, perRank: Int): Long = rank.toLong() * perRank + rank / 10L * perRank * 3

internal fun softDeckIncomePpm(raw: Long, kneeBp: Int, scalePermille: Int): Long {
    val knee = kneeBp.toDouble()
    return Math.round(knee * kotlin.math.ln1p(raw / knee) * scalePermille / 10.0)
}
