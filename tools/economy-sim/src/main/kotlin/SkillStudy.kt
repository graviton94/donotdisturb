import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger
import kotlin.random.Random

/** Shared first board, common input policy and modeled animation lock; no UI calls. */
object SkillStudy {
    internal fun run(initial: GameState,start: Long,mode: String,policy: String,seed: Int,thinkMs: Long = 1200L): String {
        val engine=Engine(RuleSet.growthV1().copy(skillPlay=mode!="base"))
        val random=Random(seed)
        var s=engine.upgradeAll(initial).first
        var now=start
        var moves=0; var feverMoves=0; var starts=0; var misses=0; var holds=0; var peak=0
        var nested=0; var setup=0; var double=0; var high=0; var gaugeMoves=0; var triples=0
        var protectedMs=0L
        var added=0L; var paused=0L; var direct=BigInteger.ZERO
        while (now<start+900000) {
            now+=thinkMs
            var cur=engine.tick(s,now)
            if (!engine.canSwipe(cur,now) && cur.feverGaugeBp<10000) {
                now=maxOf(now,cur.nextChargeAt)
                cur=engine.tick(cur,now)
            }
            if (now>=start+900000) break
            val active=engine.startFever(cur,now)
            if (active!==cur) { starts++; protectedMs=0L }
            val id=when (policy) {
                "tutorial" -> checkNotNull(engine.tutorialTarget(active,now))
                "assist" -> checkNotNull(engine.playHint(active,now).id)
                "random" -> active.rows.random(random).id
                "plan" -> active.rhythm.plan?.takeIf { it.valid(engine,active) }?.gap
                    ?: engine.plans(active,now).firstOrNull()?.first ?: checkNotNull(engine.bestTarget(active,now))
                else -> checkNotNull(engine.bestTarget(active,now))
            }
            val out=checkNotNull(engine.swipe(active,id,now,true))
            s=out.state
            val judge=checkNotNull(out.judge)
            moves++
            val bursts=out.beats.count { it is Beat.Burst }
            if (bursts>=3) triples++
            if (judge.skillGrade=="miss") misses++
            if (judge.skillGrade=="hold") holds++
            if ("setup" in judge.techniques) setup++
            if ("double" in judge.techniques) double++
            if ("nested" in judge.techniques) nested++
            if (judge.combo>=20) high++
            peak=maxOf(peak,judge.combo)
            direct+=out.earned-out.catchUpPaid
            val lock=if (bursts==0) 500L else minOf(6000L,1500L+500L*bursts)
            if (out.fever) {
                feverMoves++
                added+=judge.extendedMs
                if (mode=="clock" || mode=="budget") {
                    val protect=if (mode=="clock") lock else minOf(lock,4000L-protectedMs)
                    s=s.extendFever(protect)
                    protectedMs+=protect
                    paused+=protect
                }
            } else if (s.feverGaugeBp>active.feverGaugeBp) gaugeMoves++
            check(s.feverExtendedMs in 0..SkillPlay.EXTENSION_CAP)
            now+=lock
            if (moves%10==0) s=engine.upgradeAll(s).first
        }
        return listOf(mode,policy,moves,misses,holds,setup,double,nested,triples,peak,high,starts,feverMoves,
            gaugeMoves,added,paused,direct).joinToString(",")
    }

    @JvmStatic fun main(args: Array<String>) {
        println("profile,day,deck,mode,policy,moves,misses,holds,setup,double,nested,triples,peak,high,starts,feverMoves,gaugeMoves,added,paused,direct")
        val e=Engine(RuleSet.growthV1())
        val t=100*DAY_MS
        fun batch(s: GameState,now: Long,seed: Int) = listOf("base","skill","clock").flatMap { mode ->
            listOf("random","hint","plan").map { policy -> run(s,now,mode,policy,seed) }
        }.joinToString("\n")
        (1..30).toList().parallelStream().map { seed ->
            batch(e.newGame(t,seed.toLong()),t,seed).lines().joinToString("\n") { "New,$seed,early,$it" }
        }.forEachOrdered { println(it) }
        ReturnSpend.replay(args) { _,s,now -> batch(s,now,s.swipes) }
    }
}
