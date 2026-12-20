package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class SecondDeckTest {
    private val t=100*DAY_MS
    private val e=Engine(RuleSet.growthV1())
    private val main=StarEvolution.relay
    private val second=StarEvolution.chain
    private fun account(): GameState {
        val deck=main.members+listOf("game_blocks","alarm","weather","memo","calc","flash","phone")
        val owned=(deck+second.members).associateWith { 100 }
        return syncOfferFixture(e,t).copy(active=deck,appLevels=owned)
            .withAccount { it.copy(premium=(main.members+second.members+"game_blocks").associateWith { 5 }) }
    }

    @Test fun simultaneousTopTiersShareAnchorAndRetainMutation() {
        val start=account()
        val trial=assertNotNull(MutationTrials.start(e.rules,start,"game_blocks"))
        val paid=assertNotNull(Shop(e).researchMutation(Shop(e).credit(start,3000),"game_blocks"))
        for (s in listOf(trial,paid)) {
            val planner=StarDeck(e,s)
            assertEquals("game_blocks",planner.lostMutation(s.active-"game_blocks"))
            val deck=assertNotNull(planner.extend(second,2))
            val changed=assertNotNull(e.setDeck(s,deck))
            assertNull(planner.lostMutation(deck))
            assertEquals(1,deck.count { it=="game_match" })
            assertEquals(2,main.tier(changed))
            assertEquals(2,second.tier(changed))
            assertEquals(s.account,changed.account)
            val w=WebSession.growthV1(s,t)
            val plan=Json.parseToJsonElement(w.deckPreview(s.active)).jsonObject.getValue("starPlans").jsonArray
                .map { it.jsonObject }.single { it["id"]==JsonPrimitive("cascade") && it["tier"]==JsonPrimitive(2) }
            val pick=plan.getValue(plan.getValue("preservesBuild").jsonPrimitive.content).jsonObject
            assertTrue(pick.getValue("lost").jsonArray.isEmpty())
            assertNull(pick["lostMutation"])
            assertEquals(s.active,w.state.active)
        }
    }

    @Test fun noPhantomExtraSlotsOrFreeStars() {
        val s=account()
        val narrow=s.copy(level=3,active=main.members)
        val planner=StarDeck(e,narrow)
        assertNull(planner.extend(second,2))
        assertNotNull(planner.extend(second,1))
        assertNull(StarDeck(e,s.copy(challengeBoard=true)).extend(second,2))
        assertNull(StarDeck(e,s.copy(appLevels=s.appLevels-"mail")).extend(second,2))
        val pending=s.withAccount { it.copy(premium=it.premium-"mail") }
        assertNull(StarDeck(e,pending).extend(second,2))
        val quote=StarRoute(e).quote(pending,second,2)!!
        assertEquals(4,quote.steps.size)
        assertTrue(quote.steps.all { it.id=="mail" })
    }

    @Test fun oneCollectionBudgetChargesEachSharedAppOnce() {
        val s=account().withAccount { it.copy(premium=emptyMap(),starVouchers=73,credits=5000) }
        val plans=StarRoute(e)
        val goals=listOf(false,true).map { full ->
            val q=assertNotNull(plans.collection(s,full))
            assertEquals(11,q.members.size)
            assertEquals(5,q.steps.count { it.id=="game_match" })
            assertEquals(q.steps.size,q.steps.distinct().size)
            assertTrue(q.keepData.units<=73)
            assertEquals(q.keepData.data,q.keepData.dataSteps.sumOf { it.data })
            assertEquals(q.keepData.units,(q.steps-q.keepData.dataSteps.toSet()).sumOf { it.units })
            q
        }
        assertEquals(listOf(47,55),goals.map { it.steps.size })
        assertTrue(goals[1].keepData.data > goals[0].keepData.data)
        assertNull(plans.collection(s.copy(challengeBoard=true),true))
    }

    @Test fun solePartnerCannotBeDisplacedEvenWhenMutationOwnerStays() {
        val base=account()
        val deck=listOf("game_blocks","ott","alarm","weather","memo","calc","flash","phone")
        val trial=MutationTrials.start(e.rules,base.copy(active=deck,appLevels=base.appLevels+("ott" to 1)),"game_blocks")!!
        val planner=StarDeck(e,trial)
        assertEquals("game_blocks",planner.lostMutation(deck-"ott"))
        assertNull(planner.lostMutation(deck-"ott"+"edit"))
    }
}
