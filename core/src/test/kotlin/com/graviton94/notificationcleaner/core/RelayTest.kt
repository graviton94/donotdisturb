package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class RelayTest {
    private val rules = RuleSet.growthV1()
    private val e = Engine(rules)
    private val now = 100 * DAY_MS
    private val relay = StarEvolution.relay
    private val cascade = StarEvolution.chain
    private val ids = (relay.members + cascade.members + listOf("memo","alarm","weather")).distinct()
    private val rows = listOf("memo","alarm","mail","weather","mail","alarm","memo").mapIndexed { i,id ->
        Row(i+1L,RowKind.App,id,count=1,threshold=rules.threshold)
    }
    private val state = e.newGame(now,3L,Backup(bestLevel=124,resets=6,cloud=Cloud(syncs=2))).copy(
        level=124,runEarned=rules.levelP(124),active=ids,appLevels=ids.associateWith { 80 },
        rows=rows,swipes=120,nextId=40).withAccount { it.copy(premium=ids.associateWith { 5 }) }

    @Test fun separatePhysicalBurstsAndSeparateReceipts() {
        fun without(id: String) = Engine(rules.copy(excludedSetForAudit=id)).swipe(state,4,now,true)!!.beats.filterIsInstance<Beat.Burst>()
        val hits = without("relay")
        assertTrue(hits.size>=3)
        val o = e.swipe(state,4,now,true)!!
        assertEquals(hits[1].earned*750.toBigInteger()/1000.toBigInteger(),o.relayAddedBeforeScale)
        assertEquals(without("cascade").drop(2).sumOf { it.earned*750.toBigInteger()/1000.toBigInteger() },o.cascadeAddedBeforeScale)
        assertEquals(o.state,e.swipe(state,4,now)!!.state)
        val w = WebSession.growthV1(state,now)
        val entries = Json.parseToJsonElement(w.swipe(4,now)).jsonObject.getValue("effectSources").jsonArray
            .map { it.jsonObject }.associateBy { it.getValue("id").jsonPrimitive.content }
        for ((id,extra) in listOf("relay" to o.relayAddedBeforeScale,"cascade" to o.cascadeAddedBeforeScale)) {
            assertTrue(extra.signum()>0)
            assertEquals(extra.toString(),entries.getValue(id).getValue("addedBeforeScaleP").jsonPrimitive.content)
        }
        val limited = Engine(rules.copy(fallBurstLimit=1)).swipe(state,4,now,true)!!
        assertEquals(0,limited.relayAddedBeforeScale.signum())
        assertEquals(0,limited.cascadeAddedBeforeScale.signum())
    }

    @Test fun sharedAnchorIsPricedOnceAndEquippedOnce() {
        val sets = listOf(relay,cascade)
        val bare = state.withAccount { it.copy(premium=emptyMap(),starVouchers=0) }
        val routes = StarRoute(e)
        val q = routes.pairs(bare,sets)!!
        assertEquals(3,q.members.size)
        assertEquals(9,q.steps.size)
        assertEquals(3,q.steps.count { it.id=="game_match" })
        val total = sets.sumOf { routes.quote(bare,it,1)!!.keepData.data }
        val overlap = q.steps.filter { it.id=="game_match" }.sumOf { it.data }
        assertEquals(total-overlap,q.keepData.data)
        val joint = starCombinations(e,state).single().jsonObject
        assertEquals(JsonPrimitive(false),joint["lowerBasePower"])
        assertEquals(1,joint.getValue("apps").jsonArray.count { it==JsonPrimitive("game_match") })
        assertEquals(2,joint.getValue("deckSynergies").jsonArray.size)
        assertEquals(state,SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test fun sharedMasteryStillRequiresEachPartnersOwnPeak() {
        val both = state.withAccount { it.copy(rankRecords=ids.associateWith { 200 }+("edit" to 99)) }
        assertEquals(750,relay.amount(both,true))
        assertEquals(900,cascade.amount(both,true))
        assertEquals(250,relay.amount(state.copy(active=ids-"game_dash"),true))
        assertEquals(0,relay.amount(state.copy(challengeBoard=true),true))
        assertNull(StarRoute(Engine(rules.copy(relay=null))).quote(state,relay,1))
        assertFalse(relay in StarEvolution.setsFor(RuleSet.live()))
        assertEquals(0,Engine(rules.copy(relay=null)).swipe(state,4,now,true)!!.relayAddedBeforeScale.signum())
    }
}
