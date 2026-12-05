import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.OpeningRewards
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.account
import java.io.File
import java.math.BigInteger
import kotlin.math.ceil

private const val FIRST_TEN_MS = 600_000L
private const val SESSION_MS = 900_000L

private enum class Window { First10, RestOfDay1, Days2To7, Days29To84 }

private class FeelWindow {
    val rewardGapsMs = mutableListOf<Long>()
    val progressGapsMs = mutableListOf<Long>()
    val feverGapsMs = mutableListOf<Long>()
    val nextAppPct = mutableListOf<Int>()
    val nextLevelPct = mutableListOf<Int>()
    var secondsAtEnergyZeroMs = 0L
    var playedMs = 0L
    var swipes = 0L
    var nearMisses = 0L
    var gaugeStalls = 0L
    var feverStarts = 0L
    var energyStalls = 0L
    val batteryOnsetMs = mutableListOf<Long>()
    var timedOffers = 0
    var rewardCount = 0
    var progressCount = 0
}

private class FeelTrace(override val throughDay: Int) : DailyAudit {
    val windows = Window.entries.associateWith { FeelWindow() }
    var firstBurst: Long? = null
    var firstDouble: Long? = null
    var firstFever: Long? = null
    var firstBatteryWait: Long? = null
    private var start = 0L
    private var cursor = 0L
    private var day = 0
    private var sessionsOnDay = 0
    private var lastReward = 0L
    private var lastProgress = 0L
    private var lastFever: Long? = null
    private var nextSample = 0L
    private var lastTimed = 0
    private var stalled = false

    private fun bucket(at: Long): Window? = when {
        day == 1 && sessionsOnDay == 1 && at - start < FIRST_TEN_MS -> Window.First10
        day == 1 -> Window.RestOfDay1
        day in 2..7 -> Window.Days2To7
        day in 29..84 -> Window.Days29To84
        else -> null
    }

    private inline fun split(from: Long, to: Long, block: (Window, Long) -> Unit) {
        val boundary = start + FIRST_TEN_MS
        if (day == 1 && sessionsOnDay == 1 && from < boundary && to > boundary) {
            block(Window.First10, boundary - from)
            block(Window.RestOfDay1, to - boundary)
        } else bucket(from)?.let { block(it, to - from) }
    }

    override fun startSession(day: Int, state: GameState, now: Long) {
        sessionsOnDay = if (this.day == day) sessionsOnDay + 1 else 1
        this.day = day
        start = now
        cursor = now
        nextSample = now
        lastReward = now
        lastProgress = now
        lastFever = null
        stalled = false
        split(start, start + SESSION_MS) { key, ms -> windows.getValue(key).playedMs += ms }
    }

    private fun percentage(part: BigInteger, whole: BigInteger): Int =
        if (whole.signum() <= 0) 100 else (part * BigInteger.valueOf(100) / whole).min(BigInteger.valueOf(100)).toInt()

    override fun untilInput(engine: Engine, state: GameState, from: Long, to: Long) {
        cursor = to
        val t = minOf(to, start + SESSION_MS - 1)
        if (t < nextSample) return
        nextSample = t + 60_000L
        val w = bucket(t)?.let(windows::getValue) ?: return
        val nextApp = Catalog.forRules(engine.rules).asSequence()
            .filter { it.id !in state.appLevels && engine.unlocked(state, it.id) }
            .minOfOrNull { engine.appPrice(state, it.id) }
        if (nextApp != null) w.nextAppPct += percentage(state.wallet, nextApp)
        val boot = state.backup.lv(BackupItem.FastBoot)
        val floor = engine.rules.levelCeil(state.level, boot)
        val next = engine.rules.levelCeil(state.level + 1, boot)
        w.nextLevelPct += percentage((state.runEarned - floor).max(BigInteger.ZERO), next - floor)
    }

    override fun batteryWait(from: Long, to: Long) {
        if (to <= from) return
        if (day == 1 && sessionsOnDay == 1 && firstBatteryWait == null) firstBatteryWait = from - start
        if (!stalled) bucket(from)?.let {
            val w = windows.getValue(it)
            w.energyStalls++
            w.batteryOnsetMs += from - start
        }
        stalled = true
        split(from, to) { key, ms -> windows.getValue(key).secondsAtEnergyZeroMs += ms }
    }

    override fun reward(kind: String, now: Long) {
        val w = bucket(minOf(now, start + SESSION_MS - 1))?.let(windows::getValue) ?: return
        if (now > lastReward) split(lastReward, now) { key, ms -> windows.getValue(key).rewardGapsMs += ms }
        if (now != lastReward || kind == "attendance") w.rewardCount++
        lastReward = now
    }

