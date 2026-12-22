package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class ContestTest {
    private val t = Contest.start(2960) + 2 * DAY_MS + 12_345
    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private fun JsonObject.int(k: String) = getValue(k).jsonPrimitive.int

    @Test fun everyoneStartsFromTheSameBoardWhateverTheyOwn() {
        val a = WebSession(now = t)
        val rich = Engine(RuleSet.play()).newGame(t, 9).let { it.copy(level = 90).withAccount { a -> a.copy(premium = mapOf("memo" to 5), passUntil = t + DAY_MS) } }
        val b = WebSession(state = rich, now = t)
        val rows = listOf(a, b).map { json(it.contestStart(t)).getValue("state").jsonObject.getValue("rows") }
        assertEquals(rows[0], rows[1])
        for (w in 2950L..2990L) {
            assertEquals(6, Contest.deck(w).size)
            assertEquals(if (ContestTheme.of(w) == ContestTheme.Spam) 2 else 0, Contest.board(w).rows.count { it.kind == RowKind.Spam })
        }
    }

    @Test fun serverReplayMatchesTheClientForEveryTheme() {
        for (week in 2960L..2965L) {
            val now = Contest.start(week) + 3 * DAY_MS + 777
            val s = WebSession(now = now)
            val saved = s.saveState()
            assertTrue(json(s.contestStart(now)).getValue("ok").jsonPrimitive.boolean)
            var at = now
            while (true) {
                at += 1_700
                s.snapshot(at)   // the page polls: polling must not change the run
                if (json(s.snapshot(at)).getValue("fever").jsonObject.getValue("ready").jsonPrimitive.boolean)
                    assertTrue(json(s.fever(at)).getValue("ok").jsonPrimitive.boolean)
                val id = json(s.hint(at)).getValue("id").jsonPrimitive.longOrNull ?: break
                if (!json(s.swipe(id, at)).getValue("ok").jsonPrimitive.boolean) break
            }
            assertEquals("contest_over", json(s.swipe(1, at)).getValue("reason").jsonPrimitive.content)
            val end = json(s.contestEnd(at))
            val run = ContestRun(week, Json.decodeFromString<List<RankMove>>(end.getValue("moves").toString()))
            assertEquals(Contest.SWIPES, end.int("swipes"))
            if (ContestTheme.of(week) == ContestTheme.Fever) assertTrue(run.moves.any { it.rowId == Contest.FEVER_ROW })
            assertEquals(end.int("points"), Contest.replay(run))
            // the main game is untouched by the run
            assertEquals(saved.wallet, s.saveState().wallet)
            assertEquals(saved.account.skill, s.saveState().account.skill)
            assertEquals(saved.rows, s.saveState().rows)
            assertFailsWith<IllegalArgumentException> { Contest.replay(run.copy(moves = run.moves + run.moves.last())) }
            assertFailsWith<IllegalArgumentException> { Contest.replay(run.copy(moves = run.moves.reversed())) }
        }
    }

    @Test fun lateStartsAndMissingRunsAreRefused() {
        val s = WebSession(now = t)
        assertEquals("week_close", json(s.contestStart(Contest.start(2961) - 60_000)).getValue("reason").jsonPrimitive.content)
        assertFalse(json(s.contestEnd(t)).getValue("ok").jsonPrimitive.boolean)
        s.contestStart(t)
        assertEquals("active", json(s.contestStart(t)).getValue("reason").jsonPrimitive.content)
    }

    @Test fun masteryCountsOnlyMainPlayAndSurvivesSaves() {
        val s = WebSession(now = t)
        var at = t
        var medals = 0
        repeat(60) {
            at += 1_500; val id = json(s.hint(at)).getValue("id").jsonPrimitive.longOrNull ?: return@repeat
            medals += json(s.swipe(id, at))["masteryUp"]?.jsonArray?.size ?: 0
        }
        val counts = s.saveState().account.skill.counts
        assertTrue((counts["combo"] ?: 0) > 0)
        assertEquals(counts, SaveCodec.decode(SaveCodec.encode(s.saveState())).account.skill.counts)
        val list = json(s.meta(at)).getValue("mastery").jsonArray
        assertEquals(Mastery.entries.size, list.size)
        assertTrue(medals > 0 && medals <= list.sumOf { it.jsonObject.int("tier") })
        assertEquals(2, SkillBook.tier(SkillRecord(mapOf("two_move" to 10L)), Mastery.TwoMove))
    }
}
