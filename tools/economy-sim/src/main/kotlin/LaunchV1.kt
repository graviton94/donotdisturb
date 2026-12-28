import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.RankedBuild
import com.graviton94.notificationcleaner.core.RankLeague
import com.graviton94.notificationcleaner.core.AdSlot
import com.graviton94.notificationcleaner.core.Alert
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File
import java.math.BigInteger
import java.math.MathContext
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

private val zero = BigInteger.ZERO
private fun ratio(n: Long, d: Long): Double = if (d == 0L) 0.0 else n.toDouble() / d
private fun fixed(n: Double): String = String.format(Locale.ROOT, "%.7f", n)
private fun num(n: Double?): String = n?.let(::fixed) ?: ""

private data class ChainPath(
    val period: String,
    val physicalBursts: Int,
    val matchBonus: Int,
    val scoringChain: Int,
    val end: String,
    val steps: Int,
)

/** Collects actual committed swipes. Fever multiplies income and does not add physical explosions. */
private val milestones = System.getenv("SIM_MILESTONES") == "1"

private class LaunchFeel(override val throughDay: Int) : DailyAudit {
    var sessions = 0L
    var opening = 0L
    var late = 0L
    var earlyBlast = 0L
    var lateBlast = 0L
    var chains2 = 0L
    var chains4 = 0L
    var chains9 = 0L
    var feverSwipes = 0L
    var firstWeekRecords = 0L
    var laterRecords = 0L
    var laterSessions = 0L
    var cappedSwipes = 0L
    var earned = zero
    var clipped = zero
    var majorEvents = 0L
    var repeatedEvents = 0L
    var spamMax = 0
    var openingUnitRise = 0L
    var openingFirstUnitMs = 0L
    var laterUnitSession = 0L
    var laterUnitSessions = 0L
    val chainPaths = mutableMapOf<ChainPath, Long>()
    val adCounts = mutableMapOf<AdSlot, Long>()
    val adP = mutableMapOf<AdSlot, BigInteger>()
    val screenActions = sortedMapOf<Pair<String, String>, Long>(compareBy({ it.first }, { it.second }))
    override fun screenAction(action: String, item: String) {
        screenActions.merge(action to item, 1, Long::plus)
    }
    val weeks = mutableListOf<String>()
    val runs = RunTrace()
    private lateinit var last: GameState
    private var eventExtra = zero
    private var eventSwipes = 0L
    private var offlineEventExtra = zero
    private var offlineEventReturns = 0L
    private var previousEvent: String? = null
    private var day = 0
    private var limit = BigInteger.valueOf(1_000)
    private var newUnit = false
    private var sessionBegan = 0L
    private var sessionOpening = false

    override fun startSession(day: Int, state: GameState, now: Long) {
        this.day = day
        sessions++
        if (day > 7) laterSessions++
        sessionOpening = state.level <= 10
        if (!sessionOpening) laterUnitSessions++
        sessionBegan = now
        newUnit = false
        limit = BigInteger.valueOf(1_000).pow(if (state.wallet.signum() == 0) 1 else RuleSet.log10(state.wallet).toInt() / 3 + 1)
    }

    override fun endSession() {
        if (!sessionOpening && newUnit) laterUnitSession++
    }

    override fun offlineEvent(credited: BigInteger) {
        offlineEventExtra += credited
        offlineEventReturns++
    }

    override fun adAward(slot: AdSlot, credited: BigInteger) {
        adCounts.merge(slot, 1, Long::plus)
        adP.merge(slot, credited, BigInteger::add)
    }

    override fun payment(source: String, before: GameState, after: GameState, now: Long) = runs.payment(source, before, after)

