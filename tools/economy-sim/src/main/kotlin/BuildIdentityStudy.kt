import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

/** Frozen opening deck, no spending during the window. Comparisons are paired inside each build. */
object BuildIdentityStudy {
    private val rules = RuleSet.growthV1().copy(skillPlay=true)
    private val e = Engine(rules)

    private fun build(s: GameState, set: StarSet, tier: Int): GameState? {
        val route=StarRoute(e)
        val q=route.quote(s,set,tier) ?: return null
        val prep=route.preparation(s,q)
        if (prep.blocked!=null || q.shortfall>0) return null
        val shop=Shop(e)
        var funded=s
        for ((id,n) in prep.ranks) {
            val (next,done)=e.upgradeMany(funded,id,n)
            check(done==n)
            funded=next
        }
        for (step in q.steps) funded=checkNotNull(if(step in q.keepData.dataSteps)
            shop.upgradePremium(funded,step.id) else shop.useStarVoucher(funded,step.id))
        val planner=StarDeck(e,funded)
        val deck=planner.extend(set,tier,true) ?: planner.extend(set,tier) ?: return null
        return checkNotNull(e.setDeck(funded,deck)).also {
            check(StarEvolution.relay.tier(it)==2 && set.tier(it)>=tier)
        }
    }

    private fun choose(engine:Engine,s:GameState,t:Long,kind:String,hint:Long):Long {
        if (s.rhythm.plan!=null || s.rhythm.setup!=null) return hint
        val r=s.rows
        return when (kind) {
            "firewall" -> if (s.guardWait==0 && !engine.feverActive(s,t) && s.freeSwipes==0 && !engine.stageLive(s,t))
                engine.mergeTargets(s).firstOrNull { it.kind==RowKind.Spam }?.id ?: hint else hint
            "relay" -> engine.plans(s,t).firstOrNull()?.first ?: hint
            "cascade" -> engine.mergeTargets(s).firstOrNull { row ->
                val i=r.indexOf(row)
                i>=2 && i+2<r.size && r[i-2].kind==RowKind.App && r[i+2].app==r[i-2].app
            }?.id ?: hint
            "game_blocks","game_monster" -> engine.mergeTargets(s).firstOrNull { row ->
                r[r.indexOf(row)-1].app==kind
            }?.id ?: hint
            else -> hint
        }
    }

    private fun play(initial:GameState,t:Long,id:String,mode:String,audit:Boolean=false):String {
        val engine=when(mode) {
            "clean" -> Engine(rules.copy(directCardCopy=true))
            "hold" -> Engine(rules.copy(directCardCopy=true))
            "pilot" -> Engine(rules.copy(relayPair=true))
            "drop" -> Engine(rules.copy(directCardCopy=true,relayPair=true))
            "mute" -> Engine(rules.copy(mutePlayForAudit=id))
            "link","prefer" -> Engine(rules.copy(mutationLinks=true))
            else -> e
        }
        var s=initial
        var now=t
        var visible=0; var linked=0; var empty=0; var linkBurst=0; var conflicts=0
        var held=0; var rescued=0; var otp=0; var lotto=0; var afterSupport=0
        var heldLast=false; var drops=0; var supported=false; var wallet=BigInteger.ZERO; var credit=BigInteger.ZERO
        var peak=BigInteger.ZERO
        var direct=BigInteger.ZERO
        var moves=0; var changes=0; var triples=0; var hits=0; var follow=0; var aimed=0
        var fever=0; var starts=0; var cells=0; var steps=0; var gauge=0; var offered=0; var capped=0
        while (now<t+900000) {
            now+=1200
            s=engine.tick(s,now)
            if (!engine.canSwipe(s,now) && s.feverGaugeBp<10000) {
                now=maxOf(now,s.nextChargeAt)
                s=engine.tick(s,now)
            }
            if (now>=t+900000) break
            val active=engine.startFever(s,now)
            if (active!==s) starts++
            val hint=checkNotNull(engine.playHint(active,now).id)
            val options=if (engine.rules.mutationLinks) engine.mutationLinks(active,now) else emptyList()
            if(options.isNotEmpty()) {
                visible++
                if(e.mergeTargets(active).isEmpty()) empty++ else conflicts++
            }
            val pick=when {
                mode=="focus" -> choose(engine,active,now,id,hint)
                mode=="prefer" && options.isNotEmpty() && active.rhythm.plan==null && active.rhythm.setup==null ->
                    options.firstOrNull { it.rowId==hint }?.rowId ?: options.first().rowId
                else -> hint
            }
            if (pick!=hint) changes++
            val o=checkNotNull(engine.swipe(active,pick,now,true))
            val b=o.beats.filterIsInstance<Beat.Burst>()
            check(o.mutationLink==options.firstOrNull { it.rowId==pick })
            if(o.mutationLink!=null) {
                linked++
                if(b.firstOrNull()?.row?.id==o.mutationLink!!.upper) linkBurst++
            }
            if (audit) {
                val card=active.rows.single { it.id==pick }.event
                if (card==EventCard.Otp || card==EventCard.Lotto) {
                    if (card==EventCard.Otp) otp++ else lotto++
                    if (supported) afterSupport++
                }
                supported=o.catchUpPaid.signum()>0
                if (supported && mode!="live" && mode!="pilot") check(o.state.lastEarned<=o.earned-o.catchUpPaid)
                check(o.state.wallet-active.wallet==o.walletPaid)
                wallet+=o.walletPaid
                credit+=o.catchUpPaid
                drops+=o.relayDrops
                if (heldLast && o.followAddedBeforeScale.signum()>0) rescued++
                heldLast=mode=="hold" && active.cascadeReady && !heldLast && o.forecastHit && b.size in 1..2
                if (heldLast) held++
            }
            peak=peak.max(o.earned-o.catchUpPaid)
            moves++
            if (b.size>=3) triples++
            if (o.fever) fever++
            if (o.capped.signum()>0) capped++
            if (id in o.effectSources || b.any { it.valueApp==id }) hits++
            if (o.followAddedBeforeScale.signum()>0) follow++
            if (active.cascadeReady) {
                offered++
                if (o.forecastHit && b.size>=2) aimed++
            }
            gauge+=o.setGaugeAdded[id] ?: 0
            cells+=o.guardRefund
            steps+=o.relaySteps
            direct+=o.earned-o.catchUpPaid
            val lock=if (b.isEmpty()) 500L else minOf(6000L,1500L+500L*b.size)
            s=if(o.fever) o.state.protectPlayback(lock) else o.state
            if (heldLast) s=s.copy(cascadeReady=true)
            now+=lock
        }
        return listOf(mode,moves,changes,triples,hits,follow,offered,aimed,fever,starts,cells,steps,gauge,capped,visible,linked,empty,linkBurst,conflicts,peak,direct).joinToString(",") +
            if (audit) ",$held,$rescued,$otp,$lotto,$afterSupport,$wallet,$credit,${s.level},$drops" else ""
    }

