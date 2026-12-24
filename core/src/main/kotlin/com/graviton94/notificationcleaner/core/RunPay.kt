package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** What the swipes of one ranked board did, for the main game's goals and achievements. Its P never leaves the board. */
data class RunTally(val swipes: Int = 0, val bursts: Int = 0, val spam: Int = 0, val crashes: Int = 0, val bestChain: Int = 0, val feverSwipes: Int = 0) {
    fun plus(o: SwipeOutcome) = RunTally(swipes + 1, bursts + o.beats.count { it is Beat.Burst },
        spam + o.beats.count { it is Beat.Swiped && it.row.kind == RowKind.Spam },
        crashes + o.beats.count { it is Beat.Swiped && it.row.alert == Alert.Crash },
        maxOf(bestChain, o.chain), feverSwipes + if (o.fever) 1 else 0)
}

/**
 * Taking part pays, whatever the place: once a day the weekly contest and the daily challenge are each worth some
 * minutes of the player's own measured income, and the contest's other counted runs a fifth of that. A lent deck's earnings are far above a young game's, so nothing earned
 * on the board is handed over, and one payment lifts the game by at most [steps] levels.
 */
object RunPay {
    /** [milliMinutes] of the long average, or [swipes] of the short one when that is more: just after a reset the long one lags far behind. */
    enum class Run(val id: String, val milliMinutes: Int, val swipes: Int, val counted: Int, val again: Int) {
        Contest("contest", 8_000, 30, 3, 200), Daily("daily", 4_000, 15, 2, 0)   // the second daily run already pays a piece
    }
    data class Paid(val state: GameState, val p: BigInteger, val goals: List<Mission>)

    private fun day(s: GameState, now: Long) = maxOf(dayOf(now), s.account.runPayDay)
    private fun ledger(s: GameState, now: Long, map: Map<String, Int>) = if (s.account.runPayDay == day(s, now)) map else emptyMap()

    /** Thousandths of today's payment still open. */
    fun left(s: GameState, run: Run, now: Long): Int = 1_000 - (ledger(s, now, s.account.runPaid)[run.id] ?: 0)

    /** What a full run still pays today, in thousandths: the open part of the payment, then a fifth for each counted run after it. */
    private fun open(s: GameState, run: Run, now: Long): Int = left(s, run, now).takeIf { it > 0 }
        ?: if ((ledger(s, now, s.account.runCount)[run.id] ?: 0) < run.counted) run.again else 0

    /** One level at most, three while climbing back to a level this player already reached. */
    private fun steps(shop: Shop, s: GameState) = maxOf(shop.rules.adLevelCap, minOf(3, s.backup.bestLevel - s.level))

    fun quote(shop: Shop, s: GameState, run: Run, now: Long, permille: Int = open(s, run, now)): BigInteger =
        IncomeRewards.amount(s, run.milliMinutes * permille / 1_000)
            .max(s.swipePace * BigInteger.valueOf(run.swipes.toLong() * permille) / BigInteger.valueOf(1_000)).min(shop.room(s, steps(shop, s)))

    /**
     * Pays for the swipes made, so stopping early or running out of time costs only the rest and the next run fills it up.
     * The first [Run.counted] runs of a day count for goals and achievements; practice cannot farm them. A contest paid in
     * full also completes the day's goals that are reached by swiping.
     */
    fun finish(meta: Meta, shop: Shop, s: GameState, run: Run, tally: RunTally, limit: Int, now: Long): Paid {
        if (tally.swipes == 0) return Paid(s, BigInteger.ZERO, emptyList())
        val runs = ledger(s, now, s.account.runCount)[run.id] ?: 0
        val was = ledger(s, now, s.account.runPaid)
        val rest = left(s, run, now)
        val share = minOf(rest, tally.swipes * 1_000 / limit)
        val p = quote(shop, s, run, now, if (rest > 0) share else open(s, run, now) * minOf(tally.swipes, limit) / limit)
        val spent = if (p.signum() > 0) share else 0   // nothing measured yet (a game just reset): today's payment waits
        var next = shop.grantP(s, p, steps(shop, s))
        if (runs < run.counted) next = meta.ranked(next, tally, now)
        val full = rest > 0 && (was[run.id] ?: 0) + share >= 1_000 && runs < run.counted
        val goals = if (run == Run.Contest && full) meta.fillable(s, now) else emptyList()
        if (run == Run.Contest && full) next = meta.fillToday(next, now)
        val done = next.withAccount {
            it.copy(runPayDay = day(s, now), runPaid = was + (run.id to (was[run.id] ?: 0) + spent),
                runCount = ledger(s, now, s.account.runCount) + (run.id to minOf(runs + 1, run.counted)))
        }
        return Paid(done, p, goals)
    }
}
