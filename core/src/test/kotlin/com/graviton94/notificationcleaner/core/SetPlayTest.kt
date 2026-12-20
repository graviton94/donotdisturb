package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class SetPlayTest {
    private val rules = RuleSet.growthV1()
    private val e = Engine(rules)
    private val now = 100 * DAY_MS
    private fun load(kind: String) = checkNotNull(growthFixture(e,kind+"Play",now))
    private fun swipe(s: GameState) = checkNotNull(e.swipe(s,4,now,true))

    @Test fun guardCostsARealCellAndCannotFeedItself() {
        val s = load("guard")
        val first = swipe(s)
        assertEquals(1,first.guardRefund)
        assertEquals(3,first.state.guardWait)
        assertEquals(s.energy,first.state.energy)
        val again = SaveCodec.decode(SaveCodec.encode(first.state)).copy(rows=s.rows)
        assertEquals(0,swipe(again).guardRefund)
        assertEquals(3,swipe(again).state.guardWait)
        assertEquals(2,e.swipe(again,1,now)!!.state.guardWait)
        assertEquals(0,swipe(s.copy(freeSwipes=1)).guardRefund)
        assertEquals(0,swipe(e.startFever(s,now)).guardRefund)
        assertEquals(0,swipe(s.copy(challengeBoard=true)).guardRefund)
        val low = s.withAccount { it.copy(premium=s.active.associateWith { 3 }) }
        assertEquals(5,swipe(low).state.guardWait)
        val result = Json.parseToJsonElement(WebSession.growthV1(s,now).swipe(4,now)).jsonObject
        assertTrue(result.getValue("effectSources").jsonArray.any { it.jsonObject["refundedCells"]==JsonPrimitive(1) })
    }

    @Test fun forecastNeverOverflowsIntoNextGoal() {
        val s = load("relay")
        assertEquals(2,swipe(s).relaySteps)
        assertEquals(0,swipe(s.copy(swipes=121)).relaySteps)
        val end = swipe(s.copy(boardGoal=BoardGoal(1,20)))
        assertEquals(1,end.relaySteps)
        assertEquals(BoardGoal(2),end.state.boardGoal)
    }

    @Test fun cascadeNeedsTwoSuccessesAndBreaksOnMiss() {
        val s = load("cascade")
        val first = swipe(s)
        assertTrue(first.state.cascadeReady)
        assertEquals(0,first.followAddedBeforeScale.signum())
        val again = SaveCodec.decode(SaveCodec.encode(first.state)).copy(rows=s.rows)
        assertTrue(swipe(again).followAddedBeforeScale.signum()>0)
        assertFalse(e.swipe(again,1,now)!!.state.cascadeReady)
        assertFalse(e.setDeck(again,s.active.reversed())!!.cascadeReady)
    }

    @Test fun playReceiptsAndOptionalRules() {
        val s = load("guard")
        val noPlay = Engine(rules.copy(setPlay=false))
        assertEquals(0,noPlay.swipe(s,4,now)!!.guardRefund)
        assertEquals(0,swipe(s.copy(rows=s.rows.take(4))).guardRefund)
        assertEquals(0,swipe(s.copy(guardWait=1)).guardRefund)
        val relay = load("relay")
        val w = WebSession.growthV1(relay,now)
        val receipt = Json.parseToJsonElement(w.swipe(4,now)).jsonObject
        assertTrue(receipt.getValue("effectSources").jsonArray.any { it.jsonObject["extraGoalSteps"]==JsonPrimitive(2) })
        val c = load("cascade").copy(cascadeReady=true)
        val out = swipe(c)
        val control = noPlay.swipe(c,4,now,true)!!
        assertEquals(control.cascadeAddedBeforeScale+out.followAddedBeforeScale,out.cascadeAddedBeforeScale)
        assertEquals(out.state,e.swipe(c,4,now)!!.state)
    }

    @Test fun feverLocksTimeAtStart() {
        val s = load("ignition")
        assertEquals(16000L,e.startFever(s,now).feverUntil-now)
        val low = s.withAccount { it.copy(premium=s.active.associateWith { 3 }) }
        assertEquals(13000L,e.startFever(low,now).feverUntil-now)
        assertEquals(0L,SetPlay.read(rules,s.copy(challengeBoard=true)).feverExtraMs)
    }
}
