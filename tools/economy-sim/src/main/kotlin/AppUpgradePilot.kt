import com.graviton94.notificationcleaner.core.ActionForecast
import com.graviton94.notificationcleaner.core.Backup
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.DeckUpgrades
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Progression
import com.graviton94.notificationcleaner.core.Region
import com.graviton94.notificationcleaner.core.RunIncomePilot
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File
import java.math.BigInteger
import java.math.MathContext

private enum class Scope(val level: Int, val priceBp: Int, val growth: Int) {
    All(12, 220, 1_270), Region(16, 145, 1_240), Synergy(20, 105, 1_210),
}

private data class ScopePricing(val commonAnchor: Boolean, val synergyInIncome: Boolean, val synergyPriceBp: Int = 330,
    val roleRates: Boolean = false, val afterFactoryReset: Boolean = false, val incomeScalePermille: Int = 1_000,
    val incomeSoftKneeBp: Int = 0, val afterSync: Boolean = false)
private val livePilotPricing = ScopePricing(System.getenv("SIM_PILOT_SCOPE_COMMON_ANCHOR") == "1",
    System.getenv("SIM_PILOT_SYNERGY_INCOME") == "1", roleRates = System.getenv("SIM_PILOT_SCOPE_ROLE_RATES") == "1",
    afterFactoryReset = System.getenv("SIM_PILOT_SCOPE_AFTER_RESET") == "1",
    incomeScalePermille = System.getenv("SIM_PILOT_SCOPE_SCALE")?.toInt()?.also { require(it in 50..1_000) } ?: 1_000,
    incomeSoftKneeBp = System.getenv("SIM_PILOT_SCOPE_SOFT_KNEE_BP")?.toInt()?.also { require(it in 0..10_000) } ?: 0,
    afterSync = System.getenv("SIM_PILOT_SCOPE_AFTER_SYNC") == "1")

internal val pilotScopes = System.getenv("SIM_PILOT_SCOPES").orEmpty().split(',')
    .filter { it.isNotBlank() }.toSet().also { names -> require(names.all { it in Scope.entries.map { s -> s.name } }) }

internal data class PilotScopeQuote(val id: String, val cost: BigInteger, val next: GameState, val ratio: Double)

private val clearCount = BigInteger.valueOf(1_000)
private val ten = BigInteger.TEN
private val scale = BigInteger.valueOf(10_000)
private val walletBudgetBp = System.getenv("SIM_PILOT_SCOPE_BATCH_BUDGET_BP")?.toLong()?.also { require(it in 1..10_000) }
private val protectDeckGoal = when (val mode = System.getenv("SIM_DECK_UPGRADE_POLICY") ?: "goal") {
    "goal" -> true
    "value" -> false
    else -> error("Unknown SIM_DECK_UPGRADE_POLICY: $mode")
}
private data class ScopePriceKey(val rules: RuleSet, val scope: Scope, val rank: Int, val pricing: ScopePricing)
private val scopePrices = java.util.concurrent.ConcurrentHashMap<ScopePriceKey, BigInteger>()

private fun ratio(num: BigInteger, den: BigInteger): Double =
    num.toBigDecimal().divide(den.toBigDecimal(), MathContext.DECIMAL64).toDouble()

