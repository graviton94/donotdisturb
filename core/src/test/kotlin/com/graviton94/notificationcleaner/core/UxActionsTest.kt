package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UxActionsTest {
    private val now = 1_700_000_000_000L
    private val engine = Engine(RuleSet.live())

    private fun parse(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun JsonObject.value(key: String) = getValue(key).jsonPrimitive
    private fun JsonObject.amount(key: String) = BigInteger(value(key).content)
    private fun JsonObject.objects(key: String) = getValue(key).jsonArray.map { it.jsonObject }

    @Test fun inboxClaimsEachLedgerOnceAndLeavesAdAndChallengeActions() {
        val day = dayOf(now)
        val base = engine.newGame(now, 8).copy(level = 40, runEarned = engine.rules.levelP(40),
            earnRate = BigInteger.valueOf(50_000), energy = 4)
        val grown = base.withAccount {
            it.copy(growthEpochDay = day - 100, missionProgressDay = day,
                missionProgress = Meta(engine).missionsFor(now).associate { it.stat.name to it.goal },
                rookieDay = day, openingFirstSwipeAt = now - 100_000,
                stats = mapOf(Stat.Swipes.name to 12),
                titles = setOf(Achievement.FirstReset.title),
                achievementCounts = mapOf(Achievement.FirstReset.name to 2L),
                collectedApps = Catalog.apps.take(10).map { app -> app.id }.toSet())
        }
        val daily = GrowthProgress.period(grown, now, false).let { it.copy(progress = it.goals) }
        val week = GrowthProgress.period(grown, now, true).let { it.copy(progress = it.goals) }
        val ready = grown.withAccount { it.copy(dailyGoals = daily, weeklyGoals = week) }
        val session = WebSession(engine, ready, now)
        assertFalse(parse(session.bm(now)).value("missionsClaimed").boolean)
        val quoted = parse(session.snapshot(now)).objects("claimables")
        assertTrue(quoted.any { it.value("kind").content == "ad" })
        assertTrue(quoted.any { it.value("kind").content == "action" && it.value("remaining").int > 0 })
        assertEquals(0L, quoted.first { it.value("id").content == "daily" }.getValue("reward").jsonObject.value("data").content.toLong())
        val paid = parse(session.claimAll(now))
        assertEquals(setOf("attendance", "mission", "book", "growth", "achievement", "rookie", "opening"),
            paid.objects("claimed").map { it.value("kind").content }.toSet())
        val total = paid.getValue("total").jsonObject
        assertEquals(engine.rules.attendanceBoard.first().data + engine.rules.missionCredits + 50, total.value("data").content.toLong())
        assertEquals(4, total.value("pieces").int)
        assertTrue(total.amount("p").signum() > 0)
        assertTrue(parse(session.bm(now)).value("missionsClaimed").boolean)
        assertTrue(session.state.account.adUses.isEmpty())
        val restored = WebSession(engine, SaveCodec.decode(session.save()), now)
        assertFalse(parse(restored.claimAll(now)).value("ok").boolean)
        assertTrue(parse(restored.bm(now)).value("missionsClaimed").boolean)
        assertFalse(parse(restored.bm(now + 86_400_000L)).value("missionsClaimed").boolean)
    }

    @Test fun forecastUsesAffordableActionsAndUpgradeQuotesAgreeWithExecution() {
        val base = engine.newGame(now, 9).copy(level = 15, runEarned = engine.rules.levelP(15), wallet = BigInteger.valueOf(12_000))
            .withAccount { it.copy(attendDay = dayOf(now)) }
        val session = WebSession(engine, base, now)
        val original = parse(session.panel(now))
        val candidates = original.getValue("state").jsonObject.objects("nextActions")
        assertEquals(3, candidates.size)
        assertTrue(candidates.all { it.amount("costP") <= base.wallet })
        val paid = candidates.filter { it.amount("costP").signum() > 0 }
        for ((a, b) in paid.zipWithNext())
            assertTrue(a.amount("gainPerMin") * b.amount("costP") >= b.amount("gainPerMin") * a.amount("costP"))
        val memo = original.objects("apps").first { it.value("id").content == "memo" }
        val quote = memo.getValue("nextUpgrade").jsonObject
        val beforePower = original.amount("deckPower")
        assertTrue(parse(session.upgrade("memo", now)).value("ok").boolean)
        val actual = parse(session.panel(now))
        assertEquals(actual.amount("deckPower") - beforePower, quote.amount("deckPowerDelta"))
        assertEquals(engine.appIncomePerMinute(session.state, "memo") - engine.appIncomePerMinute(base, "memo"), quote.amount("gainPerMin"))
    }

    @Test fun returnSummaryUsesTheActualSettlementAndAwayWindow() {
        val away = 10 * 60_000L
        val base = engine.newGame(now - away, 10).copy(level = 3, runEarned = engine.rules.levelP(3),
            earnRate = BigInteger.valueOf(50_000), energy = 2, nextChargeAt = now - away + 5_000)
            .withAccount { it.copy(passUntil = now - 60_000L, boostUntil = now - 120_000L, overclockUntil = now + 60_000L) }
        val session = WebSession(engine, base, now)
        val response = parse(session.offline(away, now))
        val summary = response.getValue("returnSummary").jsonObject
        assertEquals(response.amount("paid"), summary.amount("earnedP"))
        assertEquals(0, summary.value("autoClears").int)
        assertEquals(session.state.energy - base.energy, summary.value("batteryRecharged").int)
        assertEquals(setOf("pass", "boost"), summary.objects("expired").map { it.value("id").content }.toSet())
        assertTrue(summary.objects("unlocked").any { it.value("id").content == "Update" })
    }

    @Test fun openingCheckpointsRequireWorkAndPersistOnlyCosmeticRewards() {
        val start = now
        val base = engine.newGame(start, 5).withAccount {
            it.copy(openingFirstSwipeAt = start, stats = mapOf(Stat.Swipes.name to 6), attendDay = dayOf(start))
        }
        val session = WebSession(engine, base, start)
        assertEquals(start + 50_000, parse(session.snapshot(start)).value("openingRewardNextAt").content.toLong())
        assertFalse(parse(session.claimOpening(start + 49_999)).value("ok").boolean)
        assertTrue(parse(session.claimOpening(start + 100_000)).value("ok").boolean)
        assertEquals(2, session.state.account.pieces)
        assertEquals(base.wallet, session.state.wallet)
        val restored = WebSession(engine, SaveCodec.decode(session.save()), start + 600_000)
        assertFalse(parse(restored.claimOpening(start + 600_000)).value("ok").boolean)
    }
}
