import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.LateChainGoals
import com.graviton94.notificationcleaner.core.SaveCodec
import com.graviton94.notificationcleaner.core.Shop
import com.graviton94.notificationcleaner.core.SpeedPass
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.withAccount
import java.io.File

private const val AUDIT_DAYS = 84

private fun elapsedDay(now: Long): Double = (now - 1_000_000L) / 86_400_000.0

private class PassChoiceTrace(private val waitForGoal: Boolean) : DailyAudit {
    override val throughDay = 0
    val choices = mutableListOf<List<Any?>>()
    var firstGoalDay: Double? = null
        private set
    var syncFixture: Pair<GameState, Long>? = null
        private set
    var deferrals = 0
        private set
    private var waited = false

    override fun deferPrestige(choice: PrestigeChoice, engine: Engine, state: GameState, now: Long): Boolean {
        if (!waitForGoal || waited) return false
        val goal = LateChainGoals.current(engine, state) ?: return false
        choices += listOf("defer_${choice.name.lowercase()}", elapsedDay(now), state.level, state.backup.bestLevel,
            state.backup.cloud.syncs, state.backup.resets, goal.qualifyingMoves)
        waited = true
        deferrals++
        return true
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        if (kind == "sync" && before.backup.cloud.syncs >= 4 && syncFixture == null) syncFixture = before to now
        if (waited || before.level >= LateChainGoals.minLevel || kind == "sync") {
            choices += listOf(kind, elapsedDay(now), before.level, before.backup.bestLevel, before.backup.cloud.syncs,
                before.backup.resets, before.lateChainGoal?.takeIf { it.level == before.level }?.qualifyingMoves)
        }
        waited = false
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        if (firstGoalDay == null && outcome.lateChainPaid.signum() > 0) firstGoalDay = elapsedDay(now)
    }

    override fun endDay(day: Int, state: GameState) = Unit
}

private data class PassChoiceResult(val summary: List<Any?>, val trace: PassChoiceTrace)

fun passChoiceAudit(out: File, fixture: File, seeds: Int) {
    require(seeds >= 4 && simLiveRules && screenOnly)
    val rules = simRules()
    require(rules.megaBurstBonusPilot && rules.lateChainGoalMoves == 24)
    val cases = (1..seeds).flatMap { seed ->
        listOf(Payer.Spend30, Payer.Spend100).flatMap { payer -> listOf(false, true).map { Triple(seed, payer, it) } }
    }
    val results = cases.parallelStream().map { (seed, payer, waitForGoal) ->
        val trace = PassChoiceTrace(waitForGoal)
        val t = playDays(seed.toLong(), AUDIT_DAYS, DayPlan(), resets = true, payer = payer, audit = trace, stopAtLastApp = true)
        val row = listOf(if (waitForGoal) "wait_one_session" else "baseline", payer.name, seed,
            t.tierDay[5], t.tierDay[6], t.syncDays.getOrNull(4), t.levelDays[90], trace.firstGoalDay, t.lastAppDay,
            t.resetDays.size, t.syncDays.size, trace.deferrals)
        println(row.take(9).joinToString(","))
        PassChoiceResult(row, trace)
    }.toList()
    out.mkdirs()
    val identity = listOf("policy", "profile", "seed")
    csv(out.resolve("progress.csv"), identity + listOf("tier5_day", "tier6_day", "sync5_day", "level90_day",
        "first_goal_day", "last_app_day", "resets", "syncs", "deferred"), results.asSequence().map { it.summary })
    csv(out.resolve("choices.csv"), identity + listOf("action", "day", "level", "previous_best", "syncs", "cycle_resets",
        "goal_moves"), results.asSequence().flatMap { result -> result.trace.choices.asSequence().map { result.summary.take(3) + it } })

    val source = SaveCodec.decode(fixture.readText())
    val syncSources = results.filter { it.summary[0] == "baseline" && it.summary[2] == 4 }
        .map { result -> result.summary[1].toString() to checkNotNull(result.trace.syncFixture) }
    val engine = Engine(rules)
    val shop = Shop(engine)
    val passes = listOf(SpeedPass.Turbo, SpeedPass.Ultra)
    fun applyPass(s: GameState, now: Long, pass: SpeedPass): GameState {
        val fresh = s.withAccount { it.copy(passUntil = 0, speedPassUntil = 0, passDay = -1) }
        return shop.claimPassDaily(shop.buySpeedPass(fresh, now, pass), now)
    }
    val now = source.lastActiveSwipeAt
    val ready = source.copy(energy = 1, powerBankReserve = 0, nextChargeAt = now + engine.chargeMs(source))
    val row = checkNotNull(engine.bestTarget(ready, now))
    val moveRows = passes.flatMap { pass ->
        val s = applyPass(ready, now, pass)
        val swipe = checkNotNull(engine.swipe(s, row, now))
        val away = 4 * 3_600_000L
        val offline = engine.settleOfflineWithBonus(s, away, now + away)
        val reset = checkNotNull(engine.factoryReset(s, now))
        // Each action starts from the same entitled state, including its pre-existing upgrades.
        listOf(listOf("level91", pass.name, "data_daily", s.account.passDailyPaidData),
            listOf("level91", pass.name, "swipe_earned_p", swipe.earned),
            listOf("level91", pass.name, "offline_4h_p", offline.paid),
            listOf("level91", pass.name, "reset_paid_files", reset.backup.filesExact - s.backup.filesExact))
    }
    val syncRows = syncSources.flatMap { (profile, capture) ->
        val (s, at) = capture
        passes.flatMap { pass ->
            val before = applyPass(s, at, pass)
            val after = checkNotNull(engine.sync(before, at))
            listOf(listOf("fifth_sync_$profile", pass.name, "sync_paid_gb", after.backup.cloud.gbExact - before.backup.cloud.gbExact),
                listOf("fifth_sync_$profile", pass.name, "sync_lifetime_gb", after.backup.cloud.lifetimeExact - before.backup.cloud.lifetimeExact))
        }
    }
    csv(out.resolve("same-state.csv"), listOf("fixture", "pass", "metric", "amount"), (moveRows + syncRows).asSequence())
}
