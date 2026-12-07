package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MutationTrialTest {
    private val rules = RuleSet.live().copy(mutationTrialPilot = true)
    private val engine = Engine(rules)
    private val deck = listOf("game_blocks", "ott", "dance", "maps", "agoda", "match", "career", "ride")
    private val start = 1_000_000L
    private val app = "game_blocks"

    private fun prepared(): GameState = engine.newGame(start, 5, Backup(cloud = Cloud(syncs = 2))).copy(level = 85,
        runEarned = rules.levelP(85), active = deck, appLevels = deck.associateWith { 20 },
        rows = deck.mapIndexed { i, id -> Row(i + 1L, RowKind.App, id, count = 1, threshold = rules.threshold) },
        nextId = deck.size + 1L).withAccount { it.copy(credits = 5_000, premium = mapOf(app to 5)) }

    @Test
    fun optInSessionOffersAndStartsOneTrialWithoutACharge() {
        val s = prepared()
        val live = WebSession(Engine(RuleSet.live()), s, start)
        assertNull(Json.parseToJsonElement(live.snapshot(start)).jsonObject["mutationTrial"])
        assertNull(MutationTrials.start(rules, s.withAccount { it.copy(premium = mapOf(app to 4)) }, app))
        assertNull(MutationTrials.start(rules, s.copy(challengeBoard = true), app))
        val oneSync = s.copy(backup = s.backup.copy(cloud = s.backup.cloud.copy(syncs = 1)))
        assertNull(MutationTrials.start(rules, oneSync, app))

        val session = WebSession(engine, s, start)
        val preview = Json.parseToJsonElement(session.snapshot(start)).jsonObject.getValue("mutationTrial").jsonObject
        assertEquals("available", preview.getValue("status").jsonPrimitive.content)
        val offer = preview.getValue("offers").jsonArray.single().jsonObject
        assertFalse(Json.parseToJsonElement(session.startMutationTrial("ott", start)).jsonObject.getValue("ok").jsonPrimitive.boolean)
        val accepted = Json.parseToJsonElement(session.startMutationTrial(app, start)).jsonObject
        assertTrue(accepted.getValue("ok").jsonPrimitive.boolean)
        val changes = offer.getValue("categorySynergyChanges").jsonArray.associate { entry ->
            val change = entry.jsonObject
            change.getValue("app").jsonPrimitive.content to
                (change.getValue("beforePct").jsonPrimitive.int to change.getValue("afterPct").jsonPrimitive.int)
        }
        assertTrue("ott" in changes)
        for (id in deck) {
            val before = engine.synergy(s, id).second
            val after = engine.synergy(session.state, id).second
            assertEquals(if (before != after) before to after else null, changes[id], id)
        }
        assertEquals(30, accepted.getValue("state").jsonObject.getValue("mutationTrial").jsonObject.getValue("remaining").jsonPrimitive.int)
        assertFalse(Json.parseToJsonElement(session.startMutationTrial(app, start)).jsonObject.getValue("ok").jsonPrimitive.boolean)
        assertEquals(s.account.credits, session.state.account.credits)
        assertEquals(s.account.premium, session.state.account.premium)
    }

    @Test
    fun trialSurvivesSaveAndOnlyUsesSuccessfulEligibleMainSwipes() {
        val initial = prepared()
        var s = assertNotNull(MutationTrials.start(rules, initial, app))
        val native = engine.synergy(initial, "ott").second
        assertEquals(native + 35, engine.synergy(s, "ott").second)
        val challenge = s.copy(challengeBoard = true)
        assertEquals(native, engine.synergy(challenge, "ott").second)
        assertEquals(30, assertNotNull(engine.swipe(challenge, challenge.rows.first().id, start)).state.account.mutationTrial?.remaining)
        assertNull(engine.swipe(s, Long.MAX_VALUE, start))
        val paused = s.copy(active = deck - app)
        assertNull(MutationTrials.active(rules, paused))
        assertEquals(30, assertNotNull(engine.swipe(paused, paused.rows.last().id, start)).state.account.mutationTrial?.remaining)
        for (turn in 1..31) {
            val now = start + turn * 60_000L
            s = assertNotNull(engine.swipe(s, assertNotNull(engine.bestTarget(s, now)), now)).state
            if (turn == 10) {
                val raw = SaveCodec.encode(s, checked = true)
                s = SaveCodec.decode(raw)
                assertEquals(20, s.account.mutationTrial?.remaining)
            }
            assertEquals((30 - turn).coerceAtLeast(0), s.account.mutationTrial?.remaining)
        }
        assertNull(MutationTrials.active(rules, s))
        assertNull(MutationTrials.start(rules, s, app))
        assertEquals(initial.account.credits, s.account.credits)
        assertEquals(initial.account.premium, s.account.premium)
    }

    @Test
    fun bothPrestigesExpireTheSavedTrialWithoutRenewingEligibility() {
        val s = assertNotNull(MutationTrials.start(rules, prepared(), app))
        fun verify(next: GameState) {
            val equippedAgain = next.copy(active = deck, appLevels = s.appLevels)
            assertTrue(assertNotNull(equippedAgain.account.mutationTrial).endedByPrestige)
            assertNull(MutationTrials.active(rules, equippedAgain))
            assertNull(MutationTrials.start(rules, equippedAgain, app))
        }
        verify(assertNotNull(engine.factoryReset(s, start + 1)))
        val ready = s.copy(backup = s.backup.copy(resets = rules.syncMinResets, lifetime = 100_000),
            prestigeRhythm = PrestigeRhythm(cycleStartedAt = start,
                previousRun = PrestigeRun(76, BigInteger.valueOf(500)), latestRun = PrestigeRun(78, BigInteger.valueOf(600))))
        verify(assertNotNull(engine.sync(ready, start + 14 * DAY_MS)))
    }
}
