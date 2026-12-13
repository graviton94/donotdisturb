import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Matched reallocations, never free stars. Missing targets leave the original budget intact. */
internal fun setRoutes(input: File, budgets: File, out: File) {
    require(screenOnly)
    val ledger = budgets.readLines().drop(1).map { it.split(",") }.associateBy { it.take(3).joinToString("-") }
    val files = input.walk().filter { it.name.startsWith("session-") && it.extension=="json" }.sortedBy { it.path }.toList()
    require(files.size==160)
    val rows = files.parallelStream().map { file ->
        val player = file.parentFile.name
        val (_,day,_,time) = file.nameWithoutExtension.split("-")
        val balance = ledger.getValue("$player-$day")
        val data = balance[5].toLong()
        val units = balance[8].toInt()
        val start = SaveCodec.decode(file.readText()).withAccount {
            it.copy(premium=emptyMap(),credits=data,creditsFree=data,creditsBought=0,creditsSpent=0,starVouchers=units)
        }
        val guard = StarEvolution.phoneGuard
        val ignition = StarEvolution.fever
        val cascade = StarEvolution.chain
        val strategies = linkedMapOf("hold" to emptyList(),"old" to listOf(StarEvolution.guard),
            "low" to listOf(guard),"arena" to listOf(ignition),"mail" to listOf(cascade),
            "both" to listOf(guard,ignition),"three" to listOf(guard,ignition,cascade))
        for (bp in listOf(100,200,400)) strategies["counter$bp"] = listOf(guard,ignition)
        strategies.map { (mode,sets) ->
            val e = Engine(RuleSet.growthV1().copy(phoneGuard=mode!="old",counterBp=mode.removePrefix("counter").toIntOrNull() ?: 0))
            val shop = Shop(e)
            val routes = StarRoute(e)
            var s = start
            fun invest(): String {
                if (sets.isEmpty()) return "hold"
                val q = checkNotNull(routes.pairs(start,sets))
                val prep = routes.preparation(start,q)
                prep.blocked?.let { return it.name }
                if (e.maxSlots(start)<q.members.size) return "slots"
                if (q.shortfall>0) return "budget"
                var temp = start
                for ((id,n) in prep.ranks) {
                    val (next,bought) = e.upgradeMany(temp,id,n)
                    check(bought==n)
                    temp = next
                }
                check(start.wallet-temp.wallet==prep.cost)
                for (step in q.steps) {
                    temp = checkNotNull(if (step in q.keepData.dataSteps) shop.upgradePremium(temp,step.id)
                                        else shop.useStarVoucher(temp,step.id))
                }
                check(units-temp.account.starVouchers==q.keepData.units && data-temp.account.credits==q.keepData.data)
                val planner = StarDeck(e,temp)
                val deck = planner.pairs(sets,true) ?: planner.pairs(sets,false) ?: return "deck"
                s = checkNotNull(e.setDeck(temp,deck))
                check(sets.all { it.tier(s)>0 })
                return "equipped"
            }
            val result = invest()
            var guardBp = 0
            var ignitionBp = 0
            var counters = 0
            var counterBp = 0
            var cascades = 0
            val w = playWindow(e,RunPoint(s,time.toLong()),"Save",null,settled={
                it.setGaugeAdded["counter"]?.let { bp -> counters++; counterBp += bp }
                guardBp += it.setGaugeAdded["firewall"] ?: 0
                ignitionBp += it.setGaugeAdded["ignition"] ?: 0
                if (it.cascadeAddedBeforeScale.signum()>0) cascades++
            })
            // In mixed decks, isolate only the defense component. Keep the other effects intact.
            val muted = if (result!="equipped") w else {
                val control = Engine(e.rules.copy(excludedSetForAudit=sets.first().id))
                playWindow(control,RunPoint(s,time.toLong()),"Save",null,settled={})
            }
            listOf(player,day,mode,result,data,units,data-s.account.credits,units-s.account.starVouchers,
                start.wallet-s.wallet,s.active.joinToString("+"),w.paid,w.swipes,w.triples,w.fever,guardBp,ignitionBp,cascades,muted.paid,muted.fever,muted.swipes,counters,counterBp)
        }
    }.toList().flatten()
    csv(out,listOf("player","day","mode","result","data","units","paid_data","paid_units","paid_p","deck",
        "earned","swipes","triples","fever_swipes","guard_bp","ignition_bp","cascades","muted_p","muted_fever","muted_swipes","counters","counter_bp"),rows.asSequence())
}
