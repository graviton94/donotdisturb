import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Old late-game accounts. Compare a single perk on/off, keeping the set itself and every price. */
internal fun setPlayStudy(folder: File, out: File) {
    val rules = simRules()
    require(screenOnly && rules==RuleSet.growthV1())
    val files = folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }
    check(files.isNotEmpty())
    val rows = files.parallelStream().map { file ->
        val (profile,seed,day,time) = file.nameWithoutExtension.split("-")
        val s = SaveCodec.decode(file.readText())
        val engine = Engine(rules)
        val planner = StarRoute(engine)
        val shop = Shop(engine)
        val results = mutableListOf<List<Any>>()
        fun compare(set: StarSet, start: GameState, policy: String) {
            val control = Engine(rules.copy(mutePlayForAudit=set.id))
            val point = RunPoint(start,time.toLong())
            val before = playWindow(control,point,policy,null,settled={})
            var cells = 0
            var steps = 0
            var follows = 0
            var starts = 0
            var inFever = false
            var cleared = 0
            val after = playWindow(engine,point,policy,null,settled={ o ->
                if (o.fever && !inFever) starts++
                inFever = o.fever
                if (o.beats.filterIsInstance<Beat.Swiped>().firstOrNull()?.row?.kind==RowKind.Spam) cleared++
                cells += o.guardRefund
                steps += o.relaySteps
                if (o.followAddedBeforeScale.signum()>0) follows++
            })
            results += listOf(profile,seed,day,set.id,set.tier(start),policy,before.swipes,after.swipes,
                before.fever,after.fever,starts,cleared,cells,steps,follows,before.direct,after.direct)
        }
        check(StarEvolution.relay.tier(s)==2)
        compare(StarEvolution.relay,s,"Save")
        for (set in listOf(StarEvolution.chain,StarEvolution.fever,StarEvolution.phoneGuard)) for (tier in 1..2) {
            val quote = planner.quote(s,set,tier) ?: continue
            val pre = planner.preparation(s,quote)
            if (pre.blocked!=null || quote.shortfall>0) continue
            val route = quote.keepData
            var funded = s
            for ((id,n) in pre.ranks) {
                val (next,count) = engine.upgradeMany(funded,id,n)
                check(count==n)
                funded=next
            }
            for (step in quote.steps) funded = checkNotNull(if (step in route.dataSteps)
                shop.upgradePremium(funded,step.id) else shop.useStarVoucher(funded,step.id))
            val plannerDeck = StarDeck(engine,funded)
            val deck = plannerDeck.extend(set,tier,true) ?: plannerDeck.extend(set,tier) ?: continue
            val equipped = checkNotNull(engine.setDeck(funded,deck))
            check(set.tier(equipped)>=tier && StarEvolution.relay.tier(equipped)==2)
            compare(set,equipped,"Save")
            if (set.id=="firewall") compare(set,equipped,"Guard")
        }
        results
    }.toList().flatten()
    csv(out,"profile,seed,day,set,tier,policy,oldMoves,moves,oldFever,fever,starts,spam,cells,steps,follows,oldP,p".split(","),rows.asSequence())
}
