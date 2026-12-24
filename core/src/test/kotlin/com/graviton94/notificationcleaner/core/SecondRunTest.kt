package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Climbing back after a factory reset: the old record is passed soon, and nothing already known is announced as new. */
class SecondRunTest {
    private val rules = RuleSet.growthV1()
    private val engine = Engine(rules)
    private val now = 20_600L * 86_400_000L

    /** At the old wall (Lv 19), [share] of the time the run before needed already spent. */
    private fun atWall(resets: Int, share: Double): GameState {
        val fresh = engine.newGame(now, 5)
        val runEarned = rules.levelP(19)
        return fresh.copy(level = 19, runEarned = runEarned, backup = Backup(resets = resets, bestLevel = 19),
            prestigeRhythm = PrestigeRhythm(wallLevel = 19, wallActiveMs = 1_000_000, activeMs = (share * 1_000_000).toLong(), paidResets = resets))
    }

    private fun levelAfterSwipe(resets: Int, share: Double): Int {
        val session = WebSession(engine, atWall(resets, share), now)
        session.swipe(session.state.rows.first().id, now + 3_000)
        return session.state.level
    }

    @Test fun theFirstResetsPassTheirRecordEarlier() {
        assertEquals(19, levelAfterSwipe(1, .50))
        assertEquals(20, levelAfterSwipe(1, .62))
        assertEquals(19, levelAfterSwipe(2, .62)); assertEquals(20, levelAfterSwipe(2, .72))
        assertEquals(19, levelAfterSwipe(5, .82)); assertEquals(20, levelAfterSwipe(5, .92))
    }

    @Test fun whatAnEarlierRunOpenedIsMarkedSeen() {
        fun climb(best: Int): kotlinx.serialization.json.JsonObject {
            val before = engine.newGame(now, 5).copy(level = 3, runEarned = rules.levelP(3), earnRate = rules.levelP(18),
                backup = Backup(resets = if (best > 0) 1 else 0, bestLevel = best))
            return Json.parseToJsonElement(WebSession(engine, before, now).offline(3_600_000, now + 3_600_000)).jsonObject.getValue("levelUp").jsonObject
        }
        val first = climb(0); val again = climb(40)
        assertTrue("again" !in first && first.getValue("unlocks").jsonArray.none { "seen" in it.jsonObject })
        assertTrue("again" in again && again.getValue("unlocks").jsonArray.all { "seen" in it.jsonObject })
    }

    @Test fun theWayToTheFirstFileIsAGoalUntilItPays() {
        fun progress(share: Double): Pair<Int, Boolean> {
            val best = rules.levelP(24)
            val s = atWall(2, .1).let { it.copy(level = 23, runEarned = (best.toBigDecimal() * share.toBigDecimal()).toBigInteger(),
                backup = it.backup.copy(bestRunP = best, bestLevel = 24, lifetime = rules.backupFilesExact(best, 24, Backup()).toLong())) }
            val o = Json.parseToJsonElement(WebSession(engine, s, now).snapshot(now)).jsonObject
            return o.getValue("resetProgress").jsonObject.getValue("permille").jsonPrimitive.int to (o.getValue("backupFilesNow").jsonPrimitive.int > 0)
        }
        val early = progress(.2); val near = progress(.9); val past = progress(3.0)
        assertTrue(early.first in 1 until near.first && near.first < 1000 && !near.second, "$early $near")
        assertEquals(1000 to true, past)
    }
}
