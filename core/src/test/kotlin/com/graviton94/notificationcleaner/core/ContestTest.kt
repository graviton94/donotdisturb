package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class ContestTest {
    private val t = Contest.start(2960) + 2 * DAY_MS + 12_345
    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private fun JsonObject.int(k: String) = getValue(k).jsonPrimitive.int

    private val e = Engine(RuleSet.growthV1())
    private fun grown(level: Int, rank: Int, stars: Int = 0) = e.newGame(t, 9).let { s ->
        val apps = Catalog.apps.filter { it.tier <= 6 }.take(6).map { it.id }
        s.copy(level = level, appLevels = apps.associateWith { rank }, active = apps)
            .withAccount { a -> a.copy(premium = apps.associateWith { stars }, passUntil = t + DAY_MS) } }

    private fun play(s: WebSession, start: Long, counted: Boolean = false): JsonObject {
        var at = start
        while (true) {
            at += 1_700
            s.snapshot(at); s.panel(at); s.meta(at)   // the page polls: polling must not change the run
            if (json(s.snapshot(at)).getValue("fever").jsonObject.getValue("ready").jsonPrimitive.boolean)
                assertTrue(json(s.fever(at)).getValue("ok").jsonPrimitive.boolean)
            val id = json(s.hint(at)).getValue("id").jsonPrimitive.longOrNull ?: break
            if (!json(s.swipe(id, at)).getValue("ok").jsonPrimitive.boolean) break
        }
        assertEquals("contest_over", json(s.swipe(1, at)).getValue("reason").jsonPrimitive.content)
        return json(s.contestEnd(at, counted))
    }
    private fun run(o: JsonObject) = ContestRun(o.int("week").toLong(), Json.decodeFromString(o.getValue("moves").toString()),
        o.getValue("build").jsonPrimitive.content)

    @Test fun growthDecidesTheScore() {
        val small = grown(20, 10); val more = grown(20, 12); val big = grown(60, 60, 3)
        val power = listOf(small, more, big).map { RankedBuild.points(RankedBuild.strength(RankedBuild.engine(), RankedBuild.of(it))) }
        assertTrue(power[0] < power[1] && power[1] < power[2], "$power")
        val ends = listOf(small, big).map { g -> val s = WebSession(state = g, now = t); s.contestStart(t)
            assertEquals(Contest.kinds(RankedBuild.of(g)), s.state.active); play(s, t) }
        ends.forEach { assertEquals(it.int("points"), Contest.replay(run(it))) }
        assertTrue(ends[0].int("points") < ends[1].int("power"), "a much bigger game starts above a small one's result")
        assertEquals(3_000, RankedBuild.points(1000.toBigInteger()))
        assertEquals(150_000, RankedBuild.points(java.math.BigInteger.TEN.pow(150)))
        for (w in 2950L..2990L)
            assertEquals(if (ContestTheme.of(w) == ContestTheme.Spam) 2 else 0, Contest.board(w, RankedBuild.of(small)).rows.count { it.kind == RowKind.Spam })
    }

    @Test fun everyContestBoardHoldsFiveApps() {
        val big = RankedBuild.of(grown(60, 60, 3).copy(backup = Backup(resets = 1, bestLevel = 60))); val small = RankedBuild.of(grown(12, 5).let { it.copy(active = it.active.take(3), appLevels = it.appLevels.filterKeys { id -> id in it.active.take(3) }) })
        assertTrue(big.active.size > 5 && RankedBuild.engine().minSlots(big) > 5)
        assertEquals(3, RankedBuild.engine(kinds = Contest.KINDS).planReach(Contest.board(2960, small)), "five apps still see two-move plans a drop ahead")
        for (b in listOf(big, small)) for (w in listOf(2960L, 2962L)) {
            val play = Contest.Play(w, b)
            assertEquals(5, play.state.active.size); assertEquals(5, play.state.active.distinct().size)
            assertTrue(play.state.rows.filter { it.kind == RowKind.App }.all { it.app in play.state.active })
            var ms = 0L; repeat(12) { ms += 1_000; play.swipe(play.state.rows.first { it.kind == RowKind.App }.id, ms) }
            assertEquals(12, play.swipes); assertEquals(Contest.kinds(b), play.state.active, "a swipe adds no app")
            assertEquals(RankedBuild.power(RankedBuild.engine(), b), play.power, "the whole deck still counts as growth")
        }
        assertTrue(big.active.containsAll(Contest.kinds(big)))
        assertEquals(small.active, Contest.kinds(small).take(3)); assertTrue(Contest.kinds(small).drop(3).none { it in small.appLevels })
        val s = WebSession(state = grown(12, 5), now = t); assertEquals(5, json(s.meta(t)).getValue("contest").jsonObject.getValue("kinds").jsonArray.size)
    }

    @Test fun aLentDeckIsTheSameGameForEveryone() {
        val weeks = (2961L..2979L step 2)
        assertTrue(weeks.all { ContestTheme.of(it) == ContestTheme.Deck } && (2960L..2980L step 2).all { LentDeck.of(it) == null })
        assertEquals(LentDeck.entries.toSet(), weeks.mapNotNull(LentDeck::of).toSet()); assertEquals(LentDeck.Map, LentDeck.of(2961))
        for (d in LentDeck.entries) {
            assertEquals(5, d.apps.distinct().size); assertTrue(d.apps.all(Catalog::hasApp) && d.apps.containsAll(d.tricks) && d.tricks.isNotEmpty())
        }
        val small = RankedBuild.of(grown(12, 5)); val big = RankedBuild.of(grown(60, 60, 3))
        for (w in weeks) {
            val (a, b) = Contest.Play(w, small) to Contest.Play(w, big)
            assertEquals(LentDeck.of(w)!!.apps, a.state.active); assertEquals(a.state.rows, b.state.rows)
            var ms = 0L
            while (!a.over(ms + 1_000)) { ms += 1_000
                val id = a.engine.playHint(a.engine.tick(a.state, a.at(ms)), a.at(ms)).id!!; assertNotNull(a.swipe(id, ms)); assertNotNull(b.swipe(id, ms)) }
            assertEquals(30, a.swipes); assertEquals(a.parts, b.parts, "what an account owns changes nothing on a lent deck")
            assertTrue(a.parts.getValue("chain").second > 0 && a.power < b.power, "growth still opens the score")
        }
        val at = Contest.start(2961) + DAY_MS; val s = WebSession(state = grown(40, 30), now = at); val before = s.saveState()
        val info = json(s.meta(at)).getValue("contest").jsonObject
        assertEquals("map", info.getValue("lentDeck").jsonPrimitive.content)
        assertEquals(LentDeck.Map.apps, info.getValue("kinds").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content })
        s.contestStart(at); val end = play(s, at); assertEquals(end.int("gained"), Contest.verify(run(end)).gained)
        assertEquals(before.active, s.saveState().active); assertEquals(before.appLevels, s.saveState().appLevels, "nothing borrowed is kept"); assertEquals(before.level, s.saveState().level)
    }

    @Test fun aWeakerDeckOrAResetKeepsThePlaceInTheRankings() {
        val g = grown(30, 30, 3).let { it.copy(appLevels = it.appLevels + Catalog.apps.first { a -> a.id !in it.active }.let { a -> a.id to 1 }) }
        val weak = g.active.drop(1) + g.appLevels.keys.first { it !in g.active }
        assertTrue(e.canSetDeck(g, weak), "${e.minSlots(g)}..${e.maxSlots(g)} $weak")
        val s = WebSession(state = g, now = t)
        fun contest() = json(s.meta(t)).getValue("contest").jsonObject
        val before = contest().int("power")
        assertFalse(contest().getValue("kept").jsonPrimitive.boolean)
        assertTrue(json(s.setDeck(weak, t)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(before, contest().int("power"))
        assertTrue(contest().getValue("kept").jsonPrimitive.boolean)
        assertEquals(g.active, contest().getValue("deck").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content })
        s.contestStart(t)
        assertEquals(Contest.kinds(RankedBuild.of(g)), s.state.active, "the ranked run uses the strongest growth")
        val end = play(s, t)
        val checked = Contest.verify(run(end))
        assertEquals(end.int("points"), checked.points)
        assertEquals(s.rankLeague(), checked.league)
        assertEquals(weak, s.state.active, "the main game keeps the deck in play")
        // it travels with the save, and a stronger game takes over again
        val back = SaveCodec.decode(SaveCodec.encode(s.saveState()))
        assertEquals(before, json(WebSession(state = back, now = t).meta(t)).getValue("contest").jsonObject.int("power"))
        s.setDeck(g.active, t)
        assertFalse(contest().getValue("kept").jsonPrimitive.boolean)
        assertFalse("rankBuild" in RankedBuild.encode(RankedBuild.of(back)), "a build never holds another one")
    }

    @Test fun theRecordBoardCountsOnlyWhatWasSwiped() {
        val s = WebSession(state = grown(40, 30, 2), now = t)
        fun best(at: Long) = json(s.meta(at)).getValue("contest").jsonObject.int("gainedBest")
        fun JsonObject.isNew() = getValue("gainedNew").jsonPrimitive.boolean
        assertEquals(0, best(t))
        s.contestStart(t)
        val practice = play(s, t)
        assertEquals(practice.int("points") - practice.int("power"), practice.int("gained"))
        assertTrue(practice.int("gained") > 0)
        assertEquals(0, practice.int("gainedBest")); assertFalse(practice.isNew())
        assertEquals(0, best(t), "practice leaves no record")
        s.contestStart(t)
        val run = play(s, t, counted = true)
        assertEquals(practice.int("gained"), run.int("gained"), "the week's board is the same every time")
        assertEquals(run.int("gained"), run.int("gainedBest")); assertTrue(run.isNew())
        // the server reads the same number from the moves, so the phone never has to send it
        assertEquals(run.int("gained"), Contest.verify(run(run)).gained)
        s.contestStart(t + DAY_MS)
        val short = json(s.swipe(s.state.rows.first().id, t + DAY_MS + 1_000)); assertTrue(short.getValue("ok").jsonPrimitive.boolean)
        val weaker = json(s.contestEnd(t + DAY_MS + 2_000, counted = true))
        assertTrue(weaker.int("gained") < run.int("gained"))
        assertEquals(run.int("gained"), weaker.int("gainedBest")); assertFalse(weaker.isNew())
        assertEquals(run.int("gained"), best(t + DAY_MS))
        val back = SaveCodec.decode(SaveCodec.encode(s.saveState()))
        assertEquals(run.int("gained"), json(WebSession(state = back, now = t).meta(t)).getValue("contest").jsonObject.int("gainedBest"))
        assertEquals(0, best(t + 7 * DAY_MS), "a new week starts empty")
        assertFalse("contestGained" in RankedBuild.encode(RankedBuild.of(back)))
    }

    @Test fun onlyWhatTheGameCouldHoldIsReplayed() {
        val small = grown(35, 40, 3).copy(backup = Backup(resets = 1, bestLevel = 35))   // before the first reset three apps are enough
        fun text(active: List<String>) = RankedBuild.encode(RankedBuild.of(small.copy(active = active)))
        assertEquals(6, RankedBuild.decode(text(small.active)).active.size)
        for (deck in listOf(small.active.take(1), small.active.take(3), small.active.take(5) + small.active.first()))
            assertFailsWith<IllegalArgumentException> { RankedBuild.decode(text(deck)) }
        val wild = e.assistMax(small, Assist.Wild)
        assertEquals(wild, RankedBuild.decode(RankedBuild.encode(small.copy(assists = mapOf(Assist.Wild to wild)))).assist(Assist.Wild))
        for (forged in listOf(small.copy(assists = mapOf(Assist.Wild to wild + 1)),
            small.copy(backup = small.backup.copy(items = mapOf(BackupItem.Wild to 11))),
            small.copy(events = EventCard.entries.toSet(), equipped = listOf(EventCard.AllHands, EventCard.Otp, EventCard.GroupText, EventCard.Update))))
            assertFailsWith<IllegalArgumentException> { RankedBuild.decode(RankedBuild.encode(RankedBuild.of(forged))) }
        val rich = small.copy(backup = small.backup.copy(items = mapOf(BackupItem.Value to 900)))   // sold without end
        assertEquals(900, RankedBuild.decode(RankedBuild.encode(rich)).backup.lv(BackupItem.Value))
    }

    @Test fun leaguesFollowGrowthAndNeverEnd() {
        assertEquals(listOf(0, 0, 1, 2, 5, 6, 6, 7, 8), listOf(0, 4_499, 4_500, 5_500, 21_499, 21_500, 22_099, 22_100, 22_700).map(RankLeague::of))
        for (n in 0..60) { assertEquals(n, RankLeague.of(RankLeague.opensAt(n))); assertTrue(RankLeague.opensAt(n) < RankLeague.opensAt(n + 1)) }
        assertTrue(RankLeague.of(Contest.MAX_POINTS) <= 999, "the server keeps three digits")
    }

    @Test fun practiceCannotBecomeARankedRecordAtFinish() {
        val session = WebSession(state = grown(40, 30), now = t)
        session.contestStart(t, practice = true)
        val end = play(session, t, counted = true)
        assertTrue(end.int("gained") > 0)
        assertEquals(0, end.int("gainedBest"))
        assertFalse(end.getValue("gainedNew").jsonPrimitive.boolean)
        assertFalse("moves" in end)
        assertEquals(0, SaveCodec.decode(session.save()).account.contestGained)
    }

    @Test fun lastSwipeClosesFeverInputAndReplay() {
        val week = (2960L..2964L).first { ContestTheme.of(it) == ContestTheme.Fever }
        val build = RankedBuild.of(grown(40, 30))
        val play = Contest.Play(week, build)
        repeat(Contest.SWIPES) { n -> assertNotNull(play.swipe(play.state.rows.first().id, n * 1000L)) }
        assertEquals(10_000, play.state.feverGaugeBp)
        val run = ContestRun(week, play.moves.toList(), RankedBuild.encode(build))
        assertEquals(play.points, Contest.replay(run))
        assertFalse(play.fever(31_000))
        assertFailsWith<IllegalArgumentException> {
            Contest.replay(run.copy(moves = run.moves + RankMove(Contest.FEVER_ROW, 31_000)))
        }
    }

    @Test fun practiceDealsAnotherBoard() {
        val apps = { play: Contest.Play -> play.state.rows.map { it.app } }
        for (week in 2_958L..2_961L) {
            val s = grown(60, 60, 0); val own = Contest.Play(week, RankedBuild.of(s))
            assertEquals(apps(own), apps(Contest.Play(week, RankedBuild.of(s), 0)))
            assertTrue((1L..5L).any { apps(Contest.Play(week, RankedBuild.of(s), it)) != apps(own) })
        }
    }

    @Test fun theFaceIsTheThreeBestApps() {
        val s = grown(60, 60, 0).withAccount { it.copy(premium = mapOf("memo" to 3)) }
        val face = RankedBuild.face(RankedBuild.of(s)).split(",")
        assertEquals("memo:3", face.first())
        assertEquals(minOf(3, s.active.size), face.size)
        assertTrue(face.all { it.substringBefore(":") in s.active })
    }

    @Test fun theBuildHoldsGrowthOnly() {
        val s = grown(60, 60, 3).withAccount { it.copy(credits = 500, boostUntil = t + DAY_MS, weeklyOwnerKey = "owner", processedClaims = listOf("claim")) }
            .copy(wallet = 99.toBigInteger())
        val text = RankedBuild.encode(RankedBuild.of(s))
        for (key in listOf("owner", "claim", "boostUntil", "credits", "passUntil", "wallet")) assertFalse(key in text, key)
        assertEquals(RankedBuild.of(s), RankedBuild.decode(text))
        assertTrue(text.length < RankedBuild.MAX_BYTES / 4)
        assertFailsWith<IllegalArgumentException> { RankedBuild.decode(RankedBuild.encode(RankedBuild.of(s.withAccount { it.copy(premium = mapOf("memo" to 50)) }))) }
        assertFailsWith<IllegalArgumentException> { RankedBuild.decode(RankedBuild.encode(RankedBuild.of(s).copy(active = listOf("weather", "nothing")))) }
    }

    @Test fun serverReplayMatchesTheClientForEveryTheme() {
        for (week in 2960L..2965L) {
            val now = Contest.start(week) + 3 * DAY_MS + 777
            val s = if (week % 2 == 0L) WebSession(state = grown(40, 30, 5), now = now) else WebSession.growthV1(growthFixture(Engine(RuleSet.growthV1()), "set", now), now)
            val saved = s.saveState()
            assertTrue(json(s.contestStart(now)).getValue("ok").jsonPrimitive.boolean)
            val end = play(s, now)
            val run = run(end)
            assertEquals(Contest.SWIPES, end.int("swipes"))
            if (ContestTheme.of(week) == ContestTheme.Fever) assertTrue(run.moves.count { it.rowId == Contest.FEVER_ROW } >= 2, "one fever is no fever week")
            assertEquals(end.int("points"), Contest.replay(run))
            // the parts say where every point came from, and nothing outside the week's theme pays
            val parts = end.getValue("parts").jsonArray.map { it.jsonObject }
            assertEquals(end.int("points") - end.int("power"), parts.sumOf { it.int("points") })
            val extra = when (ContestTheme.of(week)) { ContestTheme.Deck -> setOf("chain"); ContestTheme.Spam -> setOf("spam"); ContestTheme.Fever -> setOf("fever") }
            assertTrue(parts.all { it.int("count") > 0 && it.getValue("id").jsonPrimitive.content in extra + "burst" })
            // the main game is untouched by the run
            assertEquals(saved.wallet, s.saveState().wallet)
            assertEquals(saved.account.skill, s.saveState().account.skill)
            assertEquals(saved.rows, s.saveState().rows)
            assertFailsWith<IllegalArgumentException> { Contest.replay(run.copy(moves = run.moves + run.moves.last())) }
            assertFailsWith<IllegalArgumentException> { Contest.replay(run.copy(moves = run.moves.reversed())) }
        }
    }

    @Test fun entriesCloseAnHourBeforeTheWeekEndsButPracticeGoesOn() {
        val end = Contest.start(2961)
        val s = WebSession(now = end - 1_800_000)
        val info = json(s.meta(end - 1_800_000)).getValue("contest").jsonObject
        assertEquals(end - Contest.CLOSE_MS, info.getValue("closesAt").jsonPrimitive.long)
        assertEquals(end, info.getValue("endsAt").jsonPrimitive.long)
        assertTrue(Contest.CLOSE_MS > Contest.RUN_MS)
        assertTrue(json(s.contestStart(end - 1_800_000)).getValue("ok").jsonPrimitive.boolean)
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

    @Test fun aMedalInReachIsSaidOnce() {
        for (m in Mastery.entries) for (t in 1..12) {
            val from = if (t == 1) 0L else m.goal(t - 1)
            val said = (from until m.goal(t) - 1).filter { v ->
                SkillBook.near(SkillRecord(mapOf(m.id to v)), SkillRecord(mapOf(m.id to v + 1))).isNotEmpty() }
            assertEquals(if (m.goal(t) - from >= 4) 1 else 0, said.size, "${m.id} $t")
            assertTrue(said.all { m.goal(t) - it - 1 in 1..10 })
        }
        assertTrue(SkillBook.near(SkillRecord(), SkillRecord()).isEmpty())
    }

    @Test fun masteryGoesOnPastTheLastMedal() {
        for (m in Mastery.entries) for (t in 1..60) {
            assertEquals(t, m.tier(m.goal(t)), "${m.id} $t"); assertEquals(t - 1, m.tier(m.goal(t) - 1), "${m.id} $t")
        }
        assertEquals(35, Mastery.Combo.goal(5)); assertEquals(240, Mastery.TwoMove.goal(5))
        assertEquals(Mastery.MAX_TIER.toInt(), Mastery.TwoMove.tier(Long.MAX_VALUE))
        val r = SkillRecord(mapOf("two_move" to 240L, "combo" to 12L)); assertEquals(7, SkillBook.level(r))
        val row = SkillBook.json(r).first().jsonObject
        assertEquals(listOf(5, 4, 360, 240), listOf("tier", "tiers", "goal", "from").map { row.int(it) })
        assertEquals(5, SkillBook.ups(SkillRecord(mapOf("two_move" to 239L)), SkillRecord(mapOf("two_move" to 240L))).single().jsonObject.int("tier"))
    }
}
