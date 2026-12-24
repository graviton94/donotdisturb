import com.graviton94.notificationcleaner.core.Contest
import com.graviton94.notificationcleaner.core.ContestTheme
import com.graviton94.notificationcleaner.core.EarnCtx
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RankedBuild
import com.graviton94.notificationcleaner.core.burstCount
import com.graviton94.notificationcleaner.core.contestPlanMove
import com.graviton94.notificationcleaner.core.playHint
import java.io.File
import java.math.BigInteger

/**
 * What decides the points won by swiping (the contest's record board): the same growth on decks of different sizes, on
 * every weekly theme, played by the game's own hint. [builds] is builds.tsv of league-power; a week stands for a seed.
 * "own" is the deck the account really plays; other sizes keep its strongest apps or add the next best owned ones.
 * Day 0 is a game just begun. [pace]: milliseconds a swipe for a player who never waits, 0 = looks, then lets it play out.
 */
fun contestFairness(builds: File, out: File, weeks: Int, days: Set<Int>, sizes: List<Int>, pace: Int) {
    val ranked = RankedBuild.engine()
    val planner = System.getenv("SIM_PLANNER") == "1"   // someone who sets up a two-move join whenever one is there
    data class Case(val payer: String, val seed: String, val day: Int, val build: GameState, val size: String, val legal: Boolean)
    val fresh = listOf("New", "0", "0", RankedBuild.encode(RankedBuild.of(ranked.newGame(1_000_000, 1))))
    val cases = (listOf(fresh) + builds.readLines().map { it.split("\t", limit = 4) }).filter { it[2].toInt() in days }.flatMap { (payer, seed, day, text) ->
        val build = RankedBuild.decode(text)
        val pay = { s: GameState, id: String -> ranked.earn(s, id, BigInteger.TWO, 0, EarnCtx(direct = true)) }
        val inDeck = build.active.sortedByDescending { pay(build, it) }
        val stored = (build.appLevels.keys - build.active.toSet()).sortedByDescending { pay(build, it) }
        // A board with more kinds than the account owns: the next apps of the catalog at level 1.
        val next = Catalog.forRules(ranked.rules).filter { it.id !in build.appLevels }.sortedBy { it.unlockLevel }.map { it.id }
        listOf(Case(payer, seed, day.toInt(), build, "own", true)) + sizes.map { n ->
            val deck = (inDeck + stored + next).take(n)
            val sized = build.copy(active = deck, appLevels = build.appLevels + deck.filter { it !in build.appLevels }.associateWith { 1 })
            Case(payer, seed, day.toInt(), sized, "$n", deck.all { it in build.appLevels } && ranked.canSetDeck(build, deck))
        }
    }
    val first = 2_961L   // a plan week
    check(ContestTheme.of(first) == ContestTheme.Plan)
    val rows = cases.parallelStream().map { case ->
        (first until first + weeks * 3).map { week ->
            val play = Contest.Play(week, case.build)
            var ms = 0L
            while (play.swipes < play.swipeLimit) {
                ms += if (pace > 0) pace else 1_200   // look and choose
                // The button is only on the screen in the fever week.
                if (play.theme == ContestTheme.Fever) play.fever(ms)
                val now = play.engine.tick(play.state, play.at(ms))
                val id = (if (planner) play.engine.contestPlanMove(now, play.at(ms)) else null) ?: checkNotNull(play.engine.playHint(now, play.at(ms)).id)
                val bursts = checkNotNull(play.swipe(id, ms)).burstCount
                if (pace == 0) ms += if (bursts == 0) 500 else minOf(6_000, 1_500 + 500 * bursts)   // the board is locked while it plays out
            }
            listOf(case.payer, case.seed, case.day, case.build.level, play.power, case.size, case.build.active.size, case.legal, play.theme.id, week, play.gained) +
                listOf("burst", "plan", "forecast", "spam", "fever").map { play.parts[it]?.second ?: 0 }
        }
    }.toList()
    csv(out, listOf("profile", "seed", "day", "level", "power", "size", "apps", "legal", "theme", "week", "gained", "burst", "plan", "forecast", "spam", "fever"),
        rows.asSequence().flatten())
}
