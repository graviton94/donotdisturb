package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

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

/** A run of the weekly contest. A fever start is recorded as row 0; [build] is the player's growth at the start. */
@Serializable
data class ContestRun(val week: Long, val moves: List<RankMove>, val build: String, val edition: Int = 0)

/**
 * Weekly contest against other players, decided by growth: everyone plays their own deck and upgrades. A run opens at
 * the points that growth is worth and adds what 30 swipes under the week's theme earn.
 */
object Contest {
    const val SWIPES = 30
    const val RUN_MS = 300_000L
    const val MAX_POINTS = ChallengeRule.MAX_WEEKLY_POINTS
    const val FEVER_ROW = 0L
    /** The spam week needs spam to turn around: one every 4 swipes instead of 11, and two rows from the start. */
    private const val SPAM_EVERY = 4
    private const val SPAM_START = 2

    /** Monday 00:00 UTC, the same boundary as the ranked league. */
    fun week(now: Long): Long = Math.floorDiv(dayOf(now) + 3, 7)
    fun start(week: Long): Long = (week * 7 - 3) * DAY_MS

    private fun engine(week: Long, edition: Int) =
        RankedBuild.engine(edition, if (ContestTheme.of(week) == ContestTheme.Spam) SPAM_EVERY else 0)

    fun board(week: Long, build: GameState, edition: Int = 0): GameState {
        val theme = ContestTheme.of(week)
        return RankedBuild.board(engine(week, edition), build, start(week), 0x5EED7000L + week,
            spamRows = if (theme == ContestTheme.Spam) SPAM_START else 0, fever = theme == ContestTheme.Fever)
    }

    class Play(val week: Long, build: GameState, edition: Int) : RankedPlay(engine(week, edition), build, board(week, build, edition),
        start(week), SWIPES, RUN_MS, hasFever = true) {
        val theme = ContestTheme.of(week)
        var gained = 0
            private set
        override val points get() = (power + gained).coerceAtMost(MAX_POINTS)
        override fun score(o: SwipeOutcome) { gained += theme.points(o) }
    }

    fun replay(run: ContestRun): Int = verify(run).points

    fun verify(run: ContestRun): RankReplayResult {
        require(run.week in 0..100_000)
        val play = Play(run.week, RankedBuild.decode(run.build), run.edition)
        return RankReplayResult(play.replay(run.moves), MAX_POINTS, SWIPES, RankLeague.of(play.power), RankedBuild.face(play.build))
    }
}
