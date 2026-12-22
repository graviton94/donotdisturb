package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** The week's scoring theme. Plain bursts always count, so no theme can be won by one trick alone. */
enum class ContestTheme(val id: String) {
    Plan("plan"), Spam("spam"), Fever("fever");

    fun points(o: SwipeOutcome): Int {
        val bursts = o.burstCount
        return bursts * 10 + when (this) {
            Plan -> (if (o.planBonusPermille > 0) 50 else 0) + (if (o.forecastHit) 5 else 0)
            Spam -> if (o.spamSwiped) bursts * 20 else 0
            Fever -> if (o.fever) bursts * 10 else 0
        }
    }

    companion object {
        fun of(week: Long) = entries[Math.floorMod(week, entries.size.toLong()).toInt()]
    }
}

/** A run of the weekly contest. A fever start is recorded as row 0. */
@Serializable
data class ContestRun(val week: Long, val moves: List<RankMove>)

/**
 * Weekly contest against other players: everyone gets the same deck, levels, rows and random order for a UTC week.
 * Nothing owned or bought enters the board. The run lives on its own clock (week start + elapsed), so the server
 * replays the moves and gets the same score.
 */
object Contest {
    const val SWIPES = 30
    const val RUN_MS = 300_000L
    const val MAX_POINTS = 100_000
    const val FEVER_ROW = 0L
    private const val START_SWIPES = 100

    /** Monday 00:00 UTC, the same boundary as the ranked league. */
    fun week(now: Long): Long = Math.floorDiv(dayOf(now) + 3, 7)
    fun start(week: Long): Long = (week * 7 - 3) * DAY_MS

    private val plain = Engine(RuleSet.play().copy(firstRunFreeSwipes = 0))
    /** The spam week needs spam to turn around: one every 4 swipes instead of 11, and two rows from the start. */
    private val spammy = Engine(RuleSet.play().copy(firstRunFreeSwipes = 0, spamEverySwipes = 4))
    private const val SPAM_START = 2

    fun engine(week: Long): Engine = if (ContestTheme.of(week) == ContestTheme.Spam) spammy else plain

    fun deck(week: Long): List<String> {
        val pool = Catalog.apps.filter { it.tier in 3..8 }
        val rng = Rng(0x3EE4000L + week)
        return List(200) { pool[rng.next(pool.size)].id }.distinct().take(6)
    }

    fun board(week: Long): GameState {
        val at = start(week)
        val engine = engine(week)
        val spam = if (ContestTheme.of(week) == ContestTheme.Spam) (1..SPAM_START).map { it * engine.rules.baseRows / (SPAM_START + 1) } else emptyList()
        val deck = deck(week)
        val rng = Rng(0x7B0A2D00L + week)
        val rows = List(engine.rules.baseRows) { i ->
            val row = Row(i + 1L, RowKind.App, deck[rng.next(deck.size)], count = 1 + rng.next(2), threshold = engine.rules.threshold)
            if (i in spam) Row(row.id, RowKind.Spam, copyAt = START_SWIPES + 1 + engine.rules.spamCopyAfterSwipes) else row
        }
        val g = engine.newGame(at, 0x5EED7000L + week)
        return engine.restoreBoard(g.copy(level = 40, appLevels = deck.associateWith { 30 }, active = deck, rows = rows,
            nextId = rows.size + 1L, energy = engine.energyCap(), freeSwipes = 10 * SWIPES, swipes = START_SWIPES,
            feverGaugeBp = if (ContestTheme.of(week) == ContestTheme.Fever) 10_000 else 0))
    }

    fun replay(run: ContestRun): Int {
        require(run.week in 0..100_000)
        val theme = ContestTheme.of(run.week)
        val at = start(run.week)
        val engine = engine(run.week)
        var s = board(run.week)
        var last = -1L
        var points = 0
        var swipes = 0
        for ((id, ms) in run.moves) {
            require(ms in 0 until RUN_MS && ms >= last)
            last = ms
            if (id == FEVER_ROW) {
                val next = engine.startFever(s, at + ms)
                require(next !== s)
                s = next
                continue
            }
            require(++swipes <= SWIPES)
            val o = requireNotNull(engine.swipe(s, id, at + ms))
            s = o.state
            points += theme.points(o)
        }
        require(swipes > 0)
        return points.coerceAtMost(MAX_POINTS)
    }
}
