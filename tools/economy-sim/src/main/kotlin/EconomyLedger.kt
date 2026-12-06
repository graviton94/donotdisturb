import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger
import java.math.BigInteger.ZERO

private class CurrencyTrace : DailyAudit {
    override val throughDay = 84
    var withheld = ZERO
    var released = ZERO
    var paidStars = 0
    var starCost = 0L
    var purchases = ZERO
    var fileSpend = ZERO
    var gbSpend = ZERO
    var fileIssue = ZERO
    var gbIssue = ZERO
    var fileBurn = ZERO
    var seedMoney = ZERO
    var walletBurn = ZERO
    var runBurn = ZERO
    var voucherUse = 0
    val ticketsUsed = mutableMapOf<CreditItem, Int>()
    var batterySpent = 0
    var batteryResetBurn = 0
    var batteryRefilled = 0
    private var previousEnergy = 0
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        // Tick/offline, ticket and ad grants can all precede a swipe. Count actual cells only.
        withheld += outcome.reserveAdded
        released += outcome.reserveReleased
        batteryRefilled += before.energy - previousEnergy
        val spent = if (!outcome.fever && !engine.guideSwipe(before) && before.freeSwipes == 0) 1 else 0
        batterySpent += spent
        batteryRefilled += outcome.state.energy - before.energy + spent
        previousEnergy = outcome.state.energy
    }
    fun start(s: GameState) { previousEnergy = s.energy }
    override fun endDay(day: Int, state: GameState) {
        batteryRefilled += state.energy - previousEnergy
        previousEnergy = state.energy
    }
    override fun shopSpend(before: GameState, after: GameState) {
        purchases += before.wallet - after.wallet
        fileSpend += before.backup.filesExact - after.backup.filesExact
        gbSpend += before.backup.cloud.gbExact - after.backup.cloud.gbExact
    }
    override fun ticketUsed(item: CreditItem) { ticketsUsed.merge(item, 1, Int::plus) }
    override fun starBought(cost: Long) { paidStars++; starCost += cost }
    override fun voucherUsed() { voucherUse++ }
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        walletBurn += before.wallet
        runBurn += before.runEarned
        seedMoney += after.wallet
        batteryRefilled += before.energy - previousEnergy + after.energy
        batteryResetBurn += before.energy
        previousEnergy = after.energy
        if (kind == "sync") {
            fileBurn += before.backup.filesExact
            gbIssue += after.backup.cloud.gbExact - before.backup.cloud.gbExact
        } else fileIssue += after.backup.lifetimeExact - before.backup.lifetimeExact
    }
    lateinit var finalState: GameState
    override fun dayEconomy(day: Int, state: GameState, timeline: Timeline) { finalState = state }
}

private data class AccountLedger(val balances: List<String>, val summary: String)

fun economyLedger(directory: File) {
    require(simLiveRules && screenOnly)
    val overrides = System.getenv().keys.filter { it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES") }
    require(overrides.isEmpty()) { "Use the reference environment. Extra switches: $overrides" }
    val rules = RuleSet.live()
    val rows = Payer.entries.flatMap { payer -> (1L..8).map { payer to it } }.parallelStream().map { (payer, seed) ->
        val trace = CurrencyTrace()
        val initial = Engine(rules).newGame(1_000_000L, seed)
        trace.start(initial)
        val t = playDays(seed, 84, DayPlan(), true, payer = payer, audit = trace)
        val s = trace.finalState
        val a = s.account
        val issued = t.offlineP + t.activeP
        val prefix = listOf(payer.name, seed.toString())
        val balances = buildList {
            fun row(asset: String, start: BigInteger, gains: BigInteger, spend: BigInteger, burn: BigInteger, end: BigInteger) {
                check(start + gains - spend - burn == end) { "$prefix $asset $start + $gains - $spend - $burn != $end" }
                add((prefix + listOf(asset, start, gains, spend, burn, end)).joinToString(","))
            }
            fun small(asset: String, start: Int, gains: Int, spend: Int, burn: Int, end: Int) =
                row(asset, start.toBigInteger(), gains.toBigInteger(), spend.toBigInteger(), burn.toBigInteger(), end.toBigInteger())
            row("wallet_p", initial.wallet, issued + trace.seedMoney, trace.purchases, trace.walletBurn, s.wallet)
            row("run_p", initial.runEarned, issued + trace.withheld - trace.released, ZERO, trace.runBurn, s.runEarned)
            row("files", ZERO, trace.fileIssue, trace.fileSpend, trace.fileBurn, s.backup.filesExact)
            row("gb", ZERO, trace.gbIssue, trace.gbSpend, ZERO, s.backup.cloud.gbExact)
            row("data", ZERO, (a.creditsFree + a.creditsBought).toBigInteger(), a.creditsSpent.toBigInteger(), ZERO, a.credits.toBigInteger())
            row("reserve_p", ZERO, trace.withheld, trace.released, ZERO, a.growthReserve)
            small("stars", 0, trace.paidStars + trace.voucherUse, 0, 0, a.premium.values.sum())
            small("battery", initial.energy, trace.batteryRefilled, trace.batterySpent, trace.batteryResetBurn, s.energy)
            val board = (0 until 84).map { rules.attendanceBoard[it % rules.attendanceBoard.size] }
            val book = a.claimedBook.map { CollectionRewards.milestones.getValue(it) }
            // Attendance grants the streak title itself, bypassing the first-rank piece grant.
            val firstRanks = Achievement.entries.filter { it != Achievement.Streak30 && it.title in a.titles }.sumOf { it.pieces }
            val higherRanks = a.achievementRanks.values.sumOf { (it - 1).coerceIn(0, 3) }
            small("pieces", 0, firstRanks + higherRanks + book.sumOf { it.pieces } + a.openingRewardsClaimed, 0, 0, a.pieces)
            small("voucher", 0, board.sumOf { it.starVouchers } + book.sumOf { it.vouchers }, trace.voucherUse, 0, a.starVouchers)
            for (item in CreditItem.entries) small("ticket_${item.name}", 0, board.sumOf { it.tickets[item] ?: 0 },
                trace.ticketsUsed[item] ?: 0, 0, a.tickets[item] ?: 0)
        }
        val summary = listOf(payer, seed, t.tierDay[5], t.tierDay[6], t.lastAppDay ?: "",
            t.activeP, t.offlineP, trace.seedMoney, a.creditsFree, a.creditsBought, trace.starCost, trace.paidStars,
            trace.voucherUse, t.resetDays.size, t.syncDays.size).joinToString(",")
        AccountLedger(balances, summary)
    }.toList()
    directory.mkdirs()
    File(directory, "economy-ledger-84d.csv").writeText(
        "profile,seed,asset,opening,issued,spent,reset_burn,closing\n" +
            rows.flatMap { it.balances }.joinToString("\n", postfix = "\n"))
    File(directory, "economy-accounts-84d.csv").writeText(
        "profile,seed,tier5_day,tier6_day,last_app_day,active_wallet_p,offline_p,start_funds_p,free_data,paid_data,star_data_spent,data_stars,voucher_stars,resets,syncs\n" +
            rows.joinToString("\n", postfix = "\n") { it.summary })
}
