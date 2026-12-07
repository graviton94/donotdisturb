import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.DeckUpgradeRanks
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RunIncomePilot
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File
import java.math.BigInteger
import java.math.MathContext

private fun scopeLogP(value: BigInteger): Double = if (value.signum() > 0) RuleSet.log10(value) else 0.0

private class ScopeCalibrationAudit(private val engine: Engine) : DailyAudit {
    override val throughDay = 0
    private var elapsed = 0L
    private var lastPrestigeAt = 0L
    private var wall: Pair<Int, Long>? = null
    private var closedP = BigInteger.ZERO
    private val factoryLengths = mutableListOf<Double>()
    private val wallReturns = mutableListOf<Double>()
    private val scopeGains = mutableListOf<Double>()
    private val checkpoints = linkedMapOf<Int, Double>()
    private var day = 0
    private var firstScopeDay: Int? = null
    private var allPurchases = 0
    private var regionPurchases = 0
    private var synergyPurchases = 0
    private var earlyScopePurchases = 0
    private var swipes = 0L
    private var clippedSwipes = 0L
    private var lifetimeP = BigInteger.ZERO
    private var maxLevel = 1
    private var scopeChanged = false

    override fun startSession(day: Int, state: GameState, now: Long) {
        this.day = day
        scopeChanged = false
    }

    override fun activeTime(elapsedMs: Long) { elapsed += elapsedMs }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        swipes++
        if (outcome.capped.signum() > 0) clippedSwipes++
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        maxLevel = maxOf(maxLevel, state.level)
        val (target, start) = wall ?: return
        if (state.level >= target) {
            wallReturns += (elapsed - start) / 60_000.0
            wall = null
        }
    }

    override fun shopSpend(before: GameState, after: GameState) {
        if (before.runIncomePilot == after.runIncomePilot && before.deckUpgrades == after.deckUpgrades) return
        fun ranks(s: GameState): DeckUpgradeRanks = s.deckUpgrades ?: s.runIncomePilot?.let {
            DeckUpgradeRanks(it.all, it.regions, it.categories)
        } ?: DeckUpgradeRanks()
        val next = ranks(after)
        val old = ranks(before)
        val all = next.all - old.all
        val region = next.regions.values.sum() - old.regions.values.sum()
        val synergy = next.categories.values.sum() - old.categories.values.sum()
        allPurchases += all
        regionPurchases += region
        synergyPurchases += synergy
        if (engine.paidFactoryResets(before) == 0L) earlyScopePurchases += all + region + synergy
        if (firstScopeDay == null) firstScopeDay = day
        scopeChanged = true
    }

    override fun settledSession(state: GameState, now: Long) {
        if (!scopeChanged) return
        // Same deck and ranks, with and without the spending in this run.
        val count = BigInteger.valueOf(1_000)
        val before = engine.deckValuation(state.copy(runIncomePilot = null, deckUpgrades = null), count)(state.active)
        val after = engine.deckValuation(state, count)(state.active)
        if (before.signum() > 0) scopeGains += (after - before).toBigDecimal().divide(before.toBigDecimal(), MathContext.DECIMAL64).toDouble() * 100
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        closedP += before.runEarned
        if (kind == "reset") factoryLengths += (elapsed - lastPrestigeAt) / 60_000.0
        lastPrestigeAt = elapsed
        wall = before.level to elapsed
    }

    override fun endDay(day: Int, state: GameState) {
        lifetimeP = closedP + state.runEarned
        if (day in listOf(7, 14, 28, 56, 84)) checkpoints[day] = scopeLogP(lifetimeP)
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return (sorted[sorted.lastIndex / 2] + sorted[sorted.size / 2]) / 2
    }

    fun values(): List<Any?> = listOf(scopeLogP(lifetimeP), checkpoints[7], checkpoints[14], checkpoints[28], checkpoints[56],
        checkpoints[84], maxLevel, firstScopeDay, allPurchases, regionPurchases, synergyPurchases, earlyScopePurchases,
        median(scopeGains), scopeGains.maxOrNull(), swipes, clippedSwipes, median(factoryLengths), wallReturns.size, median(wallReturns))
}

fun deckScopeCalibration(out: File, days: Int, seeds: Int, selection: String?) {
    require(simLiveRules && screenOnly && days > 0 && seeds > 0)
    val rules = simRules()
    require(rules.appLocalStepPermille == 0 && rules.appDecadeJumpPermille == 0)
    val engine = Engine(rules)
    val cases = if (selection?.contains(':') == true) selection.split(',').map { entry ->
        val (profile, seed) = entry.split(':', limit = 2)
        Payer.valueOf(profile) to seed.toInt().also { require(it > 0) }
    } else {
        val profiles = selection?.split(',')?.map(Payer::valueOf) ?: Payer.entries
        profiles.flatMap { p -> (1..seeds).map { p to it } }
    }
    require(cases.size == cases.distinct().size)
    val rows = cases.parallelStream().map { (profile, seed) ->
        val audit = ScopeCalibrationAudit(engine)
        val timeline = playDays(seed.toLong(), days, DayPlan(), true, payer = profile, audit = audit)
        println("${profile.name},$seed,${timeline.lastAppDay ?: "-"}")
        listOf(profile.name, seed, days, timeline.tierDay[5], timeline.tierDay[6], timeline.resetDays.firstOrNull(),
            timeline.syncDays.firstOrNull(), timeline.lastAppDay, timeline.resetDays.size, timeline.syncDays.size) + audit.values()
    }.toList()
    csv(out, listOf("profile", "seed", "days", "tier5", "tier6", "first_reset", "first_sync", "last_app", "resets", "syncs",
        "lifetime_p_log10", "day7_log10", "day14_log10", "day28_log10", "day56_log10", "day84_log10", "max_level",
        "first_scope_day", "all_purchases", "region_purchases", "synergy_purchases", "pre_reset_purchases", "scope_gain_median_pct",
        "scope_gain_max_pct", "swipes", "clipped_swipes", "factory_length_median_min", "wall_returns", "wall_return_median_min"), rows.asSequence())
}
