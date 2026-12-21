import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Fork at naturally filled gauges on the immediate policy's path. Dates are repeated measures. */
object FeverChoiceStudy {
    private const val WINDOW = 45000L

    private class Run(val e: Engine, var s: GameState, var now: Long, val think: Long, var n: Int) {
        var direct = BigInteger.ZERO
        var gross = 0
        var feverMoves = 0
        var hits = 0
        var beforeCells = 0

        fun free() = e.guideSwipe(s) || e.stageLive(s,now) || s.freeSwipes>0 || e.feverActive(s,now)

        fun play(boundary:Long = Long.MAX_VALUE) {
            val id = checkNotNull(e.playHint(s,now).id)
            if (!free()) gross++
            val out = checkNotNull(e.swipe(s,id,now,true))
            direct += out.earned-out.catchUpPaid
            val bursts = out.beats.count { it is Beat.Burst }
            val lock = if (bursts==0) 500L else minOf(6000L,1500L+500L*bursts)
            s = out.state
            if (out.fever) {
                feverMoves++
                if (out.forecastHit) hits++
                s = s.protectPlayback(lock)
                check(s.feverPlaybackMs in 0..4000 && s.feverExtendedMs in 0..5000)
            }
            if (++n%10==0) s=e.upgradeAll(s).first
            now+=think+lock
            s=e.tick(s,minOf(now,boundary))
        }

        fun opportunity(): String {
            if (!e.canSwipe(s,now)) return "empty"
            if (free()) return "free"
            val cue=e.playHint(s,now)
            if (cue.kind=="finish") return "finish"
            if (cue.kind!="burst") return "quiet"
            val app=s.rows.first { it.id==cue.matchIds.first() }.app
            if (app!=null && s.pattern.isEmpty() && app==e.forecast(s)) return "hit"
            if (e.plans(s,now).isNotEmpty()) return "plan"
            return "other"
        }

        fun branch(wait:Int):String {
            val start=now
            val startMoves=n
            val end=start+WINDOW
            repeat(wait) {
                // Never wait for a charge to force a branch.
                if (!e.canSwipe(s,now)) return "$wait,0,0,0,0,0,0,0,0,0,0"
                play()
            }
            beforeCells=gross
            check(s.feverGaugeBp==10000 && now<end)
            val delay=now-start
            while(now<end) {
                s=e.startFever(s,now)
                if (!e.canSwipe(s,now)) {
                    if (s.nextChargeAt !in (now+1) until end) break
                    now=s.nextChargeAt
                    s=e.tick(s,now)
                }
                play(end)
            }
            return listOf(wait,1,delay,beforeCells,gross,n-startMoves,feverMoves,hits,s.feverGaugeBp,e.tick(s,end).energy,direct).joinToString(",")
        }
    }

    private fun trace(initial:GameState,t:Long,think:Long):List<String> {
        val e=Engine(RuleSet.growthV1().copy(skillPlay=true))
        val r=Run(e,e.upgradeAll(initial).first,t+think,think,0)
        r.s=e.tick(r.s,r.now)
        val rows=mutableListOf<String>()
        while(r.now<t+900000) {
            if (r.s.feverGaugeBp==10000 && !e.feverActive(r.s,r.now)) {
                val prefix="$think,${r.n},${r.s.energy},${r.opportunity()}"
                for (wait in 0..2) {
                    rows.add(prefix+","+Run(e,r.s,r.now,think,r.n).branch(wait))
                }
                r.s=e.startFever(r.s,r.now)
            }
            if (!e.canSwipe(r.s,r.now)) {
                if (r.s.nextChargeAt !in (r.now+1) until (t+900000)) break
                r.now=r.s.nextChargeAt
                r.s=e.tick(r.s,r.now)
            }
            r.play()
        }
        if (rows.isEmpty()) rows.add("$think,-1,0,none,0,0,0,0,0,0,0,0,0,0,0")
        return rows
    }

    @JvmStatic fun main(args:Array<String>) {
        println("profile,day,deck,thinkMs,move,energy,opening,wait,valid,delayMs,paidBefore,spent,moves,feverMoves,hits,gaugeBp,endEnergy,direct")
        fun batch(s:GameState,t:Long)=listOf(1200L,6000L).flatMap { trace(s,t,it) }.joinToString("\n")
        val t=100*DAY_MS
        val e=Engine(RuleSet.growthV1())
        (1..30).toList().parallelStream().map { seed ->
            batch(e.newGame(t,seed.toLong()),t).lines().joinToString("\n") { "New,$seed,early,$it" }
        }.forEachOrdered { println(it) }
        ReturnSpend.replay(args) { _,s,now -> batch(s,now) }
    }
}
