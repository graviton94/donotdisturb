package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class SkillPlayTest {
    private val e=Engine(RuleSet.growthV1().copy(skillPlay=true))
    private val t=100*DAY_MS
    private val initial=e.newGame(t,5).copy(swipes=20,rhythm=Rhythm(combo=10))
    private fun json(raw: String)=Json.parseToJsonElement(raw).jsonObject
    private fun hot(s: GameState)=e.startFever(s.copy(feverGaugeBp=10000),t)

    @Test fun realMissHalvesThenBreaksAndNeverDrainsGauge() {
        val guide=e.swipe(initial.copy(swipes=59),1,t)!!
        assertEquals("hold",guide.judge!!.comboAction)
        val a=e.swipe(initial.copy(swipes=60),1,t)!!
        assertEquals("halve",a.judge!!.comboAction)
        assertEquals(5,a.state.rhythm.combo)
        assertTrue(a.state.feverGaugeBp>=initial.feverGaugeBp)
        val restored=SaveCodec.decode(SaveCodec.encode(a.state))
        val b=e.swipe(restored,restored.rows.last().id,t+1)!!
        assertEquals("break",b.judge!!.comboAction)
        assertEquals(0,b.state.rhythm.combo)
    }

    @Test fun setupPersistsAndCompletesOnlyWithTheSameRows() {
        val base=checkNotNull(growthFixture(e,"plan",t)).copy(rhythm=Rhythm(combo=6))
        val a=e.swipe(base,2,t)!!
        assertEquals("hold",a.judge!!.comboAction)
        assertTrue("setup" in a.judge.techniques)
        assertEquals(6,a.state.rhythm.combo)
        val restored=SaveCodec.decode(SaveCodec.encode(a.state))
        assertTrue(restored.rhythm.setup!!.intact(restored))
        val b=e.swipe(restored,3,t+1000)!!
        assertEquals(7,b.state.rhythm.combo)
        assertTrue("double" in b.judge!!.techniques)
        assertEquals(750,b.planBonusPermille)
        assertEquals(150,b.judge.techniqueBonusPermille)
        assertFalse("nested" in b.judge.techniques)
        assertNull(b.state.rhythm.setup)
        assertEquals(b.state,e.swipe(restored,3,t+1000,true)!!.state)
        val changed=restored.copy(rows=restored.rows.map { if (it.id==1L) it.copy(id=999) else it })
        assertFalse("double" in e.swipe(changed,3,t+1000)!!.judge!!.techniques)
    }

    @Test fun holdsAreNotFailuresOrBonusSources() {
        for (kind in listOf(RowKind.Alert,RowKind.Spam,RowKind.Event,RowKind.Call)) {
            val s=initial.copy(rows=initial.rows.mapIndexed { i,row -> if (i==0) Row(row.id,kind) else row })
            val j=SkillPlay.judge(s,0,2,emptyList(),ChoiceJudge("perfect",11,30),false,false,true,false)
            assertEquals("hold",j.comboAction)
            assertEquals(10,j.combo)
            assertEquals(0,j.comboBonusPermille)
            assertEquals(0L,j.extendedMs)
        }
        val forced=SkillPlay.judge(initial,0,2,emptyList(),ChoiceJudge("good",0,0),false,false,false,true)
        assertEquals("hold",forced.skillGrade)
    }

    @Test fun originalNestedRowsOnlyAndExtensionBudget() {
        val s=hot(initial).copy(rows=listOf("alarm","weather","memo","weather","alarm").mapIndexed { i,id ->
            Row((i+1).toLong(),RowKind.App,id,count=1,threshold=2)
        })
        val natural=e.swipe(s,3,t,true)!!
        assertEquals(0,natural.judge!!.techniqueBonusPermille)
        val prepared=s.copy(rhythm=s.rhythm.copy(setup=SkillSetup(2,3,4,s.swipes,1,5)))
        val a=e.swipe(prepared,3,t,true)!!
        assertEquals(350,a.judge!!.techniqueBonusPermille)
        assertTrue("nested" in a.judge!!.techniques)
        assertTrue(a.judge.extendedMs in listOf(700L,1000L))
        assertEquals(s.feverUntil+a.judge.extendedMs,a.state.feverUntil)
        val wrong=a.beats.map { if (it is Beat.Merged && it.fromId==5L) it.copy(fromId=444) else it }
        assertFalse("nested" in SkillPlay.judge(s,2,2,wrong,ChoiceJudge("great",11,30),false,false,true,false).techniques)
        val capped=e.swipe(prepared.copy(feverExtendedMs=4900),3,t)!!
        assertEquals(100L,capped.judge!!.extendedMs)
        assertEquals(5000L,capped.state.feverExtendedMs)
        assertEquals(0L,e.startFever(capped.state.copy(feverGaugeBp=10000),capped.state.feverUntil).feverExtendedMs)
    }

    @Test fun playbackIsBoundedAndIdempotent() {
        val w=WebSession(e,hot(initial),t)
        val result=json(w.swipe(3,t+10,true))
        val token=result.getValue("feverPlaybackToken").jsonPrimitive.content
        val until=w.state.feverUntil
        val rejected=json(w.swipe(w.state.rows.first().id,t+11,true))
        assertEquals("playback",rejected["reason"]!!.jsonPrimitive.content)
        assertFalse(json(w.feverInputReady("stale",t+250))["ok"]!!.jsonPrimitive.boolean)
        w.snapshot(t+1010)
        assertEquals(until+1000,w.state.feverUntil)
        assertEquals(3000,json(w.feverInputReady(token,t+3010))["pausedMs"]!!.jsonPrimitive.int)
        assertFalse(json(w.feverInputReady(token,t+4000))["ok"]!!.jsonPrimitive.boolean)
        assertEquals(until+3000,w.state.feverUntil)
        val other=WebSession(e,hot(initial),t)
        val key=json(other.swipe(3,t,true)).getValue("feverPlaybackToken").jsonPrimitive.content
        val before=other.state.feverUntil
        other.feverInputReady(key,t+8500)
        assertEquals(before+4000,other.state.feverUntil)
    }

    @Test fun playbackBudgetPersistsAcrossInputsAndReloadButResetsOnNextFever() {
        val w=WebSession(e,hot(initial),t)
        val first=json(w.swipe(3,t,true)).getValue("feverPlaybackToken").jsonPrimitive.content
        w.snapshot(t+1200)
        assertEquals(3000L,json(w.feverInputReady(first,t+3000)).getValue("pausedMs").jsonPrimitive.long)
        val v=WebSession(e,SaveCodec.decode(SaveCodec.encode(w.saveState())),t+3100)
        val second=json(v.swipe(v.state.rows.first().id,t+3200,true)).getValue("feverPlaybackToken").jsonPrimitive.content
        val before=v.state.feverUntil
        val snap=json(v.snapshot(t+4800)).getValue("fever").jsonObject
        assertEquals(4000L,snap.getValue("playbackUsedMs").jsonPrimitive.long)
        assertEquals(4000L,snap.getValue("playbackCapMs").jsonPrimitive.long)
        assertEquals(1000L,json(v.feverInputReady(second,t+5500)).getValue("pausedMs").jsonPrimitive.long)
        assertEquals(before+1000,v.state.feverUntil)
        assertEquals(v.state,v.state.protectPlayback(1000))
        assertEquals(0L,e.startFever(v.state.copy(feverGaugeBp=10000),before+1000).feverPlaybackMs)
    }

    @Test fun backgroundReloadAndLegacyCallDoNotGrantPlaybackTime() {
        val w=WebSession(e,hot(initial),t)
        val token=json(w.swipe(3,t,true)).getValue("feverPlaybackToken").jsonPrimitive.content
        val restored=WebSession(e,SaveCodec.decode(SaveCodec.encode(w.saveState())),t+2500)
        assertFalse(json(restored.feverInputReady(token,t+3000))["ok"]!!.jsonPrimitive.boolean)
        w.offline(2500,t+2500)
        assertFalse(json(w.feverInputReady(token,t+3000))["ok"]!!.jsonPrimitive.boolean)
        assertFalse("feverPlaybackToken" in json(restored.swipe(restored.state.rows.first().id,t+3000)))
    }

    @Test fun fullOriginalSixRowsAreRequiredForDesignedNested() {
        val ids=listOf("weather","alarm","weather","memo","alarm","weather","memo","alarm","memo")
        val start=initial.copy(rows=ids.mapIndexed { i,app -> Row(i+1L,RowKind.App,app,count=1,threshold=2) })
        val first=e.swipe(start,3,t)!!.state
        assertEquals(1L,first.rhythm.setup?.outerUpper)
        assertEquals(6L,first.rhythm.setup?.outerLower)
        val saved=SaveCodec.decode(SaveCodec.encode(first))
        val win=e.swipe(saved,4,t+100)!!.judge!!
        assertEquals(350,win.techniqueBonusPermille)
        assertTrue("nested" in win.techniques)
        val replaced=saved.copy(rows=saved.rows.map { if (it.id==1L) it.copy(id=999) else it })
        val fall=e.swipe(replaced,4,t+100)!!.judge!!
        assertEquals(150,fall.techniqueBonusPermille)
        assertTrue("layer" in fall.techniques)
    }

    @Test fun recoveryWindowTracksFeverAndChallengeStaysSeparate() {
        val s=hot(initial)
        val job=RecoveryJobProgress(RecoveryJobKind.Fever,0,"alarm",feverUntil=s.feverUntil)
        val longer=s.copy(recoveryJob=job).extendFever(300)
        assertEquals(longer.feverUntil,longer.recoveryJob!!.feverUntil)
        assertNull(e.swipe(initial.copy(challengeBoard=true),3,t)!!.judge)
        val w=WebSession(e,s,t)
        assertTrue(json(w.challengeStartV2(t))["ok"]!!.jsonPrimitive.boolean)
        val out=json(w.swipe(w.state.rows.first().id,t+100,true))
        assertFalse("feverPlaybackToken" in out)
        assertEquals(s.account.skill, w.saveState().account.skill)
    }
}
