import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger
import java.math.BigInteger.ZERO

private const val STALL_DAYS = 84
private const val STALL_WINDOW = 28

private data class SessionStart(
    val day: Int,
    val level: Int,
    val wallet: BigInteger,
    val rate: BigInteger,
    val now: Long,
    val syncApp: String?,
)
private data class GoalPrice(val id: String, val price: BigInteger)
private data class GapQuote(val app: GoalPrice?, val rank: GoalPrice?)

private data class StallRow(
    val start: SessionStart,
    val endLevel: Int,
    val endWallet: BigInteger,
    val endRate: BigInteger,
    val activeP: BigInteger,
    val elapsedMs: Long,
    val batteryMs: Long,
    val shopP: BigInteger,
    val meaningful: Boolean,
    val rebuilt: Boolean,
    val status: String,
    val quote: GapQuote?,
)

private class EconomyStallAudit(private val engine: Engine, private val captureDay: Int = -1) : DailyAudit {
    val snapshots = linkedMapOf<Long, GameState>()
    override val throughDay = STALL_DAYS
    val history = mutableListOf<StallRow>()
    private var entry: SessionStart? = null
    private var lastSyncApp: String? = null
    private var activeP = ZERO
    private var shopP = ZERO
    private var batteryMs = 0L
    private var meaningful = false

    override fun startSession(day: Int, state: GameState, now: Long) {
        if (day == captureDay) snapshots[now] = state
        entry = SessionStart(day, state.level, state.wallet, state.earnRate, now,
            lastSyncApp?.takeUnless { it in state.appLevels })
        activeP = ZERO
        shopP = ZERO
        batteryMs = 0
        meaningful = false
    }

    override fun batteryWait(from: Long, to: Long) { batteryMs += to - from }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        activeP += outcome.walletPaid
    }

    override fun shopSpend(before: GameState, after: GameState) {
        if (entry == null || after.wallet >= before.wallet) return
        shopP += before.wallet - after.wallet
        if (meaningful) return
        meaningful = after.appLevels.size > before.appLevels.size || after.pro.size > before.pro.size ||
            after.events.size > before.events.size || after.assists != before.assists ||
            after.appLevels.any { (app, rank) ->
                val old = before.appLevels.getValue(app)
                rank > old && engine.rules.nextAppMilestone(old, Catalog.app(app))?.let { rank >= it } == true
            }
        if (lastSyncApp in after.appLevels) lastSyncApp = null
    }

    override fun settledSession(state: GameState, now: Long) {
        val start = checkNotNull(entry)
        val handoff = lastSyncApp
        val rebuilt = start.syncApp != null && start.syncApp in state.appLevels
        if (handoff in state.appLevels) lastSyncApp = null
        val quote = if (shopP.signum() == 0) endQuote(state) else null
        val status = when {
            meaningful -> "milestone_or_item"
            shopP.signum() > 0 -> "ranks_only"
            quote?.rank?.price?.let { state.wallet >= it } == true -> "rank_affordable_at_end"
            quote?.app?.price?.let { state.wallet >= it } == true -> "app_affordable_at_end"
            quote?.rank == null && quote?.app == null -> "no_app_or_rank_quote"
            else -> "p_short_at_end"
        }
        history += StallRow(start, state.level, state.wallet, state.earnRate, activeP, now - start.now,
            batteryMs, shopP, meaningful, rebuilt, status, quote)
        entry = null
    }

    private fun endQuote(s: GameState): GapQuote {
        val app = Catalog.forRules(engine.rules).asSequence()
            .filter { it.id !in s.appLevels && engine.unlocked(s, it.id) }
            .map { GoalPrice(it.id, engine.appPrice(s, it.id)) }.minByOrNull { it.price }
        val rank = s.active.asSequence().filter { s.appLevels.getValue(it) < Int.MAX_VALUE }
            .map { GoalPrice(it, engine.upgradePrice(s, it)) }.minByOrNull { it.price }
        return GapQuote(app, rank)
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        if (kind == "sync") lastSyncApp = engine.bestApp(before)
        if (lastSyncApp in after.appLevels) lastSyncApp = null
    }
    override fun endDay(day: Int, state: GameState) = Unit
}

private data class StallCase(val payer: Payer, val seed: Long, val history: List<StallRow>)

private fun longestGap(rows: List<StallRow>, blocked: (StallRow) -> Boolean): List<StallRow> {
    var best = emptyList<StallRow>()
    var start = 0
    for (i in rows.indices) {
        if (!blocked(rows[i])) {
            start = i + 1
        } else if (i + 1 - start > best.size) {
            best = rows.subList(start, i + 1)
        }
    }
    return best
}