    private fun progress(now: Long) {
        val w = bucket(now)?.let(windows::getValue) ?: return
        if (now > lastProgress) {
            split(lastProgress, now) { key, ms -> windows.getValue(key).progressGapsMs += ms }
            w.progressCount++
        }
        lastProgress = now
        reward("progress", now)
    }

    override fun screenAction(action: String, item: String) {
        if (action == "fever") {
            if (day == 1 && sessionsOnDay == 1 && firstFever == null) firstFever = cursor - start
            bucket(cursor)?.let {
                val w = windows.getValue(it)
                w.feverStarts++
                lastFever?.let { previous -> w.feverGapsMs += cursor - previous }
            }
            lastFever = cursor
            progress(cursor)
        }
        if (action in setOf("buy", "upgrade", "buyPro", "buyEvent", "buyAssist")) progress(cursor)
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        stalled = false
        val w = bucket(now)?.let(windows::getValue) ?: return
        w.swipes++
        val bursts = outcome.beats.count { it is Beat.Burst }
        if (day == 1 && sessionsOnDay == 1) {
            if (bursts >= 1 && firstBurst == null) firstBurst = now - start
            if (bursts >= 2 && firstDouble == null) firstDouble = now - start
        }
        if (bursts == 0 && outcome.state.rows.windowed(3).any { rows ->
                rows[0].kind == RowKind.App && rows[2].kind == RowKind.App && rows[0].app == rows[2].app
            }) w.nearMisses++
        if (before.energy > 0 && outcome.state.energy == 0 && outcome.state.feverGaugeBp in 9_000..9_999) w.gaugeStalls++
        if (outcome.state.level > before.level) progress(now)
        if (outcome.earned > before.bestSwipe && outcome.state.swipes > 3) reward("record", now)
        val timed = OpeningRewards.earned(outcome.state, now, engine.rules)
        if (timed > lastTimed) {
            w.timedOffers += timed - lastTimed
            lastTimed = timed
            reward("timed", now)
        }
    }

    override fun endSession() {
        val end = start + SESSION_MS
        // Include time before the first and after the last progress of each session.
        split(lastReward, end) { key, ms -> if (ms > 0) windows.getValue(key).rewardGapsMs += ms }
        split(lastProgress, end) { key, ms -> if (ms > 0) windows.getValue(key).progressGapsMs += ms }
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

private fun p(samples: List<Number>, fraction: Double): String = if (samples.isEmpty()) "" else
    samples.sortedBy { it.toDouble() }[(ceil(samples.size * fraction).toInt() - 1)].toString()

fun feelAudit(output: File, days: Int, seeds: Int, profiles: List<Profile>, input: InputPolicy) {
    require(days in 1..84 && seeds > 0)
    val results = profiles.flatMap { profile -> (1..seeds).map { profile to it } }.parallelStream().map { (profile, seed) ->
        val audit = FeelTrace(days)
        playDays(seed.toLong(), days, DayPlan(), true, payer = profile.payer, slots = profile.slots, audit = audit, input = input)
        Window.entries.map { window ->
            val m = audit.windows.getValue(window)
            listOf(profile.payer, seed, input, window, audit.firstBurst, audit.firstDouble, audit.firstFever, audit.firstBatteryWait,
                m.playedMs, m.rewardCount, p(m.rewardGapsMs, .5), p(m.rewardGapsMs, .9), p(m.rewardGapsMs, 1.0),
                m.progressCount, p(m.progressGapsMs, .5), p(m.progressGapsMs, .9), p(m.progressGapsMs, 1.0),
                p(m.nextAppPct, .5), p(m.nextLevelPct, .5), m.swipes, m.nearMisses,
                m.feverStarts, p(m.feverGapsMs, .5), m.energyStalls, m.secondsAtEnergyZeroMs, p(m.batteryOnsetMs, .5), m.gaugeStalls, m.timedOffers)
                .joinToString(",") { it?.toString() ?: "" }
        }
    }.toList()
    output.parentFile?.mkdirs()
    output.bufferedWriter().use { writer ->
        writer.appendLine("profile,seed,input,window,first_burst_ms,first_chain2_ms,first_fever_ms,first_battery_wait_ms,play_ms,reward_count," +
            "reward_p50_ms,reward_p90_ms,reward_max_ms,progress_count,progress_p50_ms,progress_p90_ms,progress_max_ms," +
            "next_app_wallet_pct,next_level_pct,swipes,near_misses,fever_starts,fever_gap_p50_ms,energy_stalls,energy_wait_ms,battery_wait_episode_start_p50_ms,gauge_stalls,timed_offers")
        results.flatten().forEach(writer::appendLine)
    }
}
