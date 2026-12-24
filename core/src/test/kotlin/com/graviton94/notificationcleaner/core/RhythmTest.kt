package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class RhythmTest {
    private val now = DAY_MS * 30
    private val e = Engine(RuleSet.growthV1().copy(firstRunPace = emptyList()))  // Lv 1 at swipe 110 would be paid the floor
    private val base = e.newGame(now,5)
    private fun json(text:String) = Json.parseToJsonElement(text).jsonObject

    @Test fun gradeIsIndependentOfSpeedAndUsesBigIntegers() {
        val unit = 10.toBigInteger().pow(400)
        val best = unit*100.toBigInteger()
        fun rate(n:Int) = ChoiceJudge.rate(unit*n.toBigInteger(),best,40)
        assertEquals("perfect",rate(90).grade)
        assertEquals("great",rate(60).grade)
        assertEquals(0,rate(59).combo)
        assertEquals(30,rate(100).comboBonusPermille)
        val w = WebSession.growthV1(base,now)
        val result = json(w.swipe(4,now))
        assertEquals(result.getValue("judge"),result.getValue("state").jsonObject["judge"])
        assertFalse("judge" in json(w.snapshot(now)))
        assertEquals(e.swipe(base,4,now)!!.judge,e.swipe(base,4,now+5000)!!.judge)
    }

    @Test fun overflowAndNotesResumeSafely() {
        val a = base.copy(assists=mapOf(Assist.Board to 1),backup=Backup(items=mapOf(BackupItem.Board to 1)),
            active=listOf("alarm","memo","weather","flash","phone","mail"))
        assertEquals(10,e.rowCount(a))
        assertEquals(100,forecastBonus(a))
        val over = a.copy(rows=a.rows+listOf(Row(21,RowKind.Spam),Row(22,RowKind.Spam),Row(23,RowKind.Spam)))
        assertEquals(over.rows.takeLast(10),e.restoreBoard(over).rows)
        val s = base.copy(swipes=12)
        val one = e.rhythmMove(s,now,true,false)
        val two = SaveCodec.decode(SaveCodec.encode(s.copy(swipes=13,rhythm=one.next)))
        assertTrue(e.rhythmMove(two,now,true,false).note)
        assertFalse(e.rhythmMove(two,now,false,false).note)
        assertFalse(e.rhythmMove(two.copy(pattern=listOf("memo")),now,true,false).note)
        val w = WebSession.growthV1(two,now)
        assertEquals(1,json(w.snapshot(now)).getValue("patternNote").jsonObject.getValue("apps").jsonArray.size)
    }

    @Test fun stageFixturesWarnThenStartAndSurviveReload() {
        for ((fixture,kind) in mapOf("hunt" to "forecast_hunt","rush" to "spam_rush")) {
            val w = WebSession.growthV1(checkNotNull(growthFixture(e,fixture,now)),now)
            val warning = json(w.snapshot(now)).getValue("specialStage").jsonObject
            assertEquals(kind,warning.getValue("kind").jsonPrimitive.content)
            assertEquals(2,warning.getValue("startsInSwipes").jsonPrimitive.int)
            w.swipe(4,now)
            w.swipe(w.state.rows.first().id,now+1000)
            val restored = WebSession.growthV1(SaveCodec.decode(SaveCodec.encode(w.state)),now+2000)
            val active = json(restored.snapshot(now+2000)).getValue("specialStage").jsonObject
            assertEquals(29000,active.getValue("activeMs").jsonPrimitive.int)
            assertEquals(kind,active.getValue("kind").jsonPrimitive.content)
            assertFalse("specialStage" in json(restored.snapshot(now+31000)))
        }
        val w = WebSession.growthV1(checkNotNull(growthFixture(e,"note",now)),now)
        val move = json(w.swipe(4,now))
        assertTrue(move.getValue("forecastHit").jsonPrimitive.boolean)
        val first = move.getValue("state").jsonObject
        assertEquals(1,first.getValue("patternNote").jsonObject.getValue("progress").jsonPrimitive.int)
    }

    @Test fun rushBridgesOnlyTheRemovedSpamAndNeverCreditsMaps() {
        val rows = listOf(Row(1,RowKind.App,"alarm",count=2,threshold=2), Row(2,RowKind.Spam),
            Row(3,RowKind.App,"memo",count=2,threshold=2))
        val s = base.copy(rows=rows,swipes=110,rhythm=Rhythm(stageNo=2,stageEnd=now+30000))
        val hit = e.swipe(s,2,now,true)!!
        assertEquals(250,hit.stageBonusPermille)
        assertTrue("maps" !in hit.effectSources)
        assertEquals("alarm",hit.beats.filterIsInstance<Beat.Burst>().first().valueApp)
        assertEquals(2L,e.bestTarget(s,now))
        assertTrue(e.swipe(s,2,now+30000)!!.beats.none { it is Beat.Merged })
        assertTrue(e.swipe(s.copy(challengeBoard=true),2,now)!!.beats.none { it is Beat.Merged })
    }

    @Test fun stackedSpamHasARewardButCannotRefillTheBudget() {
        val s = base.copy(rows=base.rows + Row(80,RowKind.Spam),swipes=110,
            rhythm=Rhythm(stageNo=2,stageEnd=now+30000,prizes=4))
        val fifth = e.swipe(s,80,now)!!
        val exhausted = e.swipe(s.copy(rhythm=s.rhythm.copy(prizes=5)),80,now)!!
        assertEquals(250,fifth.stageBonusPermille)
        assertEquals(5,fifth.state.rhythm.prizes)
        assertEquals(0,exhausted.stageBonusPermille)
        val credit = (exhausted.beats.first() as Beat.Swiped).earned
        assertEquals(credit + credit/4.toBigInteger(),(fifth.beats.first() as Beat.Swiped).earned)
        assertEquals(fifth.state.earnRate,exhausted.state.earnRate)
        assertEquals(fifth.state.lastEarned,exhausted.state.lastEarned)
    }

    @Test fun specialsExpireAndDoNotSpendBatteryOrStackExtraTickets() {
        val before = base.copy(swipes=110,rhythm=Rhythm(untilStage=1),energy=1)
        val s = e.swipe(before,4,now)!!.state
        assertEquals(now+30000,s.rhythm.stageEnd)
        assertEquals("forecast_hunt",s.rhythm.kind(now))
        val empty = s.copy(energy=0,nextChargeAt=now+60000)
        assertTrue(e.canSwipe(empty,now+29999))
        assertFalse(e.canSwipe(empty,now+30000))
        val paid = e.swipe(s.copy(freeSwipes=2),s.rows.first().id,now+1)!!.state
        assertEquals(2,paid.freeSwipes)
        assertEquals(s.energy,paid.energy)
        var active = s
        repeat(6) { i ->
            val r = e.rhythmMove(active,now,true,false)
            assertEquals(if(i<5) 250 else 0,r.prize)
            active = active.copy(rhythm=r.next)
        }
        val second = active.copy(rhythm=active.rhythm.copy(stageNo=2,prizes=0))
        assertEquals(250,e.rhythmMove(second,now,false,true).prize)
        assertEquals(0,e.rhythmMove(second,now,true,false).prize)
        assertNull(e.swipe(second.copy(challengeBoard=true),second.rows.first().id,now)!!.judge)
    }
}
