import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Branch from a common hint trajectory. Use only the visible pair, not future RNG, to choose a setup. */
internal fun forecastChoice(out: File, seeds: Int, moves: Int) {
    require(seeds>0 && moves>=2)
    val e = Engine(RuleSet.play())
    val variants = listOf(0,250,500,750,1000).map { Engine(e.rules.copy(planPermille=it)) }
    val rows = sequence<List<Any?>> {
        for (seed in 1..seeds) {
            var now = DAY_MS*20000
            var s = e.newGame(now,seed.toLong())
            repeat(moves) { i ->
                now += 3000L
                s = e.tick(s,now)
                if (!e.canSwipe(s,now)) {
                    now = maxOf(now,s.nextChargeAt)
                    s = e.tick(s,now)
                }
                val direct = checkNotNull(e.bestTarget(s,now))
                val hit = checkNotNull(e.swipe(s,direct,now))
                val proposal = e.plans(s,now).firstOrNull()
                if (i+1<moves && proposal!=null && hit.chain>0 && e.canSwipe(hit.state,now+3000)) {
                    val (first,plan) = proposal
                    val next = now+3000
                    val follow = checkNotNull(e.bestTarget(hit.state,next))
                    val second = checkNotNull(e.swipe(hit.state,follow,next))
                    val prep = checkNotNull(e.swipe(s,first,now))
                    val finish = variants.map { checkNotNull(it.swipe(prep.state,plan.gap,next)) }
                    check(finish[3].planBonusPermille==750 && finish[3].forecastHit)
                    check(finish[0].planBonusPermille==0)
                    val pair = listOf(seed,i,direct,follow,first,plan.gap,plan.app,hit.earned+second.earned,
                        hit.chain,second.chain,finish[3].chain,prep.judge?.grade,s.rhythm.combo)
                    yield(pair+finish.map { prep.earned+it.earned })
                }
                s = hit.state
            }
        }
    }
    csv(out,"seed,swipes,hint,follow,first,second,app,immediate,chain1,chain2,setupChain,firstGrade,combo,p0,p250,p500,p750,p1000".split(","),rows)
}