    @JvmStatic fun main(args:Array<String>) {
        val audit=args.drop(1)==listOf("--settlement")
        require(args.size==1 || audit)
        println("profile,day,id,tier,mode,moves,changes,triples,hits,follow,offered,aimed,fever,starts,cells,steps,gauge,capped,visible,linked,empty,linkBurst,conflicts,peak,direct" +
            if (audit) ",held,rescued,otp,lotto,afterSupport,wallet,credit,level,drops" else "")
        // Fixed high-rank sandboxes cover both mutation families, not acquisition feasibility.
        val t=100*DAY_MS
        if (!audit) for ((kind,app) in listOf("linkMedia" to "game_blocks","linkDaily" to "game_monster")) {
            val template=checkNotNull(growthFixture(Engine(rules.copy(mutationLinks=true)),kind,t))
            for(seed in 1..20) {
                val s=template.copy(rng=e.newGame(t,seed.toLong()).rng)
                check(PrestigeExchange.activeMutation(rules,s)?.appId==app)
                for(mode in listOf("live","link","prefer","mute","focus","zero")) {
                    val start=when (mode) {
                        "mute" -> s.withAccount { it.copy(prestigeExchange=it.prestigeExchange?.copy(mutation=null)) }
                        "zero" -> s.withAccount { it.copy(premium=emptyMap()) }
                        else -> s
                    }
                    println("Fixture,$seed,$app,1,"+play(start,t,app,mode))
                }
            }
        }
        File(args.first()).listFiles()!!.filter { it.extension=="json" && it.nameWithoutExtension.split("-")[2].toInt()%7==0 }
            .parallelStream().sorted().map { f ->
                val (profile,_,day,time)=f.nameWithoutExtension.split("-")
                val s=SaveCodec.decode(f.readText())
                val t=time.toLong()
                val results=mutableListOf<String>()
                fun compare(start:GameState,id:String,tier:Int,members:List<String>) {
                    fun run(mode:String,state:GameState=start) {
                        results.add("$profile,$day,$id,$tier,"+play(state,t,id,mode,audit))
                    }
                    run("live")
                    if (audit) {
                        run("clean")
                        if (id=="cascade") {
                            run("hold")
                            run("drop")
                            run("pilot")
                        }
                        return
                    }
                    if(id in MutationTrials.choices) {
                        run("link")
                        run("prefer")
                        run("mute",start.withAccount { it.copy(prestigeExchange=it.prestigeExchange?.copy(mutation=null)) })
                    } else run("mute")
                    if(id!="ignition") run("focus")
                    run("zero",start.withAccount { it.copy(premium=it.premium-members.toSet()) })
                }
                check(StarEvolution.relay.tier(s)==2)
                compare(s,"relay",2,StarEvolution.relay.members)
                for (set in listOf(StarEvolution.chain,StarEvolution.phoneGuard,StarEvolution.fever)) for (tier in 1..2) {
                    val loaded=build(s,set,tier) ?: continue
                    compare(loaded,set.id,tier,set.members.take(set.targets(tier).size))
                }
                val app=s.account.prestigeExchange?.mutation?.app
                if (app!=null) compare(s,app,if(PrestigeExchange.activeMutation(rules,s)!=null) 1 else 0,listOf(app))
                results.joinToString("\n")
            }.forEachOrdered { println(it) }
    }
}
