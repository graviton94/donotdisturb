import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.DeckUpgradeRanks
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RunIncomePilot
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SaveCodec
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File
import java.math.BigInteger
import java.math.MathContext

private fun scopeLogP(value: BigInteger): Double = if (value.signum() > 0) RuleSet.log10(value) else 0.0

private class ScopeCalibrationAudit(
    private val engine: Engine, private val traceFrom: Int?, private val captureResetDay: Int?, private val paymentsFrom: Int?,
) : DailyAudit {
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
    private var lateGoalPayments = 0
    private var lateGoalP = BigInteger.ZERO
    private var firstLateGoalDay: Double? = null
    private var lifetimeP = BigInteger.ZERO
    private var maxLevel = 1
    private var scopeChanged = false
    private val trace = mutableListOf<List<Any?>>()
    private var traceStage: String? = null
    private val payments = mutableListOf<List<Any?>>()
    var captured: GameState? = null
        private set

    private fun tracing() = traceFrom?.let { day >= it } == true

    private fun targetStage(state: GameState): String = when {
        lastApp.id in state.appLevels -> "owned"
        !engine.unlocked(state, lastApp.id) -> "locked"
        engine.canBuy(state, lastApp.id) -> "affordable"
        else -> "saving"
    }

    private fun trace(event: String, state: GameState, now: Long, stage: String = targetStage(state)) {
        if (!tracing()) return
        val next = engine.openShopApps(state).minByOrNull { engine.appPrice(state, it.id) }
        trace.add(listOf(day, now, event, state.level, state.backup.bestLevel, maxLevel, state.wallet, state.runEarned,
            lastApp.id, engine.rules.appUnlockLevel(lastApp), engine.appPrice(state, lastApp.id), stage,
            next?.id, next?.let { engine.appPrice(state, it.id) }, state.backup.resets, state.backup.cloud.syncs,
            engine.backupFilesExact(state), engine.cloudGbExact(state, now), state.active.joinToString("|")))
    }

    fun writeTrace(file: File) = csv(file, listOf("day", "at_ms", "event", "level", "saved_best_level", "peak_level",
        "wallet_p", "run_p", "last_app", "last_app_gate", "last_app_price_p", "last_app_stage", "cheapest_open_app",
        "cheapest_open_app_price_p", "resets_since_sync", "syncs", "files_offer", "gb_offer", "deck"), trace.asSequence())

    fun writePayments(file: File) = csv(file, listOf("at_ms", "source", "from_level", "to_level", "credited_p",
        "catchup_p", "capped_p", "before_run_p", "last_swipe_p", "rate_p_per_min", "row_id", "row_app", "physical_bursts",
        "burst_apps", "row_p", "swipe_p", "fever", "last_burst_p", "mega_burst_p", "mega_bonus_offered_p", "deck",
        "late_chain_paid_p"), payments.asSequence())

    private fun recordPayment(source: String, before: GameState, after: GameState, now: Long, swipe: SwipeOutcome? = null) {
        if (paymentsFrom == null || now < 1_000_000L + (paymentsFrom - 1L) * 86_400_000L ||
            maxOf(before.level, after.level) < 85) return
        val credited = after.runEarned - before.runEarned
        if (credited.signum() <= 0 || (after.level <= before.level && credited * BigInteger.valueOf(100) < before.runEarned)) return
        val removed = swipe?.beats?.filterIsInstance<Beat.Swiped>()?.firstOrNull()
        val bursts = swipe?.beats?.filterIsInstance<Beat.Burst>().orEmpty()
        val megaBurstP = swipe?.let { bursts.filter { it.valueApp == "mega" }.fold(BigInteger.ZERO) { total, burst -> total + burst.earned } }
        payments += listOf(now, source, before.level, after.level, credited, swipe?.catchUpPaid,
            swipe?.capped, before.runEarned, before.lastEarned, before.earnRate, removed?.row?.id, removed?.row?.app,
            swipe?.let { bursts.size }, bursts.joinToString("|") { it.valueApp }, removed?.earned, swipe?.earned,
            swipe?.fever, before.lastBurstP, megaBurstP, swipe?.megaBonusOffered, before.active.joinToString("|"), swipe?.lateChainPaid)
    }

    override fun payment(source: String, before: GameState, after: GameState, now: Long) =
        recordPayment(source, before, after, now)

    override fun startSession(day: Int, state: GameState, now: Long) {
        this.day = day
        scopeChanged = false
        trace("session_start", state, now)
    }

    override fun activeTime(elapsedMs: Long) { elapsed += elapsedMs }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        swipes++
        if (outcome.capped.signum() > 0) clippedSwipes++
        if (outcome.lateChainPaid.signum() > 0) {
            lateGoalPayments++
            lateGoalP += outcome.lateChainPaid
            if (firstLateGoalDay == null) firstLateGoalDay = (now - 1_000_000L) / 86_400_000.0
        }
        if (paymentsFrom != null) {
            val row = outcome.beats.filterIsInstance<Beat.Swiped>().firstOrNull()?.row
            val source = "swipe:${row?.event?.name ?: row?.kind?.name ?: "swap"}"
            recordPayment(source, before, outcome.state, now, outcome)
        }
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        maxLevel = maxOf(maxLevel, state.level)
        if (tracing()) {
            val stage = targetStage(state)
            if (stage != traceStage) {
                trace("last_app_stage", state, now, stage)
                traceStage = stage
            }
        }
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
        trace("session_end", state, now)
        if (!scopeChanged) return
        // Same deck and ranks, with and without the spending in this run.
        val count = BigInteger.valueOf(1_000)
        val before = engine.deckValuation(state.copy(runIncomePilot = null, deckUpgrades = null), count)(state.active)
        val after = engine.deckValuation(state, count)(state.active)
        if (before.signum() > 0) scopeGains += (after - before).toBigDecimal().divide(before.toBigDecimal(), MathContext.DECIMAL64).toDouble() * 100
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        if (kind == "reset" && captured == null && captureResetDay?.let { day >= it } == true) captured = before
        trace(kind, before, now)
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
        median(scopeGains), scopeGains.maxOrNull(), swipes, clippedSwipes, median(factoryLengths), wallReturns.size, median(wallReturns),
        lateGoalPayments, lateGoalP, firstLateGoalDay)
}

