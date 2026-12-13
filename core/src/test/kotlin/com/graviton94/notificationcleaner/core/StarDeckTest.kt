package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class StarDeckTest {
    private val e = Engine(RuleSet.live().copy(starMode=StarMode.PathTen))
    private val set = StarEvolution.chain
    private val start = e.newGame(DAY_MS,5)
    private val rich = start.copy(appLevels=start.appLevels+set.members.associateWith { 3 }).withAccount {
        it.copy(premium=set.members.zip(set.targets(2)).toMap())
    }

    @Test fun fullAndEmptySlotsRespectOwnershipAndKeepStrongestBase() {
        val planner = StarDeck(e,rich)
        val deck = assertNotNull(planner.candidate(set,1))
        assertEquals(3,deck.size)
        assertTrue(deck.containsAll(set.members.take(2)))
        val best = start.active.maxOf { planner.power(set.members.take(2)+it) }
        assertEquals(best,planner.power(deck))
        assertEquals(2,set.tier(assertNotNull(e.setDeck(rich,planner.candidate(set,2)!!))))
        val spare = rich.copy(level=8)
        assertEquals(start.active+set.members.take(2),StarDeck(e,spare).candidate(set,1))
        assertNull(StarDeck(e,start).candidate(set,1))
        assertNull(StarDeck(e,rich.copy(appLevels=rich.appLevels-"mail")).candidate(set,1))
        assertNull(StarDeck(e,rich.copy(challengeBoard=true)).candidate(set,1))
        assertNull(StarDeck(e,rich.withAccount { it.copy(premium=emptyMap()) }).candidate(set,1))
    }

    @Test fun plansDoNotSpendOrEquipAndPreviewMatchesActualDeck() {
        val web = WebSession(e,rich,DAY_MS)
        val save = web.save()
        fun preview(apps: List<String>) = Json.parseToJsonElement(web.deckPreview(apps)).jsonObject
        val plans = preview(rich.active).getValue("starPlans").jsonArray
        assertEquals(6,plans.size)
        val suggested = plans[1].jsonObject.getValue("preview").jsonObject
        val apps = suggested.getValue("apps").jsonArray.map { it.jsonPrimitive.content }
        val inspect = preview(apps)
        assertEquals(inspect["power"],suggested["power"])
        assertEquals(inspect["deckSynergies"],suggested["deckSynergies"])
        assertFalse("starPlans" in inspect)
        assertEquals(save,web.save())
        web.setDeck(apps,DAY_MS)
        assertEquals(2,set.tier(web.saveState()))
        assertFalse(WebSession(Engine(RuleSet.live()),start,DAY_MS).deckPreview(start.active).contains("starPlans"))
    }

    @Test fun sustainAlternativeRetainsLimitedSlotsOrIsOmitted() {
        val old = listOf("pay","memo","alarm")
        val s = rich.copy(active=old,appLevels=rich.appLevels+mapOf("pay" to 1,"memo" to 80,"alarm" to 80))
        val plans = starPlans(e,s,SetHistory(),"a")
        val low = plans.first().jsonObject
        assertEquals("pay",low.getValue("preview").jsonObject.getValue("lostSustain").jsonArray.single().jsonPrimitive.content)
        val alternative = low.getValue("sustainPreview").jsonObject
        val deck = alternative.getValue("apps").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("pay" in deck)
        assertEquals(1,set.tier(assertNotNull(e.setDeck(s,deck))))
        assertFalse("sustainPreview" in plans[1].jsonObject)
    }

    @Test fun realSessionOnlyCountsSuccessfulSwipes() {
        val web = WebSession(e,start,DAY_MS)
        assertEquals(true,Json.parseToJsonElement(web.snapshot(DAY_MS)).jsonObject["starPlansAvailable"]?.jsonPrimitive?.boolean)
        fun sample() = Json.parseToJsonElement(web.deckPreview(start.active)).jsonObject.getValue("starPlans")
            .jsonArray.first().jsonObject.getValue("recentMoves").jsonPrimitive.int
        web.swipe(-1,DAY_MS)
        assertEquals(0,sample())
        web.swipe(e.tutorialTarget(start,DAY_MS)!!,DAY_MS)
        assertEquals(1,sample())
    }

    @Test fun rollingPhysicalTriggersAreIndependentOfChainNumberAndRun() {
        val h = SetHistory()
        val row = Row(1L,RowKind.Spam)
        val burst = Beat.Burst(row,9,1.toBigInteger(),"mail")
        fun push(n: Int, free: Boolean=false, fever: Boolean=false) {
            val beats = listOf(Beat.Swiped(row,0.toBigInteger())) + List(n) { burst }
            h.record("a",SwipeOutcome(start,beats,0.toBigInteger(),9,0.toBigInteger(),fever),free)
        }
        push(1); push(2); push(3,true); push(3,fever=true)
        assertEquals(2,h.hits("a",set))
        assertEquals(1,h.hits("a",StarEvolution.fever))
        assertEquals(2,h.hits("a",StarEvolution.guard))
        repeat(30) { push(0) }
        assertEquals(30,h.size("a"))
        assertEquals(0,h.hits("a",set))
        assertEquals(0,h.size("b"))
        assertEquals(0,h.hits("b",StarEvolution.guard))
    }
}