fun economyStalls(directory: File, seeds: Int) {
    require(screenOnly && simLiveRules && System.getenv().keys.none {
        it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES")
    })
    require(seeds > 0)
    val engine = Engine(RuleSet.live())
    val runs = Payer.entries.flatMap { payer -> (1L..seeds.toLong()).map { payer to it } }
        .parallelStream().map { (payer, seed) ->
            val audit = EconomyStallAudit(engine)
            playDays(seed, audit.throughDay, DayPlan(), true, payer = payer, audit = audit)
            StallCase(payer, seed, audit.history)
        }.toList()
    directory.mkdirs()
    csv(File(directory, "economy-stall-periods.csv"),
        listOf("profile", "seed", "period", "sessions", "milestone_or_item", "ranks_only", "rank_affordable_at_end",
            "app_affordable_at_end", "p_short_at_end", "no_app_or_rank_quote", "longest_no_purchase",
            "longest_no_major_purchase", "missing_sync_app_sessions", "made_purchase_while_missing",
            "sync_app_rebuilt_sessions", "short_with_half_battery_wait", "short_with_level_gain"),
        runs.asSequence().flatMap { case ->
            case.history.chunked(STALL_WINDOW * DayPlan().sessions).asSequence().mapIndexed { period, rows ->
                val counts = rows.groupingBy { it.status }.eachCount()
                listOf(case.payer, case.seed, period + 1, rows.size,
                    counts["milestone_or_item"] ?: 0, counts["ranks_only"] ?: 0,
                    counts["rank_affordable_at_end"] ?: 0, counts["app_affordable_at_end"] ?: 0,
                    counts["p_short_at_end"] ?: 0, counts["no_app_or_rank_quote"] ?: 0,
                    longestGap(rows) { it.shopP.signum() == 0 }.size, longestGap(rows) { !it.meaningful }.size,
                    rows.count { it.start.syncApp != null }, rows.count { it.start.syncApp != null && it.shopP.signum() > 0 },
                    rows.count { it.rebuilt },
                    rows.count { it.status == "p_short_at_end" && it.batteryMs * 2 >= it.elapsedMs },
                    rows.count { it.status == "p_short_at_end" && it.endLevel > it.start.level })
            }
        })
    csv(File(directory, "economy-stall-longest.csv"),
        listOf("profile", "seed", "kind", "sessions", "start_day", "end_day", "start_level", "end_level",
            "opening_wallet_p", "closing_wallet_p", "start_rate_p", "end_rate_p", "active_p",
            "battery_wait_ms", "elapsed_ms", "sync_app_at_start", "p_short_sessions", "rank_goal", "rank_price_p",
            "app_goal", "app_price_p"),
        runs.asSequence().flatMap { case ->
            listOf(
                "no_purchase" to longestGap(case.history) { it.shopP.signum() == 0 },
                "no_major_purchase" to longestGap(case.history) { !it.meaningful },
            ).asSequence().map { (kind, rows) ->
                val first = rows.firstOrNull()
                val last = rows.lastOrNull()
                listOf(case.payer, case.seed, kind, rows.size, first?.start?.day, last?.start?.day,
                    first?.start?.level, last?.endLevel, first?.start?.wallet, last?.endWallet,
                    first?.start?.rate, last?.endRate, rows.fold(ZERO) { n, row -> n + row.activeP },
                    rows.sumOf { it.batteryMs }, rows.sumOf { it.elapsedMs }, first?.start?.syncApp,
                    rows.count { it.status == "p_short_at_end" }, last?.quote?.rank?.id, last?.quote?.rank?.price,
                    last?.quote?.app?.id, last?.quote?.app?.price)
            }
        })
}

private data class BatteryStallCase(val payer: Payer, val seed: Long, val day: Int)

fun economyStallBatteryProbe(output: File) {
    require(screenOnly && simLiveRules)
    val cases = listOf(BatteryStallCase(Payer.Free, 1, 36), BatteryStallCase(Payer.Ads, 1, 49),
        BatteryStallCase(Payer.Spend30, 1, 56), BatteryStallCase(Payer.Spend100, 3, 52))
    val engine = Engine(RuleSet.live())
    val rows = cases.parallelStream().map { case ->
        val audit = EconomyStallAudit(engine, case.day)
        playDays(case.seed, case.day + 2, DayPlan(), true, payer = case.payer, audit = audit)
        val day = audit.history.first { it.start.day == case.day && it.status == "p_short_at_end" }
        val stamp = day.start.now
        val s = audit.snapshots.getValue(stamp)
        val app = s.active.minBy { engine.upgradePrice(s, it) }
        val price = engine.upgradePrice(s, app)
        check(price > s.wallet)
        val charged = engine.addEnergy(s, engine.rules.powerBankCells, stamp, allowReserve = true)
        val buy: (GameState) -> GameState = { engine.upgrade(it, app) }
        val regular = replayPurchase(engine, s, stamp, buy = buy)
        val extra = replayPurchase(engine, charged, stamp, buy = buy)
        listOf(case.payer, case.seed, case.day, s.level, app, s.wallet, price, s.energy, charged.energy - s.energy,
            regular.reason, regular.activeMs, regular.elapsedMs, regular.touches,
            extra.reason, extra.activeMs, extra.elapsedMs, extra.touches)
    }.toList()
    csv(output, listOf("profile", "seed", "day", "level", "app", "wallet_p", "goal_price_p", "opening_energy",
        "added_energy", "control_end", "control_active_ms", "control_elapsed_ms", "control_swipes",
        "battery_end", "battery_active_ms", "battery_elapsed_ms", "battery_swipes"), rows.asSequence())
}
