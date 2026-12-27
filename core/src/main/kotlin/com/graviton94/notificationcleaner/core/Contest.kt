package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import java.math.BigInteger

/** The week's scoring theme. Plain bursts always count, so no theme can be won by one trick alone. */
enum class ContestTheme(val id: String) {
    Deck("deck"), Spam("spam"), Fever("fever");

    /** What one swipe earns, by where it came from. */
    fun parts(o: SwipeOutcome): Map<String, Int> {
        val bursts = o.burstCount
        return buildMap {
            put("burst", bursts * 10)
            when (this@ContestTheme) {
                // The nth burst of a chain is worth n times 10, so one long chain beats many short ones.
                Deck -> put("chain", o.beats.sumOf { if (it is Beat.Burst) (it.chain - 1) * 10 else 0 })
                Spam -> if (o.spamSwiped) put("spam", bursts * 20)
                Fever -> if (o.fever) put("fever", bursts * 10)
            }
        }.filterValues { it > 0 }
    }

    companion object {
        /** Every other week lends a deck; the player's own deck meets spam and fever in between. */
        private val turns = listOf(Deck, Spam, Deck, Fever)
        fun of(week: Long) = turns[Math.floorMod(week + 3, turns.size.toLong()).toInt()]
    }
}

/**
 * A finished deck lent to everyone for a week: five apps that work together, all at five stars, on the very same board.
 * It shows what a deck is for before its apps are bought. [tricks]: the apps that make the chains, named on the screen.
 * Compared by `economy-sim lent-decks` (docs/balance/lent-decks.md).
 */
enum class LentDeck(val id: String, val apps: List<String>, val tricks: List<String>) {
    Guard("guard", listOf("flash", "phone", "secret", "meet", "sms"), listOf("flash", "secret")),
    Pair("pair", listOf("match", "line", "chat", "reddit", "why"), listOf("match")),
    Map("map", listOf("maps", "ctaxi", "grab", "ride", "travel"), listOf("maps", "ctaxi")),
    Clock("clock", listOf("alarm", "memo", "sms", "contacts", "camera"), listOf("alarm", "camera")),
    Copy("copy", listOf("dance", "camera", "gallery", "beat", "ott"), listOf("dance", "camera"));

    companion object {
        fun of(week: Long): LentDeck? = if (ContestTheme.of(week) != ContestTheme.Deck) null
            else entries[Math.floorMod(Math.floorDiv(week + 3, 2L), entries.size.toLong()).toInt()]
    }
}

/** A run of the weekly contest. A fever start is recorded as row 0; [build] is the player's growth at the start. */
@Serializable
data class ContestRun(val week: Long, val moves: List<RankMove>, val build: String)

/**
 * Weekly contest against other players, decided by growth. On a deck week everyone swipes the same lent deck ([LentDeck]),
 * on the others their own deck and upgrades. A run opens at
 * the points that growth is worth and adds what 30 swipes under the week's theme earn. The whole deck counts as growth,
 * but every board holds [KINDS] apps: on fewer kinds more rows match, and a small deck alone would win. A second list, the record
 * board, ranks [Play.gained] alone: the points won by swiping, best run of the week, everyone together, no reward.
 */
object Contest {
    const val SWIPES = 30
    /** One short sitting: ten seconds a swipe. The clock is on the board from the start. */
    const val RUN_MS = 300_000L
    /** Ranked entries of both weekly ladders close this long before the week ends (functions/weekly_rank.py RANK_CLOSE_MS): the last places are counted, nobody can jump in at the bell. Practice stays open. */
    const val CLOSE_MS = 3_600_000L
    const val MAX_POINTS = ChallengeRule.MAX_WEEKLY_POINTS
    const val FEVER_ROW = 0L
    /** The spam week needs spam to turn around: one every 4 swipes instead of 11, and two rows from the start. */
    private const val SPAM_EVERY = 4
    private const val SPAM_START = 2
    /** The fever week refills by bursting, so a run lights it several times: 2x is worth aiming, not a one-off. */
    private const val FEVER_BURST_BP = 800

