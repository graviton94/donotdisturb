import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/** Matched 15 minute windows. Hold back the intervening days for confirmation. */
object ReplayCardStudy {
    private val rules = RuleSet.growthV1()
    private val policies = linkedMapOf(
        "live" to Engine(rules),
        "off" to Engine(rules.copy(directCardCopy=true)),
        "exit" to Engine(rules.copy(replayCopy=ReplayCopy.ExitOnly)),
        "tenth" to Engine(rules.copy(replayCopy=ReplayCopy.Tenth)),
        "play" to Engine(rules.copy(replayCopy=ReplayCopy.ProtectPlay)),
        "hint" to Engine(rules.copy(skillPlay=true,relayPair=true)),
        "hintPlay" to Engine(rules.copy(skillPlay=true,relayPair=true,replayCopy=ReplayCopy.ProtectPlay)),
        "hintMiss" to Engine(rules.copy(skillPlay=true,relayPair=true,replayCopy=ReplayCopy.MissOnly)),
        "random" to Engine(rules.copy(skillPlay=true,relayPair=true)),
        "randomMiss" to Engine(rules.copy(skillPlay=true,relayPair=true,replayCopy=ReplayCopy.MissOnly)),
        "half" to Engine(rules.copy(replayCopy=ReplayCopy.Half)),
    )

    private val skillOff = Engine(policies.getValue("hint").rules.copy(directCardCopy=true))

    private fun play(policy:String,e: Engine, initial: GameState, start: Long, reach: Int, trace: File?): String {
        val clean = if (e.rules.skillPlay) skillOff else policies.getValue("off")
        val random=java.util.Random(initial.rng)
        var now=start
        var s=initial
        var moves=0
        var copies=0
        var boosted=0
        var exits=0
        var credit=BigInteger.ZERO
        var direct=BigInteger.ZERO
        var wallet=BigInteger.ZERO
        var previousBase: BigInteger?=null
        var crossed=false
        var copyExtra=BigInteger.ZERO
        val lines=mutableListOf<String>()
        fun available(state: GameState) = e.openShopApps(state).count { e.appPrice(state,it.id)<=state.wallet }
        fun upgrades(state: GameState) = state.active.count { e.canRank(state,it) && e.upgradePrice(state,it)<=state.wallet }
        fun summary() = listOf(moves,copies,boosted,exits,copyExtra,credit,direct,wallet,s.level,available(s),upgrades(s)).joinToString(",")
        var result: String?=null
        while (true) {
            now+=3000
            s=e.startFever(e.tick(s,now),now)
            if (!e.canSwipe(s,now)) {
                now=maxOf(now,s.nextChargeAt)
                s=e.tick(s,now)
            }
            if (now>=start+900000 && result==null) result=summary()
            if (now>=start+if (trace!=null) 3600000 else 900000) break
            val action=if (policy.startsWith("random")) s.rows[random.nextInt(s.rows.size)].id else if (e.rules.skillPlay) checkNotNull(e.playHint(s,now).id) else s.rhythm.plan?.takeIf { it.valid(e,s) }?.gap
                ?: (if (reach>0 && now+3000<start+900000) e.plans(s,now).firstOrNull()?.takeIf { it.second.sourceSlot<=reach }?.first else null)
                ?: checkNotNull(e.bestTarget(s,now))
            val row=s.rows.first { it.id==action }
            val o=checkNotNull(e.swipe(s,action,now))
            check(o.state.wallet-s.wallet==o.walletPaid)
            val earned=o.earned-o.catchUpPaid
            val prior=previousBase
            if (prior!=null && (row.event==EventCard.Otp || row.event==EventCard.Lotto)) {
                copies++
                if (crossed) exits++
                val plain=checkNotNull(e.swipe(s.copy(lastEarned=prior),action,now))
                val extra=earned-(plain.earned-plain.catchUpPaid)
                if (extra.signum()>0) {
                    boosted++
                    copyExtra+=extra
                }
            }
            previousBase=if (o.catchUpPaid.signum()>0) checkNotNull(clean.swipe(s,action,now)).state.lastEarned else null
            crossed=s.level<=s.prestigeRhythm.wallLevel && o.state.level>s.prestigeRhythm.wallLevel
            moves++
            credit+=o.catchUpPaid
            direct+=earned
            wallet+=o.walletPaid
            if (trace!=null) lines+=listOf(moves,now-start,row.event?:row.app?:row.kind,s.level,o.state.level,earned,
                o.catchUpPaid,o.reserveAdded,o.reserveReleased,o.walletPaid,o.state.wallet,o.state.runEarned,
                s.lastEarned,available(o.state),upgrades(o.state),o.judge?.comboAction ?: "-",e.mergeTargets(s).size).joinToString(",")
            s=o.state
        }
        trace?.writeText("move,ms,action,from,to,direct,credit,held,released,net,wallet,run,copyBase,apps,upgrades,comboAction,contacts\n"+lines.joinToString("\n",postfix="\n"))
        return checkNotNull(result)
    }

    @JvmStatic fun main(args: Array<String>) {
        val dir=File(args[1]).apply { mkdirs() }
        val states=File(args[0]).listFiles()!!.filter { it.extension=="json" }.sorted()
        require(states.isNotEmpty())
        val rows=states.parallelStream().map { file ->
            val (profile,seed,day,stamp)=file.nameWithoutExtension.split("-")
            val base=SaveCodec.decode(file.readText())
            val small=base.active.toMutableList()
            for (i in small.indices.reversed()) {
                if (small.size<=policies.getValue("live").minSlots(base)) break
                if (small[i] !in StarEvolution.relay.members) small.removeAt(i)
            }
            val output=mutableListOf<String>()
            val matched=day.toInt()%7==0
            for ((deck,apps) in listOf("original" to base.active,"small" to small)) {
                if (!matched && deck=="small") continue
                val initial=checkNotNull(policies.getValue("live").setDeck(base,apps))
                for (reach in listOf(0,5)) for ((policy,engine) in policies) {
                    if (engine.rules.skillPlay && (deck!="original" || reach!=0)) continue
                    if (!matched && policy in listOf("off","half")) continue
                    val trace=if (reach==0 && deck=="original" && ((profile=="Pass" && day=="119" && policy in listOf("live","off","play")) || (profile=="Ads" && day=="130" && policy in listOf("hint","hintPlay","hintMiss"))))
                        File(dir,"trace-$profile-$day-$seed-$policy.csv") else null
                    output+="$profile,$seed,$day,$deck,$reach,$policy,"+play(policy,engine,initial,stamp.toLong(),reach,trace)
                }
            }
            output
        }.toList().flatten()
        File(dir,"windows.csv").writeText("profile,seed,day,deck,reach,policy,moves,copies,boosted,exits,extra,credit,direct,wallet,level,apps,upgrades\n"+rows.joinToString("\n",postfix="\n"))
    }
}
