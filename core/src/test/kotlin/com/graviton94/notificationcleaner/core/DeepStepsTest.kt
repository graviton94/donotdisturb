package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class DeepStepsTest {
    private val r = RuleSet.growthV1()
    private val e = Engine(r)
    private val now = 100 * DAY_MS
    private val set = StarEvolution.guard
    private fun state(rank: Int, stars: Int = 5): GameState {
        val ids = set.members + listOf("memo","alarm","weather","music","calc")
        return e.newGame(now,5).copy(level=124,runEarned=r.levelP(124),swipes=120,
            appLevels=ids.associateWith { 80 },active=ids,nextId=10,
            rows=listOf(Row(1,RowKind.App,"flash"),Row(2,RowKind.Spam),Row(3,RowKind.App,"alarm")))
            .withAccount { it.copy(premium=set.members.associateWith { stars },rankRecords=set.members.associateWith { rank }) }
    }

    @Test fun eachAbilityPaysTwoLargerSteps() {
        for ((id,curve) in StarEvolution.curves) {
            val d = curve.values.zipWithNext { a,b -> b-a }
            assertTrue(d[2]>d[1] && d[4]>d[3], id)
        }
        val zero = state(80,0)
        for ((id,_) in StarEvolution.curves) for (stars in 0..5) {
            val s=zero.withAccount { it.copy(premium=mapOf(id to stars)) }
            val display = buildJsonObject { with(StarContract) { display(r,s,id) } }.getValue("starDisplay").jsonObject
            if (stars==5) { assertNull(display["breakpoint"]); continue }
            val goal=display.getValue("breakpoint").jsonObject
            val target=if (stars<3) 3 else 5
            val app=Catalog.app(id)
            assertEquals(StarContract.step(r,id,target),goal["effect"])
            assertEquals((stars+1..target).sumOf { r.premiumCost(app,it) },goal.getValue("dataTotal").jsonPrimitive.long)
            assertEquals((stars+1..target).sumOf { GrowthPath.units(app.tier,it) },goal.getValue("ticketTotal").jsonPrimitive.int)
        }
    }

    @Test fun repeatedStepsDoNotChangeEarlyIncomeOrPrices() {
        val old = r.copy(deepSteps=false)
        for (rank in 1..149) assertEquals(old.extraSteps(rank),r.extraSteps(rank))
        assertEquals(listOf(8,9,9,11,12,14,20),listOf(149,150,199,200,250,300,500).map(r::extraSteps))
        for (app in Catalog.forRules(r)) for (n in listOf(150,200,300,500,600,1000)) {
            assertTrue(r.appMilestonePermille(app,n,Backup())>old.appMilestonePermille(app,n,Backup()))
            assertEquals(old.upgradePrice(app,n),r.upgradePrice(app,n))
        }
        assertEquals(8,RuleSet.live().copy(starMode=StarMode.PathTen).extraSteps(500))
    }

    @Test fun weakestMemberGatesMasteryAndCannotLendItToAnotherApp() {
        for ((rank,depth) in listOf(99 to 0,100 to 1,199 to 1,200 to 2,399 to 2,400 to 3,800 to 4)) {
            val s = state(rank)
            assertEquals(depth,set.depth(s))
            assertEquals(85,set.amount(s))
            assertEquals(set.boosted(depth),set.amount(s,true))
            assertEquals(0,set.amount(s.copy(active=s.active-"flash"),true))
            assertEquals(0,set.amount(s.copy(challengeBoard=true),true))
        }
        val s=state(400)
        assertEquals(1,set.depth(s.withAccount { it.copy(rankRecords=it.rankRecords+("phone" to 150)) }))
        assertEquals(85,set.amount(s.withAccount { it.copy(premium=it.premium+("phone" to 4)) },true))
        val peak = state(80).copy(appLevels=s.appLevels.mapValues { 200 })
        val fresh=s.withAccount { GrowthPath.seal(r,peak) }
        assertEquals(2,set.depth(SaveCodec.decode(SaveCodec.encode(fresh))))
    }

    @Test fun realGaugeAndPreviewAgreeAndNeverOverflow() {
        val s=state(200)
        val old=Engine(RuleSet.oldSets())
        val w=oldSession(s,now)
        val preview=Json.parseToJsonElement(w.deckPreview(s.active)).jsonObject
        val plan=preview.getValue("starPlans").jsonArray.map { it.jsonObject }
            .single { it["id"]==JsonPrimitive(set.id) && it["tier"]==JsonPrimitive(2) }
        assertEquals(400,plan.getValue("mastery").jsonObject.getValue("nextPeak").jsonPrimitive.int)
        assertEquals(102,plan.getValue("value").jsonPrimitive.int)
        val swipe=old.swipe(s,2,now,true)!!
        assertEquals(102,swipe.setGaugeAdded[set.id])
        val receipt=Json.parseToJsonElement(w.swipe(2,now)).jsonObject
        val source=receipt.getValue("effectSources").jsonArray.single { it.jsonObject["id"]==JsonPrimitive(set.id) }.jsonObject
        assertEquals(plan["value"],source["value"])
        assertEquals(10000,old.swipe(s.copy(feverGaugeBp=9999),2,now,true)!!.state.feverGaugeBp)
        assertNull(old.swipe(s.copy(freeSwipes=1),2,now,true)!!.setGaugeAdded[set.id])
    }

    @Test fun masteryGrowsSharesAndLeavesCountsAlone() {
        fun deep(id: String): Pair<StarSet,GameState> {
            val set=StarEvolution.set(e.rules,id)
            return set to state(200).copy(active=set.members,appLevels=set.members.associateWith { 200 }).withAccount { it.copy(premium=set.members.associateWith { 5 }) }
        }
        for ((id,shown,used) in listOf(Triple("ignition",3600,"blaze" to 3600),Triple("cascade",900,"rate" to 900),Triple("firewall",3,"battery" to 3),Triple("relay",2,"reply" to 2))) {
            val (set,s)=deep(id)
            assertEquals(shown,set.amount(s,true),id)
            assertEquals(used.second,SetPlay.read(e.rules,s).perk(used.first),id)
            val plan=Json.parseToJsonElement(WebSession.growthV1(s,now).deckPreview(s.active)).jsonObject.getValue("starPlans").jsonArray
                .map { it.jsonObject }.single { it["id"]==JsonPrimitive(id) && it["tier"]==JsonPrimitive(2) }
            assertEquals(shown,plan.getValue("value").jsonPrimitive.int)
            assertEquals(set.deepens,"mastery" in plan)
        }
    }
}
