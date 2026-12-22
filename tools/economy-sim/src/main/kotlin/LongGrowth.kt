import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

private const val LONG_DAY_MS = 86_400_000L

private class LongGrowth(private val profile: Profile, private val seed: Int, private val checkpoints: File,
    private val trackDailyEffects: Boolean = false) : DailyAudit {
    override val throughDay = 0
    private var foregroundMs = 0L
    private var eventP = BigInteger.ZERO
    private var lastDigitDay = 0
    private var digits = 0
    private var lastUpgradeAt = 0L
    private var observedUpgradeCount = 0L
    private var dayRankPeak = 1
    private var allTimeRankPeak = 1
    private var rankStepsBought = 0L
    private var gateP = BigInteger.ZERO
    private var frontierP = BigInteger.ZERO
    private var carryP = BigInteger.ZERO
    val starSets = sortedMapOf<String, Int>()
    val dailyEffectClaims = LongArray(3) // Momo only, Airbnb only, both on one swipe.
    val jellyGuideCounts = LongArray(3) // Offered, followed, and followed with the proposed pair bursting.
    private val previousPrestige = mutableMapOf<String, Pair<Long, Long>>()
    private val previousClaim = mutableMapOf<String, Long>()
    private var run = 1
    private var runAt = 0L
    private var runStartActiveMs = 0L
    private var wasSuggested = false
    private var suggestionCount = 0
    private var firstSuggestionAt: Long? = null
    private var firstSuggestionActiveMs: Long? = null
    private var firstSuggestionLevel: Int? = null
    private var firstSuggestionRatio: Int? = null
    private val trackBalances = simRules().starMode.path
    val balances = mutableListOf<List<Any?>>()
    val daily = mutableListOf<List<Any?>>()
    val prestige = mutableListOf<List<Any?>>()
    val rhythm = mutableListOf<List<Any?>>()
    val gaps = mutableListOf<List<Any?>>()
    val purchases = sortedMapOf<String, Long>()
    private var permanent: Backup? = null

    override fun screenAction(action: String, item: String) {
        if (action in setOf("buy", "buyEvent", "buyAssist", "buyPro", "upgrade")) purchases.merge("P", 1, Long::plus)
    }
    private fun gap(axis: String, now: Long, previous: Long?) {
        if (previous != null) gaps += listOf(profile.payer, seed, axis, now / 60_000.0, (now - previous) / 60_000.0)
    }

    override fun activeTime(elapsedMs: Long) {
        foregroundMs += elapsedMs
    }

    override fun jellyGuide(offered: Boolean, followed: Boolean, burst: Boolean) {
        if (offered) jellyGuideCounts[0]++
        if (followed) jellyGuideCounts[1]++
        if (burst) jellyGuideCounts[2]++
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        if (runAt == 0L) runAt = now
        val suggested = engine.resetSuggested(state)
        if (suggested && !wasSuggested) {
            suggestionCount++
            if (firstSuggestionAt == null) {
                firstSuggestionAt = now
                firstSuggestionActiveMs = state.prestigeRhythm.activeMs
                firstSuggestionLevel = state.level
                firstSuggestionRatio = state.prestigeRhythm.rateRatioPermille()
            }
        }
        wasSuggested = suggested
        if (permanent !== state.backup) {
            permanent?.let { old ->
                if (state.backup.resets == old.resets && state.backup.cloud.syncs == old.cloud.syncs) {
                    for ((key, lv) in state.backup.items) if (lv > old.lv(key)) purchases.merge("files", (lv - old.lv(key)).toLong(), Long::plus)
                    for ((key, lv) in state.backup.cloud.items) if (lv > old.cloud.lv(key)) purchases.merge("GB", (lv - old.cloud.lv(key)).toLong(), Long::plus)
                }
            }
            permanent = state.backup
        }
        val upgrades = state.account.stats[Stat.Upgrades.name] ?: 0
        if (upgrades > observedUpgradeCount) {
            gap("appUpgrade", foregroundMs, lastUpgradeAt)
            observedUpgradeCount = upgrades
            lastUpgradeAt = foregroundMs
            val rank = state.appLevels.values.maxOrNull() ?: 1
            dayRankPeak = maxOf(dayRankPeak, rank)
            allTimeRankPeak = maxOf(allTimeRankPeak, rank)
        }
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        if (engine.rules.starMode.hasSets) for (set in StarEvolution.setsFor(engine.rules)) {
            val tier = set.tier(before)
            if (tier > 0) starSets.merge(set.id + tier, 1, Int::plus)
        }
        eventP += outcome.liveEventExtra
        gateP += outcome.lateChainPaid
        frontierP += outcome.frontierChainPaid
        carryP += outcome.prestigeCarryPaid
        if (trackDailyEffects && before.dailyBonusDay !== outcome.state.dailyBonusDay) {
            val after = outcome.state.dailyBonusDay
            val momo = before.dailyBonusDay["momo"] != after["momo"]
            val airbnb = before.dailyBonusDay["airbnb"] != after["airbnb"]
            when {
                momo && airbnb -> dailyEffectClaims[2]++
                momo -> dailyEffectClaims[0]++
                airbnb -> dailyEffectClaims[1]++
            }
        }
    }

    override fun shopSpend(before: GameState, after: GameState) {
        if (before.appLevels === after.appLevels) return
        for ((app, rank) in after.appLevels) {
            val previous = before.appLevels[app] ?: 1
            if (rank > previous) rankStepsBought += rank / 10 - previous / 10
        }
    }

    override fun offlineEvent(credited: BigInteger) {
        eventP += credited
    }

    fun finishRun(kind: String, state: GameState, now: Long, signalAfter: Boolean?) {
        val date = (now - 1_000_000L) / LONG_DAY_MS.toDouble()
        rhythm += listOf(profile.payer, seed, run, kind, (runAt - 1_000_000L) / LONG_DAY_MS.toDouble(),
            date, state.prestigeRhythm.activeMs / 60_000.0, (foregroundMs - runStartActiveMs) / 60_000.0,
            state.level, suggestionCount, firstSuggestionAt?.let { (it - 1_000_000L) / LONG_DAY_MS.toDouble() },
            firstSuggestionActiveMs?.div(60_000.0), firstSuggestionLevel, firstSuggestionRatio, wasSuggested, signalAfter)
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        val paid = if (kind == "reset") after.backup.lifetimeExact - before.backup.lifetimeExact
            else after.backup.cloud.lifetimeExact - before.backup.cloud.lifetimeExact
        permanent = after.backup
        val previous = previousPrestige.put(kind, now to foregroundMs)
        val signalAfter = after.prestigeRhythm.resetSuggested
        finishRun(kind, before, now, signalAfter)
        run++
        runAt = now
        runStartActiveMs = foregroundMs
        wasSuggested = signalAfter
        suggestionCount = 0
        firstSuggestionAt = null
        firstSuggestionActiveMs = null
        firstSuggestionLevel = null
        firstSuggestionRatio = null
        prestige += listOf(profile.payer, seed, kind, (now - 1_000_000L) / LONG_DAY_MS.toDouble(),
            previous?.let { (now - it.first) / LONG_DAY_MS.toDouble() },
            (foregroundMs - (previous?.second ?: 0L)) / 60_000.0, before.level, paid, gain,
            before.prestigeRhythm.activeMs / 60_000.0, before.backup.resets, before.prestigeRhythm.wallLevel,
            before.prestigeRhythm.wallReachedMs.takeIf { it > 0 }?.let { it / before.prestigeRhythm.wallActiveMs.toDouble() },
            before.prestigeRhythm.levelImprovement(), before.prestigeRhythm.fileImprovementPermille(),
            before.prestigeRhythm.rateRatioPermille(), before.prestigeRhythm.bigWallLevel,
            before.prestigeRhythm.fileYieldImprovementPermille())
    }

    override fun endDay(day: Int, state: GameState) = Unit

    override fun dayEconomy(day: Int, state: GameState, timeline: Timeline) {
        lastState = state
        if (trackBalances) {
            val acc = state.account
            check(acc.creditsFree + acc.creditsBought == acc.creditsSpent + acc.credits)
            balances += listOf(profile.payer,seed,day,acc.creditsFree,acc.creditsBought,timeline.starData,
                acc.creditsSpent-timeline.starData,acc.credits,timeline.vouchersEarned,timeline.unitsUsed,
                acc.starVouchers,timeline.unitSavings,acc.tickets[CreditItem.Battery] ?: 0,
                acc.premium.values.sum(),acc.premium.values.count { it >= 3 },acc.premium.values.count { it == 5 })
        }
        val cumulative = timeline.activeP + timeline.offlineP
        val nextDigits = cumulative.toString().length
        if (nextDigits > digits) {
            lastDigitDay = day
            digits = nextDigits
        }
        val rank = Achievement.entries.maxOf { GrowthProgress.achievement(state, it).rank }
        val now = (day - 1L) * LONG_DAY_MS + 1_000_000
        for ((axis, period) in listOf("daily" to state.account.dailyGoals, "weekly" to state.account.weeklyGoals)) {
            if (period?.claimed == true && previousClaim[axis + "_period"] != period.key) {
                gap(axis, now, previousClaim.put(axis, now))
                previousClaim[axis + "_period"] = period.key
            }
        }
        for ((id, reached) in state.account.achievementRanks) {
            val axis = "achievement:$id"
            if (previousClaim[axis + "_rank"] != reached.toLong()) {
                gap(axis, now, previousClaim.put(axis, now))
                previousClaim[axis + "_rank"] = reached.toLong()
            }
        }
        if (day in listOf(84, 168, 365, 730, 1_095))
            println("${profile.payer}/$seed day $day peak ${maxOf(state.level,state.backup.bestLevel)} digits $digits resets ${timeline.resetDays.size} syncs ${timeline.syncDays.size}")
        daily += listOf(profile.payer, seed, day, state.level, maxOf(state.level, state.backup.bestLevel),
            state.appLevels.values.maxOrNull(), rank, RuleSet.log10(cumulative), digits, day - lastDigitDay,
            timeline.resetDays.size, timeline.syncDays.size, state.backup.lifetimeExact, state.backup.cloud.lifetimeExact,
            eventP, timeline.activeMin, dayRankPeak, allTimeRankPeak, rankStepsBought, gateP, frontierP, carryP)
        dayRankPeak = 1
        if (day in listOf(84, 168, 365, 730, 1_095)) {
            val milestone = File(checkpoints, "${profile.payer}-$seed.$day.csv")
            csv(milestone, dailyFields, daily.takeLast(29).asSequence())
        }
        eventP = BigInteger.ZERO
        rankStepsBought = 0L
        gateP = BigInteger.ZERO
        frontierP = BigInteger.ZERO
        carryP = BigInteger.ZERO
    }

    private var lastState: GameState? = null
    fun emitOpenRun(days: Int) {
        lastState?.let { finishRun("open", it, 1_000_000L + days * LONG_DAY_MS, null) }
    }
}

