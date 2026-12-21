package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class PlayHintTest {
    private val e = Engine(RuleSet.growthV1().copy(skillPlay=true))
    private val t = 100*DAY_MS
    private fun hint(w:WebSession) = Json.parseToJsonElement(w.hint(t)).jsonObject

    @Test fun openingLegacyAndRankedContractRemainIdOnly() {
        val start = e.newGame(t,5)
        for ((engine,s) in listOf(e to start, e to start.copy(swipes=7,challengeBoard=true),
            Engine(RuleSet.growthV1()) to start.copy(swipes=7))) {
            val result = hint(WebSession(engine,s,t))
            assertEquals(setOf("id"),result.keys)
            assertEquals(engine.tutorialTarget(s,t),result["id"]!!.jsonPrimitive.longOrNull)
        }
    }

    @Test fun reservedPairIsHonoredWithoutChangingPayout() {
        val start=checkNotNull(growthFixture(e,"plan",t))
        val state=e.swipe(start,2,t)!!.state
        val a=WebSession(e,state,t)
        val b=WebSession(e,state,t)
        val result=hint(a)
        assertEquals("finish",result["kind"]!!.jsonPrimitive.content)
        assertEquals(3L,result["id"]!!.jsonPrimitive.long)
        assertEquals(state.swipes,result["atSwipe"]!!.jsonPrimitive.int)
        assertEquals(listOf(1L,4L),result["matchIds"]!!.jsonArray.map { it.jsonPrimitive.long })
        assertEquals(result,hint(a))
        assertEquals(b.swipe(3,t),a.swipe(3,t))
        assertEquals(b.state,a.state)
        assertNotEquals("finish",e.playHint(state.copy(swipes=state.swipes+1),t).kind)
        assertNull(e.playHint(state.copy(energy=0,freeSwipes=0,swipes=100),t).id)
    }

    @Test fun burstCueMatchesVisibleNeighbors() {
        val s=e.newGame(t,5).copy(swipes=7)
        val h=e.playHint(s,t)
        assertEquals("burst",h.kind)
        val i=s.rows.indexOfFirst { it.id==h.id }
        assertEquals(listOf(s.rows[i-1].id,s.rows[i+1].id),h.matchIds)
        val o=e.swipe(s,h.id!!,t,true)!!
        assertTrue(o.beats.any { it is Beat.Burst && it.row.id in h.matchIds })
    }
}
