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

    private val pilot = Engine(rules.copy(directCardCopy=false, replayCopy=ReplayCopy.ProtectPlay))
    private val control = Engine(rules.copy(directCardCopy=false))
    private fun replayBoard(wall: Int=20, ms: Long=60_000): GameState {
        val start=control.newGame(now,5)
        return start.copy(swipes=80, rows=listOf(card(EventCard.Firmware)), nextId=90,
            prestigeRhythm=start.prestigeRhythm.copy(activeMs=ms,wallLevel=wall,wallActiveMs=90_000))
    }

    @Test fun replayShareOnlyAppliesToTheUnplayedPart() {
        for (row in listOf(card(EventCard.Firmware),Row(81,RowKind.App,"alarm",count=1,threshold=2))) {
            val s=replayBoard().copy(rows=listOf(row))
            val base=control.swipe(s,81,now,true)!!
            val out=pilot.swipe(s,81,now,true)!!
            assertTrue(out.catchUpPaid.signum()>0)
            val expected=out.earned-out.catchUpPaid+out.catchUpPaid/BigInteger.TEN
            assertEquals(expected,out.state.lastEarned)
            assertEquals(base, out.copy(state=out.state.copy(lastEarned=base.state.lastEarned)))
            assertEquals(expected*BigInteger.TEN,copy(out.state,EventCard.Otp))
        }
    }

    @Test fun crossingTheWallAndOpeningAssistanceRemainIntact() {
        val s=replayBoard(wall=2,ms=88_000)
        val out=pilot.swipe(s,81,now,true)!!
        assertTrue(out.state.level>2 && out.catchUpPaid.signum()>0)
        assertEquals(control.swipe(s,81,now,true),out)
        val opening=replayBoard(wall=0,ms=60*60_000L)
        val first=pilot.swipe(opening,81,now,true)!!
        assertTrue(first.catchUpPaid.signum()>0)
        assertEquals(control.swipe(opening,81,now,true),first)
    }

    @Test fun physicalBurstAndSetupProtectTheCardBase() {
        fun app(id:Long, name:String)=Row(id,RowKind.App,name,count=1,threshold=2)
        val rows=listOf(app(80,"alarm"),app(81,"weather"),app(82,"alarm"))
        for (board in listOf(rows,rows.take(2)+app(83,"memo")+rows.last())) {
            val s=replayBoard().copy(rows=board)
            val out=pilot.swipe(s,81,now,true)!!
            assertTrue(out.catchUpPaid.signum()>0)
            assertTrue(out.chain>0 || "setup" in out.judge!!.techniques)
            assertEquals(control.swipe(s,81,now,true),out)
        }
    }

    @Test fun missedCopyNeverChargesForAClearOrASetup() {
        val miss=Engine(control.rules.copy(replayCopy=ReplayCopy.MissOnly))
        val empty=replayBoard()
        val held=miss.swipe(empty,81,now,true)!!
        assertEquals("hold",held.judge?.comboAction)
        assertEquals(control.swipe(empty,81,now,true),held)
        fun row(id:Long,app:String)=Row(id,RowKind.App,app,count=1,threshold=2)
        val s=empty.copy(rows=listOf(row(1,"alarm"),row(2,"weather"),row(3,"alarm"),row(4,"memo")))
        assertEquals(control.swipe(s,2,now,true),miss.swipe(s,2,now,true))
        val skipped=miss.swipe(s,4,now,true)!!
        assertEquals("miss",skipped.judge?.skillGrade)
        assertTrue(skipped.catchUpPaid.signum()>0)
        assertEquals(skipped.earned-skipped.catchUpPaid+skipped.catchUpPaid/BigInteger.TEN,skipped.state.lastEarned)
        assertEquals(control.swipe(s,4,now,true)!!.state.wallet,skipped.state.wallet)
        val guided=s.copy(swipes=1)
        assertEquals(control.swipe(guided,4,now,true),miss.swipe(guided,4,now,true))
        val unranked=s.copy(challengeBoard=true)
        assertEquals(control.swipe(unranked,4,now,true),miss.swipe(unranked,4,now,true))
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