private val dailyFields = listOf("profile", "seed", "day", "level", "peak", "app_rank", "achievement_rank", "cumulative_log10",
    "digits", "days_since_new_digit", "resets", "syncs", "cycle_files", "lifetime_gb", "event_p", "active_minutes",
    "day_peak_app_rank", "all_time_peak_app_rank", "rank_steps_bought", "gate_paid_p", "frontier_paid_p", "prestige_carry_p")

fun firstWall(out: File, seeds: Int, input: InputPolicy) {
    require(screenOnly && seeds > 0)
    val checkpoints = File(out, "checkpoints").apply { mkdirs() }
    val profile = profilesFor("Free").single()
    val first = (1..seeds).toList().parallelStream().map { seed ->
        val audit = LongGrowth(profile, seed, checkpoints)
        playDays(seed.toLong(), 14, DayPlan(), true, payer = profile.payer, slots = profile.slots,
            audit = audit, input = input, stopAtFirstReset = true)
        val run = audit.rhythm.firstOrNull()
        listOf(seed, input, run?.get(5), run?.get(6), run?.get(8), run?.get(11))
    }.toList()
    csv(File(out, "first-wall.csv"), listOf("seed", "input", "reset_day", "active_minutes", "level", "dot_minutes"),
        first.asSequence())
}

