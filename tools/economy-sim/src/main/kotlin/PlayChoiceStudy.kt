import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/**
 * How much does the player's row choice matter? (screen session, 12-18)
 * Along a trajectory played by Engine.bestTarget, every sampled state is swiped every possible way
 * (pure engine calls on the same state and time) and compared:
 *   oracle  = Engine.bestTarget (tries every row with the real refill, so it sees the future)
 *   visible = what a person can see: a row whose two neighbours are the same app (or wild), largest pair,
 *             lowest first; else event, spam, bottom row (the documented auto-clean order)
 *   random  = mean over all rows
 *   worst   = the worst row
 * Usage: [PLAY_CHOICE_ROWS=n] economy-sim play-choice OUT.csv SEEDS SWIPES [save.json]   (n = baseRows test, default rules 7)
 */
fun playChoiceStudy(out: File, seeds: Int, swipes: Int, savePath: String?) {
    val rows = System.getenv("PLAY_CHOICE_ROWS")?.toInt()
    val engine = if (rows == null) Engine() else Engine(RuleSet(baseRows = rows, maxRows = maxOf(12, rows + 5)))
    fun d(b: BigInteger) = b.toDouble()
    fun visible(s: GameState): Long? {
        val r = s.rows
        var best: Row? = null; var bestN = -1
        for (i in 1 until r.lastIndex) {
            val a = r[i - 1]; val b = r[i + 1]
            val same = (a.kind == RowKind.App || a.kind == RowKind.Wild) && (b.kind == RowKind.App || b.kind == RowKind.Wild) &&
                (a.kind == RowKind.Wild || b.kind == RowKind.Wild || a.app == b.app)
            if (same && a.count + b.count >= bestN) { best = r[i]; bestN = a.count + b.count }
        }
        return best?.id ?: r.firstOrNull { it.kind == RowKind.Event }?.id ?: r.firstOrNull { it.kind == RowKind.Spam }?.id ?: r.lastOrNull()?.id
    }
    val lines = mutableListOf("source,seed,step,level,rows,oracle,visible,random,worst,oracle_chain,visible_chain,random_chain,rows_with_burst,visible_is_oracle")
    val sources = (1..seeds).map { "new" to it.toLong() } + (if (savePath != null) listOf("save" to 0L) else emptyList())
    for ((src, seed) in sources) {
        var now = 20_000L * 86_400_000L
        var s = if (src == "save") SaveCodec.decode(File(savePath!!).readText()).let { now = maxOf(now, it.nextChargeAt, it.lastActiveSwipeAt + 1); it } else engine.newGame(now, seed)
        for (step in 0 until swipes) {
            now += 3_000L
            s = engine.tick(s, now)
            val target = engine.bestTarget(s, now) ?: continue
            if (step % 2 == 0 && s.rows.size >= 3) {
                val outs = s.rows.associate { it.id to engine.swipe(s, it.id, now) }
                val ok = outs.values.filterNotNull()
                if (ok.isNotEmpty()) {
                    val o = outs[target]; val v = outs[visible(s)]
                    val earned = ok.map { d(it.earned) }
                    lines += listOf(src, seed, step, s.level, s.rows.size, d(o?.earned ?: BigInteger.ZERO), d(v?.earned ?: BigInteger.ZERO),
                        earned.average(), earned.min(), o?.chain ?: 0, v?.chain ?: 0, ok.map { it.chain }.average(),
                        ok.count { out -> out.beats.any { it is Beat.Burst } }, if (visible(s) == target) 1 else 0).joinToString(",")
                }
            }
            s = engine.swipe(s, target, now)?.state ?: s
        }
    }
    out.writeText(lines.joinToString("\n") + "\n")
    println("wrote ${lines.size - 1} states to $out")
}
