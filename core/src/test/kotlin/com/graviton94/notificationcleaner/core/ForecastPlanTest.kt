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

    @Test fun relayCopiesOnlyTheNextMoveAndHonorsBothStarThresholds() {
        val full = checkNotNull(growthFixture(e,"planRelay",t))
        val low = full.withAccount { it.copy(premium=mapOf("game_match" to 3,"edit" to 3)) }
        val plain = full.withAccount { it.copy(premium=emptyMap()) }
        assertEquals(listOf(3,4,5),listOf(plain,low,full).map(e::planReach))
        for ((slot,moves) in listOf(3 to 19,4 to 18,5 to 17)) {
            for (deck in listOf(plain,low,full)) {
                val start = deck.copy(swipes=moves)
                val plan = e.plans(start,t).firstOrNull { it.first==2L }?.second
                if (slot>e.planReach(start)) {
                    assertNull(plan)
                    continue
                }
                assertEquals(slot,plan?.sourceSlot)
                val original = (0..4).map { e.forecast(start,it) }
                val prepared = e.swipe(start,2,t)!!.state
                val restored = SaveCodec.decode(SaveCodec.encode(prepared))
                assertEquals("game_match",e.forecast(restored))
                assertEquals(original.subList(2,5),(1..3).map { e.forecast(restored,it) })
                val finish = e.swipe(restored,3,t+3000)!!
                assertTrue(finish.forecastHit)
                assertEquals(750,finish.planBonusPermille)
                assertEquals(original[2],e.forecast(finish.state))
                assertNull(finish.state.rhythm.plan)
                assertEquals(0,e.swipe(restored,6,t+3000)!!.planBonusPermille)
            }
        }
        assertNull(e.plans(full.copy(swipes=11),t).firstOrNull { it.first==2L })
        val w = WebSession.growthV1(full,t)
        assertEquals(5,obj(w.snapshot(t)).getValue("forecastPlan").jsonObject.getValue("sourceSlot").jsonPrimitive.int)
        val ready = obj(w.swipe(2,t)).getValue("state").jsonObject
        assertEquals("game_match",ready.getValue("nextRefill").jsonArray.first().jsonPrimitive.content)
        assertEquals("ready",ready.getValue("forecastPlan").jsonObject.getValue("phase").jsonPrimitive.content)
    }

    @Test fun stageWarningDoesNotConsumeAForecastSlotOrPayEarly() {
        val start = checkNotNull(growthFixture(e,"planStage",t))
        val w = WebSession.growthV1(start,t)
        fun checkLane(state: JsonObject, phase: String, countdown: Int, app: String) {
            val plan = state.getValue("forecastPlan").jsonObject
            assertEquals(phase,plan.getValue("phase").jsonPrimitive.content)
            assertEquals(5,plan.getValue("sourceSlot").jsonPrimitive.int)
            val stage = state.getValue("specialStage").jsonObject
            assertEquals(countdown,stage.getValue("startsInSwipes").jsonPrimitive.int)
            assertEquals(0L,stage.getValue("activeMs").jsonPrimitive.long)
            val slots = state.getValue("nextRefill").jsonArray
            assertEquals(5,slots.size)
            assertEquals(app,slots[if (phase=="ready") 0 else 4].jsonPrimitive.content)
        }
        for (left in 2..4) {
            val state = start.copy(rhythm=Rhythm(untilStage=left))
            checkLane(obj(WebSession.growthV1(state,t).snapshot(t)),"possible",left,"game_match")
        }
        val a = obj(w.swipe(2,t))
        checkLane(a.getValue("state").jsonObject,"ready",1,"game_match")
        val b = obj(w.swipe(3,t+3000))
        assertEquals(750,b.getValue("planBonusPermille").jsonPrimitive.int)
        assertFalse("stageBonusPermille" in b)
        val after = b.getValue("state").jsonObject
        assertFalse("forecastPlan" in after)
        val live = after.getValue("specialStage").jsonObject
        assertEquals(30000L,live.getValue("activeMs").jsonPrimitive.long)
        assertEquals(5,live.getValue("bonusLeft").jsonPrimitive.int)
    }
}