private fun scopeQuotes(engine: Engine, state: GameState, scopes: Set<String>, limit: BigInteger?,
    pricing: ScopePricing = livePilotPricing): List<PilotScopeQuote> {
    if (pricing.afterSync && state.backup.cloud.syncs == 0) return emptyList()
    if (pricing.afterFactoryReset && engine.paidFactoryResets(state) == 0L) return emptyList()
    val available = Scope.entries.filter { it.name in scopes && state.level >= it.level }
    if (available.isEmpty()) return emptyList()
    val ranks = state.runIncomePilot ?: if (pricing.roleRates) RunIncomePilot(categoryInIncomeBudget = true,
        regionPerRankBp = 55, categoryPerRankBp = 140, categoryThreeMembersBp = 80,
        incomeScalePermille = pricing.incomeScalePermille, incomeSoftKneeBp = pricing.incomeSoftKneeBp)
        else RunIncomePilot(categoryInIncomeBudget = pricing.synergyInIncome,
            incomeScalePermille = pricing.incomeScalePermille, incomeSoftKneeBp = pricing.incomeSoftKneeBp)
    val apps = state.active.map(Catalog::app)
    val oldValue by lazy { engine.deckValuation(state, clearCount)(state.active) }
    val quotes = mutableListOf<PilotScopeQuote>()
    fun quote(scope: Scope, id: String, rank: Int, after: RunIncomePilot) {
        val price = scopePrices.computeIfAbsent(ScopePriceKey(engine.rules, scope, rank, pricing)) {
            val basis = if (pricing.commonAnchor) 12 else scope.level
            val priceBp = if (!pricing.commonAnchor) scope.priceBp else when (scope) {
                Scope.All -> 220
                Scope.Region -> 280
                Scope.Synergy -> pricing.synergyPriceBp
            }
            val initial = (engine.rules.levelP(basis) * BigInteger.valueOf(priceBp.toLong()) / scale).max(BigInteger.ONE)
            Progression.rankedPrice(initial, scope.growth, rank, 10, 35)
        }
        if (limit != null && price > limit) return
        val next = state.copy(runIncomePilot = after, wallet = state.wallet - price)
        val gain = engine.deckValuation(next, clearCount)(state.active) - oldValue
        if (gain.signum() > 0) quotes += PilotScopeQuote(id, price, next, ratio(gain, price))
    }
    if (Scope.All in available) quote(Scope.All, "All", ranks.all, ranks.copy(all = ranks.all + 1))
    if (Scope.Region in available) for (region in apps.map { it.region }.distinct().filter { it != Region.Stock }) {
        val rank = ranks.regions[region] ?: 0
        quote(Scope.Region, "Region:${region.id}", rank, ranks.copy(regions = ranks.regions + (region to rank + 1)))
    }
    if (Scope.Synergy in available) for ((category, members) in apps.groupBy { it.category }) {
        if (members.size < 2) continue
        val rank = ranks.categories[category] ?: 0
        quote(Scope.Synergy, "Synergy:${category.name}", rank, ranks.copy(categories = ranks.categories + (category to rank + 1)))
    }
    return quotes
}

internal fun pilotScopeBatchBudget(wallet: BigInteger): BigInteger? =
    if (pilotScopes.isEmpty()) null else walletBudgetBp?.let { wallet * BigInteger.valueOf(it) / scale }

internal fun bestPilotScope(engine: Engine, state: GameState, savingFor: BigInteger?, budget: BigInteger?): PilotScopeQuote? {
    if (engine.rules.deckUpgradePilot) {
        val forecast = ActionForecast(engine, state)
        val goal = savingFor ?: forecast.protectedApp()?.let { engine.appPrice(state, it) }
        val gap = goal?.minus(state.wallet)
        val action = forecast.scopeActions.asSequence()
            .filter { budget == null || it.cost <= budget }
            .filter { !protectDeckGoal || gap == null || forecast.scopeAdvancesGoal(it, gap) }
            .maxWithOrNull { a, b -> (a.gain * b.cost).compareTo(b.gain * a.cost) } ?: return null
        val rank = forecast.deckUpgradeLines.first { it.id == action.id }.rank
        val next = DeckUpgrades.buy(engine, state, action.id, rank, action.count)
        val marginal = engine.deckValuation(next, clearCount)(next.active) -
            engine.deckValuation(state, clearCount)(state.active)
        return PilotScopeQuote(action.id, action.cost, next, ratio(marginal, action.cost))
    }
    if (pilotScopes.isEmpty()) return null
    val limit = if (savingFor != null && state.wallet < savingFor) state.wallet.min(savingFor / ten) else state.wallet
    val available = if (budget == null) limit else limit.min(budget)
    if (available.signum() <= 0) return null
    return scopeQuotes(engine, state, pilotScopes, available).maxByOrNull { it.ratio }
}

