import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Branch at the same board, without feeding either branch's future drops to the selector. */
object DecisionStudy {
    private fun pair(s: GameState, i: Int, j: Int, threshold: Int): Boolean {
        val a = s.rows.getOrNull(i) ?: return false
        val b = s.rows.getOrNull(j) ?: return false
        return a.kind == RowKind.App && b.kind == RowKind.App && a.app == b.app && a.count+b.count >= threshold
    }

    // A-B-X-B-Y-A or A-Y-B-X-B-A. Remove X, then Y, with no hidden refill required.
    private fun link(s: GameState, index: Int, threshold: Int): SkillSetup? {
        if (!pair(s,index-1,index+1,threshold)) return null
        if (s.rows[index].kind !in setOf(RowKind.App,RowKind.Spam)) return null
        for (left in listOf(index-2,index-3)) {
            if (!pair(s,left,left+5,threshold)) continue
            val gap=s.rows[if (index==left+2) left+4 else left+1]
            if (gap.kind in setOf(RowKind.App,RowKind.Spam))
                return SkillSetup(s.rows[left].id,gap.id,s.rows[left+5].id,s.swipes+1)
        }
        return null
    }

    // Preserve an existing A-Y-A until A reaches slot one. Use only visible rows and slot two.
    private fun reserves(e: Engine, s: GameState): List<Pair<Long,SkillSetup>> {
        if (!e.rhythmOn(s) || s.pattern.isNotEmpty() || s.rhythm.plan!=null) return emptyList()
        val app=e.forecast(s,1) ?: return emptyList()
        val r=s.rows
        val hits=(1 until r.lastIndex).filter { i ->
            pair(s,i-1,i+1,e.rules.threshold) && (r[i].kind==RowKind.App || r[i].kind==RowKind.Spam)
        }
        return buildList {
            for (y in hits) {
                if (r[y-1].app!=app) continue
                for (x in hits) {
                    if (kotlin.math.abs(x-y)<3 || r[x-1].app==app) continue
                    add(r[x].id to SkillSetup(r[y-1].id,r[y].id,r[y+1].id,s.swipes+1))
                }
            }
        }
    }

    private data class Step(val state:GameState,val now:Long,val p:BigInteger,val bursts:Int)
    private fun step(e:Engine,s:GameState,t:Long,id:Long,n:Int):Step {
        val out=checkNotNull(e.swipe(s,id,t,true))
        val bursts=out.beats.count { it is Beat.Burst }
        val lock=if (bursts==0) 500L else minOf(6000L,1500L+500L*bursts)
        var next=if(out.fever) out.state.extendFever(lock) else out.state
        if(n%10==0) next=e.upgradeAll(next).first
        return Step(next,t+lock+1200,out.earned-out.catchUpPaid,bursts)
    }
    private fun play(initial:GameState,start:Long,reserve:Boolean):String {
        val e=Engine(RuleSet.growthV1().copy(skillPlay=true))
        var s=e.upgradeAll(initial).first
        var t=start+1200
        val end=start+900000
        var moves=0; var choices=0; var plans=0; var different=0; var plain=0
        var links=0; var alt=0; var accepts=0; var both=0; var wins=0; var losses=0; var comparable=0
        var earned=BigInteger.ZERO
        while(t<end) {
            var cur=e.tick(s,t)
            if(!e.canSwipe(cur,t) && cur.feverGaugeBp<10000) {
                t=maxOf(t,cur.nextChargeAt)
                cur=e.tick(cur,t)
            }
            if(t>=end) break
            val a=e.startFever(cur,t)
            val hint=checkNotNull(e.bestTarget(a,t))
            val immediate=e.mergeTargets(a).map { it.id }
            if(immediate.size>=2) choices++
            val plan=a.rhythm.plan?.takeIf { it.valid(e,a) }?.gap ?: e.plans(a,t).firstOrNull()?.first
            if(plan!=null) plans++
            if(plan!=null && plan!=hint) different++
            if(a.rows.indices.any { a.rows[it].id !in immediate && SkillPlay.setup(a,it,e.rules.threshold)!=null }) plain++
            val h=step(e,a,t,hint,++moves)
            earned+=h.p
            val options=if(reserve) reserves(e,a) else a.rows.indices.mapNotNull { i -> link(a,i,e.rules.threshold)?.let { a.rows[i].id to it } }
            if(options.isNotEmpty()) links++
            val option=if (options.any { it.first==hint }) null else options.firstOrNull()
            if(option!=null) {
                alt++
                val x=step(e,a,t,option.first,moves)
                val link=option.second
                if(link.intact(x.state)) {
                    accepts++
                    fun follow(b:Step,id:Long?):Step? {
                        if(b.now>=end) return null
                        val next=e.startFever(e.tick(b.state,b.now),b.now)
                        if(!e.canSwipe(next,b.now)) return null
                        return step(e,next,b.now,id ?: checkNotNull(e.bestTarget(next,b.now)),moves+1)
                    }
                    val u=follow(x,link.gap)
                    val v=follow(h,null)
                    if(u!=null && v!=null) {
                        comparable++
                        if(x.bursts>0 && u.bursts>0) both++
                        val ratio=(x.p+u.p).toBigDecimal().divide((h.p+v.p).max(BigInteger.ONE).toBigDecimal(),5,java.math.RoundingMode.HALF_UP).toDouble()
                        if(ratio>1.01) wins++ else if(ratio<0.99) losses++
                    }
                }
            }
            s=h.state; t=h.now
        }
        return listOf(moves,choices,plans,different,plain,links,alt,accepts,comparable,both,wins,losses,earned).joinToString(",")
    }
    private fun sessions(args:Array<String>) {
        println("profile,day,deck,thinkMs,mode,policy,moves,misses,holds,setup,double,nested,triples,peak,high,starts,feverMoves,gaugeMoves,added,paused,direct")
        fun batch(s:GameState,start:Long)=buildList {
            for (delay in listOf(1200L,6000L)) {
                for (policy in listOf("tutorial","assist")) {
                    add("$delay,"+SkillStudy.run(s,start,"clock",policy,0,delay))
                    if (policy=="assist") for (mode in listOf("budget","skill"))
                        add("$delay,"+SkillStudy.run(s,start,mode,policy,0,delay))
                }
            }
        }.joinToString("\n")
        val t=100*DAY_MS
        val e=Engine(RuleSet.growthV1())
        (1..30).toList().parallelStream().map { seed ->
            batch(e.newGame(t,seed.toLong()),t).lines().joinToString("\n") { "New,$seed,early,$it" }
        }.forEachOrdered { println(it) }
        ReturnSpend.replay(arrayOf(args.first())) { _,s,now -> batch(s,now) }
    }

    @JvmStatic fun main(args:Array<String>) {
        require(args.size==2 && args[1] in setOf("sessions","reserve","link"))
        if (args[1]=="sessions") return sessions(args)
        println("profile,day,deck,moves,choices,plans,different,plain,links,alt,accepts,comparable,both,wins,losses,direct")
        val reserve=args.getOrNull(1)=="reserve"
        val t=100*DAY_MS
        val e=Engine(RuleSet.growthV1())
        (1..30).toList().parallelStream().map { seed -> "New,$seed,early,"+play(e.newGame(t,seed.toLong()),t,reserve) }.forEachOrdered { println(it) }
        ReturnSpend.replay(arrayOf(args.first())) { _,s,now -> play(s,now,reserve) }
    }
}
