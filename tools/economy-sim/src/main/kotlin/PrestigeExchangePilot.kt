import com.graviton94.notificationcleaner.core.Account
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Category
import com.graviton94.notificationcleaner.core.DeckMutationPilot
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.withAccount
import java.math.BigInteger

internal enum class ExchangePolicy { Fixed, Limited, Full }
private val exchangePolicy = System.getenv("SIM_PILOT_EXCHANGE")?.let(ExchangePolicy::valueOf) ?: ExchangePolicy.Fixed
private val researchInPilot = System.getenv("SIM_PILOT_MUTATION") == "1"
private const val MUTATION_COST = 2_000L

private val mutationOptions = listOf(DeckMutationPilot("game_blocks", Category.Media),
    DeckMutationPilot("game_monster", Category.Daily))

private fun inventory(stars: Map<String, Int>) = stars.entries.filter { it.value > 0 }
    .groupingBy { (id, n) -> Catalog.app(id).tier to n }.eachCount()

/** A swap does not create a new voucher or overwrite a second bundle. */
private fun swapBundles(stars: Map<String, Int>, from: String, to: String): Map<String, Int> {
    require(from != to && Catalog.app(from).tier == Catalog.app(to).tier && (stars[from] ?: 0) > 0)
    val destination = stars[to] ?: 0
    val withoutSource = if (destination == 0) stars - from else stars + (from to destination)
    return withoutSource + (to to stars.getValue(from))
}

