package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class DeckDisplayTest {
    private val now = 100 * DAY_MS
    private val engine = Engine(RuleSet.growthV1().copy(skillPlay=true,mutationLinks=true,relayPair=true))
    private fun fixture(kind: String) = checkNotNull(growthFixture(engine,kind,now))
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private fun snapshot(s: GameState) = json(WebSession(engine,s,now).snapshot(now))
    private fun JsonObject.items(key: String) = getValue(key).jsonArray.map { it.jsonObject }
    private fun JsonObject.cascade() = items("setProgress").single { it["setId"] == JsonPrimitive("cascade") }

    @Test fun categoryTracksTheAssignedRightAndTrialWithoutActivatingEither() {
        for ((kind, category) in listOf("linkMedia" to "Media","linkDaily" to "Daily")) {
            val s = fixture(kind)
            fun mutation(state: GameState) = snapshot(state).getValue("prestigeExchange").jsonObject.getValue("mutation").jsonObject
            assertEquals(JsonPrimitive(category),mutation(s)["category"])
            val inactive = mutation(s.withAccount { it.copy(premium=emptyMap()) })
            assertEquals(JsonPrimitive(false),inactive["active"])
            assertEquals(JsonPrimitive(category),inactive["category"])
            val unassigned = s.withAccount { it.copy(prestigeExchange=PrestigeExchangeInventory(mutation=MutationResearchRight())) }
            assertNull(mutation(unassigned)["category"])
            val app = s.account.prestigeExchange!!.mutation!!.app!!
            val trial = s.withAccount { it.copy(prestigeExchange=null,mutationTrial=MutationTrialProgress(app,1)) }
            val state = snapshot(trial)
            assertEquals(JsonPrimitive(category),state.getValue("mutationTrial").jsonObject["category"])
            assertNull(state.getValue("prestigeExchange").jsonObject["mutation"])
        }
    }

    @Test fun targetIsAbsoluteAndMissingEquippedIsDistinctFromMissingStars() {
        val full = fixture("cascadePlay")
        assertTrue(snapshot(full).cascade().items("missing").isEmpty())
        val s = full.copy(active=full.active-"tube").withAccount {
            it.copy(premium=mapOf("game_match" to 5,"mail" to 3,"tube" to 5))
        }
        val snap = snapshot(s)
        assertEquals(JsonPrimitive(3),snap.items("deckApps").single { it["id"]==JsonPrimitive("mail") }["stars"])
        val set = snap.cascade()
        assertEquals(JsonPrimitive(2),set["tier"])
        assertEquals(set["missingAppIds"], JsonArray(set.items("missing").map { it.getValue("app") }))
        assertEquals(json("""{"app":"mail","stars":3,"needStars":4,"equipped":true}"""),set.items("missing")[0])
        assertEquals(json("""{"app":"tube","stars":5,"needStars":4,"equipped":false}"""),set.items("missing")[1])
        val fresh=snapshot(full.withAccount { it.copy(premium=emptyMap()) }).cascade()
        assertEquals(JsonPrimitive(1),fresh["tier"])
        assertEquals(2,fresh.items("missing").size)
        assertTrue(fresh.items("missing").all { it["needStars"]==JsonPrimitive(3) && it["stars"]==JsonPrimitive(0) })
    }

    @Test fun receiptsOnlyListFiredSetsOnceAtCurrentTier() {
        for (kind in listOf("relayPair","guardPlay","ignitionPlay","cascadePlay")) {
            val s=fixture(kind).copy(feverGaugeBp=0)
            val out=json(WebSession(engine,s,now).swipe(4,now))
            val sets=out.items("effectSources").filter { it["kind"]==JsonPrimitive("set") }
            assertTrue(sets.isNotEmpty(),kind)
            assertEquals(sets.map { it["id"] to it["tier"] }.toSet(),
                out.items("setFired").map { it["setId"] to it["tier"] }.toSet())
            assertEquals(sets.size,out.items("setFired").size)
        }
        val first=fixture("cascadePlay").withAccount { it.copy(premium=mapOf("game_match" to 3,"mail" to 3)) }
        assertEquals(JsonPrimitive(1),json(WebSession(engine,first,now).swipe(4,now)).items("setFired").single()["tier"])
        assertTrue(json(WebSession(engine,first,now).swipe(1,now)).items("setFired").isEmpty())
    }

    @Test fun challengeDoesNotUseTheHomeDeck() {
        val w=WebSession(engine,fixture("linkMedia"),now)
        assertEquals(JsonPrimitive(true),json(w.challengeStartV2(now))["ok"])
        val snap=json(w.snapshot(now))
        assertNull(snap["prestigeExchange"])
        assertNull(snap["setProgress"])
        assertTrue(snap.items("deckApps").all { it["stars"]==JsonPrimitive(0) })
        val id=snap.items("rows").first().getValue("id").jsonPrimitive.long
        val out=json(w.swipe(id,now+100))
        assertEquals(JsonPrimitive(true),out["ok"])
        assertNull(out["setFired"])
    }
}
