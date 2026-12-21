import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Compare only visible ordinary pairs. No changes to the board or its random stream. */
object NestedStudy {
    private data class PairIds(val a: Long,val b: Long) {
        fun burstIndex(beats: List<Beat>): Int {
            val merged = beats.filterIsInstance<Beat.Merged>().firstOrNull {
                it.fromId==b && it.into.id==a || it.fromId==a && it.into.id==b
            } ?: return -1
            return beats.indexOfFirst { it is Beat.Burst && it.row.id==merged.into.id }
        }
    }
    private data class Move(val first: Long,val gap: Long,val inner: PairIds,val outer: PairIds)

    private fun visible(e: Engine,s: GameState): List<Move> {
        val r=s.rows
        val contacts=e.mergeTargets(s).map { it.id }.toSet()
        fun pair(i: Int,j: Int) = r[i].kind==RowKind.App && r[j].kind==RowKind.App &&
            r[i].app==r[j].app && r[i].count+r[j].count>=e.rules.threshold
        fun plain(i: Int) = r[i].kind==RowKind.App || r[i].kind==RowKind.Spam
        return buildList {
            for (i in 0..r.size-6) {
                if (!pair(i,i+5) || !pair(i+1,i+4) || !plain(i+2) || !plain(i+3)) continue
                for (j in listOf(3,2)) {
                    if (r[i+j].id in contacts) continue
                    add(Move(r[i+j].id,r[i+5-j].id,PairIds(r[i+1].id,r[i+4].id),PairIds(r[i].id,r[i+5].id)))
                }
            }
        }
    }

    private fun play(e: Engine,back: GameState,start: Long,early: Boolean,prefer: Boolean): String {
        var s=e.upgradeAll(back).first
        var now=start
        var pending: Move?=null
        var moves=0; var wins=0; var triples=0; var blank=0; var bursts=0
        var seen=0; var competing=0; var offered=0; var tried=0; var second=0; var inner=0; var both=0
        var direct=BigInteger.ZERO
        val end=start+900000
        while (true) {
            now+=3000
            var cur=e.startFever(e.tick(s,now),now)
            if (!e.canSwipe(cur,now)) {
                now=maxOf(now,cur.nextChargeAt)
                cur=e.tick(cur,now)
            }
            if (now>=end || early && moves>=120) break
            val ready=cur.rhythm.plan?.takeIf { it.valid(e,cur) }
            val plans=if (now+3000<end) e.plans(cur,now) else emptyList()
            val follow=pending?.takeIf { m ->
                val ids=cur.rows.map { it.id }
                val at=ids.indexOf(m.gap)
                at>=2 && at+2<ids.size && ids.subList(at-2,at+3)==listOf(m.outer.a,m.inner.a,m.gap,m.inner.b,m.outer.b)
            }
            val choices=if (follow==null && ready==null && !e.guideSwipe(cur) && now+3000<end &&
                !e.stageLive(cur,now) && cur.pattern.isEmpty() && cur.rhythm.untilStage>1 &&
                (cur.energy.toLong()+cur.freeSwipes>=2 || e.feverActive(cur,now))) visible(e,cur) else emptyList()
            if (choices.isNotEmpty()) {
                seen++
                if (e.immediateBurst(cur)!=null) competing++
                if (choices.any { m -> plans.any { it.first==m.first && it.second.gap==m.gap } }) offered++
            }
            val startMove=choices.firstOrNull { m -> plans.any { it.first==m.first && it.second.gap==m.gap } }
                ?: choices.firstOrNull()
            val row=ready?.gap ?: follow?.gap ?: startMove?.first?.takeIf { prefer }
                ?: plans.firstOrNull()?.first ?: checkNotNull(e.bestTarget(cur,now))
            val out=checkNotNull(e.swipe(cur,row,now,true))
            if (follow!=null && row==follow.gap) {
                second++
                val a=follow.inner.burstIndex(out.beats)
                val b=follow.outer.burstIndex(out.beats)
                if (a>=0) inner++
                if (a>=0 && b>a) both++
            }
            pending=if (prefer) startMove else null
            if (prefer && startMove!=null) tried++
            moves++
            val count=out.beats.count { it is Beat.Burst }
            if (count>=3) triples++
            if (count==0) blank++
            bursts+=count
            if (out.planBonusPermille>0) wins++
            direct+=out.earned-out.catchUpPaid
            s=if (moves%10==0) e.upgradeAll(out.state).first else out.state
        }
        check(both<=inner && inner<=second && second<=tried)
        return listOf(if (prefer) "nested" else "base",moves,seen,competing,offered,tried,second,inner,both,wins,triples,blank,bursts,direct).joinToString(",")
    }

    @JvmStatic fun main(args: Array<String>) {
        println("profile,day,deck,mode,moves,seen,competing,offered,tried,second,inner,both,wins,triples,blank,bursts,direct")
        ReturnSpend.replay(args) { e,s,start ->
            listOf(false,true).joinToString("\n") { play(e,s,start,false,it) }
        }
        val e=Engine(RuleSet.growthV1())
        val start=100*86_400_000L
        for (seed in 1L..30L) {
            val s=e.newGame(start,seed)
            for (prefer in listOf(false,true)) println("New,$seed,early,"+play(e,s,start,true,prefer))
        }
    }
}