fun deckScopeCalibration(out: File, days: Int, seeds: Int, selection: String?) {
    require(simLiveRules && screenOnly && days > 0 && seeds > 0)
    val rules = simRules()
    require(rules.appLocalStepPermille == 0 && rules.appDecadeJumpPermille == 0)
    val engine = Engine(rules)
    val traceFrom = System.getenv("SIM_DECK_SCOPE_TRACE_FROM")?.toInt()?.also { require(it in 1..days) }
    val captureResetDay = System.getenv("SIM_DECK_SCOPE_CAPTURE_RESET_DAY")?.toInt()?.also { require(it in 1..days) }
    val paymentsFrom = System.getenv("SIM_DECK_SCOPE_PAYMENTS_FROM")?.toInt()?.also { require(it in 1..days) }
    val cases = if (selection?.contains(':') == true) selection.split(',').map { entry ->
        val (profile, seed) = entry.split(':', limit = 2)
        Payer.valueOf(profile) to seed.toInt().also { require(it > 0) }
    } else {
        val profiles = selection?.split(',')?.map(Payer::valueOf) ?: Payer.entries
        profiles.flatMap { p -> (1..seeds).map { p to it } }
    }
    require(cases.size == cases.distinct().size)
    val rows = cases.parallelStream().map { (profile, seed) ->
        val audit = ScopeCalibrationAudit(engine, traceFrom, captureResetDay, paymentsFrom)
        val timeline = playDays(seed.toLong(), days, DayPlan(), true, payer = profile, audit = audit)
        if (traceFrom != null) audit.writeTrace(out.resolveSibling("${out.nameWithoutExtension}-${profile.name}-$seed-trace.csv"))
        if (paymentsFrom != null) audit.writePayments(out.resolveSibling("${out.nameWithoutExtension}-${profile.name}-$seed-payments.csv"))
        if (captureResetDay != null) {
            val captured = checkNotNull(audit.captured) { "No reset on or after day $captureResetDay for ${profile.name}:$seed" }
            out.resolveSibling("${out.nameWithoutExtension}-${profile.name}-$seed-reset.json")
                .writeText(SaveCodec.encode(captured, checked = true))
        }
        println("${profile.name},$seed,${timeline.lastAppDay ?: "-"}")
        listOf(profile.name, seed, days, timeline.tierDay[5], timeline.tierDay[6], timeline.resetDays.firstOrNull(),
            timeline.syncDays.firstOrNull(), timeline.lastAppDay, timeline.resetDays.size, timeline.syncDays.size) + audit.values()
    }.toList()
    csv(out, listOf("profile", "seed", "days", "tier5", "tier6", "first_reset", "first_sync", "last_app", "resets", "syncs",
        "lifetime_p_log10", "day7_log10", "day14_log10", "day28_log10", "day56_log10", "day84_log10", "max_level",
        "first_scope_day", "all_purchases", "region_purchases", "synergy_purchases", "pre_reset_purchases", "scope_gain_median_pct",
        "scope_gain_max_pct", "swipes", "clipped_swipes", "factory_length_median_min", "wall_returns", "wall_return_median_min",
        "late_goal_payments", "late_goal_p", "first_late_goal_day"), rows.asSequence())
}
