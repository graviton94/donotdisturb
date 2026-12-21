import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/** Paired return sessions. All discounts are simulator-only and expire at session end. */
object ReturnSpend {
    private const val WINDOW = 900_000L
    private data class Trial(val state: GameState, val csv: String)

    private fun play(e: Engine, initial: GameState, start: Long, mode: String): Trial {
        val (opened, opening) = e.upgradeAll(initial)
        check(e.upgradeAll(opened).second == 0)
        var s = opened
        var now = start
        var moves = 0
        var successes = 0
        var bought = 0
        var freeRanks = 0
        var first = -1
        var used = 0
        var enabled = 0
        var capped = 0
        var saved = BigInteger.ZERO
        var earned = BigInteger.ZERO
        var pending: String? = null
        val pct = mode.filter(Char::isDigit).toLongOrNull() ?: 0L
        while (true) {
            now += 3000
            var cur = e.startFever(e.tick(s,now),now)
            if (!e.canSwipe(cur,now)) {
                now = maxOf(now,cur.nextChargeAt)
                cur = e.tick(cur,now)
            }
            if (now >= start + WINDOW) break
            val ready = cur.rhythm.plan?.takeIf { it.valid(e,cur) }
            val prep = if (mode != "hint" && now+3000 < start+WINDOW) e.plans(cur,now).firstOrNull()?.first else null
            val row = ready?.gap ?: prep ?: checkNotNull(e.bestTarget(cur,now))
            val result = checkNotNull(e.swipe(cur,row,now))
            moves++
            s = result.state
            if (s.appLevels !== cur.appLevels) {
                freeRanks += s.appLevels.values.sum()-cur.appLevels.values.sum()
                if (pending?.let { s.appLevels[it]!=cur.appLevels[it] }==true) pending=null
            }
            earned += result.earned - result.catchUpPaid
            if (result.planBonusPermille > 0) {
                successes++
                val id = checkNotNull(ready).app
                if (!e.canRank(s,id)) capped++
                if (mode.startsWith("app") || mode.startsWith("deck")) {
                    val target = if (mode.startsWith("deck")) s.active.filter { e.canRank(s,it) }
                        .minByOrNull { e.upgradePrice(s,it) } else id.takeIf { e.canRank(s,it) }
                    if (target != null) pending = target
                }
            }
            pending?.let { id ->
                check(e.canRank(s,id))
                val full = e.upgradePrice(s,id)
                val cut = full * BigInteger.valueOf(pct) / BigInteger.valueOf(100)
                if (s.wallet >= full-cut) {
                    if (s.wallet < full) enabled++
                    val next = e.upgrade(s.copy(wallet=s.wallet+cut),id)
                    check(next.wallet == s.wallet-(full-cut) && next.appLevels.getValue(id)==s.appLevels.getValue(id)+1)
                    s = next
                    saved += cut
                    pending = null
                    used++
                    bought++
                }
            }
            if (moves%10==0) {
                val (raised,n) = e.upgradeAll(s)
                s = raised
                bought += n
            }
            if (first<0 && bought>0) first=moves
        }
        check(s.appLevels.values.sum()-opened.appLevels.values.sum()==bought+freeRanks)
        check(enabled<=used && used<=successes)
        val power = ActionForecast(e,s).power
        return Trial(s,listOf(mode,opening,moves,successes,capped,used,enabled,first,bought,freeRanks,saved,earned,power,s.wallet).joinToString(","))
    }

    internal fun replay(args: Array<String>, test: (Engine, GameState, Long) -> String) {
        val files = File(args.single()).listFiles()!!.filter { it.extension=="json" && it.nameWithoutExtension.split("-")[2].toInt()%7==0 }
        check(files.size==40)
        files.parallelStream().sorted().map { file ->
            val e = Engine(RuleSet.growthV1())
            val base = SaveCodec.decode(file.readText())
            val (profile,_,day,t) = file.nameWithoutExtension.split("-")
            val start=t.toLong()
            val small=base.active.toMutableList()
            for (i in small.indices.reversed()) {
                if (small.size>e.minSlots(base) && small[i] !in StarEvolution.relay.members) small.removeAt(i)
            }
            listOf("original" to base.active,"small" to small).joinToString("\n") { (deck,ids) ->
                val state=checkNotNull(e.setDeck(base,ids))
                check(StarEvolution.relay.tier(state)==2)
                val warm=play(e,state,start,"hint").state
                val back=e.settleOfflineWithBonus(warm,21_600_000L-WINDOW,start+21_600_000L).state
                test(e,back,start+21_600_000L).lines().joinToString("\n") { "$profile,$day,$deck,$it" }
            }
        }.forEachOrdered { println(it) }
    }

    @JvmStatic fun main(args: Array<String>) {
        println("profile,day,deck,mode,opening,moves,successes,capped,used,enabled,first,bought,freeRanks,saved,direct,power,wallet")
        replay(args) { e,back,start ->
            listOf("hint","plan","app0","app25","app50","deck0","deck25").joinToString("\n") { mode ->
                play(e,back,start,mode).csv
            }
        }
    }
}
