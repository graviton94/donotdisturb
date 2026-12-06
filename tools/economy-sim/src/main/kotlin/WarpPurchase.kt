import com.graviton94.notificationcleaner.core.*
import java.io.File

private enum class WarpStage { Opening, AfterSync, LateDeckAtStarFive }

private data class WarpCheckpoint(val state: GameState, val stamp: Long, val app: String)

private class WarpCheckpoints : DailyAudit {
    override val throughDay = 84
    val checkpoints = linkedMapOf<WarpStage, WarpCheckpoint>()
    private var previousDeck = emptyList<String>()

    override fun observe(engine: Engine, state: GameState, now: Long) {
        val stage = when {
            state.appLevels.keys.all { it in Catalog.starter } && state.backup.resets == 0 && state.backup.cloud.syncs == 0 ->
                WarpStage.Opening
            state.backup.cloud.syncs == 1 && state.backup.resets == 0 && previousDeck.isNotEmpty() -> WarpStage.AfterSync
            state.level >= 100 && state.backup.cloud.syncs >= 2 -> WarpStage.LateDeckAtStarFive
            else -> return
        }
        if (stage in checkpoints || state.earnRate.signum() <= 0) return
        val available = Catalog.forRules(engine.rules).filter { it.id !in state.appLevels && engine.unlocked(state, it.id) }
        val target = if (stage == WarpStage.AfterSync) available.filter { it.id in previousDeck }.maxByOrNull { it.tier }
            else available.minByOrNull { engine.appPrice(state, it.id) }
        if (target == null || engine.canBuy(state, target.id)) return
        checkpoints[stage] = WarpCheckpoint(state, now, target.id)
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        if (kind == "sync" && after.backup.cloud.syncs == 1) previousDeck = before.active
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

private data class WarpFinish(val reason: String, val elapsedMs: Long, val activeMs: Long, val touches: Int)
private const val WARP_WINDOW_MS = 15 * 60_000L
private const val WARP_GAP_MS = 4 * 3_600_000L
private const val WARP_WINDOWS = 3

private fun replayPurchase(
    engine: Engine, initial: GameState, stamp: Long, buy: (GameState) -> GameState,
): WarpFinish {
    val meta = Meta(engine)
    var s = initial
    var t = stamp
    var activeMs = 0L
    var touches = 0
    fun finish(reason: String) = WarpFinish(reason, t - stamp, activeMs, touches)
    fun purchased(): Boolean {
        val bought = buy(s)
        if (bought === s) return false
        check(bought.wallet < s.wallet)
        return true
    }
    if (purchased()) return finish("purchase")

    // Reserve P for one named app in both branches with the same input and break schedule.
    repeat(WARP_WINDOWS) {
        val end = t + WARP_WINDOW_MS
        val controls = SessionControls(t, end)
        while (t < end) {
            val waitForEnergy = if (engine.canSwipe(s, t) || s.feverGaugeBp >= 10_000) t else maxOf(s.nextChargeAt, t + 1)
            val move = controls.next(t, 3_000L, waitForEnergy)
            val next = move ?: end
            activeMs += next - t
            t = next
            if (move == null) break
            s = engine.startFever(engine.tick(s, t), t)
            val target = s.rows.firstOrNull { row -> row.kind == RowKind.Call }?.id ?: engine.bestTarget(s, t)
            val swipe = target?.let { id -> engine.swipe(s, id, t) }
            controls.dispatched(t, swipe)
            if (swipe != null) {
                touches++
                s = meta.record(swipe.state, swipe, t)
                if (purchased()) return finish("purchase")
            }
        }
        if (engine.syncWall(s, t)) return finish("sync_due")
        if (engine.resetCadenceReady(s) && engine.backupFilesExact(s).signum() > 0) return finish("reset_due")
        if (it < WARP_WINDOWS - 1) {
            val returnAt = stamp + (it + 1) * WARP_GAP_MS
            s = engine.settleOfflineWithBonus(s, returnAt - t, returnAt).state
            t = returnAt
            if (purchased()) return finish("purchase")
        }
    }
    return finish("window_end")
}

fun warpPurchaseAudit(output: File, seeds: Int) {
    require(screenOnly && simLiveRules && System.getenv().keys.none {
        it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES")
    })
    require(seeds > 0)
    val engine = Engine(RuleSet.live())
    val shop = Shop(engine)
    val rows = Payer.entries.flatMap { payer -> (1L..seeds.toLong()).map { payer to it } }
        .parallelStream().map { (payer, seed) ->
            val audit = WarpCheckpoints()
            playDays(seed, audit.throughDay, DayPlan(), true, payer = payer, audit = audit)
            WarpStage.entries.map { stage ->
                val checkpoint = audit.checkpoints[stage]
                if (checkpoint == null) listOf(payer, seed, stage, "missing") + List(20) { null }
                else {
                    val source = checkpoint.state
                    val stars = if (stage == WarpStage.LateDeckAtStarFive)
                        source.withAccount { a -> a.copy(premium = a.premium + source.active.associateWith { engine.rules.premiumMaxStars }) }
                    else source
                    val s = engine.tick(stars, checkpoint.stamp)
                    val price = engine.appPrice(s, checkpoint.app)
                    val baseP = IncomeRewards.amount(s, engine.rules.warpMinutes * engine.rules.passiveYieldPermille)
                    // The app shop spends tickets first. Do not report a ticket as an 80-data purchase.
                    val ticket = (s.account.tickets[CreditItem.Warp] ?: 0) > 0
                    val paid = shop.useTicket(s, CreditItem.Warp, checkpoint.stamp) ?: shop.buyItem(s, CreditItem.Warp, checkpoint.stamp)
                    val credited = paid?.let { it.wallet - s.wallet }
                    val buy: (GameState) -> GameState = { engine.buy(it, checkpoint.app, equip = true) }
                    val baseline = replayPurchase(engine, s, checkpoint.stamp, buy)
                    val result = paid?.let { replayPurchase(engine, it, checkpoint.stamp, buy) }
                    val mode = if (paid == null) "unavailable" else if (ticket) "ticket" else "data"
                    listOf(payer, seed, stage, mode, checkpoint.app, checkpoint.stamp, s.level, s.backup.cloud.syncs,
                        s.wallet, price, s.account.credits, s.earnRate, baseP, credited, credited?.let { baseP - it },
                        paid?.let { s.account.credits - it.account.credits },
                        baseline.reason, baseline.elapsedMs, baseline.activeMs, baseline.touches,
                        result?.reason, result?.elapsedMs, result?.activeMs, result?.touches)
                }
            }
        }.toList()
    csv(output, listOf("profile", "seed", "stage", "warp", "app", "timestamp_ms", "level", "syncs",
        "wallet_p", "goal_price_p", "data_before", "earn_rate_p", "quote_p", "paid_p", "capped_p", "data_spent",
        "control_end", "control_elapsed_ms", "control_active_ms", "control_swipes",
        "warp_end", "warp_elapsed_ms", "warp_active_ms", "warp_swipes"), rows.asSequence().flatten())
}

/** A purchase-price-only prototype using the normal upgrade operation for the ranks. */
fun upgradeQuotePurchaseAudit(output: File, seeds: Int) {
    require(screenOnly && simLiveRules && System.getenv().keys.none {
        it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES")
    })
    require(seeds > 0)
    val engine = Engine(RuleSet.live())
    val cost = 45L
    val rows = Payer.entries.flatMap { payer -> (1L..seeds.toLong()).map { payer to it } }
        .parallelStream().map { (payer, seed) ->
            val audit = WarpCheckpoints()
            playDays(seed, audit.throughDay, DayPlan(), true, payer = payer, audit = audit)
            listOf(WarpStage.AfterSync, WarpStage.LateDeckAtStarFive).map stageResult@ { stage ->
                val point = audit.checkpoints[stage]
                if (point == null) return@stageResult listOf(payer, seed, stage, "missing") + List(12) { null }
                val s = engine.tick(point.state, point.stamp)
                val app = engine.bestApp(s)
                val rank = s.appLevels.getValue(app)
                val steps = minOf(5, (engine.rules.nextAppMilestone(rank, Catalog.app(app)) ?: Int.MAX_VALUE) - rank)
                val quote = engine.upgradeCost(s, app, steps)
                val rebate = quote / 10.toBigInteger()
                val status = when {
                    steps <= 0 || s.wallet >= quote -> "already_affordable"
                    s.account.credits < cost -> "unavailable"
                    else -> "tested"
                }
                val purchase: (GameState, Boolean) -> GameState = { state, discounted ->
                    val price = engine.upgradeCost(state, app, steps)
                    val saved = if (discounted) price / 10.toBigInteger() else java.math.BigInteger.ZERO
                    if (state.wallet < price - saved) state else {
                        // This rebate is confined to the simulated shop transaction and never enters run P.
                        val (bought, count) = engine.upgradeMany(state.copy(wallet = state.wallet + saved), app, steps)
                        check(count == steps && bought.wallet == state.wallet - price + saved)
                        if (discounted) bought.withAccount { a ->
                            a.copy(credits = a.credits - cost, creditsSpent = a.creditsSpent + cost)
                        } else bought
                    }
                }
                val before = if (status == "tested") replayPurchase(engine, s, point.stamp) { purchase(it, false) } else null
                val after = if (status == "tested") replayPurchase(engine, s, point.stamp) { purchase(it, true) } else null
                listOf(payer, seed, stage, status, app, rank, steps, s.wallet, quote, rebate,
                    before?.reason, before?.activeMs, before?.elapsedMs, after?.reason, after?.activeMs, after?.elapsedMs)
            }
        }.toList()
    csv(output, listOf("profile", "seed", "stage", "quote_status", "app", "starting_rank", "steps", "wallet_p",
        "quoted_p", "rebate_p", "control_end", "control_active_ms", "control_elapsed_ms",
        "discount_end", "discount_active_ms", "discount_elapsed_ms"), rows.asSequence().flatten())
}
