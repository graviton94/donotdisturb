package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class MutationLinkTest {
    private val t=100*DAY_MS
    private val rules=RuleSet.growthV1().copy(skillPlay=true,mutationLinks=true)
    private val e=Engine(rules)
    private fun load(id:String)=checkNotNull(growthFixture(e,id,t))
    private fun parse(s:String)=Json.parseToJsonElement(s).jsonObject

    @Test fun bothCategoriesWorkInBothDirectionsOnTheManualCutOnly() {
        for (id in listOf("linkDaily","linkMedia")) {
            val base=load(id)
            for (s in listOf(base,base.copy(rows=base.rows.reversed()))) {
                val link=e.mutationLinks(s,t).single { it.rowId==3L }
                val w=WebSession(e,SaveCodec.decode(SaveCodec.encode(s)),t)
                assertTrue(link.json() in parse(w.snapshot(t)).getValue("mutationLinks").jsonArray)
                val hit=parse(w.swipe(3,t+1))
                assertEquals(link.json(),hit["mutationLink"])
                val out=e.swipe(s,3,t,true)!!
                assertEquals(s.energy-1,out.state.energy)
                assertEquals(link.upper,out.beats.filterIsInstance<Beat.Burst>().first().row.id)
                assertEquals(link.lower,out.beats.filterIsInstance<Beat.Merged>().first().fromId)
                assertEquals(out.state,e.swipe(s,3,t,false)!!.state)
                assertNull(e.swipe(s,1,t)!!.mutationLink)
            }
        }
    }

    @Test fun noEntitlementNoPartnerNoPilotOrRankedMeansNoLink() {
        val s=load("linkMedia")
        val old=Engine(rules.copy(mutationLinks=false))
        assertTrue(old.mutationLinks(s,t).isEmpty())
        assertNull(old.swipe(s,3,t)!!.mutationLink)
        assertTrue("mutationLinks" !in parse(WebSession(old,s,t).snapshot(t)))
        for (state in listOf(s.copy(challengeBoard=true),s.copy(active=s.active-"ott"),
            s.withAccount { it.copy(premium=mapOf("game_blocks" to 4)) },
            s.withAccount { it.copy(prestigeExchange=null) })) {
            assertTrue(e.mutationLinks(state,t).isEmpty())
            assertNull(e.swipe(state,3,t)!!.mutationLink)
        }
        val trial=s.withAccount { it.copy(prestigeExchange=null,mutationTrial=MutationTrialProgress("game_blocks",1)) }
        val played=e.swipe(trial,3,t)!!
        assertNotNull(played.mutationLink)
        assertTrue(e.mutationLinks(played.state.copy(rows=s.rows),t).isEmpty())
    }

    @Test fun noPassiveMergeOrCompetingSpamAttribution() {
        val s=load("linkMedia")
        val adjacent=s.copy(rows=s.rows.filterNot { it.id==3L })
        assertEquals(adjacent.rows,e.tick(adjacent,t).rows)
        val spam=s.copy(rows=s.rows.map { if(it.id==3L) Row(3L,RowKind.Spam,copyAt=300) else it })
        assertNotNull(e.swipe(spam,3,t)!!.mutationLink)
        val rush=spam.copy(rhythm=Rhythm(stageNo=2,stageEnd=t+10000))
        assertNull(e.swipe(rush,3,t)!!.mutationLink)
    }

    @Test fun stageAndGuideDoNotInflateSetOpportunities() {
        val h=SetHistory()
        val s=load("linkMedia")
        val row=Row(3L,RowKind.Spam)
        val burst=Beat.Burst(row,1,1.toBigInteger(),"mail")
        val o=SwipeOutcome(s,listOf(Beat.Swiped(row,0.toBigInteger()),burst,burst),0.toBigInteger(),2,0.toBigInteger(),false)
        h.record("r",o,false,stage=true)
        assertEquals(0,h.hits("r",StarEvolution.fever))
        h.record("r",o,false,guided=true)
        assertEquals(1,h.hits("r",StarEvolution.fever))
        assertEquals(0,h.hits("r",StarEvolution.phoneGuard))
        h.record("r",o,false,guided=true,stage=true)
        assertEquals(2,h.hits("r",StarEvolution.fever))
        assertEquals(0,h.hits("r",StarEvolution.phoneGuard))
        h.record("r",o,false)
        assertEquals(1,h.hits("r",StarEvolution.phoneGuard))
    }
}
