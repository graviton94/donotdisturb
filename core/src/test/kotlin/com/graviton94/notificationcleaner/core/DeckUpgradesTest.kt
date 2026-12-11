package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DeckUpgradesTest {
    private val rules = RuleSet.live().copy(deckUpgradePilot = true, mutationTrialPilot = true)
    private val engine = Engine(rules)
    private val now = 60 * DAY_MS
    private val count = BigInteger.valueOf(1_000)
    private val level = 125
    private val deck = listOf("game_blocks", "dance", "ott", "maps")

    private fun ready() = engine.newGame(now, 18, Backup(
        resets = maxOf(rules.syncMinResets, 5), lifetime = 100_000, cloud = Cloud(syncs = 2),
    )).copy(
        level = level, runEarned = rules.levelP(level), wallet = BigInteger.TEN.pow(20),
        active = deck, appLevels = deck.associateWith { 12 },
        rows = deck.mapIndexed { i, id -> Row(i + 1L, RowKind.App, id, count = 4, threshold = 6) },
        nextId = (deck.size + 1).toLong(),
        prestigeRhythm = PrestigeRhythm(cycleStartedAt = now - 21 * DAY_MS, paidResets = 10,
            previousRun = PrestigeRun(115, BigInteger.valueOf(600)), latestRun = PrestigeRun(116, BigInteger.valueOf(650))),
    ).withAccount { it.copy(premium = mapOf("game_blocks" to 5)) }

    private fun json(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test
    fun tierGatesAndPurchaseGuardsAreEnforced() {
        val s = ready()
        assertTrue(DeckUpgrades.lines(engine, s.copy(backup = Backup(), prestigeRhythm = PrestigeRhythm())).isEmpty())
        assertTrue(DeckUpgrades.lines(engine, s.copy(challengeBoard = true)).isEmpty())
        assertSame(s, DeckUpgrades.buy(Engine(RuleSet.live()), s, "all", 0, 1))
        val locked = s.copy(level = 15)
        assertSame(locked, DeckUpgrades.buy(engine, locked, "region:asia", 0, 1))
        val poor = s.copy(wallet = BigInteger.ZERO)
        assertSame(poor, DeckUpgrades.buy(engine, poor, "all", 0, 1))
        assertSame(s, DeckUpgrades.buy(engine, s, "region:stock", 0, 1))
        assertSame(s, DeckUpgrades.buy(engine, s, "all", 0, 2))
        val bought = DeckUpgrades.buy(engine, s, "all", 0, 1)
        assertEquals(1, bought.deckUpgrades?.all)
        assertSame(bought, DeckUpgrades.buy(engine, bought, "all", 0, 1))
    }

    @Test
    fun bundleDebitsTheSamePAsSinglesAndSurvivesSave() {
        val s = ready()
        val line = DeckUpgrades.lines(engine, s).first { it.id == "synergy:Media" }
        val quote = assertNotNull(DeckUpgrades.quote(engine, s, line, 10))
        val bundle = DeckUpgrades.buy(engine, s, line.id, 0, 10)
        val singles = (0..9).fold(s) { state, rank -> DeckUpgrades.buy(engine, state, line.id, rank, 1) }
        assertEquals(singles, bundle)
        assertEquals(quote.cost, s.wallet - bundle.wallet)
        assertEquals(bundle, SaveCodec.decode(SaveCodec.encode(bundle, checked = true)))
        assertNull(assertNotNull(engine.factoryReset(bundle, now)).deckUpgrades)
        assertNull(assertNotNull(engine.sync(bundle, now)).deckUpgrades)
        val nine = bundle.copy(deckUpgrades = DeckUpgradeRanks(categories = mapOf(Category.Media to 9)))
        val eight = nine.copy(deckUpgrades = DeckUpgradeRanks(categories = mapOf(Category.Media to 8)))
        val jump = engine.earn(bundle, "ott", count, 0) - engine.earn(nine, "ott", count, 0)
        assertTrue(jump > engine.earn(nine, "ott", count, 0) - engine.earn(eight, "ott", count, 0))
    }

    @Test
    fun purchasedBoostChangesActualSwipesAndSleepsOutsideItsDeck() {
        val s = ready()
        val boosted = DeckUpgrades.buy(engine, s, "synergy:Media", 0, 10)
        assertTrue(s.rows.any { row ->
            val base = assertNotNull(engine.swipe(s, row.id, now))
            val changed = assertNotNull(engine.swipe(boosted, row.id, now))
            changed.earned > base.earned
        })
        assertEquals(engine.earn(s, "maps", count, 0), engine.earn(boosted, "maps", count, 0))
        val dormant = boosted.copy(active = deck - "dance")
        assertFalse(DeckUpgrades.lines(engine, dormant).first { it.id == "synergy:Media" }.active)
        assertEquals(engine.earn(dormant.copy(deckUpgrades = null), "ott", count, 0),
            engine.earn(dormant, "ott", count, 0))
        val preview = engine.deckValuation(boosted, count)
        assertTrue(preview(boosted.active) > engine.deckValuation(s, count)(s.active))
        assertEquals(engine.deckValuation(dormant.copy(deckUpgrades = null), count)(dormant.active), preview(dormant.active))
        assertEquals(engine.deckValuation(dormant, count)(dormant.active), preview(dormant.active))
        val trial = assertNotNull(MutationTrials.start(rules, dormant, "game_blocks"))
        assertFalse(DeckUpgrades.lines(engine, trial).first { it.id == "synergy:Media" }.active)
        assertTrue(engine.synergy(trial, "ott").second > engine.synergy(dormant, "ott").second)
    }

    @Test
    fun sameScopeIsWithheldNearGoalAndRecommendedFartherAway() {
        val s = ready()
        val forecast = ActionForecast(engine, s)
        val option = forecast.scopeActions.first { it.id == "all" && it.count == 1 }
        assertFalse(forecast.scopeAdvancesGoal(option, BigInteger.ONE))
        val gap = option.cost * forecast.power / option.gain + BigInteger.ONE
        assertTrue(forecast.scopeAdvancesGoal(option, gap))
        val goalReady = ready().copy(wallet = BigInteger.TEN.pow(60), batteryGoalApp = "flash")
        val web = WebSession(engine, goalReady, now)
        val response = json(web.snapshot(now))
        val actions = response.getValue("nextActions").jsonArray.map { it.jsonObject }
        assertEquals("sync", actions.first().getValue("kind").jsonPrimitive.content)
        val spending = actions.first { it.getValue("kind").jsonPrimitive.content == "buy" }
        assertEquals("flash", spending.getValue("id").jsonPrimitive.content)
        assertNull(json(WebSession(Engine(RuleSet.live()), goalReady, now).snapshot(now))["deckUpgrades"])
        assertFalse(json(web.buyDeckUpgrade("all", 0, 1, "stale", now)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(json(web.buyDeckUpgrade("all", 0, 1, "0:0", now)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(json(web.reset(now)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(json(web.buyDeckUpgrade("all", 0, 1, "0:0", now)).getValue("ok").jsonPrimitive.boolean)
    }
}
