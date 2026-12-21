import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Counterfactual substitutions in fresh refill rows only. Never edits a production save. */
object RelayEcho {
    private data class Contact(val state: GameState,val gap: Long,val pair: Set<Long>)

    private fun contact(e: Engine, result: SwipeOutcome, app: String, mode: String, reserved: Int, now: Long): Contact? {
        val s=result.state
        val rows=s.rows
        if (s.challengeBoard || e.stageLive(s,now) || s.pattern.isNotEmpty() || s.rhythm.plan!=null ||
            result.beats.any { it is Beat.AppSetup }) return null
        val fresh=result.beats.filterIsInstance<Beat.Spawned>().map { it.row } +
            result.beats.filterIsInstance<Beat.Spawn>().drop(reserved).map { it.row }
        val old=e.mergeTargets(s).map { it.id }.toSet()
        // Keep every existing contact intact, including the two endpoints.
        val protected=rows.indices.filter { rows[it].id in old }.flatMap { listOf(it-1,it,it+1) }.toSet()
        for (same in if (mode=="any" || mode=="anyWait") listOf(true,false) else listOf(true)) {
            for ((i,r) in rows.withIndex()) {
                if (r.kind!=RowKind.App || r !in fresh || i in protected) continue
                for (j in listOf(i+2,i-2)) {
                    val anchor=rows.getOrNull(j) ?: continue
                    val replaceBoth=mode=="pair" && anchor.app!=app
                    if (replaceBoth && (anchor !in fresh || j in protected)) continue
                    val id=if (replaceBoth) app else anchor.app ?: continue
                    val gap=rows[(i+j)/2]
                    if (anchor.kind!=RowKind.App || (id==app)!=same || id==r.app || id !in s.active ||
                        gap.id in old || gap.kind !in setOf(RowKind.App,RowKind.Spam) ||
                        r.count+anchor.count<e.rules.threshold || rows.any { it.alert==Alert.Crash && it.app==id }) continue
                    val next=s.copy(rows=rows.toMutableList().apply {
                        set(i,r.copy(app=id))
                        if (replaceBoth) set(j,anchor.copy(app=id))
                    })
                    // Ask the engine about adjacency by inserting a dummy gap between neighbors.
                    if (next.rows.zipWithNext().any { (a,b) ->
                        e.mergeTargets(next.copy(rows=listOf(a,gap,b))).isNotEmpty()
                    }) continue
                    val targets=e.mergeTargets(next).map { it.id }
                    check(gap.id in targets && targets.containsAll(old))
                    check((0..4).all { e.forecast(s,it)==e.forecast(next,it) })
                    if (!e.plans(next,now).containsAll(e.plans(s,now))) continue
                    return Contact(next,gap.id,setOf(r.id,anchor.id))
                }
            }
        }
        return null
    }

    private fun play(e: Engine, back: GameState, start: Long, mode: String): String {
        val (opened,opening)=e.upgradeAll(back)
        var s=opened
        var now=start
        var moves=0
        var wins=0
        var eligible=0
        var replaced=0
        var followed=0
        var triples=0
        var bursts=0
        var blank=0
        var queued: String?=null
        var left=0
        var cue: Contact?=null
        val blocked=mutableSetOf<Long>()
        var direct=BigInteger.ZERO
        while (true) {
            now+=3000
            var cur=e.startFever(e.tick(s,now),now)
            if (!e.canSwipe(cur,now)) {
                now=maxOf(now,cur.nextChargeAt)
                cur=e.tick(cur,now)
            }
            if (now>=start+900000) break
            val ready=cur.rhythm.plan?.takeIf { it.valid(e,cur) }
            val prep=if (now+3000<start+900000) e.plans(cur,now).firstOrNull()?.first else null
            val row=ready?.gap ?: cue?.gap ?: prep ?: checkNotNull(e.bestTarget(cur,now))
            val result=checkNotNull(e.swipe(cur,row,now,true))
            val hits=result.beats.filterIsInstance<Beat.Burst>()
            if (hits.size>=3) triples++
            if (hits.isEmpty()) blank++
            bursts+=hits.size
            val merged=result.beats.filterIsInstance<Beat.Merged>()
            cue?.let { c ->
                val m=merged.firstOrNull { setOf(it.into.id,it.fromId)==c.pair }
                if (m!=null && hits.any { it.row.id==m.into.id }) followed++
            }
            cue=null
            s=result.state
            moves++
            direct+=result.earned-result.catchUpPaid
            if (e.stageLive(cur,now) || e.stageLive(s,now) || cur.pattern.isNotEmpty() || s.pattern.isNotEmpty()) {
                queued=null
            } else if (result.planBonusPermille>0 && merged.none { it.fromId in blocked || it.into.id in blocked }) {
                eligible++
                if (mode!="base") {
                    queued=checkNotNull(ready).app
                    left=if (mode in setOf("wait","pair","anyWait")) 4 else 1
                }
            }
            if (result.planBonusPermille>0) wins++
            queued?.let { id ->
                val reserved=when {
                    !result.forecastHit -> 1
                    e.forecast(cur)=="memo" && (cur.appLevels["memo"] ?: 0)>=10 -> 4
                    else -> 2
                }
                val c=contact(e,result,id,mode,reserved,now)
                if (c!=null) {
                    s=c.state
                    blocked.addAll(c.pair)
                    replaced++
                    cue=c
                }
                if (--left==0 || c!=null) queued=null
            }
            if (moves%10==0) s=e.upgradeAll(s).first
        }
        check(followed<=replaced && replaced<=eligible && eligible<=wins)
        return listOf(mode,opening,moves,wins,eligible,replaced,followed,triples,bursts,blank,direct,ActionForecast(e,s).power,s.wallet).joinToString(",")
    }

    @JvmStatic fun main(args: Array<String>) {
        println("profile,day,deck,mode,opening,moves,wins,eligible,replaced,followed,triples,bursts,blank,direct,power,wallet")
        ReturnSpend.replay(args) { e,s,start ->
            listOf("base","same","wait","any","pair","anyWait").joinToString("\n") { play(e,s,start,it) }
        }
    }
}
