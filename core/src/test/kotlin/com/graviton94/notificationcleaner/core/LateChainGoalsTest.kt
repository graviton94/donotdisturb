package com.graviton94.notificationcleaner.core

import java.math.BigInteger.ONE
import java.math.BigInteger.ZERO
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LateChainGoalsTest {
    private val now = 60 * DAY_MS
    private val rules = RuleSet.live().copy(lateChainGoalMoves = 2, fallingChains = false)
    private val engine = Engine(rules)
    private val control = Engine(rules.copy(lateChainGoalMoves = 0))
    private val apps = listOf("alarm", "weather", "memo", "flash")

    private fun record(level: Int = 91) = engine.newGame(now, 6, Backup(bestLevel = 90, cloud = Cloud(syncs = 1))).copy(
        level = level, runEarned = rules.levelCeil(level, 0), appLevels = apps.associateWith { 1 }, active = apps,
    )

    private fun chain(s: GameState): GameState {
        val board = listOf("alarm", "weather", "memo", "flash", "memo", "weather", "alarm")
        val firstId = s.nextId
        return s.copy(rows = board.mapIndexed { i, app ->
            Row(firstId + i, RowKind.App, app, count = rules.threshold, threshold = rules.threshold)
        }, nextId = firstId + board.size)
    }

    @Test fun qualifyingSwipesRestoreAndPayOnlyTheNextLevelOutsideOrdinaryIncome() {
        val start = chain(record())
        val first = assertNotNull(engine.swipe(start, start.rows[3].id, now))
        assertEquals(3, first.beats.count { it is Beat.Burst })
        assertEquals(ZERO, first.lateChainPaid)
        assertEquals(1, first.state.lateChainGoal?.qualifyingMoves)
        val restored = SaveCodec.decode(SaveCodec.encode(first.state, checked = true))
        assertEquals(first.state, restored)

        val ready = chain(restored)
        val ordinary = assertNotNull(control.swipe(ready, ready.rows[3].id, now + 5_000))
        val session = WebSession(engine, ready, now)
        val result = Json.parseToJsonElement(session.swipe(ready.rows[3].id, now + 5_000)).jsonObject
        val rewarded = session.state
        val received = rules.levelCeil(92, 0) - ordinary.state.runEarned
        assertTrue(received > ZERO)
        assertEquals(received.toString(), result.getValue("lateChainPaidP").jsonPrimitive.content)
        assertEquals((ordinary.walletPaid + received).toString(), result.getValue("walletPaid").jsonPrimitive.content)
        assertEquals(ordinary.state.wallet + received, rewarded.wallet)
        assertEquals(ordinary.state.runEarned + received, rewarded.runEarned)
        assertEquals(92, rewarded.level)
        assertEquals(ordinary.state.earnRate, rewarded.earnRate)
        assertEquals(ordinary.state.lastEarned, rewarded.lastEarned)
        assertEquals(ordinary.state.lastBurstP, rewarded.lastBurstP)
        assertEquals(ordinary.state.bestSwipe, rewarded.bestSwipe)
        assertEquals(ordinary.state.prestigeRhythm.activeP, rewarded.prestigeRhythm.activeP)
        assertNull(rewarded.lateChainGoal)
        assertEquals(listOf("92"), result.getValue("beats").jsonArray.map { it.jsonObject }
            .filter { it["t"]?.jsonPrimitive?.content == "levelUp" }.map { it.getValue("level").jsonPrimitive.content })
        val staleInput = Json.parseToJsonElement(session.swipe(ready.rows[3].id, now + 5_001)).jsonObject
        assertEquals("false", staleInput.getValue("ok").jsonPrimitive.content)
        assertNull(staleInput["lateChainPaidP"])
    }

    @Test fun onlyNewMainBoardTerritoryAndPhysicalChainsQualify() {
        val s = chain(record())
        assertNotNull(LateChainGoals.current(engine, s))
        assertNull(LateChainGoals.current(control, s))
        assertNull(LateChainGoals.current(engine, s.copy(challengeBoard = true)))
        assertNull(LateChainGoals.current(engine, s.copy(backup = s.backup.copy(bestLevel = 92))))
        assertNull(LateChainGoals.current(engine, s.copy(backup = s.backup.copy(cloud = Cloud()))))
        assertNull(LateChainGoals.current(engine, record(124)))
        val weak = assertNotNull(engine.swipe(s, s.rows.first().id, now))
        assertNull(weak.state.lateChainGoal)

        val event = s.copy(rows = s.rows.mapIndexed { i, row ->
            if (i == 3) Row(row.id, RowKind.Event, event = EventCard.Otp) else row
        })
        val card = assertNotNull(engine.swipe(event, event.rows[3].id, now))
        assertEquals(3, card.beats.count { it is Beat.Burst })
        assertNull(card.state.lateChainGoal)
        val challenge = assertNotNull(engine.swipe(s.copy(challengeBoard = true), s.rows[3].id, now))
        assertNull(challenge.state.lateChainGoal)
    }

    @Test fun naturalLevelUpWinsAndResetDropsIncompleteProgress() {
        val start = chain(record())
        val first = assertNotNull(engine.swipe(start, start.rows[3].id, now))
        val almost = chain(first.state.copy(runEarned = rules.levelCeil(92, 0) - ONE))
        val natural = assertNotNull(engine.swipe(almost, almost.rows[3].id, now + 5_000))
        assertTrue(natural.state.level >= 92)
        assertEquals(ZERO, natural.lateChainPaid)
        assertNull(natural.state.lateChainGoal)

        val reset = assertNotNull(engine.factoryReset(first.state, now + 10_000))
        assertNull(reset.lateChainGoal)
        assertTrue(reset.backup.bestLevel >= 91)
    }

    @Test fun insufficientPayoutRoomHoldsTheCompletedStepUntilItCanSettle() {
        val first = record()
        val goal = assertNotNull(LateChainGoals.current(engine, first))
        val oneLeft = first.copy(lateChainGoal = goal.copy(qualifyingMoves = 1))
        val wait = LateChainGoals.settle(engine, oneLeft, oneLeft, ZERO)
        assertEquals(ZERO, wait.paid)
        assertEquals(2, wait.state.lateChainGoal?.qualifyingMoves)
        val settled = LateChainGoals.settle(engine, wait.state, wait.state, goal.quotedP)
        assertEquals(goal.quotedP, settled.paid)
        assertEquals(92, settled.state.level)
        assertNull(settled.state.lateChainGoal)
    }
}