private fun BigInteger.digits(): Double = if (signum() > 0) RuleSet.log10(this) else 0.0

private class UpgradePilotAudit(private val engine: Engine, val payer: Payer, val seed: Int) : DailyAudit {
    override val throughDay = 0
    private val waits = LinkedHashMap<Boolean, MutableList<Double>>()
    private val wins = sortedMapOf<String, Int>()
    private var snapshots = 0
    private var day = 0
    private var lifetimeP = BigInteger.ZERO
    private var lastRun: GameState? = null
    private var capped = 0L
    private var swipes = 0L
    private val exchange = PrestigeExchangePilot(engine)
    private var activeMs = 0L
    private var wall: Pair<Int, Long>? = null
    private val wallReturnMinutes = mutableListOf<Double>()
    private var lastPurchaseAt = 0L
    private val purchaseGaps = LinkedHashMap<Boolean, MutableList<Double>>()

    override fun startSession(day: Int, state: GameState, now: Long) { this.day = day }
    override fun activeTime(elapsedMs: Long) { activeMs += elapsedMs }
    override fun observe(engine: Engine, state: GameState, now: Long) {
        val (target, start) = wall ?: return
        if (state.level >= target) {
            wallReturnMinutes += (activeMs - start) / 60_000.0
            wall = null
        }
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        swipes++
        if (outcome.beats.any { it is com.graviton94.notificationcleaner.core.Beat.Capped }) capped++
    }

    override fun shopSpend(before: GameState, after: GameState) {
        if (before.runIncomePilot != after.runIncomePilot || before.appLevels.any { (id, rank) -> (after.appLevels[id] ?: 0) > rank }) {
            val since = activeMs - lastPurchaseAt
            if (since > 0) purchaseGaps.getOrPut(before.backup.cloud.syncs > 0) { mutableListOf() } += since / 1_000.0
            lastPurchaseAt = activeMs
        }
        if (before.runIncomePilot != after.runIncomePilot) {
            val old = before.runIncomePilot ?: RunIncomePilot()
            val next = checkNotNull(after.runIncomePilot)
            fun count(key: String, amount: Int) { if (amount > 0) wins[key] = (wins[key] ?: 0) + amount }
            count("bought:All", next.all - old.all)
            count("bought:Region", next.regions.values.sum() - old.regions.values.sum())
            count("bought:Synergy", next.categories.values.sum() - old.categories.values.sum())
        }
        if (before.appLevels == after.appLevels || before.earnRate.signum() <= 0) return
        // The batch took place during one input. Quote price from each rank at the observed pre-purchase rate.
        for ((id, rank) in before.appLevels) {
            val next = after.appLevels[id] ?: continue
            if (next <= rank || id !in before.active) continue
            for (level in rank until next) {
                val atRank = if (level == rank) before else before.copy(appLevels = before.appLevels + (id to level))
                val price = engine.upgradePrice(atRank, id)
                waits.getOrPut(before.backup.cloud.syncs > 0) { mutableListOf() } += ratio(price, before.earnRate) * 60
            }
        }
    }

