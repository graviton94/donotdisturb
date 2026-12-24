import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Contest
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RankedBuild
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.playHint
import java.io.File

/** Which five apps make a good deck to lend: chains, by someone who swipes at random, follows the hint, or finds the best swipe. */
fun lentDeckStudy(decks: File, seeds: Int) {
    val e = RankedBuild.engine(0, Contest.KINDS)
    val base = RankedBuild.of(e.newGame(1_000_000, 1))
    println("deck,player,points,plain,bursts,best_chain,swipes_of_2,swipes_of_3,swipes_of_5")
    decks.readLines().filter { it.isNotBlank() }.parallelStream().map { line ->
        val apps = line.trim().split(' ')
        val build = base.copy(level = 130, active = apps, appLevels = apps.associateWith { 100 },
            backup = base.backup.copy(cloud = base.backup.cloud.copy(account = base.backup.cloud.account.copy(premium = apps.associateWith { 5 }))))
        fun ladder(o: SwipeOutcome) = o.beats.filterIsInstance<Beat.Burst>().sumOf { it.chain * 10 }
        listOf("random", "hint", "best").map { who ->
            var pts = 0; var plain = 0; var bursts = 0; var top = 0; var two = 0; var three = 0; var five = 0
            for (seed in 1L..seeds) {
                var s: GameState = RankedBuild.board(e, build, 0, seed * 977); var ms = 0L; val rng = java.util.Random(seed)
                repeat(Contest.SWIPES) {
                    ms += 2_000
                    val now = e.tick(s, ms)
                    val id = when (who) {
                        "random" -> now.rows[rng.nextInt(now.rows.size)].id
                        "hint" -> checkNotNull(e.playHint(now, ms).id)
                        else -> now.rows.maxByOrNull { r -> e.swipe(now, r.id, ms)?.let(::ladder) ?: -1 }!!.id
                    }
                    val o = checkNotNull(e.swipe(now, id, ms)); val b = o.beats.filterIsInstance<Beat.Burst>()
                    pts += ladder(o); plain += b.size * 10; bursts += b.size; top = maxOf(top, b.maxOfOrNull { it.chain } ?: 0)
                    if (b.size >= 2) two++; if (b.size >= 3) three++; if (b.size >= 5) five++
                    s = o.state.copy(level = build.level, runEarned = java.math.BigInteger.ZERO, feverGaugeBp = 0)
                }
            }
            listOf(line, who, pts / seeds, plain / seeds, "%.1f".format(bursts.toDouble() / seeds), top, "%.1f".format(two.toDouble() / seeds),
                "%.1f".format(three.toDouble() / seeds), "%.1f".format(five.toDouble() / seeds)).joinToString(",")
        }
    }.toList().flatten().forEach(::println)
}