fun longGrowth(out: File, days: Int, seeds: Int, profiles: List<Profile>, sessions: Int = 4, minutes: Int = 15,
    input: InputPolicy = InputPolicy.Best, deckPolicy: DeckPolicy = DeckPolicy.Synergy,
    seedIds: List<Int> = (1..seeds).toList()) {
    require(screenOnly && days > 0 && seeds > 0 && sessions in 1..16 && minutes in 1..60)
    require(seedIds.size == seeds && seedIds.distinct().size == seeds && seedIds.all { it > 0 })
    out.mkdirs()
    val checkpoints = File(out, "checkpoints").apply { mkdirs() }
    val trackDailyEffects = System.getenv("SIM_DAILY_APP_EFFECTS") == "1"
    val parameters = "schema=9;days=$days;seeds=$seedIds;profiles=${profiles.map { it.payer }};sessions=$sessions;minutes=$minutes;input=$input;deck=$deckPolicy;tuning=$simTuningJson;rules=${System.getenv("SIM_RULES").orEmpty()};player=$upgradePolicy;reset=${if (derivativeReset) "derivative" else "threshold"};syncAfterReset=$syncAfterReset" +
        (pathTarget?.let { ";target=$it" } ?: "") + (starOwner?.let { ";owner=$it" } ?: "") + (if (System.getenv("SIM_GROWTH_V1") == "1") ";preset=growthV1;chainBp=${simRules().starChainChargeBp}${if (simRules().deepSteps) ";deep=1" else ""}${if (simRules().phoneGuard) ";phoneGuard=1;counterBp=${simRules().counterBp};relay=${simRules().relay?.members}" else ""}" else if (simLiveRules) ";preset=v3" else "") + (if (trackDailyEffects) ";dailyAppEffects=true" else "") +
        (jellyGuideFollowPercent?.let { ";jellyGuideFollowPercent=$it" } ?: "") + (if (noMega) ";noMega=true" else "")
    val manifest = File(out, "parameters.txt")
    if (manifest.isFile) require(manifest.readText().trim() == parameters) else manifest.writeText(parameters + "\n")
    val cases = profiles.flatMap { profile -> seedIds.map { seed -> profile to seed } }
    cases.parallelStream().forEach { (profile, seed) ->
        val prefix = "${profile.payer}-$seed"
        val last = File(out, "$prefix.daily.csv")
        if (last.isFile) return@forEach
        val a = LongGrowth(profile, seed, checkpoints, trackDailyEffects)
        val timeline = playDays(seed.toLong(), days, DayPlan(sessions, minutes), true, payer = profile.payer,
            slots = profile.slots, audit = a, input = input, deckPolicy = deckPolicy)
        a.emitOpenRun(days)
        if (simRules().starMode.path) with(timeline) {
            csv(File(out,"$prefix.balances.csv"),listOf("profile","seed","day","free","paid","star_data","other_data","wallet","issued","used","left","saved","bank_left","stars","three_plus","five"),a.balances.asSequence())
            check(vouchersEarned == unitsUsed + vouchers)
            csv(File(out, "$prefix.path.csv"), listOf("profile","seed","first_supply","first_use","issued","spent","left","steps","data_spent","first_five","mutation_ready","checks","any_active_cap","all_active_cap","all_owned_cap","target_rank","target_spend"),
                sequenceOf(listOf(profile.payer,seed,firstUnits,firstVoucher,vouchersEarned,unitsUsed,vouchers,voucherSteps,starData,firstFive,mutationReady,pathChecks,cappedAny,cappedDeck,cappedAll,targetRank,targetSpend)))
        }
        csv(File(out, "$prefix.stars.csv"), listOf("app", "stars"), timeline.premiumByApp.asSequence().map { listOf(it.key, it.value) })
        csv(File(out, "$prefix.sets.csv"), listOf("set", "equipped_swipes"), a.starSets.asSequence().map { listOf(it.key, it.value) })
        csv(File(out, "$prefix.rhythm.csv"), listOf("profile", "seed", "run", "ending", "start_day", "end_day",
            "wall_active_minutes", "foreground_minutes", "end_level", "dot_rises", "first_dot_day", "first_dot_wall_minutes",
            "first_dot_level", "first_dot_rate_permille", "dot_at_end", "dot_after_prestige"), a.rhythm.asSequence())
        csv(File(out, "$prefix.prestige.csv"),
            listOf("profile", "seed", "kind", "day", "interval_days", "interval_active_minutes", "level", "paid", "file_gain", "run_active_minutes",
                "resets_in_cycle", "previous_wall_level", "wall_replay_ratio", "cycle_level_delta", "cycle_file_delta_permille",
                "shallow_wall_ratio_permille", "previous_big_wall_level", "cycle_file_yield_delta_permille"), a.prestige.asSequence())
        csv(File(out, "$prefix.goals.csv"),
            listOf("profile", "seed", "axis", "time_minutes", "interval_minutes"), a.gaps.asSequence())
        csv(File(out, "$prefix.milestones.csv"), listOf("milestone", "day"),
            sequenceOf("reset" to timeline.resetDays.firstOrNull(), "tier5" to timeline.tierDay[5], "tier6" to timeline.tierDay[6], "lv60" to timeline.levelDays[60],
                "lv124" to timeline.level124Day, "last_app" to timeline.lastAppDay, "sync" to timeline.syncDays.firstOrNull()).map { listOf(it.first, it.second) })
        csv(File(out, "$prefix.purchases.csv"), listOf("currency", "count"), a.purchases.asSequence().map { listOf(it.key,it.value) })
        csv(File(out, "$prefix.game-apps.csv"), listOf("profile", "seed", "app", "first_purchase_day"),
            timeline.appBuys.asSequence().filter { Catalog.app(it.key).gameExpansion }.map { listOf(profile.payer, seed, it.key, it.value) })
        if (trackDailyEffects) csv(File(out, "$prefix.daily-app-effects.csv"),
            listOf("profile", "seed", "momo_only", "airbnb_only", "same_swipe"),
            sequenceOf(listOf(profile.payer, seed) + a.dailyEffectClaims.toList()))
        if (jellyGuideFollowPercent != null) csv(File(out, "$prefix.jelly-guide.csv"),
            listOf("profile", "seed", "offered", "followed", "pair_burst"),
            sequenceOf(listOf(profile.payer, seed) + a.jellyGuideCounts.toList()))
        val pending = File(out, "$prefix.pending")
        csv(pending, dailyFields, a.daily.asSequence())
        check(pending.renameTo(last))
        println("complete $prefix $days")
    }
}

