import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Each row is an independent counterfactual from an actual account, never a cumulative sale. */
internal fun secondDeck(folder: File,out: File) {
    require(screenOnly && simRules()==RuleSet.growthV1())
    val files=folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }
    require(files.isNotEmpty())
    val data=files.parallelStream().map { file ->
        val (profile,seed,day,time)=file.nameWithoutExtension.split("-")
        val t=time.toLong()
        val s=SaveCodec.decode(file.readText())
        val e=Engine(simRules())
        val relay=StarEvolution.relay
        check(relay.tier(s)==2)
        val shop=Shop(e)
        val planner=StarRoute(e)
        val base=playWindow(e,RunPoint(s,t),"Save",null,settled={})
        val budget=s.wallet/java.math.BigInteger.TEN
        val reinvest=rebuildProbe(e,s,relay.members,budget)
        val stronger=if (reinvest==s) base else playWindow(e,RunPoint(reinvest,t),"Save",null,settled={})
        val results=mutableListOf<List<Any?>>()
        for (set in listOf(StarEvolution.chain,StarEvolution.fever,StarEvolution.phoneGuard)) for (tier in 1..2) {
            val quote=planner.quote(s,set,tier)!!
            val pre=planner.preparation(s,quote)
            val route=quote.keepData
            val block=pre.blocked?.name ?: if (quote.shortfall>0) "budget" else ""
            fun record(status: String, mode: String, deck: List<String> = emptyList(), mutationLost: Boolean=false,
                       w: RunResult?=null, hits: Int=0, muted: RunResult?=null, rebuilt: RunResult?=null, extra: java.math.BigInteger?=null) {
                results+=listOf(profile,seed,day,set.id,tier,mode,status,s.account.credits,s.account.starVouchers,
                    pre.cost,route.data,route.units,quote.shortfall,quote.steps.size,
                    s.active.joinToString("+"),deck.joinToString("+"),mutationLost,
                    if (w==null) null else relay.tier(s.copy(active=deck)),
                    base.paid,w?.paid,muted?.paid,base.swipes,w?.swipes,base.fever,w?.fever,
                    base.triples,w?.triples,if (w==null) null else hits,w?.capped,budget,s.wallet-reinvest.wallet,
                    stronger.paid,extra,rebuilt?.paid,rebuilt?.swipes,rebuilt?.fever,rebuilt?.triples,
                    base.direct,w?.direct,muted?.direct,stronger.direct,rebuilt?.direct)
            }
            if (block.isNotEmpty()) {
                for (mode in listOf("replace","preserve")) record(block,mode)
                continue
            }
            var funded=s
            for ((id,n) in pre.ranks) {
                val (after,count)=e.upgradeMany(funded,id,n)
                check(count==n)
                funded=after
            }
            check(s.wallet-funded.wallet==pre.cost)
            for (step in quote.steps) {
                check(funded.account.stars(step.id)+1==step.star)
                funded=checkNotNull(if (step in route.dataSteps) shop.upgradePremium(funded,step.id)
                    else shop.useStarVoucher(funded,step.id))
            }
            check(s.account.credits-funded.account.credits==route.data && s.account.starVouchers-funded.account.starVouchers==route.units)
            val decks=StarDeck(e,funded)
            val normal=decks.candidate(set,tier,true) ?: decks.candidate(set,tier)
            val keep=decks.extend(set,tier,true) ?: decks.extend(set,tier)
            val played=mutableMapOf<List<String>,Triple<RunResult,Int,RunResult>>()
            for ((mode,deck) in listOf("replace" to normal,"preserve" to keep)) {
                if (deck==null) { record("slots",mode); continue }
                val active=checkNotNull(e.setDeck(funded,deck))
                check(set.tier(active)>=tier)
                val lost=decks.lostMutation(deck)!=null
                if (mode=="preserve") check(!lost && relay.tier(active)==2)
                val (window,hits,control)=played.getOrPut(deck) {
                    var hits=0
                    val w=playWindow(e,RunPoint(active,t),"Save",null,settled={ o ->
                        if (if (set==StarEvolution.chain) o.cascadeAddedBeforeScale.signum()>0
                            else (o.setGaugeAdded[set.id] ?: 0)>0) hits++
                    })
                    val mute=Engine(e.rules.copy(excludedSetForAudit=set.id))
                    val muted=playWindow(mute,RunPoint(active,t),"Save",null,settled={})
                    Triple(w,hits,muted)
                }
                val remaining=budget-checkNotNull(pre.cost)
                if (mode=="preserve" && remaining.signum()>=0) {
                    val extraApps=set.members.take(set.targets(tier).size)-relay.members.toSet()
                    val upgraded=rebuildProbe(e,active,extraApps,remaining)
                    val result=if (upgraded==active) window else playWindow(e,RunPoint(upgraded,t),"Save",null,settled={})
                    record("equipped",mode,deck,lost,window,hits,control,result,active.wallet-upgraded.wallet)
                } else record("equipped",mode,deck,lost,window,hits,control)
            }
        }
        results
    }.toList().flatten()
    csv(out,listOf("profile","seed","day","set","tier","mode","result","wallet","vouchers","cost_p","cost_data",
        "cost_units","shortfall","steps","original","deck","mutation_lost","relay","base_p","paid","muted_p",
        "base_swipes","swipes","base_fever","fever","base_triples","triples","hits","capped","budget_p","reinvest_cost","reinvest_p","extra_p","rebuilt_p",
        "rebuilt_swipes","rebuilt_fever","rebuilt_triples","base_direct","direct","muted_direct","reinvest_direct","rebuilt_direct"),data.asSequence())
}

