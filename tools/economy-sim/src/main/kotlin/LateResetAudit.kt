import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.rateRatioPermille
import java.io.File
import java.util.Locale

private data class LateResetCase(val payer: Payer, val seed: Int) {
    val prefix = "${payer.name},$seed"
}

private fun Double.csvNumber() = String.format(Locale.ROOT, "%.7f", this)

private class LateResetTrace(override val throughDay: Int) : DailyAudit {
    val decisions = mutableListOf<String>()
    val crossings = mutableListOf<String>()
    private val throughLevel = lastApp.unlockLevel
    private var sessionDay = 0

    override fun startSession(day: Int, state: GameState, now: Long) {
        sessionDay = day
    }

    override fun latePrestigeChoice(action: String, state: GameState, day: Double, activeMin: Double) {
        val rhythm = state.prestigeRhythm
        decisions += listOf(action, day.csvNumber(), activeMin.csvNumber(), (rhythm.activeMs / 60_000.0).csvNumber(),
            state.level, state.backup.bestLevel, RuleSet.log10(state.runEarned).csvNumber(),
            rhythm.rateRatioPermille() ?: "", state.backup.resets, state.backup.cloud.syncs).joinToString(",")
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        val rhythm = before.prestigeRhythm
        val after = outcome.state
        val record = rhythm.wallLevel
        if (record !in 99 until throughLevel || rhythm.wallActiveMs <= 0 || before.level > record || after.level <= record) return
        val previousRunRatio = after.prestigeRhythm.activeMs.toDouble() / rhythm.wallActiveMs
        val nextLevelFloor = engine.rules.levelCeil(record + 1, before.backup.lv(BackupItem.FastBoot))
        val exactFloor = previousRunRatio >= .90 && after.level == record + 1 && after.runEarned == nextLevelFloor
        crossings += "$sessionDay,$record,${before.level},${after.level},${previousRunRatio.csvNumber()},$exactFloor"
    }
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

private data class LateResetResult(val seed: String, val decisions: List<String>, val crossings: List<String>)

internal fun lateResetAudit(out: File, days: Int, policy: String, requestedCases: String?) {
    require(days > 0 && policy in setOf("baseline", "hold") && screenOnly && simLiveRules)
    val cases = requestedCases?.split(',')?.map { spec ->
        val (payer, seed) = spec.split(':', limit = 2)
        LateResetCase(Payer.valueOf(payer), seed.toInt().also { require(it > 0) })
    }?.distinct() ?: Payer.entries.flatMap { payer -> (1..8).map { LateResetCase(payer, it) } }
    val rows = cases.parallelStream().map { case ->
        val trace = LateResetTrace(days)
        val t = playDays(case.seed.toLong(), days, DayPlan(), resets = true, payer = case.payer,
            audit = trace, holdLateReset = policy == "hold", stopAtLastApp = true)
        fun field(day: Double?) = day?.csvNumber().orEmpty()
        val milestones = listOf(t.resetDays.firstOrNull(), t.tierDay[5], t.tierDay[6], t.syncDays.firstOrNull(),
            t.levelDays[100], t.level124Day, t.lastAppDay).joinToString(",", transform = ::field)
        val prefix = "$policy,${case.prefix}"
        val row = "$prefix,$days,$milestones,${t.resetDays.size},${t.syncDays.size}"
        println(row)
        LateResetResult(row, trace.decisions.map { "$prefix,$it" }, trace.crossings.map { "$prefix,$it" })
    }.toList()
    out.mkdirs()
    File(out, "seeds.csv").bufferedWriter().use { writer ->
        writer.appendLine("policy,profile,seed,max_day,reset_day,tier5_day,tier6_day,sync_day,lv100_day,lv124_day,last_app_day,resets,syncs")
        rows.forEach { writer.appendLine(it.seed) }
    }
    File(out, "walls.csv").bufferedWriter().use { writer ->
        writer.appendLine("policy,profile,seed,action,day,active_min,run_min,level,previous_best,run_earned_log10,rate_ratio_permille,cycle_resets,syncs")
        rows.forEach { row -> row.decisions.forEach { writer.appendLine(it) } }
    }
    File(out, "crossings.csv").bufferedWriter().use { writer ->
        writer.appendLine("policy,profile,seed,session_day,record_level,before_level,after_level,active_ratio,exact_replay_floor")
        rows.forEach { row -> row.crossings.forEach { writer.appendLine(it) } }
    }
}