    fun closeOpenRun(days: Int) = runs.close("open", last, 1_000_000L + days * 86_400_000L)

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        runs.swipe(outcome)
        if (outcome.liveEventExtra.signum() > 0) {
            eventExtra += outcome.liveEventExtra
            eventSwipes++
        }
        var physicalBursts = 0
        var preWaveChain = 0
        var chainEnd: Beat.ChainEnd? = null
        for (beat in outcome.beats) when (beat) {
            is Beat.Burst -> {
                physicalBursts++
                preWaveChain = beat.chain
            }
            is Beat.ChainEnd -> chainEnd = beat
            is Beat.Spawned -> {
                val row = beat.row
                val event = when (row.kind) {
                    RowKind.Call -> "call"
                    RowKind.Alert -> row.alert?.takeIf { it == Alert.LowBattery || it == Alert.Crash }?.name
                    RowKind.Event -> row.event?.takeIf { it == EventCard.Drill || it == EventCard.Lotto }?.name
                    else -> null
                }
                if (event != null) {
                    majorEvents++
                    if (previousEvent == event) repeatedEvents++
                    previousEvent = event
                }
            }
            else -> Unit
        }
        val burst = physicalBursts > 0
        val path = ChainPath(if (day <= 14) "days1_14" else "day15_on", physicalBursts, preWaveChain - physicalBursts,
            outcome.chain, chainEnd?.reason?.name?.lowercase() ?: "", chainEnd?.steps ?: 0)
        chainPaths.merge(path, 1, Long::plus)
        if (before.level <= 10) { opening++; if (burst) earlyBlast++ }
        else { late++; if (burst) lateBlast++ }
        if (outcome.chain >= 2) chains2++
        if (outcome.chain >= 4) chains4++
        if (outcome.chain >= 9) chains9++
        if (outcome.fever) feverSwipes++
        if (outcome.earned > before.bestSwipe) {
            if (day <= 7) firstWeekRecords++ else laterRecords++
        }
        if (outcome.capped.signum() > 0) cappedSwipes++
        earned += outcome.earned
        clipped += outcome.capped
        if (outcome.state.wallet >= limit) {
            while (outcome.state.wallet >= limit) limit *= BigInteger.valueOf(1_000)
            if (!newUnit && sessionOpening) { openingUnitRise++; openingFirstUnitMs += now - sessionBegan }
            newUnit = true
        }
        spamMax = maxOf(spamMax, outcome.state.rows.count { it.kind == RowKind.Spam })
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        capturePower(before)
        runs.close(kind, before, now)
    }
    // Same checkpoints as LeaguePowerAudit. Use the end of the day as the observation date.
    private val ranked = if (milestones) RankedBuild.engine() else null
    private var bestPower = -1
    val reached = mutableMapOf<Int, Int>()
    private fun capturePower(state: GameState) {
        if (ranked == null) return
        val build = RankedBuild.decode(RankedBuild.encode(RankedBuild.of(state)))
        bestPower = maxOf(bestPower, RankedBuild.power(ranked, build))
    }
    override fun endDay(day: Int, state: GameState) {
        last = state
        if (milestones) {
            capturePower(state)
            RankLeague.opens.filter { it <= bestPower }.forEach { reached.putIfAbsent(it, day) }
        }
    }

    override fun dayEconomy(day: Int, state: GameState, timeline: Timeline) {
        if (day % 7 != 0) return
        val peak = timeline.bestLevelByWeek.getValue(day / 7)
        weeks += "$day,$peak,${timeline.activeP},${timeline.offlineP},$eventExtra,$eventSwipes," +
            "${state.backup.resets},${state.backup.cloud.syncs},${state.account.claimedBook.size},$offlineEventExtra,$offlineEventReturns"
    }
}

private fun storeCompletedCase(file: File, line: String) {
    val dir = file.parentFile.toPath()
    val temporary = Files.createTempFile(dir, file.name, ".tmp")
    try {
        Files.writeString(temporary, line)
        Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temporary)
    }
}

private data class LaunchCase(val profile: Profile, val seed: Int, val input: InputPolicy, val resets: Boolean) {
    val payer get() = profile.payer
    val label = if (resets) input.name else "NoReset"
    val key = "${payer.name},$seed,$label"
}

