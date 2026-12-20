import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Sample every offered slot against the same hint path. No future payouts guide either action. */
internal fun relayForecastStudy(folder: File, out: File) {
    val files = folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }
    require(files.isNotEmpty())
    val rules = RuleSet.growthV1()
    val rows = files.parallelStream().map { file ->
        val (profile,seed,day,time) = file.nameWithoutExtension.split("-")
        val e = Engine(rules)
        var s = SaveCodec.decode(file.readText())
        val width = s.active.size
        var now = time.toLong()
        val data = mutableListOf<List<Any>>()
        fun next(start: GameState, at: Long): Pair<GameState,Long> {
            var t = at+3000L
            var state = e.startFever(e.tick(start,t),t)
            if (!e.canSwipe(state,t)) {
                t = maxOf(t,state.nextChargeAt)
                state = e.tick(state,t)
            }
            return state to t
        }
        var total = java.math.BigInteger.ZERO
        repeat(120) { i ->
            val (base,stamp) = next(s,now)
            val hint = checkNotNull(e.bestTarget(base,stamp))
            val direct = checkNotNull(e.swipe(base,hint,stamp))
            val proposal = e.plans(base,stamp).firstOrNull()
            if (proposal!=null && i<119) {
                val (first,plan) = proposal
                val setup = checkNotNull(e.swipe(base,first,stamp))
                val (b,t) = next(setup.state,stamp)
                val (a,u) = next(direct.state,stamp)
                val valid = b.rhythm.plan==plan && plan.valid(e,b)
                val finish = if (valid) e.swipe(b,plan.gap,t,true) else null
                val after = checkNotNull(e.swipe(a,checkNotNull(e.bestTarget(a,u)),u))
                val done = (finish?.planBonusPermille ?: 0)>0
                val matchedNow = e.mergeTargets(base).any { row ->
                    val j = base.rows.indexOf(row)
                    base.rows[j-1].app == e.forecast(base) && base.rows[j+1].app == e.forecast(base)
                }
                data += listOf(profile,seed,day,width,base.level,i,plan.sourceSlot,plan.app,matchedNow,
                    valid,done,direct.earned+after.earned,setup.earned+(finish?.earned ?: java.math.BigInteger.ZERO),
                    finish?.relaySteps ?: 0,finish?.capped ?: 0,t-stamp,u-stamp)
            }
            total += direct.earned
            s=direct.state
            now=stamp
        }
        data += listOf(profile,seed,day,width,s.level,120,0,"",false,false,false,total,0,0,0,0,0)
        data
    }.toList().flatten()
    csv(out,"profile,seed,day,width,level,step,slot,app,matchedNow,ready,done,hintP,planP,steps,capped,planMs,hintMs".split(","),rows.asSequence())
}
