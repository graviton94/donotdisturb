import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/** Reuse the exact RelayDeckWindow clocks and actions. Replay both policies through the same production settlement. */
internal fun copyAudit(folder: File, out: File) {
    val rules=RuleSet.growthV1()
    val engine=Engine(rules)
    val cleanEngine=Engine(rules.copy(directCardCopy=true))
    val states=folder.listFiles()!!.filter { it.extension=="json" && it.name.split("-")[2].toInt()%7==0 }.sortedBy { it.name }
    require(states.isNotEmpty())
    val records=states.parallelStream().map { file ->
        val (profile,_,day,stamp)=file.nameWithoutExtension.split("-")
        val base=SaveCodec.decode(file.readText())
        val small=base.active.toMutableList()
        for (i in small.indices.reversed()) {
            if (small.size<=engine.minSlots(base)) break
            if (small[i] !in StarEvolution.relay.members) small.removeAt(i)
        }
        val rows=mutableListOf<List<Any>>()
        for ((label,deck) in listOf("original" to base.active,"small" to small)) {
            val initial=checkNotNull(engine.setDeck(base,deck))
            check(StarEvolution.relay.tier(initial)==2)
            for (reach in listOf(0,5)) for (exclude in listOf(false,true)) {
                val policy=if (exclude) cleanEngine else engine
                val noPlanPay=Engine(policy.rules.copy(planPermille=0))
                var s=initial
                var now=stamp.toLong()
                val end=now+900000L
                var cleanLast: BigInteger?=null
                var moves=0; var wins=0; var levelUps=0; var warnings=0; var hidden=0
                var paid=0; var masked=0; var capped=0
                var copies=0; var amplified=0
                var direct=BigInteger.ZERO; var wallet=BigInteger.ZERO; var support=BigInteger.ZERO
                var replayed=BigInteger.ZERO
                while (true) {
                    now+=3000
                    s=engine.startFever(engine.tick(s,now),now)
                    if (!engine.canSwipe(s,now)) {
                        now=maxOf(now,s.nextChargeAt)
                        s=engine.tick(s,now)
                    }
                    if (now>=end) break
                    val option=engine.plans(s,now).firstOrNull()
                    if (option!=null && s.rhythm.untilStage in 2..4) {
                        warnings++
                        val count=if (s.rows.count { it.kind==RowKind.Spam }>=3) maxOf(3,option.second.sourceSlot) else 5
                        if (option.second.sourceSlot==count && s.rhythm.untilStage<count) hidden++
                    }
                    val action=s.rhythm.plan?.takeIf { it.valid(engine,s) }?.gap
                        ?: option?.takeIf { it.second.sourceSlot<=reach && now+3000<end }?.first
                        ?: checkNotNull(engine.bestTarget(s,now))
                    val o=checkNotNull(policy.swipe(s,action,now))
                    if (o.planBonusPermille>0) {
                        wins++
                        if (o.state.level>s.level) levelUps++
                        val neutral=checkNotNull(noPlanPay.swipe(s,action,now))
                        when {
                            o.walletPaid>neutral.walletPaid -> paid++
                            neutral.catchUpPaid.signum()>0 -> masked++
                            o.capped.signum()>0 -> capped++
                        }
                    }
                    val event=s.rows.first { it.id==action }.event
                    if (!exclude && cleanLast!=null && event in listOf(EventCard.Otp,EventCard.Lotto)) {
                        copies++
                        val clean=checkNotNull(engine.swipe(s.copy(lastEarned=cleanLast),action,now))
                        val diff=o.earned-o.catchUpPaid-(clean.earned-clean.catchUpPaid)
                        if (diff.signum()>0) { amplified++; replayed+=diff }
                    }
                    support+=o.catchUpPaid
                    direct+=o.earned-o.catchUpPaid
                    wallet+=o.walletPaid
                    cleanLast=if (!exclude && o.catchUpPaid.signum()>0)
                        checkNotNull(cleanEngine.swipe(s,action,now)).state.lastEarned else null
                    s=o.state
                    moves++
                }
                rows+=listOf(profile,day,label,reach,exclude,moves,wins,levelUps,warnings,hidden,paid,masked,capped,copies,amplified,replayed,support,direct,wallet,s.level)
            }
        }
        rows
    }.toList().flatten()
    csv(out,"profile,day,deck,reach,exclude,moves,wins,levelUps,warnings,hidden,paid,masked,capped,copies,amplified,replayed,support,directP,walletP,level".split(","),records.asSequence())
}
