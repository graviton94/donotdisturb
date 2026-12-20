import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/**
 * How much does the player's row choice matter? (screen session, 12-18)
 * Along a trajectory played by Engine.bestTarget, every sampled state is swiped every possible way
 * (pure engine calls on the same state and time) and compared:
 *   oracle  = Engine.bestTarget (contact heuristic, not the maximum payout)
 *   visible = what a person can see: a row whose two neighbours are the same app (or wild), largest pair,
 *             lowest first; else event, spam, bottom row (the documented auto-clean order)
 *   random  = mean over all rows
 *   worst   = the worst row
 * Usage: [PLAY_CHOICE_ROWS=n] economy-sim play-choice OUT.csv SEEDS SWIPES [save.json]   (n = baseRows test, default rules 7)
 */
fun playChoiceStudy(out: File, seeds: Int, swipes: Int, savePath: String?) {
    val rows = System.getenv("PLAY_CHOICE_ROWS")?.toInt()
    val mode = System.getenv("PLAY_CHOICE_MODE")
    val rules = RuleSet.growthV1()
    val engine = if (mode != null) Engine(when(mode) {
        "prior" -> RuleSet.play().copy(rhythm=false,maxRows=12)
        "standard" -> RuleSet.play()
        "legacy" -> rules.copy(baseRows=7, choiceBoard=false)
        "rows" -> rules.copy(choiceBoard=false)
        else -> rules.copy(boardIncomePermille=System.getenv("PLAY_PAY")?.toInt() ?: rules.boardIncomePermille, previewCount=System.getenv("PLAY_STACK")?.toInt() ?: rules.previewCount)
    }) else if (rows == null) Engine() else Engine(RuleSet(baseRows = rows, maxRows = maxOf(12, rows + 5)))
    fun d(b: BigInteger) = b.toBigDecimal()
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
    val full = System.getenv("PLAY_CHOICE_FULL")=="1"
    val actions = mutableListOf("seed,step,grade,combo,note,stage,bonus,energy,physical,paid")
    val lines = mutableListOf("source,seed,step,level,rows,oracle,visible,random,worst,oracle_chain,visible_chain,random_chain,rows_with_burst,visible_is_oracle,max_p,goal_id,goal_age_ms,goal_done,goal_kind,paid_p")
    val sources = (1..seeds).map { "new" to it.toLong() } + (if (savePath != null) listOf("save" to 0L) else emptyList())
    val outcomes = mutableListOf("source,seed,step,goal_id,kind,age_ms,completed,cumulative_p")
    for ((src, seed) in sources) {
        var now = 20_000L * 86_400_000L
        var s = if (src == "save") SaveCodec.decode(File(savePath!!).readText()).let { now = maxOf(now, it.nextChargeAt, it.lastActiveSwipeAt + 1); it } else engine.newGame(now, seed)
        var goalStart = now
        var paid = BigInteger.ZERO
        for (step in 0 until swipes) {
            now += 3_000L
            s = engine.tick(s, now)
            if (full && !engine.canSwipe(s,now)) {
                now = maxOf(now,s.nextChargeAt)
                s = engine.tick(s,now)
            }
            val target = engine.bestTarget(s, now) ?: continue
            val move = engine.swipe(s,target,now) ?: continue
            if (full) actions += listOf(seed,step,move.judge?.grade ?: "-",move.judge?.combo ?: 0,
                move.noteCompleted,if (s.rhythm.active(now)) s.rhythm.kind(now) else "-",move.stageBonusPermille,
                s.energy,move.beats.count { it is Beat.Burst },move.earned).joinToString(",")
            paid += move.earned
            val done = move.state.boardGoal.id != s.boardGoal.id
            if (step % 2 == 0 && s.rows.size >= 3) {
                val outs = s.rows.associate { it.id to engine.swipe(s, it.id, now) }
                val ok = outs.values.filterNotNull()
                if (ok.isNotEmpty()) {
                    val o = outs[target]; val v = outs[visible(s)]
                    val earned = ok.map { d(it.earned) }
                    lines += listOf(src, seed, step, s.level, s.rows.size, d(o?.earned ?: BigInteger.ZERO), d(v?.earned ?: BigInteger.ZERO),
                        earned.reduce { a,b -> a+b }.divide(earned.size.toBigDecimal(),java.math.MathContext.DECIMAL64), earned.min(), o?.chain ?: 0, v?.chain ?: 0, ok.map { it.chain }.average(),
                        ok.count { out -> out.beats.any { it is Beat.Burst } }, if (visible(s) == target) 1 else 0, earned.max(), s.boardGoal.id,
                        now-goalStart, if (done) 1 else 0, s.boardGoal.chain, paid).joinToString(",")
                }
            }
            if (done) {
                outcomes += listOf(src, seed, step, s.boardGoal.id, s.boardGoal.chain, now-goalStart, true, paid).joinToString(",")
                goalStart = now
            }
            s = move.state
        }
        outcomes += listOf(src,seed,swipes,s.boardGoal.id,s.boardGoal.chain,now-goalStart,false,paid).joinToString(",")
    }
    if (full) File(out.parentFile,out.nameWithoutExtension+"-moves.csv").writeText(actions.joinToString("\n")+"\n")
    if (mode != null) File(out.parentFile,out.nameWithoutExtension+"-goals.csv").writeText(outcomes.joinToString("\n")+"\n")
    out.writeText(lines.joinToString("\n") + "\n")
    println("wrote ${lines.size - 1} states to $out")
}
