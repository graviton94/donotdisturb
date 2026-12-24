package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class RankReplayTest {
    @Test fun everyWeekdayReplaysExactWebSessionPoints() {
        val start = java.time.LocalDate.of(2026, 12, 14).toEpochDay()
        for (day in start until start + 7) {
            val at = day * DAY_MS + 3_000L
            val session = WebSession(now = at)
            session.challengeStartV2(at)
            repeat(10) { index ->
                session.swipe(session.state.rows[index % session.state.rows.size].id, at + 20L + 800L * index)
            }
            val output = Json.parseToJsonElement(session.challengeEnd(at + 60_000)).jsonObject
            val moves = Json.decodeFromString<List<RankMove>>(output.getValue("rankMoves").toString())
            assertEquals(10, moves.size)
            val verified = RankReplay.verify(RankRun(day, moves, output.getValue("build").jsonPrimitive.content))
            assertEquals(output.getValue("weeklyPoints").jsonPrimitive.int, verified.points)
            assertEquals(ChallengeRule.today(at).swipeLimit, verified.swipeLimit)
            assertNull(verified.gained, "only the weekly contest has a record board")
        }
    }

    private val build = RankedBuild.encode(RankedBuild.of(Engine(RuleSet.growthV1()).newGame(0, 3)))

    @Test fun impossibleRowsTimingAndBudgetAreRejected() {
        assertFailsWith<IllegalArgumentException> { RankReplay.verify(RankRun(0, listOf(RankMove(999, 1)), build)) }
        assertFailsWith<IllegalArgumentException> { RankReplay.verify(RankRun(0, listOf(RankMove(1, 60_000)), build)) }
        assertFailsWith<IllegalArgumentException> { RankReplay.verify(RankRun(1, List(13) { RankMove(1, 1) }, build)) }
    }

    @Test fun aRunCannotNameItsOwnRules() {
        val run = """{"utcDay":0,"moves":[{"rowId":1,"atMs":1}],"build":${Json.encodeToString(build)}"""
        assertEquals(RankMove(1, 1), Json.decodeFromString<RankRun>("$run}").moves.single())
        assertFailsWith<IllegalArgumentException> { Json.decodeFromString<RankRun>("""$run,"edition":0}""") }
    }
}