internal fun secondSources(folder: File,out: File) {
    require(screenOnly && simRules()==RuleSet.growthV1())
    val rows=folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }.parallelStream().map { file ->
        val (profile,seed,day,time)=file.nameWithoutExtension.split("-")
        val s=SaveCodec.decode(file.readText())
        val e=Engine(simRules())
        var recovery=java.math.BigInteger.ZERO
        var carry=recovery
        var floor=recovery
        var goals=recovery
        var high=recovery
        var total=recovery
        var release=recovery
        var saved=recovery
        var earned=recovery
        val base=playWindow(e,RunPoint(s,time.toLong()),"Save",null,settled={ o ->
            total+=o.walletPaid
            earned+=o.earned
            high=maxOf(high,o.walletPaid)
            floor+=o.catchUpPaid
            carry+=o.prestigeCarryPaid
            goals+=o.lateChainPaid+o.frontierChainPaid
            recovery+=o.recoveryPaid
            saved+=o.reserveAdded
            release+=o.reserveReleased
        })
        check(total==base.paid && total==earned+goals+carry+recovery+release-saved)
        listOf(profile,seed,day,total,earned,floor,carry,goals,recovery,saved,release,high)
    }.toList()
    csv(out,listOf("profile","seed","day","total","earned","floor_in_earned","carry","goals","recovery",
        "reserve_added","reserve_released","max_swipe"),rows.asSequence())
}

internal fun collectionCost(folder: File,out: File) {
    val e=Engine(simRules())
    require(screenOnly && e.rules==RuleSet.growthV1())
    val planner=StarRoute(e)
    val rows=folder.listFiles()!!.filter { it.name.contains("-168-") && it.extension=="json" }.sortedBy { it.name }.flatMap { file ->
        val (profile,seed,day)=file.nameWithoutExtension.split("-")
        val s=SaveCodec.decode(file.readText())
        listOf(false,true).map { full ->
            val q=checkNotNull(planner.collection(s,full))
            check(q.members.map { it.id }.distinct().size==q.members.size)
            listOf(profile,seed,day,if (full) "all5" else "top",q.members.size,q.steps.size,
                q.members.count { it.gate==StarRoute.Gate.Acquire },s.account.credits,s.account.starVouchers,
                q.keepData.units,q.keepData.data,s.account.credits-q.keepData.data,q.steps.sumOf { it.data })
        }
    }
    csv(out,listOf("profile","seed","day","goal","apps","steps","absent","data","units","use_units","use_data","surplus","data_only"),rows.asSequence())
}