fun weekdayChallengeAudit(output: File, weeks: Int) {
    val engine = Engine()
    val meta = Meta(engine)
    val base = 350L * LONG_DAY_MS + 1_000_000
    val rows = sequence {
        for (week in 0 until weeks) for (day in 0..6) {
            val start = base + (week * 7 + day) * LONG_DAY_MS
            val rule = ChallengeRule.today(start)
            for (strategy in listOf("Best", "Random")) {
                val rng = kotlin.random.Random(25L * week + day)
                var board = meta.challengeBoard(start)
                var points = BigInteger.ZERO
                var moves = 0
                var now = start
                while (moves < rule.swipeLimit) {
                    now += 1_500
                    if (now >= start + 60_000) break
                    board = engine.tick(board, now)
                    val id = if (strategy == "Best") engine.bestTarget(board, now) else board.rows.randomOrNull(rng)?.id
                    val outcome = id?.let { engine.swipe(board, it, now) } ?: continue
                    board = outcome.state
                    moves++
                    points += rule.raw(outcome)
                }
                yield(listOf(week + 1, day, rule.id, strategy, moves, points, rule.points(points, RankedBuild.strength(engine, board))))
            }
        }
    }
    csv(output, listOf("week", "day", "rule", "strategy", "swipes", "raw_points", "weekly_points"), rows)
}
