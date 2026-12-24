package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.valueOf
import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rules that carry a new player to the first factory reset, and forecasts that agree with the board (docs/balance/first-day.md). */
class FirstRunTest {
    private val now = 1_000_000L
    private val plain = RuleSet.play()
    private val table = listOf(1_000, 1_000, 1_000, 700, 600)
    private val starters = listOf("alarm", "weather", "memo")

    private fun state(e: Engine, vararg ranks: Pair<String, Int>, level: Int = 12) = e.newGame(now, 1).copy(level = level,
        runEarned = e.rules.levelP(level), wallet = BigInteger.TEN.pow(9), appLevels = mapOf(*ranks), active = starters)

    @Test
    fun aBoughtAppStartsAtTheMeanRankOfTheBestApps() {
        val e = Engine(plain.copy(deckCatchUp = true))
        val s = state(e, "alarm" to 31, "weather" to 20, "memo" to 24)
        val bought = e.buy(s, "phone")
        assertEquals(25, bought.appLevels["phone"])
        assertEquals(s.wallet - e.appPrice(s, "phone"), bought.wallet, "the ranks are free")
        assertEquals(25, assertNotNull(e.asBought(s, "phone")).appLevels["phone"], "the shop shows the same rank")
        val shop = Json.parseToJsonElement(WebSession(e, s, now).panel(now)).jsonObject.getValue("apps").jsonArray.map { it.jsonObject }
        assertEquals(25, shop.first { it.getValue("id").jsonPrimitive.content == "phone" }.getValue("startLevel").jsonPrimitive.int)
        val later = s.copy(backup = Backup(bestLevel = e.rules.resetLevel, resets = 1))
        assertEquals(25, e.buy(later, "phone").appLevels["phone"], "in every run")
        val narrow = later.copy(active = listOf("alarm"))
        assertEquals(25, e.buy(narrow, "phone").appLevels["phone"], "a deck emptied of its weak apps gains nothing")
        assertEquals(1, Engine(plain).buy(s, "phone").appLevels["phone"])
    }

    @Test
    fun theFirstResetIsCountedDownInItsLastLevels() {
        val e = Engine(RuleSet.growthV1())
        fun at(level: Int, resets: Int = 0) = Json.parseToJsonElement(WebSession(e, state(e, "alarm" to 31, "weather" to 20, "memo" to 24, level = level)
            .copy(runEarned = e.rules.levelCeil(level, 0), backup = Backup(resets = resets, bestLevel = level)), now).snapshot(now)).jsonObject["firstResetPermille"]?.jsonPrimitive?.int
        assertEquals(listOf(null, 0, 250, 500, 750, null), (14..19).map { at(it) })
        assertEquals(null, at(17, resets = 1))
    }

    @Test
    fun theFirstRunNeverForcesAFourthAppIntoTheDeck() {
        val e = Engine(plain.copy(firstRunMinSlots = 3))
        val s = state(e, "alarm" to 9, "weather" to 9, "memo" to 9)
        val bought = e.buy(s, "phone")
        assertEquals(starters, bought.active)
        assertEquals(3, e.minSlots(bought))
        assertTrue(e.canSetDeck(bought, starters))
        val later = s.copy(backup = Backup(bestLevel = e.rules.resetLevel, resets = 1))
        assertEquals(starters + "phone", e.buy(later, "phone").active, "Lv 10 asks for four apps again")
    }