    override fun endDay(day: Int, state: GameState) { lastRun = state }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        lifetimeP += before.runEarned
        wall = before.level to activeMs
        lastPurchaseAt = activeMs
    }

    override fun startNextRun(kind: String, before: GameState, after: GameState): GameState = exchange.apply(kind, before, after)

    override fun settledSession(state: GameState, now: Long) {
        if (pilotScopes.isNotEmpty() || day % 7 != 0 || state.active.size < 3 || state.level < 20) return
        val phases = setOf("All", "Region", "Synergy")
        val all = scopeQuotes(engine, state, phases, null)
        val native = state.active.maxOfOrNull {
            ratio(engine.upgradeEarnGain(state, it, clearCount), engine.upgradePrice(state, it))
        } ?: return
        val best = all.maxByOrNull { it.ratio }
        val name = if (best == null || native >= best.ratio) "App" else best.id.substringBefore(':')
        val apps = state.active.map(Catalog::app)
        val shape = when {
            apps.groupingBy { it.category }.eachCount().values.max() * 2 > apps.size -> "category-majority"
            apps.filter { it.region != Region.Stock }.groupingBy { it.region }.eachCount().values.any { it * 2 > apps.size } -> "region-majority"
            else -> "mixed"
        }
        val key = "$shape:$name"
        wins[key] = (wins[key] ?: 0) + 1
        snapshots++
    }

    fun waits(): List<List<Any?>> = waits.map { (late, times) ->
        times.sort()
        fun pct(p: Double) = times[((times.lastIndex) * p).toInt()]
        val inBand = if (late) times.count { it in 60.0..600.0 } else times.count { it in 3.0..60.0 }
        val gaps = purchaseGaps[late]?.sorted().orEmpty()
        listOf(payer.name, seed, if (late) "post-sync" else "pre-sync", times.size, pct(.1), pct(.5), pct(.9), inBand, times.count { it > 600 },
            gaps.size, gaps.takeIf { it.isNotEmpty() }?.let { it[it.lastIndex * 9 / 10] }, gaps.count { it > 600 })
    }

    fun scopes(): List<List<Any?>> = wins.map { (key, value) -> listOf(payer.name, seed, key, value, snapshots) }

    fun growth(): List<Any?> = listOf((lifetimeP + (lastRun?.runEarned ?: BigInteger.ZERO)).digits(), swipes, capped,
        wallReturnMinutes.size, wallReturnMinutes.sorted().let { if (it.isEmpty()) null else (it[it.lastIndex / 2] + it[it.size / 2]) / 2 },
        exchange.transitions, exchange.resetMoves, exchange.syncMoves, exchange.mutationMoves, exchange.research, exchange.errors)
}

fun appUpgradePilot(output: File, days: Int, seeds: Int, profiles: List<Payer> = Payer.entries) {
    require(simLiveRules && screenOnly && days > 0 && seeds > 0)
    PrestigeExchangePilot.checkFixture()
    output.mkdirs()
    val engine = Engine(simRules())
    val jobs = profiles.flatMap { p -> (1..seeds).map { p to it } }
    val results = jobs.parallelStream().map { (payer, seed) ->
        val audit = UpgradePilotAudit(engine, payer, seed)
        val timeline = playDays(seed.toLong(), days, DayPlan(), true, payer = payer, audit = audit)
        println("${payer.name},$seed,${timeline.lastAppDay ?: "-"}")
        audit to timeline
    }.toList()
    csv(File(output, "progress.csv"), listOf("profile", "seed", "first_tier5", "first_tier6", "first_reset",
        "first_sync", "last_app", "resets", "syncs", "lifetime_p_log10", "swipes", "capped_swipes", "wall_reached",
        "wall_active_minutes_median", "exchange_transitions", "reset_moves", "sync_moves", "mutation_moves", "researches", "exchange_errors"), results.asSequence().map { (a, t) ->
        listOf(a.payer.name, a.seed, t.tierDay[5], t.tierDay[6], t.resetDays.firstOrNull(), t.syncDays.firstOrNull(),
            t.lastAppDay, t.resetDays.size, t.syncDays.size) + a.growth()
    })
    csv(File(output, "waits.csv"), listOf("profile", "seed", "phase", "count", "p10_seconds", "p50_seconds", "p90_seconds",
        "in_target_band", "over_10_minutes", "observed_batch_gaps", "observed_gap_p90_seconds", "observed_gaps_over_10_minutes"),
        results.asSequence().flatMap { it.first.waits() })
    csv(File(output, "scopes.csv"), listOf("profile", "seed", "shape_and_winner", "quotes", "snapshots"),
        results.asSequence().flatMap { it.first.scopes() })
    csv(File(output, "curve.csv"), listOf("app", "rank", "rank_income_factor", "next_milestone"),
        sequenceOf("alarm", "game_blocks", "search").flatMap { id ->
            val app = Catalog.app(id)
            (2..600).asSequence().map { rank ->
                val (before, beforeDen) = engine.rules.baseValue(app, rank - 1, Backup())
                val (after, afterDen) = engine.rules.baseValue(app, rank, Backup())
                listOf(id, rank, ratio(after * beforeDen, before * afterDen), engine.rules.nextAppMilestone(rank, app))
            }
        })
}

