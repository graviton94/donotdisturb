import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.account
import java.io.File
import java.math.BigInteger

private class CrossoverAudit(
    engine: Engine,
    policy: ExchangePolicy,
    private val plan: Map<Int, PrestigeChoice>? = null,
    preferRebuy: Boolean = false,
) : DailyAudit {
    override val throughDay = 0
    val actions = sortedMapOf<Int, PrestigeChoice>()
    val beforePrestige = mutableListOf<BigInteger>()
    val missed = mutableListOf<Int>()
    private val exchange = PrestigeExchangePilot(engine, policy, false, preferRebuy = preferRebuy)
    private var session = -1
    private var closedP = BigInteger.ZERO
    private var targets = mutableMapOf<String, Int>()
    private var reassignments = 0
    private var used = 0
    private var retained = 0
    var lifetimeP = BigInteger.ZERO
        private set

    override fun prestigeAt(sessionIndex: Int): PrestigeChoice? {
        session = sessionIndex
        return plan?.let { it[sessionIndex] ?: PrestigeChoice.Hold }
    }

    override fun missedPrestige(sessionIndex: Int, action: PrestigeChoice) { missed += sessionIndex }

    override fun settledSession(state: GameState, now: Long) {
        beforePrestige += closedP + state.runEarned
        for (id in targets.keys) {
            if (id !in state.active || id !in state.appLevels) continue
            val count = checkNotNull(targets[id])
            if (count == 0) used++
            if (count == 1) retained++
            targets[id] = count + 1
        }
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        check(actions.put(session, if (kind == "sync") PrestigeChoice.Sync else PrestigeChoice.Reset) == null)
        closedP += before.runEarned
    }

    override fun startNextRun(kind: String, before: GameState, after: GameState): GameState {
        val next = exchange.apply(kind, before, after)
        targets = next.account.premium.asSequence().filter { (id, stars) -> stars > after.account.stars(id) }
            .associate { it.key to 0 }.toMutableMap()
        reassignments += targets.size
        return next
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun endDay(day: Int, state: GameState) { lifetimeP = closedP + state.runEarned }

    fun details(): List<Any?> = listOf(reassignments, used, retained, exchange.errors)
}

private fun logP(value: BigInteger): Double = if (value.signum() > 0) RuleSet.log10(value) else 0.0

fun prestigeCrossover(output: File, days: Int, seeds: Int, compareRebuy: Boolean) {
    require(simLiveRules && screenOnly && days > 0 && seeds > 0 && pilotScopes.isEmpty())
    val engine = Engine(simRules())
    val cases = Payer.entries.flatMap { p -> (1..seeds).map { p to it } }
    val rows = cases.parallelStream().map { (profile, seed) ->
        fun run(policy: ExchangePolicy, schedule: Map<Int, PrestigeChoice>? = null,
            preferRebuy: Boolean = false): Pair<Timeline, CrossoverAudit> {
            val audit = CrossoverAudit(engine, policy, schedule, preferRebuy)
            val timeline = playDays(seed.toLong(), days, DayPlan(), true, payer = profile, audit = audit)
            check(audit.beforePrestige.size == days * 4)
            return timeline to audit
        }
        val (control, base) = run(ExchangePolicy.Fixed)
        if (profile == Payer.Pass && seed == 1) {
            val (checkTimeline, checkAudit) = run(ExchangePolicy.Fixed, base.actions)
            check(checkAudit.actions == base.actions && checkAudit.missed.isEmpty())
            check(checkAudit.lifetimeP == base.lifetimeP && checkTimeline.lastAppDay == control.lastAppDay)
            check(checkAudit.beforePrestige == base.beforePrestige)
        }
        val (scheduled, scheduledAudit) = run(ExchangePolicy.Limited, base.actions)
        check(scheduledAudit.actions.all { (session, action) -> base.actions[session] == action })
        check(scheduledAudit.actions.size + scheduledAudit.missed.size == base.actions.size)
        val rebuy = if (compareRebuy) run(ExchangePolicy.Limited, base.actions, preferRebuy = true) else null
        val free = if (!compareRebuy) run(ExchangePolicy.Limited) else null
        val prefix = listOfNotNull(scheduledAudit.missed.firstOrNull(), rebuy?.second?.missed?.firstOrNull()).minOrNull()
            ?: scheduledAudit.beforePrestige.lastIndex
        println("${profile.name},$seed,${scheduledAudit.missed.size}")
        fun row(name: String, t: Timeline, a: CrossoverAudit): List<Any?> =
            listOf(profile.name, seed, name, days, t.tierDay[5], t.tierDay[6], t.lastAppDay,
                t.resetDays.size, t.syncDays.size, base.actions.size, a.missed.size, a.missed.firstOrNull(),
                logP(a.lifetimeP), logP(a.beforePrestige[prefix]) - logP(base.beforePrestige[prefix]), prefix) + a.details()
        val compared = mutableListOf(row("fixedRights", control, base))
        if (free != null) compared += row("limitedFree", free.first, free.second)
        compared += row("limitedScheduled", scheduled, scheduledAudit)
        if (rebuy != null) {
            check(rebuy.second.actions.all { (session, action) -> base.actions[session] == action })
            check(rebuy.second.actions.size + rebuy.second.missed.size == base.actions.size)
            compared += row("limitedRebuy", rebuy.first, rebuy.second)
        }
        compared
    }.toList()
    csv(output, listOf("profile", "seed", "mode", "days", "first_tier5", "first_tier6", "last_app", "resets", "syncs",
        "reference_actions", "missed_actions", "first_missed_session", "lifetime_log10_p", "matched_prefix_delta_log10_p",
        "prefix_end_session", "new_star_holders", "used_next_run", "retained_two_sessions", "conservation_errors"),
        rows.asSequence().flatten())
}
