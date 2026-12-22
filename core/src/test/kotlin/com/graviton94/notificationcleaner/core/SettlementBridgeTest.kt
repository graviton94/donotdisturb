package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*
import kotlinx.serialization.json.*

class SettlementBridgeTest {
    private val now = 100 * DAY_MS
    private val rules = RuleSet.growthV1().copy(skillPlay = true, relayPair = true, directCardCopy = true)
    private val e = Engine(rules)

    private fun card(card: EventCard) = Row(81, RowKind.Event, event = card)
    private fun copy(s: GameState, card: EventCard): BigInteger {
        val next = SaveCodec.decode(SaveCodec.encode(s)).copy(rows = listOf(card(card)), nextId = 90)
        return e.swipe(next, 81, now, true)!!.beats.filterIsInstance<Beat.Swiped>().single().earned
    }

    @Test fun pureReplayCreditPaysOnceEvenAcrossReload() {
        val start = e.newGame(now, 2)
        val s = start.copy(rows=listOf(card(EventCard.Firmware)), nextId=90, swipes=40,
            prestigeRhythm=start.prestigeRhythm.copy(activeMs=60_000,wallLevel=20,wallActiveMs=90_000))
        val o = e.swipe(s,81,now,true)!!
        assertTrue(o.catchUpPaid.signum()>0)
        assertEquals(o.catchUpPaid,o.earned)
        assertEquals(s.wallet+o.earned,o.state.wallet)
        assertEquals(o.earned,o.state.bestSwipe)
        assertEquals(BigInteger.ZERO,copy(o.state,EventCard.Otp))
        val win = (1L..100L).map { o.state.copy(rng=e.newGame(now,it).rng) }.first {
            copy(it.copy(lastEarned=BigInteger.ONE),EventCard.Lotto).signum()>0
        }
        assertEquals(BigInteger.ZERO,copy(win,EventCard.Lotto))
    }

    @Test fun mixedSwipeCopiesTheDirectShareOnly() {
        val start = e.newGame(now, 5)
        val s = start.copy(rows=listOf(Row(81, RowKind.App,"alarm",count=1,threshold=2)), nextId=90,swipes=40,
            prestigeRhythm=start.prestigeRhythm.copy(activeMs=60_000,wallLevel=20,wallActiveMs=90_000))
        val o=e.swipe(s,81,now,true)!!
        val direct=o.earned-o.catchUpPaid
        assertTrue(o.catchUpPaid.signum()>0 && direct.signum()>0)
        assertEquals(direct*BigInteger.TEN,copy(o.state,EventCard.Otp))
    }

    @Test fun forecastDeliversOneExtraPairOnlyWithBothSetsReady() {
        val s = growthFixture(e,"relayPair",now)!!
        val out = e.swipe(s,4,now,true)!!
        assertTrue(out.forecastHit)
        assertEquals(2,out.relayDrops)
        assertEquals(out.state,e.swipe(s,4,now)!!.state)
        val web=WebSession(e,s,now)
        val fields=Json.parseToJsonElement(web.snapshot(now)).jsonObject
        assertEquals(JsonPrimitive(true),fields.getValue("setPlay").jsonObject["relayPair"])
        val effects=Json.parseToJsonElement(web.swipe(4,now)).jsonObject.getValue("effectSources").jsonArray
        assertTrue(effects.any { it.jsonObject["id"]==JsonPrimitive("relay") && it.jsonObject["extraDrops"]==JsonPrimitive(2) })
        for (off in listOf(rules.copy(relayPair=false),rules.copy(mutePlayForAudit="relay"),
            rules.copy(mutePlayForAudit="cascade"),rules.copy(skillPlay=false))) {
            assertEquals(0,Engine(off).swipe(s,4,now)!!.relayDrops)
        }
        for (miss in listOf(s.copy(swipes=121),s.copy(challengeBoard=true),s.copy(cascadeReady=false)))
            assertEquals(0,e.swipe(miss,4,now)!!.relayDrops)
    }
}
