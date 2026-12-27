package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*
import java.math.BigInteger

/** Taking part in the weekly contest and the daily challenge pays by the player's own pace, once a day, whatever the place. */
class RunPayTest {

    @Test fun restoredLentDeckRunCannotPayTwiceOrRestartTheDailyAllowance() {
        val at = Contest.start(2961) + DAY_MS
        val s = WebSession(state = game(), now = at)
        val before = s.saveState()
        run(s, at)
        val paid = s.saveState()
        assertEquals(before.active, paid.active)
        assertEquals(before.account.appBursts, paid.account.appBursts)
        assertEquals(before.account.skill, paid.account.skill)
        assertEquals(8_000.toBigInteger(), paid.wallet - before.wallet)
        val restored = WebSession(state = SaveCodec.decode(s.save()), now = at + hour)
        assertFalse(json(restored.contestEnd(at + hour, true)).flag("ok"))
        assertEquals(paid.wallet, restored.saveState().wallet)
        repeat(3) { run(restored, at + (it + 1) * hour) }
        assertEquals(3_200.toBigInteger(), restored.saveState().wallet - paid.wallet)
    }
    private val t = Contest.start(2960) + DAY_MS + 12_345   // a lent-deck week
    private val e = Engine(RuleSet.growthV1())
    private val hour = 3_600_000L
    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private fun JsonObject.flag(k: String) = getValue(k).jsonPrimitive.boolean
    private fun game(level: Int = 14, rate: Long = 1_000): GameState {
        val apps = Catalog.apps.filter { it.unlockLevel <= level }.take(4).map { it.id }
        return e.newGame(t, 9).copy(level = level, runEarned = e.rules.levelP(level), active = apps, appLevels = apps.associateWith { 8 }, earnRate = BigInteger.valueOf(rate))
    }
    private fun run(s: WebSession, from: Long, swipes: Int = 30, daily: Boolean = false): JsonObject {
        assertTrue(json(if (daily) s.challengeStartV2(from) else s.contestStart(from)).flag("ok"))
        var at = from
        repeat(swipes) { at += 1_500; val id = json(s.hint(at)).getValue("id").jsonPrimitive.longOrNull; if (id != null) s.swipe(id, at) }
        return json(if (daily) s.challengeEnd(at) else s.contestEnd(at))
    }

    @Test fun aRunPaysMinutesOfTheOwnIncomeAndNothingOfTheLentDeck() {
        val s = WebSession(state = game(), now = t); val was = s.state
        val quoted = json(s.meta(t)).toString().contains("\"payP\"")
        val o = run(s, t)
        assertTrue(quoted && o.flag("ok"))
        assertEquals(BigInteger.valueOf(8_000), s.state.runEarned - was.runEarned, "eight minutes of a thousand P")
        assertEquals(s.state.runEarned - was.runEarned, s.state.wallet - was.wallet)
        assertEquals(was.earnRate, s.state.earnRate, "the lent deck does not raise the measured pace")
        val again = s.state.runEarned; run(s, t + hour)
        assertEquals(again + BigInteger.valueOf(1_600), s.state.runEarned, "a fifth for the second run")
        run(s, t + 2 * hour); assertEquals(again + BigInteger.valueOf(3_200), s.state.runEarned, "and for the third")
        run(s, t + 3 * hour); assertEquals(again + BigInteger.valueOf(3_200), s.state.runEarned, "practice pays nothing")
        val tomorrow = s.state.runEarned; run(s, t + DAY_MS); assertEquals(tomorrow + BigInteger.valueOf(8_000), s.state.runEarned)
        val daily = s.state.runEarned; run(s, t + DAY_MS + hour, swipes = ChallengeRule.today(t + DAY_MS).swipeLimit / 2, daily = true)
        assertEquals(daily + BigInteger.valueOf(4_000), s.state.runEarned, "the daily challenge pays by itself, in full from half its swipes")
    }

    @Test fun aYoungGameRisesOneLevelAtMost() {
        val s = WebSession(state = game(rate = Long.MAX_VALUE), now = t)
        run(s, t); assertTrue(s.state.level in 14..15, "${s.state.level}")
    }

