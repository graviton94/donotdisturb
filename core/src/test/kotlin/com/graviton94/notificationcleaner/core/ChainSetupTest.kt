package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChainSetupTest {
    private val engine = Engine(RuleSet.live().copy(firstRunFreeSwipes = 0))
    private val now = 1_700_000_000_000L

    private fun app(id: Long, app: String, count: Int = engine.rules.threshold) =
        Row(id, RowKind.App, app, count = count, threshold = engine.rules.threshold)

    private fun board(seed: Long = 1L) = engine.newGame(now, seed).copy(
        rows = listOf(app(1, "alarm"), app(2, "memo"), Row(3, RowKind.Spam), app(4, "alarm")),
        active = listOf("alarm", "memo", "weather"), nextId = 5, swipes = 1, energy = 2,
    )

    @Test
    fun setupUsesTheOriginalRowsAcrossRefillSeeds() {
        for (seed in 1L..128L) {
            val state = board(seed)
            val setup = assertNotNull(engine.chainSetup(state))
            assertEquals(ChainSetup(3, 2, listOf(1L, 4L)), setup)
            verifySetup(engine, state, setup, now)
        }
    }

    @Test
    fun declinesWhenAnotherMoveOrTooLittleBatteryMakesTheSetupInappropriate() {
        val state = board()
        assertNull(engine.chainSetup(state.copy(energy = 1, feverUntil = now + 10_000)))
        assertNotNull(engine.chainSetup(state.copy(energy = 1, freeSwipes = 1)))
        assertNull(engine.chainSetup(state.copy(challengeBoard = true)))
        assertNull(engine.chainSetup(state.copy(rows = state.rows.drop(2) + state.rows.take(1))))
        val low = state.rows.map { if (it.app != null) it.copy(count = 1) else it }
        assertNull(Engine(engine.rules.copy(threshold = 3)).chainSetup(state.copy(rows = low)))
    }

    @Test
    fun snapshotOffersASetupForThisBoardAndClearsItAfterTheFirstMove() {
        val state = board()
        val session = WebSession(engine, state, now)
        val setup = Json.parseToJsonElement(session.snapshot(now)).jsonObject.getValue("chainSetup").jsonObject
        fun id(key: String) = setup.getValue(key).jsonPrimitive.long
        assertEquals(state.swipes.toLong(), id("atSwipe"))
        assertEquals(listOf(1L, 4L), setup.getValue("matchIds").jsonArray.map { it.jsonPrimitive.long })
        val next = Json.parseToJsonElement(session.swipe(id("firstId"), now)).jsonObject.getValue("state").jsonObject
        assertNull(next["chainSetup"])
        assertEquals(id("nextId"), Json.parseToJsonElement(session.hint(now)).jsonObject.getValue("id").jsonPrimitive.long)
    }

    @Test
    fun webSessionLetsThePlayerFindTheSecondMoveAndChecksTheOriginalPair() {
        val (session, at) = findReadingSession()
        val before = session.state
        val setup = assertNotNull(engine.chainSetup(before))
        val first = Json.parseToJsonElement(session.swipe(setup.firstId, at)).jsonObject
        val prepared = first.getValue("state").jsonObject.getValue("chainReading").jsonObject
        assertEquals("prepared", prepared.getValue("phase").jsonPrimitive.content)
        assertEquals(before.swipes.toLong() + 1, prepared.getValue("atSwipe").jsonPrimitive.long)
        assertNull(prepared["firstId"])
        assertNull(prepared["nextId"])
        assertEquals(setup.matchIds, prepared.getValue("matchIds").jsonArray.map { it.jsonPrimitive.long })
        assertEquals("prepared", first.getValue("chainReadingResult").jsonObject.getValue("kind").jsonPrimitive.content)

        val refused = Json.parseToJsonElement(session.swipe(-1, at)).jsonObject
        assertEquals(prepared, refused.getValue("state").jsonObject["chainReading"])
        val reopened = WebSession(engine, session.state, at)
        assertNull(Json.parseToJsonElement(reopened.snapshot(at)).jsonObject["chainReading"])

        val second = Json.parseToJsonElement(session.swipe(setup.nextId, at + 1_500)).jsonObject
        val result = second.getValue("chainReadingResult").jsonObject
        assertEquals("completed", result.getValue("kind").jsonPrimitive.content)
        assertEquals(setup.matchIds, result.getValue("matchIds").jsonArray.map { it.jsonPrimitive.long })
        assertNull(second.getValue("state").jsonObject["chainReading"])
    }

    private fun findReadingSession(): Pair<WebSession, Long> {
        // Search with the same inputs as the paired replay and replay only the matching seed through WebSession.
        for (seed in 1L..80L) {
            val random = Random(seed)
            val initial = engine.newGame(now, seed)
            var state = initial
            var at = now
            val moves = mutableListOf<Pair<Long, Long>>()
            val reading = ChainReading()
            repeat(100) {
                at += 3_000
                state = engine.tick(state, at)
                if (!engine.canSwipe(state, at)) {
                    at = state.nextChargeAt
                    state = engine.tick(state, at)
                }
                val run = "0:0"
                val scheduled = reading.cue(state, run, engine.chainSetup(state))
                if (scheduled?.phase == "first") {
                    val session = WebSession(engine, initial, now)
                    moves.forEach { (id, time) -> session.swipe(id, time) }
                    val cue = Json.parseToJsonElement(session.snapshot(at)).jsonObject.getValue("chainReading").jsonObject
                    assertEquals("first", cue.getValue("phase").jsonPrimitive.content)
                    assertEquals(scheduled.firstId, cue.getValue("firstId").jsonPrimitive.long)
                    assertNull(cue["nextId"])
                    return session to at
                }
                val id = if (random.nextInt(4) != 0) state.rows.random(random).id else
                    assertNotNull(engine.tutorialTarget(state, at))
                val move = assertNotNull(engine.swipe(state, id, at))
                reading.record(state, move, run) { engine.chainSetup(state) }
                moves.add(id to at)
                state = move.state
            }
        }
        error("Fixed seeds should produce a two-move cue after dry swipes")
    }

    @Test
    fun comparesTwoMoveHintsAfterTwoDrySwipesOnTheSameBoards() {
        val engine = Engine(RuleSet.live())
        for (novice in listOf(true, false)) {
            var eligible = 0
            var offered = 0
            var existingHit = 0
            var newHit = 0
            var existingHitWhenOffered = 0
            var existingDouble = 0
            var newDouble = 0
            for (seed in 1L..80L) {
                val random = Random(seed)
                var time = now
                var state = engine.newGame(time, seed)
                var dry = 0
                var compared = false
                repeat(100) {
                    time += 3_000
                    state = engine.tick(state, time)
                    if (!engine.canSwipe(state, time)) {
                        time = state.nextChargeAt
                        state = engine.tick(state, time)
                    }
                    val ordinary = engine.tutorialTarget(state, time) ?: return@repeat
                    if (!compared && dry >= 2 && engine.mergeTargets(state).isEmpty()) {
                        compared = true
                        eligible++
                        val first = assertNotNull(engine.swipe(state, ordinary, time))
                        val secondTime = time + 1_500
                        val existing = engine.tutorialTarget(first.state, secondTime)
                            ?.let { engine.swipe(first.state, it, secondTime) }
                        val oldBursts = maxOf(first.bursts(), existing?.bursts() ?: 0)
                        val setup = engine.chainSetup(state)
                        val newBursts = if (setup == null) oldBursts else {
                            offered++
                            if (oldBursts > 0) existingHitWhenOffered++
                            verifySetup(engine, state, setup, time).bursts()
                        }
                        if (oldBursts > 0) existingHit++
                        if (newBursts > 0) newHit++
                        if (oldBursts >= 2) existingDouble++
                        if (newBursts >= 2) newDouble++
                    }
                    val id = if (novice && random.nextInt(4) != 0) state.rows.random(random).id else ordinary
                    val move = assertNotNull(engine.swipe(state, id, time))
                    state = move.state
                    dry = if (move.bursts() == 0) dry + 1 else 0
                    if (dry == 0) compared = false
                }
            }
            assertTrue(offered > 0 && newHit > existingHit)
            println("CHAIN_SETUP ${if (novice) "mixed" else "existing_hint"} " +
                "eligible=$eligible offered=$offered oldOnOffered=$existingHitWhenOffered " +
                "oldHit=$existingHit newHit=$newHit oldDouble=$existingDouble newDouble=$newDouble")
        }
    }

    private fun SwipeOutcome.bursts() = beats.count { it is Beat.Burst }

    private fun verifySetup(engine: Engine, state: GameState, setup: ChainSetup, at: Long): SwipeOutcome {
        val first = assertNotNull(engine.swipe(state, setup.firstId, at))
        assertEquals(0, first.bursts())
        val next = assertNotNull(engine.swipe(first.state, setup.nextId, at + 1_500))
        val firstMerge = next.beats.filterIsInstance<Beat.Merged>().first()
        assertEquals(setup.matchIds, listOf(firstMerge.into.id, firstMerge.fromId))
        assertTrue(next.bursts() > 0)
        return next
    }
}