internal class PrestigeExchangePilot(
    private val engine: Engine,
    private val policy: ExchangePolicy = exchangePolicy,
    private val enableMutation: Boolean = researchInPilot,
    initialMutation: DeckMutationPilot? = null,
    private val preferRebuy: Boolean = false,
) {
    private var mutation: DeckMutationPilot? = initialMutation
    var resetMoves = 0
        private set
    var syncMoves = 0
        private set
    var mutationMoves = 0
        private set
    var research = 0
        private set
    var transitions = 0
        private set
    var errors = 0
        private set

    fun apply(kind: String, before: GameState, after: GameState): GameState {
        if (policy == ExchangePolicy.Fixed && !enableMutation) return after
        val eligible = if (kind == "sync") after.backup.cloud.syncs > before.backup.cloud.syncs else after.backup.resets > before.backup.resets
        if (!eligible) return after.copy(deckMutationPilot = mutation)
        transitions++
        val priorStars = after.account.premium
        var stars = priorStars
        var deck = before.active
        var moves = 0
        val limit = when (policy) {
            ExchangePolicy.Fixed -> 0
            ExchangePolicy.Limited -> if (kind == "reset") 1 else priorStars.size + 1
            ExchangePolicy.Full -> priorStars.size + 1
        }
        val owned = before.appLevels.keys.sorted().groupBy { Catalog.app(it).tier }
        val touched = mutableSetOf<String>()
        val scoringState = if (preferRebuy) after.copy(appLevels = before.appLevels.mapValues { 1 }) else before
        fun value(premium: Map<String, Int>, board: List<String>, mut: DeckMutationPilot?): BigInteger {
            val score = scoringState.withAccount { it.copy(premium = premium) }.copy(deckMutationPilot = mut)
            return engine.deckValuation(score, BigInteger.valueOf(1_000))(board)
        }
        var best = if (limit > 0) value(stars, deck, mutation) else BigInteger.ZERO
        for (from in priorStars.keys.sorted()) {
            if (moves == limit) break
            if (from in touched || (stars[from] ?: 0) == 0) continue
            var bestTarget: String? = null
            var bestDeck = deck
            var bestStars = stars
            var bestValue = best
            for (to in owned[Catalog.app(from).tier].orEmpty()) {
                if (to == from || to in touched || stars[to] == stars[from] || (to !in deck && from !in deck)) continue
                if (preferRebuy && (!engine.unlocked(after, to) || engine.appPrice(after, to) > engine.appPrice(after, from))) continue
                val changed = swapBundles(stars, from, to)
                val trialDeck = if (to in deck) deck else deck.map { if (it == from) to else it }
                val trial = value(changed, trialDeck, mutation)
                if (trial > bestValue) {
                    bestTarget = to
                    bestDeck = trialDeck
                    bestStars = changed
                    bestValue = trial
                }
            }
            if (bestTarget != null) {
                moves++
                touched += from
                touched += bestTarget
                stars = bestStars
                deck = bestDeck
                best = bestValue
            }
        }
        if (kind == "sync") syncMoves += moves else resetMoves += moves
        var next = after.withAccount { it.copy(premium = stars) }
        val mutationBefore = mutation
        if (enableMutation && after.backup.cloud.syncs >= 2) {
            val options = mutationOptions.filter { next.account.stars(it.appId) >= engine.rules.premiumMaxStars && it.appId in deck }
            val current = value(stars, deck, mutation)
            val target = options.maxByOrNull { value(stars, deck, it) }
            if (target != null && value(stars, deck, target) > current) {
                if (mutation == null && next.account.credits >= MUTATION_COST) {
                    next = next.withAccount { it.copy(credits = it.credits - MUTATION_COST, creditsSpent = it.creditsSpent + MUTATION_COST) }
                    mutation = target
                    research++
                } else if (mutation != null && moves < limit) {
                    mutation = target
                    mutationMoves++
                }
            }
        }
        if (inventory(stars) != inventory(priorStars) || next.account.starVouchers != after.account.starVouchers ||
            (mutationBefore != null && mutation == null) || research > 1) errors++
        return next.copy(deckMutationPilot = mutation)
    }

    companion object {
        fun checkFixture() {
            val id = "game_blocks"
            val original = mapOf(id to 5, "dance" to 2)
            val swapped = swapBundles(original, id, "dance")
            check(inventory(original) == inventory(swapped) && swapped == mapOf(id to 2, "dance" to 5))
            check(runCatching { swapBundles(original, id, "search") }.isFailure)
            val reserved = swapBundles(mapOf(id to 5), id, "dance")
            check(reserved == mapOf("dance" to 5))
            val random = kotlin.random.Random(1024)
            val eligible = Catalog.apps.filter { it.tier == 8 }.map { it.id }
            var portfolio = original
            repeat(1_000) {
                val origin = portfolio.keys.sorted().random(random)
                val dest = eligible.filter { it != origin }.random(random)
                portfolio = swapBundles(portfolio, origin, dest)
                check(inventory(portfolio) == inventory(original))
            }
            val engine = Engine(simRules())
            val state = engine.newGame(1_000_000L, 5).copy(active = listOf(id, "ott", "dance", "game_monster"),
                appLevels = mapOf(id to 2, "ott" to 2, "dance" to 2, "game_monster" to 2))
                .withAccount { Account(premium = mapOf(id to 5, "game_monster" to 5)) }
            val broadcast = state.copy(deckMutationPilot = mutationOptions[0])
            check(engine.synergy(state, "ott").second == 25)
            check(engine.synergy(broadcast, "ott").second == 60)
            check(engine.activeSets(state) == engine.activeSets(broadcast))
            val researchMoved = broadcast.copy(deckMutationPilot = mutationOptions[1])
            check(engine.synergy(researchMoved, "ott").second == 25)
            val noStar = broadcast.withAccount { it.copy(premium = swapBundles(it.premium, id, "dance")) }
            check(engine.synergy(noStar, "ott").second == 25)
        }

        fun lateMutationFixture(): List<List<Any?>> {
            val engine = Engine(simRules())
            val legacy = engine.newGame(1_000_000L, 17)
            val scenarios = listOf(
                Triple("daily", listOf("game_blocks", "game_monster", "maps", "agoda"), "maps"),
                Triple("media", listOf("game_blocks", "game_monster", "ott", "dance"), "ott"),
            )
            return ExchangePolicy.entries.flatMap { policy ->
                val pilot = PrestigeExchangePilot(engine, policy, true, mutationOptions[0])
                var current = mutationOptions[0]
                scenarios.mapIndexed { index, (name, deck, app) ->
                    val old = legacy.copy(level = 85, runEarned = engine.rules.levelP(85), active = deck,
                        appLevels = deck.associateWith { 20 }, deckMutationPilot = current,
                        backup = legacy.backup.copy(cloud = legacy.backup.cloud.copy(syncs = 2)))
                        .withAccount { it.copy(premium = deck.associateWith { 5 }) }
                    val reset = checkNotNull(engine.factoryReset(old, 2_000_000L + index))
                    check(reset.backup.resets > old.backup.resets)
                    val next = pilot.apply("reset", old, reset)
                    current = checkNotNull(next.deckMutationPilot)
                    check(next.account.premium == old.account.premium && pilot.research == 0 && pilot.errors == 0)
                    // A matched post-repurchase quote: identical ranks and deck in both states.
                    val beforeP = engine.earn(old, app, BigInteger.valueOf(1_000), 0)
                    val afterP = engine.earn(old.copy(deckMutationPilot = current), app, BigInteger.valueOf(1_000), 0)
                    check(if (policy == ExchangePolicy.Fixed) afterP == beforeP else afterP > beforeP) {
                        "$policy/$name: ${old.deckMutationPilot} -> $current, $beforeP -> $afterP"
                    }
                    listOf(policy.name, name, app, old.deckMutationPilot?.appId, current.appId, beforeP, afterP, pilot.errors)
                }
            }
        }
    }
}