    @Test fun climbingBackToALevelAlreadyReachedMayRiseThree() {
        fun after(best: Int): Int { val s = WebSession(state = game(rate = Long.MAX_VALUE).let { it.copy(backup = it.backup.copy(bestLevel = best, resets = 1)) }, now = t); run(s, t); return s.state.level }
        assertTrue(after(14) in 14..15); assertTrue(after(16) in 15..16); assertTrue(after(40) in 16..17, "${after(40)}")
    }

    @Test fun stoppingEarlyKeepsTheRestForTheNextRun() {
        val s = WebSession(state = game(), now = t); val was = s.state.runEarned
        run(s, t, swipes = 15); assertEquals(BigInteger.valueOf(4_000), s.state.runEarned - was)
        run(s, t + hour); assertEquals(BigInteger.valueOf(8_000), s.state.runEarned - was)
        run(s, t + 2 * hour, swipes = 0); assertEquals(BigInteger.valueOf(8_000), s.state.runEarned - was)
    }

    @Test fun aRunGrowingFastIsPaidByWhatASwipeEarnsNow() {
        val s = WebSession(state = game(rate = 100).copy(swipePace = BigInteger.valueOf(500)), now = t); val was = s.state.runEarned
        run(s, t); assertEquals(BigInteger.valueOf(15_000), s.state.runEarned - was, "thirty swipes of 500 P beat eight minutes of 100 P")
        assertEquals(BigInteger.valueOf(500), s.state.swipePace, "the lent deck does not raise it")
        // the short average follows the game: after thirty swipes it is most of what they paid each
        val g = WebSession(state = game(), now = t); val from = g.state.runEarned; var at = t
        repeat(30) { at += 2_000; json(g.hint(at)).getValue("id").jsonPrimitive.longOrNull?.let { g.swipe(it, at) } }
        val mean = (g.state.runEarned - from).toDouble() / 30
        assertTrue(g.state.swipePace.toDouble() in mean * .3..mean * 1.2, "${g.state.swipePace} of $mean")
    }

    @Test fun aGameWithNoPaceYetKeepsTodaysPay() {
        val s = WebSession(state = game(rate = 0), now = t); val was = s.state.runEarned
        run(s, t); assertEquals(was, s.state.runEarned)
        assertEquals(1_000, RunPay.left(s.state, RunPay.Run.Contest, t + hour))
    }

    @Test fun takingPartClearsTheDaysGoalsAndCountsForAchievements() {
        for (d in 0L..5L) {   // every mix of the day's three missions
            val day = WebSession(state = game(), now = t + d * DAY_MS); val m = Meta(e)
            run(day, t + d * DAY_MS)
            assertTrue(m.missionsFor(t + d * DAY_MS).filter { it != Mission.Upgrades }.all { m.missionProgress(day.state, it, t + d * DAY_MS) >= it.goal }, "day $d")
            assertEquals(0, day.state.account.missionProgress[Stat.Upgrades.name] ?: 0, "the reward buys the upgrades")
        }
        val s = WebSession(state = game().withAccount { it.copy(growthEpochDay = dayOf(t) - 100) }, now = t)   // the longer goals of a settled game
        fun done(k: Stat) = s.state.account.dailyGoals!!.let { it.progress[k.name] == it.goals[k.name] }
        assertTrue(run(s, t).getValue("paidGoals").jsonArray.isNotEmpty())
        assertTrue(done(Stat.Swipes) && done(Stat.Bursts) && !done(Stat.Upgrades))
        fun swipes() = s.state.account.stats[Stat.Swipes.name] ?: 0
        assertEquals(30, swipes()); assertTrue((s.state.account.stats[Stat.Bursts.name] ?: 0) > 0)
        for (i in 1..4) run(s, t + i * hour)
        assertEquals(90, swipes(), "three runs a day count, practice cannot farm the goals")
        assertTrue(s.state.account.weeklyGoals!!.progress.getValue(Stat.Swipes.name) <= 90)
    }

    @Test fun turningTheClockBackPaysNothingMore() {
        val s = WebSession(state = game(), now = t); run(s, t + DAY_MS); val was = s.state.runEarned
        assertEquals(0, RunPay.left(s.state, RunPay.Run.Contest, t)); assertEquals(was, s.state.runEarned)
    }
}
