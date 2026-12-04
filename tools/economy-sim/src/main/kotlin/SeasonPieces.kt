import com.graviton94.notificationcleaner.core.Account
import com.graviton94.notificationcleaner.core.CollectionRewards
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Shop
import com.graviton94.notificationcleaner.core.Stat
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.WeeklyTier
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.withAccount
import java.io.File

private class SeasonPiecesAudit(private val payer: Payer, private val seed: Int, engine: Engine) : DailyAudit {
    private val shop = Shop(engine)
    private var collection = Account()
    private var challenges = 0
    private var weekly = 0
    private var entered = false
    val rows = mutableListOf<List<Any?>>()
    override val throughDay = 0

    override fun endDay(day: Int, state: GameState) {
        // Isolated copies keep projected claims from changing the main benchmark's decisions.
        var book = state.withAccount { it.copy(pieces = collection.pieces, claimedBook = collection.claimedBook) }
        for (at in CollectionRewards.milestones.keys) book = CollectionRewards.claimBook(book, at, shop) ?: book
        collection = book.account
        val weekday = (day - 1) % 7 + 1
        if (weekday == 1) {
            if (entered) weekly += WeeklyTier.Participant.pieces
            entered = false
        }
        if (weekday <= 5 && maxOf(state.level, state.backup.bestLevel) >= 11) {
            challenges++
            entered = true
        }
        // L1 gives one piece per accepted attempt. The opening fixture assumes all eleven are claimed after 33 swipes.
        val opening = if ((state.account.stats[Stat.Swipes.name] ?: 0L) >= 33) 11 else 0
        val total = state.account.pieces + collection.pieces + challenges + weekly + opening
        rows += listOf(payer.name, seed, day, state.account.pieces, collection.pieces, challenges, weekly, opening, total)
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
}

fun seasonPieces(out: File, seeds: Int, days: Int) {
    require(simLiveRules && screenOnly && !claimBookRewards && seeds > 0 && days > 0)
    val cases = Payer.entries.flatMap { payer -> (1..seeds).map { payer to it } }
    val results = cases.parallelStream().map { (payer, seed) ->
        val audit = SeasonPiecesAudit(payer, seed, Engine(simRules()))
        playDays(seed.toLong(), days, DayPlan(), resets = true, payer = payer, audit = audit)
        audit.rows
    }.toList()
    csv(out, listOf("profile", "seed", "day", "main", "book", "challenge", "weekly", "opening", "total"),
        results.asSequence().flatten())
}
