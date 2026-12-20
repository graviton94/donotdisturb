package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class ForecastPlanTest {
    private val e = Engine(RuleSet.growthV1())
    private val t = 100*DAY_MS
    private val s = checkNotNull(growthFixture(e,"plan",t))
    private fun obj(str: String) = Json.parseToJsonElement(str).jsonObject

    @Test fun bothDirectionsUseTheOriginalPairAndPayOnce() {
        for (first in listOf(2L,3L)) {
            val w = WebSession.growthV1(s,t)
            assertEquals("possible",obj(w.snapshot(t)).getValue("forecastPlan").jsonObject["phase"]!!.jsonPrimitive.content)
            val a = obj(w.swipe(first,t))
            assertFalse("planBonusPermille" in a)
            val ready = a.getValue("state").jsonObject.getValue("forecastPlan").jsonObject
            assertEquals("ready",ready.getValue("phase").jsonPrimitive.content)
            assertEquals("[1,4]",ready.getValue("matchIds").toString())
            val restored = SaveCodec.decode(SaveCodec.encode(w.state))
            val b = e.swipe(restored,5-first,t+3000,true)!!
            val noBonus = Engine(e.rules.copy(planPermille=0)).swipe(restored,5-first,t+3000,true)!!
            assertEquals(750,b.planBonusPermille)
            assertTrue(b.earned>noBonus.earned)
            assertNull(b.state.rhythm.plan)
            assertEquals(b.state,e.swipe(restored,5-first,t+3000)!!.state)
            assertEquals(750,obj(w.swipe(5-first,t+3000)).getValue("planBonusPermille").jsonPrimitive.int)
            assertFalse(obj(w.swipe(5-first,t+3000)).getValue("ok").jsonPrimitive.boolean)
        }
    }

    @Test fun noCarryToUnrelatedInputsOrChangedBoard() {
        val a = e.swipe(s,2,t)!!.state
        assertNull(e.swipe(a,6,t)!!.state.rhythm.plan)
        assertNull(e.setDeck(a,a.active.reversed())!!.rhythm.plan)
        for (bad in listOf(a.copy(pattern=listOf("alarm")),a.copy(challengeBoard=true),
            a.copy(rows=a.rows.map { if (it.id==1L) it.copy(id=999L) else it }))) {
            assertEquals(0,e.swipe(bad,3,t)!!.planBonusPermille)
        }
        for (bad in listOf(s.copy(challengeBoard=true),s.copy(swipes=2),s.copy(pattern=listOf("memo")),
            s.copy(rhythm=Rhythm(untilStage=1)),s.copy(rhythm=Rhythm(stageEnd=t+30000)),
            s.copy(swipes=110,energy=1))) assertTrue(e.plans(bad,t).isEmpty())
    }
}