    /** Monday 00:00 UTC, the same boundary as the ranked league. */
    fun week(now: Long): Long = Math.floorDiv(dayOf(now) + 3, 7)
    fun start(week: Long): Long = (week * 7 - 3) * DAY_MS

    /** Apps on every contest board, whatever the size of the deck. */
    const val KINDS = 5

    /** The apps [build] plays with: its deck's strongest, then its strongest stored ones, then the next of the catalog at level 1. */
    fun kinds(build: GameState): List<String> {
        val e = RankedBuild.engine()
        fun best(ids: Collection<String>) = ids.sortedByDescending { e.earn(build, it, BigInteger.TWO, 0, EarnCtx(direct = true)) }
        if (build.active.size == KINDS) return build.active
        if (build.active.size > KINDS) return best(build.active).take(KINDS).toSet().let { five -> build.active.filter { it in five } }
        val next = Catalog.forRules(e.rules).filter { it.id !in build.appLevels }.sortedBy { it.unlockLevel }.map { it.id }
        return build.active + (best(build.appLevels.keys - build.active.toSet()) + next).take(KINDS - build.active.size)
    }

    private fun seated(build: GameState) = kinds(build).let { five ->
        build.copy(active = five, appLevels = build.appLevels + five.filter { it !in build.appLevels }.associateWith { 1 })
    }

    private fun engine(week: Long) = RankedBuild.engine(if (ContestTheme.of(week) == ContestTheme.Spam) SPAM_EVERY else 0, KINDS)

    private const val LENT_LEVEL = 130
    /** The lent deck on nobody's game: the same levels, stars and nothing else, so the swiped points compare skill alone. */
    fun lent(deck: LentDeck): GameState = GameState(rulesVersion = RankedBuild.engine().rules.version, rows = listOf(Row(1, RowKind.App, deck.apps.first())),
        rng = 0, nextId = 2, energy = 1, level = LENT_LEVEL, active = deck.apps, appLevels = deck.apps.associateWith { 100 },
        backup = Backup(cloud = Cloud(account = Account(premium = deck.apps.associateWith { 5 }))))

    /** [practice] 0 is the week's own board. Anything else deals other rows, so practice cannot be used to learn the ranked one by heart. */
    fun board(week: Long, build: GameState, practice: Long = 0): GameState {
        val theme = ContestTheme.of(week)
        return RankedBuild.board(engine(week), LentDeck.of(week)?.let(::lent) ?: seated(build), start(week), 0x5EED7000L + week + practice * 1_000_003L,
            spamRows = if (theme == ContestTheme.Spam) SPAM_START else 0, fever = theme == ContestTheme.Fever)
    }

    class Play(val week: Long, build: GameState, practice: Long = 0) : RankedPlay(engine(week), build, board(week, build, practice),
        start(week), SWIPES, RUN_MS, hasFever = true) {
        val isPractice = practice != 0L
        val theme = ContestTheme.of(week)
        /** Points earned by swiping, by source: how often it paid and how much. */
        val parts = linkedMapOf<String, Pair<Int, Int>>()
        /** The run's entry on the record board: what the swipes earned, without the growth points. */
        val gained get() = parts.values.sumOf { it.second }
        override val points get() = (power + gained).coerceAtMost(MAX_POINTS)
        override fun gauge(o: SwipeOutcome) = super.gauge(o).let {
            if (theme == ContestTheme.Fever && !o.fever) (it + FEVER_BURST_BP * o.burstCount).coerceAtMost(10_000) else it
        }
        override fun score(o: SwipeOutcome) {
            theme.parts(o).forEach { (id, n) ->
                val was = parts[id] ?: (0 to 0)
                parts[id] = (was.first + if (id == "burst") o.burstCount else 1) to (was.second + n)
            }
        }
    }

    fun replay(run: ContestRun): Int = verify(run).points

    fun verify(run: ContestRun): RankReplayResult {
        require(run.week in 0..100_000)
        val play = Play(run.week, RankedBuild.decode(run.build))
        return RankReplayResult(play.replay(run.moves), MAX_POINTS, SWIPES, RankLeague.of(play.power), RankedBuild.face(play.build), play.gained, play.power)
    }
}