    /** Every swipe fills a deck below its minimum, so the ranked board has to know the player is still in the first run. */
    @Test
    fun aThreeAppDeckIsPlayedAndReplayedAsItIsOnRankedBoards() {
        val e = Engine(RuleSet.growthV1())
        val at = java.time.LocalDate.of(2026, 12, 15).toEpochDay() * DAY_MS + 3_000L
        for (level in listOf(10, 14, 19, 24)) {
            val s = state(e, "alarm" to 20, "weather" to 20, "memo" to 20, "phone" to 25, "sms" to 25, "camera" to 25, level = level)
            val build = RankedBuild.decode(RankedBuild.encode(RankedBuild.of(s)))
            assertEquals(3, RankedBuild.engine().minSlots(build))
            fun play(contest: Boolean) {
                val session = WebSession(e, s, at)
                val began = Json.parseToJsonElement(if (contest) session.contestStart(at) else session.challengeStartV2(at)).jsonObject
                assertTrue(began["ok"]?.jsonPrimitive?.boolean != false, "$began")
                repeat(8) { i -> session.swipe(session.state.rows[i % session.state.rows.size].id, at + 20L + 800L * i)
                    assertEquals(if (contest) Contest.kinds(build) else starters, session.state.active, "Lv $level, swipe ${i + 1}") }
                val end = Json.parseToJsonElement(if (contest) session.contestEnd(at + 50_000) else session.challengeEnd(at + 50_000)).jsonObject
                fun text(key: String) = end.getValue(key).jsonPrimitive.content
                val sent = end.getValue(if (contest) "moves" else "rankMoves").toString()
                val moves = Json.decodeFromString<List<RankMove>>(sent)
                assertEquals(8, moves.size)
                val points = if (contest) Contest.verify(ContestRun(text("week").toLong(), moves, text("build"))).points
                    else RankReplay.verify(RankRun(dayOf(at), moves, text("build"))).points
                assertEquals(text(if (contest) "points" else "weeklyPoints").toInt(), points, "Lv $level, contest $contest")
            }
            play(false); play(true)
        }
        // The same deck after a reset is short of its minimum at Lv 14, and a swipe does fill it.
        val later = RankedBuild.of(state(e, "alarm" to 20, "weather" to 20, "memo" to 20, "phone" to 25, level = 14)
            .let { it.copy(backup = Backup(bestLevel = 19, resets = 1)) })
        val board = RankedBuild.board(RankedBuild.engine(), later, at, 7)
        assertEquals(starters + "phone", assertNotNull(RankedBuild.engine().swipe(board, board.rows.first().id, at)).state.active)
    }

    @Test
    fun startIncomeEndsAtLevelTen() {
        val e = Engine(plain.copy(firstRunStartPermille = 1_500))
        val s = state(e, "alarm" to 1, "weather" to 1, "memo" to 1, level = 9)
        val p = valueOf(1_000_000)
        val scale = e.manualP(s.copy(backup = Backup(bestLevel = e.rules.resetLevel, resets = 1)), p)
        assertEquals(scale * valueOf(3) / valueOf(2), e.manualP(s, p))
        assertEquals(scale * valueOf(e.rules.v3OpeningManualPermille.toLong()) / valueOf(1_000), e.manualP(s.copy(level = 10), p))
    }

    @Test
    fun slowHandsGetAMinimumPayUpToTheFirstReset() {
        val e = Engine(plain.copy(firstRunPace = listOf(45, 65)))
        val reset = e.rules.resetLevel
        val s = state(e, "alarm" to 1, "weather" to 1, "memo" to 1, level = 10)
        assertEquals(BigInteger.ZERO, e.firstRunFloor(s, 44))
        assertEquals(e.rules.levelP(reset - 1), e.firstRunFloor(s, 45))
        assertEquals((e.rules.levelP(reset - 1) + e.rules.levelP(reset)) / valueOf(2), e.firstRunFloor(s, 55), "it rises evenly")
        assertEquals(e.rules.levelP(reset), e.firstRunFloor(s, 500), "and stops at the reset level")
        val close = s.copy(level = reset - 2, runEarned = e.rules.levelP(reset - 1) - valueOf(5_000_000), swipes = 44)
        val paid = assertNotNull(e.swipe(close, close.rows.first { it.app == "alarm" }.id, now))
        assertEquals(e.rules.levelP(reset - 1), paid.state.runEarned)
        assertEquals(reset - 1, paid.state.level)
        val ahead = close.copy(level = reset - 1, runEarned = e.rules.levelP(reset - 1) * valueOf(2))
        val own = Engine(plain.copy(v3FirstRunSupport = false))
        assertEquals(own.swipe(ahead, ahead.rows.first().id, now)?.earned, e.swipe(ahead, ahead.rows.first().id, now)?.earned, "nothing for those ahead")
        assertEquals(BigInteger.ZERO, e.firstRunFloor(s.copy(challengeBoard = true), 60))
        assertTrue(RankedBuild.engine(1).rules.firstRunPace.isEmpty(), "a ranked run pays what its swipes earn")
        assertEquals(BigInteger.ZERO, e.firstRunFloor(s.copy(backup = Backup(bestLevel = reset, resets = 1)), 60))
    }