fun launchV1(out: File, days: Int, seeds: Int, profiles: List<Profile>, modes: Set<String>) {
    require(days > 0 && seeds > 0 && modes.all { it in setOf("Best", "Random", "NoReset") })
    require(profiles.map { it.payer }.distinct().size == profiles.size) { "Each payer needs its own results directory" }
    val slots = profiles.joinToString(";") { "${it.payer}=${it.slots.map { slot -> slot.name }.sorted()}" }
    val actionPlan = if (screenOnly) ";screenOnly=true;screenActions=v2;saveForLastApp=true" else ""
    val adPlan = when {
        scheduledAds -> ";adsPlan=scheduled"
        splitAdBoosts -> ";adsPlan=split"
        screenOnly -> ";adsPlan=stacked"
        else -> ""
    }
    val stopPaidAfterDay = System.getenv("SIM_STOP_PAID_AFTER_DAY")?.toInt()
    require(stopPaidAfterDay == null || stopPaidAfterDay in 1..days)
    val earlyStop = stopPaidAfterDay?.let { ";stopPaidAfterDay=$it" }.orEmpty()
    val parameters = listOf("SIM_SEED_START", "SIM_FIRST_RESET_LEVEL", "SIM_PACE", "SIM_FIRST_MOVES", "SIM_ONE_STAR", "SIM_DUNGEON", "SIM_LAST_HOLD_SESSIONS")
        .mapNotNull { key -> System.getenv(key)?.let { "$key=$it;" } }.joinToString("")
    val signature = parameters + (if (milestones) "milestones=1;" else "") + "launch-v1;schema=9;bookClaims=$claimBookRewards;liveTuning=$simTuningJson;days=$days;seeds=$seeds;profiles=${profiles.map { it.payer }};modes=${modes.sorted()};rules=${System.getenv("SIM_RULES").orEmpty()};slots=$slots$actionPlan$adPlan$earlyStop" +
        (if (simLiveRules) ";preset=v3" else "") + if (System.getenv("SIM_GROWTH_V1") == "1") ";growthV1=true" else ""
    out.mkdirs()
    val manifest = File(out, "parameters.txt")
    if (manifest.isFile) require(manifest.readText().trim() == signature) { "Results directory already has different parameters" }
    else manifest.writeText(signature + "\n")
    val path = File(out, "cases").apply { mkdirs() }
    val startSeed = System.getenv("SIM_SEED_START")?.toInt() ?: 1
    require(startSeed in 1..seeds)
    val cases = profiles.flatMap { profile -> (startSeed..seeds).flatMap { seed ->
        modes.mapNotNull { name ->
            if (name != "Best" && profile.payer != Payer.Free) return@mapNotNull null
            LaunchCase(profile, seed, if (name == "NoReset") InputPolicy.Best else InputPolicy.valueOf(name), name != "NoReset")
        }
    } }
    val metrics = "profile,seed,input,days,reset_day,tier5_day,tier6_day,sync_day,lv124_day,last_app_day,peak," +
        "stalled_weeks,unlock_gap_days,offline_share,opening_swipes,late_swipes,opening_burst,late_burst,chain2,chain4,chain9," +
        "fever_swipes_per_session,first_week_records_per_day,late_records_per_session,opening_first_unit_minutes,late_unit_sessions_share," +
        "events_per_session,repeat_events,clipped_swipe_share,clipped_p_share,max_spam,ads_per_day,weekly_peaks,tier5_first_app,day1_unlocks,day1_unlock_cluster,late_resets,late_reset_gap_days"
    val ads = "profile,seed,input,slot,claims,credited_p"
    cases.parallelStream().forEach { case ->
        val filename = case.key.replace(',', '-')
        val main = File(path, "$filename.metrics")
        val ad = File(path, "$filename.ads")
        val chain = File(path, "$filename.chains")
        val span = File(path, "$filename.unlocks")
        val actions = File(path, "$filename.screen-actions")
        val weeksFile = File(path, "$filename.weeks")
        val runs = File(path, "$filename.runs")
        val levels = File(path, "$filename.levels")
        val leagueFile = File(path, "$filename.leagues")
        if ((pace.isEmpty() || File(path, "$filename.pacing").isFile) && (!milestones || leagueFile.isFile) && runs.isFile && levels.isFile && weeksFile.isFile && main.isFile && ad.isFile && chain.isFile && span.isFile && (!screenOnly || actions.isFile)) return@forEach
        val horizon = if (case.resets) days else minOf(30, days)
        val feel = LaunchFeel(horizon)
        val tl = playDays(case.seed.toLong(), horizon, if (pace == "short") DayPlan(1,12) else DayPlan(), case.resets, payer = case.payer,
            slots = case.profile.slots, stopPaidAfterDay = stopPaidAfterDay, audit = feel, input = case.input)
        feel.closeOpenRun(horizon)
        if (tl.dungeonRows.isNotEmpty()) storeCompletedCase(File(path, "$filename.dungeon"),
            tl.dungeonRows.joinToString("\n", postfix = "\n") { "${case.key},$it" })
        if (pace.isNotEmpty()) storeCompletedCase(File(path, "$filename.pacing"),
            tl.pacingRows.joinToString("\n", postfix = "\n") { "${case.key},$it" })
        if (milestones) storeCompletedCase(leagueFile, case.key + "," +
            RankLeague.opens.joinToString(",") { feel.reached[it]?.toString().orEmpty() } + "\n")
        val end = tl.lastAppDay ?: horizon.toDouble()
        val unlocks = listOf(0.0 to "start") + tl.unlocks.filter { it.second <= end }.map { it.second to it.third } + (end to "end")
        val (gapFrom, gapTo) = unlocks.zipWithNext().maxBy { (from, to) -> to.first - from.first }
        val gap = gapTo.first - gapFrom.first
        val weeks = tl.bestLevelByWeek.values.toList()
        val swipes = feel.opening + feel.late
        fun pct(a: BigInteger, b: BigInteger): String = if (b.signum() <= 0) "0" else a.toBigDecimal().divide(b.toBigDecimal(), MathContext.DECIMAL64).toPlainString()
        val firstDayUnlocks = tl.unlocks.filter { it.second < 1.0 }
        val lateResets = tl.resetDays.filter { it >= 28.0 }
        val lateGaps = lateResets.zipWithNext { a, b -> b - a }.sorted()
        val lateMedian = lateGaps.takeIf { it.isNotEmpty() }?.let { (it[it.size / 2] + it[(it.size - 1) / 2]) / 2 }
        val firstTier5 = tl.appBuys.entries.filter { com.graviton94.notificationcleaner.core.Catalog.app(it.key).tier == 5 }
            .minWithOrNull(compareBy({ it.value }, { it.key }))?.key.orEmpty()
        val record = listOf(case.key, horizon, num(tl.resetDays.firstOrNull()), num(tl.tierDay[5]), num(tl.tierDay[6]),
            num(tl.syncDays.firstOrNull()), num(tl.level124Day), num(tl.lastAppDay), weeks.maxOrNull() ?: tl.finalLevel,
            weeks.zipWithNext().count { (a,b) -> b <= a }, fixed(gap), pct(tl.offlineP, tl.offlineP + tl.activeP),
            feel.opening, feel.late, fixed(ratio(feel.earlyBlast, feel.opening)), fixed(ratio(feel.lateBlast, feel.late)),
            fixed(ratio(feel.chains2, swipes)), fixed(ratio(feel.chains4, swipes)), fixed(ratio(feel.chains9, swipes)),
            fixed(ratio(feel.feverSwipes, feel.sessions)), fixed(ratio(feel.firstWeekRecords, minOf(horizon, 7).toLong())),
            fixed(ratio(feel.laterRecords, feel.laterSessions)), num(if (feel.openingUnitRise == 0L) null else ratio(feel.openingFirstUnitMs, feel.openingUnitRise) / 60_000),
            fixed(ratio(feel.laterUnitSession, feel.laterUnitSessions)), fixed(ratio(feel.majorEvents, feel.sessions)), feel.repeatedEvents,
            fixed(ratio(feel.cappedSwipes, swipes)), pct(feel.clipped, feel.earned + feel.clipped), feel.spamMax,
            fixed(tl.ads.toDouble() / horizon), weeks.joinToString("|"), firstTier5, firstDayUnlocks.size,
            firstDayUnlocks.groupingBy { it.second }.eachCount().values.maxOrNull() ?: 0,
            lateResets.size, num(lateMedian)).joinToString(",")
        ad.writeText(AdSlot.entries.joinToString("\n", postfix = "\n") { "${case.key},${it.name},${feel.adCounts[it] ?: 0},${feel.adP[it] ?: zero}" })
        storeCompletedCase(chain, feel.chainPaths.entries
            .sortedWith(compareBy({ it.key.period }, { it.key.scoringChain }, { it.key.physicalBursts }, { it.key.matchBonus },
                { it.key.end }, { it.key.steps }))
            .joinToString("\n", postfix = "\n") { (path, count) ->
                "${case.key},${path.period},${path.physicalBursts},${path.matchBonus},0,${path.scoringChain},$count,Player,${path.end},${path.steps}"
            })
        fun quote(label: String) = "\"" + label.replace("\"", "\"\"") + "\""
        storeCompletedCase(span, "${case.key},${fixed(gapFrom.first)},${quote(gapFrom.second)},${fixed(gapTo.first)},${quote(gapTo.second)},${fixed(gap)}\n")
        if (screenOnly) {
            storeCompletedCase(actions, feel.screenActions.entries.joinToString("\n", postfix = "\n") { (action, count) ->
                "${case.key},${action.first},${quote(action.second)},$count"
            }.takeIf { feel.screenActions.isNotEmpty() }.orEmpty())
        }
        storeCompletedCase(weeksFile, feel.weeks.joinToString("\n", postfix = "\n") { "${case.key},$it" }.takeIf { feel.weeks.isNotEmpty() }.orEmpty())
        storeCompletedCase(runs, feel.runs.rows.joinToString("\n", postfix = "\n") { "${case.key},$it" })
        storeCompletedCase(levels, tl.levelDays.entries.joinToString("\n", postfix = "\n") { "${case.key},${it.key},${num(it.value)}" })
        storeCompletedCase(main, record + "\n")
        println(record)
    }
    val chains = "profile,seed,input,period,physical_bursts,match_bonus,waves,scoring_chain,swipes,actor,end_reason,processing_steps"
    val gaps = "profile,seed,input,from_day,from_unlock,to_day,to_unlock,gap_days"
    val outputs = mutableListOf(Triple("seeds.csv", metrics, "metrics"), Triple("ad-slots.csv", ads, "ads"),
        Triple("chain-paths.csv", chains, "chains"), Triple("unlock-gaps.csv", gaps, "unlocks"),
        Triple("weeks.csv", "profile,seed,input,day,peak,active_p,offline_p,event_extra_p,event_swipes,cycle_resets,syncs,book_claims,offline_event_extra_p,offline_event_returns", "weeks"),
        Triple("runs.csv", "profile,seed,input,${RunTrace.header}", "runs"),
        Triple("levels.csv", "profile,seed,input,level,first_day", "levels"))
    if (milestones) outputs += Triple("leagues.csv", "profile,seed,input," +
        RankLeague.opens.joinToString(",") { "league_$it" }, "leagues")
    if (System.getenv("SIM_DUNGEON") != null) outputs += Triple("dungeon.csv",
        if (System.getenv("SIM_DUNGEON").startsWith("play-")) "profile,seed,input,day,dungeon,floor,moves,ratioBp,win,paid,high,deck" else
        "profile,seed,input,day,firstPair,firstSingle,minSingle,minPair,validPools,minPower,maxPower,injected,powers", "dungeon")
    if (pace.isNotEmpty()) outputs += Triple("pacing.csv", "profile,seed,input,day,peak,level,moves,wallet,left,plateau,tenLevel,tenMoves,units,resets", "pacing")
    if (screenOnly) outputs += Triple("screen-actions.csv", "profile,seed,input,action,item,count", "screen-actions")
    for ((file, header, extension) in outputs) {
        File(out,file).bufferedWriter().use { writer ->
            writer.appendLine(header)
            for (case in cases) writer.write(File(path,"${case.key.replace(',', '-')}.$extension").readText())
        }
    }
}