fun appExchangeFixture(output: File) {
    require(simLiveRules)
    PrestigeExchangePilot.checkFixture()
    csv(output, listOf("policy", "deck", "valued_app", "previous_holder", "next_holder", "before_p", "after_p", "errors"),
        PrestigeExchangePilot.lateMutationFixture().asSequence())
}

/** Isolate how much one group can earn when all groups see the same wallet and prepared deck. */
fun appScopeBudget(output: File) {
    require(simLiveRules)
    val engine = Engine(simRules())
    val fixtures = listOf(
        Triple("mixed", "split", listOf("dance", "maps", "chat", "shopee")),
        Triple("mixed", "one-pair", listOf("dance", "beat", "maps", "shopee")),
        Triple("region", "asia", listOf("dance", "chat", "mall", "portal")),
        Triple("region", "southeast", listOf("game_arena", "shopee", "michat", "agoda")),
        Triple("synergy", "media", listOf("dance", "beat", "ott", "maps")),
        Triple("synergy", "game", listOf("game_blocks", "game_kingdom", "game_arena", "shopee")),
    )
    val base = engine.newGame(1_000_000L, 5).copy(level = 40)
    val rows = fixtures.asSequence().flatMap { (shape, name, deck) ->
        val state = base.copy(active = deck, appLevels = deck.associateWith { 12 })
        val initial = engine.deckValuation(state, clearCount)(deck)
        val cheapestApp = deck.minOf { engine.upgradePrice(state, it) }
        sequenceOf(ScopePricing(true, true, 330), ScopePricing(true, true, 450), ScopePricing(true, true, 550),
            ScopePricing(true, true, 330, roleRates = true,
                incomeScalePermille = livePilotPricing.incomeScalePermille, incomeSoftKneeBp = livePilotPricing.incomeSoftKneeBp)).flatMap { pricing ->
            sequenceOf(650, 1_800).flatMap { budgetBp ->
                val budget = engine.rules.levelP(12) * BigInteger.valueOf(budgetBp.toLong()) / scale
                Scope.entries.asSequence().map { scope ->
                    var paid = state.copy(wallet = budget)
                    var purchases = 0
                    while (true) {
                        val quote = scopeQuotes(engine, paid, setOf(scope.name), paid.wallet, pricing).maxByOrNull { it.ratio } ?: break
                        paid = quote.next
                        purchases++
                    }
                    val gained = engine.deckValuation(paid, clearCount)(deck) - initial
                    listOf(shape, name, deck.joinToString("|"), pricing.roleRates, pricing.synergyPriceBp, budgetBp, budget, cheapestApp, scope.name,
                        purchases, budget - paid.wallet, initial, gained, ratio(gained, initial) * 100)
                }
            }
        }
    }
    csv(output, listOf("shape", "fixture", "deck", "role_rates", "synergy_price_bp", "wallet_bp", "wallet_p", "cheapest_app_rank_p",
        "scope", "purchases", "spent_p", "original_p", "gain_p", "gain_pct"), rows)
}