    @Test
    fun everyForecastCountsDeckSizeTheSameWay() {
        val e = Engine(plain.copy(deckSizePermille = table))
        val s = state(e, "alarm" to 20, "weather" to 20, "memo" to 20, "phone" to 20, "flash" to 1)
        val deck = starters + "phone"
        val sum = e.deckValuation(s, valueOf(e.rules.referenceClearsPerMinute.toLong()))(deck)
        assertEquals(e.manualP(s, sum) * valueOf(700) / valueOf(4_000), e.deckPower(s.copy(active = deck)))
        assertEquals(e.deckPower(s.copy(active = deck)), StarDeck(e, s).power(deck))
        assertEquals(e.manualP(s, sum) * valueOf(600) / valueOf(5_000), e.deckIncome(s, sum, 5))
        assertEquals(e.manualP(s, sum) * valueOf(600) / valueOf(8_000), e.deckIncome(s, sum, 8), "the last step holds for wider decks")
        val strong = s.copy(appLevels = s.appLevels + ("phone" to 40))
        val offer = assertNotNull(e.deckOffer(strong, "phone"))
        assertEquals(e.deckPower(strong.copy(active = offer.apps)), offer.after)
        assertEquals(offer.after - offer.before, ActionForecast(e, strong).swap?.gain)
        val open = Engine(plain)
        assertEquals(open.manualP(s, open.deckValuation(s, valueOf(20))(deck)) / valueOf(4), open.deckPower(s.copy(active = deck)), "not counted by default")
    }

    @Test
    fun aFreeSlotIsSuggestedOnlyWhenTheWiderDeckEarnsMore() {
        val strong = Engine(plain.copy(deckSizePermille = table))
        val s = state(strong, "alarm" to 20, "weather" to 20, "memo" to 20, "phone" to 40)
        val swap = assertNotNull(ActionForecast(strong, s).swap)
        val best = assertNotNull(strong.deckOffer(s, "phone"))
        assertEquals(best.replaces, swap.replaces)
        val flat = Engine(plain.copy(deckSizePermille = listOf(1_000, 1_000, 1_000, 1_300)))
        assertNull(assertNotNull(ActionForecast(flat, s).swap).replaces, "no app has to leave when four earn more")
    }

    @Test
    fun pocketChangeDoesNotComeBeforeABigStep() {
        fun first(change: Int): NextAction {
            val e = Engine(plain.copy(deckSizePermille = table, firstRunMinSlots = 3, deckCatchUp = true, adviceChangePermille = change))
            val s = state(e, "alarm" to 9, "weather" to 9, "memo" to 9, level = 14)
            val papago = e.appPrice(s, "papago")
            return ActionForecast(e, s.copy(wallet = papago * valueOf(3))).spending().first { it.kind != "upgradeAll" }
        }
        assertEquals("upgrade", first(0).kind)
        assertEquals("buy" to "papago", first(250).let { it.kind to it.id })
    }

    @Test fun theShownDeckPowerDoesNotCollapseWhenTheFirstRunBoostEnds() {
        val e = Engine(RuleSet.growthV1())
        val s = e.newGame(1_800_000_000_000L, 1).copy(level = e.rules.resetLevel - 1)
        val next = s.copy(level = e.rules.resetLevel)
        assertTrue(e.deckPower(next) * valueOf(2) < e.deckPower(s), "the boost itself still ends")
        assertTrue(e.shownPower(next, e.deckPower(next)) >= e.shownPower(s, e.deckPower(s)) - valueOf(1))
    }
}
