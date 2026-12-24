package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WebSessionTest {
    private val t0 = 1_700_000_000_000L
    private fun parse(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun snapshotHasTheBoardAndHud() {
        val w = WebSession(state = Engine().newGame(t0, 11), now = t0)
        val s = parse(w.snapshot(t0))
        assertEquals(7, s.getValue("rows").jsonArray.size)
        assertEquals("0", s.getValue("wallet").jsonPrimitive.content)
        assertTrue(s.getValue("rows").jsonArray.all { it.jsonObject.getValue("threshold").jsonPrimitive.content == "2" })
        assertTrue(s.getValue("deckApps").jsonArray.isNotEmpty())
    }

    @Test fun feverStartsManuallyAllowsEmptyBatteryAndEndsOnce() {
        val engine = Engine()
        val state = engine.newGame(t0, 11).copy(swipes = engine.rules.firstRunFreeSwipes, energy = 0, feverGaugeBp = 10_000)
        val session = WebSession(engine, state, t0)
        val ready = parse(session.snapshot(t0)).getValue("fever").jsonObject
        assertEquals("true", ready.getValue("ready").jsonPrimitive.content)
        val start = parse(session.fever(t0))
        assertEquals("true", start.getValue("ok").jsonPrimitive.content)
        assertEquals("fever_start", start.getValue("beats").jsonArray.single().jsonObject.getValue("t").jsonPrimitive.content)
        assertEquals("false", parse(session.fever(t0)).getValue("ok").jsonPrimitive.content)
        val swipe = parse(session.swipe(session.state.rows.first().id, t0 + 1))
        assertEquals("true", swipe.getValue("ok").jsonPrimitive.content)
        assertEquals(0, session.state.energy)
        assertEquals(0, session.state.feverGaugeBp)
        val ended = parse(session.snapshot(t0 + 10_000))
        assertEquals("fever_end", ended.getValue("beats").jsonArray.single().jsonObject.getValue("t").jsonPrimitive.content)
        assertTrue("beats" !in parse(session.snapshot(t0 + 10_001)))
    }

    @Test fun buyCanReplaceInPlaceAndDeckOrderSurvivesSave() {
        val engine = Engine()
        val base = engine.newGame(t0, 11).copy(level = 30, wallet = java.math.BigInteger.TEN.pow(300))
        val deck = Catalog.apps.take(engine.maxSlots(base)).map { it.id }
        val incoming = Catalog.apps.last { it.id !in deck && engine.unlocked(base, it.id) }.id
        val ranked = base.copy(active = deck, appLevels = deck.associateWith { if (it == deck[1]) 1 else 100 })
        val session = WebSession(engine, ranked, t0)
        val result = parse(session.buy(incoming, t0, equip = true))
        assertEquals("true", result.getValue("equipped").jsonPrimitive.content)
        val place = checkNotNull(engine.deckOffer(checkNotNull(engine.asBought(ranked, incoming)), incoming))
        assertEquals(place.replaces, result.getValue("replaced").jsonPrimitive.content)
        val expected = deck.map { if (it == place.replaces) incoming else it }
        assertEquals(expected, session.state.active)
        assertEquals(expected, SaveCodec.decode(session.save()).active)
        val reversed = expected.reversed()
        session.setDeck(reversed, t0)
        assertEquals(reversed, SaveCodec.decode(session.save()).active)

        val strong = ranked.copy(appLevels = deck.associateWith { 500 })
        val weaker = Catalog.apps.first { it.id !in deck && engine.unlocked(strong, it.id) &&
            checkNotNull(engine.deckOffer(checkNotNull(engine.asBought(strong, it.id)), it.id)).permille < 0 }.id
        val stronger = WebSession(engine, strong, t0)
        val unequipped = parse(stronger.buy(weaker, t0, equip = true))
        assertEquals("true", unequipped.getValue("ok").jsonPrimitive.content)
        assertEquals("false", unequipped.getValue("equipped").jsonPrimitive.content)
        assertEquals("null", unequipped.getValue("replaced").toString())
        assertEquals(deck, stronger.state.active)
        assertTrue(weaker in stronger.state.appLevels)
        assertTrue(unequipped.getValue("deckOffer").jsonObject.getValue("permille").jsonPrimitive.content.toInt() < 0, "the purchase card shows why it stays in storage")
    }

    @Test fun deckPreviewUsesSameQuoteWithoutChangingTheSave() {
        val session = WebSession(now = t0)
        val panel = parse(session.panel(t0))
        val before = session.save()
        val deck = session.state.active.reversed()
        val preview = parse(session.deckPreview(deck))
        assertEquals(panel["deckPower"], preview["power"])
        assertEquals(panel["deckPowerShort"], preview["powerShort"])
        assertEquals("false", parse(session.deckPreview(listOf(deck.first(), deck.first()))).getValue("ok").jsonPrimitive.content)
        assertEquals(before, session.save())
    }

    @Test fun shopAndGoalQuoteAgreeAtTheExactPrice() {
        val engine = Engine()
        val base = engine.newGame(t0, 11).copy(level = 4)
        val id = Catalog.apps.filter { it.id !in base.appLevels && engine.unlocked(base, it.id) }
            .minBy { engine.appPrice(base, it.id) }.id
        val price = engine.appPrice(base, id)

        for (wallet in listOf(price - java.math.BigInteger.ONE, price)) {
            val w = WebSession(engine, base.copy(wallet = wallet), t0)
            val goal = parse(w.snapshot(t0)).getValue("shopApps").jsonArray.first().jsonObject
            val store = parse(w.panel(t0)).getValue("apps").jsonArray.map { it.jsonObject }
                .single { it.getValue("id").jsonPrimitive.content == id }
            assertEquals(id, goal.getValue("id").jsonPrimitive.content)
            assertEquals(store.getValue("price"), goal.getValue("price"))
            assertEquals(store.getValue("priceShort"), goal.getValue("priceShort"))
            assertEquals(store.getValue("canBuy"), goal.getValue("canBuy"))
            assertEquals((wallet >= price).toString(), goal.getValue("canBuy").jsonPrimitive.content)
        }
    }

    @Test fun upgradeAllUnavailableQuoteMatchesExecution() {
        val engine = Engine()
        val base = engine.newGame(t0, 11)
        val price = base.active.minOf { engine.upgradePrice(base, it) }
        for (wallet in listOf(price - java.math.BigInteger.ONE, price)) {
            val w = WebSession(engine, base.copy(wallet = wallet), t0)
            val quote = parse(w.panel(t0)).getValue("upgradeAll").jsonObject
            val result = parse(w.upgradeN("", "all", t0))
            assertEquals(result.getValue("ok"), quote.getValue("canBuy"))
            assertEquals((price - wallet).toString(), quote.getValue("shortfallP").jsonPrimitive.content)
        }
    }

    @Test fun activeSpeedBenefitsUseTheActualDailyGrantAndExpire() {
        val engine = Engine()
        val w = WebSession(engine, engine.newGame(t0, 11), t0)
        assertEquals(null, parse(w.snapshot(t0))["activeSpeedPass"])
        assertEquals("true", parse(w.buyPass("month", "fixture-month", t0)).getValue("ok").jsonPrimitive.content)
        assertEquals("true", parse(w.buyPass("Ultra", "fixture-speed", t0)).getValue("ok").jsonPrimitive.content)
        val before = parse(w.bm(t0)).getValue("activeSpeedPass").jsonObject
        assertEquals("8000", before.getValue("speedPermille").jsonPrimitive.content)
        assertEquals(engine.rules.passDailyCredits, before.getValue("todayData").jsonPrimitive.long)
        val tomorrow = (dayOf(t0) + 1) * DAY_MS
        val after = parse(w.bm(tomorrow)).getValue("activeSpeedPass").jsonObject
        assertEquals(engine.rules.passDailyCredits + SpeedPass.Ultra.dailyData, after.getValue("todayData").jsonPrimitive.long)
        val restored = WebSession(engine, SaveCodec.decode(w.save()), tomorrow)
        assertEquals(after, parse(restored.bm(tomorrow)).getValue("activeSpeedPass"))
        val expires = before.getValue("until").jsonPrimitive.long
        assertEquals(null, parse(restored.snapshot(expires))["activeSpeedPass"])
    }

    @Test fun existingLevel73DeckKeepsItsEquippedTenthSlot() {
        val engine = Engine()
        val apps = Catalog.apps.take(10).map { it.id }
        val saved = engine.newGame(t0, 11).copy(
            level = 73,
            appLevels = apps.associateWith { 1 },
            active = apps,
        )
        val session = WebSession(engine, SaveCodec.decode(SaveCodec.encode(saved)), t0)

        assertEquals(10L, parse(session.snapshot(t0)).getValue("slots").jsonPrimitive.long)
        assertEquals(10L, parse(session.panel(t0)).getValue("maxSlots").jsonPrimitive.long)
        assertEquals(apps, session.state.active)
        val newDeck = saved.copy(active = apps.dropLast(1))
        assertEquals(9, engine.maxSlots(newDeck))
        assertEquals(10, engine.maxSlots(newDeck.copy(level = 74)))
    }

    @Test fun hintedSwipeReplaysAsBeatsAndRefillsTheBoard() {
        val w = WebSession(state = Engine().newGame(t0, 11), now = t0)
        val id = parse(w.hint(t0)).getValue("id").jsonPrimitive.long
        val o = parse(w.swipe(id, t0 + 1_000))
        assertEquals("true", o.getValue("ok").jsonPrimitive.content)
        val kinds = o.getValue("beats").jsonArray.map { it.jsonObject.getValue("t").jsonPrimitive.content }
        assertEquals("swiped", kinds.first())
        assertTrue("spawned" in kinds)
        assertEquals(9, o.getValue("state").jsonObject.getValue("rows").jsonArray.size)
        // the save round-trips the session
        assertEquals(w.state, SaveCodec.decode(w.save()))
    }

    @Test fun fallingBeatsPreserveReplayOrderAndExposeSlotsAndReasons() {
        val engine = Engine(RuleSet(fallMatchPermille = 1_000, fallSpamStepPermille = 0))
        val session = WebSession(engine, engine.newGame(t0, 41), t0)
        val outcome = parse(session.swipe(4, t0))
        val beats = outcome.getValue("beats").jsonArray.map { it.jsonObject }
        val kinds = beats.map { it.getValue("t").jsonPrimitive.content }
        assertEquals(listOf("swiped", "merged", "burst", "spawn", "spawn"), kinds.take(5))
        val fall = beats[3]
        assertEquals("0", fall.getValue("slot").jsonPrimitive.content)
        assertEquals("1", fall.getValue("chain").jsonPrimitive.content)
        assertTrue(fall.getValue("row").jsonObject.getValue("id").jsonPrimitive.long > 7)
        val ends = beats.filter { it.getValue("t").jsonPrimitive.content == "chainEnd" }
        assertEquals(1, ends.size)
        assertEquals("cap", ends.single().getValue("reason").jsonPrimitive.content)
        assertTrue(kinds.indexOf("chainEnd") > kinds.lastIndexOf("burst"))
        assertTrue(kinds.indexOf("spawned") > kinds.indexOf("chainEnd"))
    }

    @Test fun burstExposesActualPresentationMetadata() {
        val e = Engine()
        val s = e.newGame(t0, 11).copy(
            rows = listOf(
                Row(1, RowKind.App, "green", count = 1), Row(2, RowKind.App, "memo", count = 1),
                Row(3, RowKind.App, "green", count = 1), Row(4, RowKind.App, "weather", count = 1),
                Row(5, RowKind.App, "alarm", count = 1),
            ),
            active = listOf("green", "memo", "weather", "alarm", "maps"),
            appLevels = listOf("green", "memo", "weather", "alarm", "maps").associateWith { 1 },
            feverGaugeBp = 10_000,
        )
        val w = WebSession(e, s, t0)
        val bits = parse(w.swipe(2, t0)).getValue("beats").jsonArray.map { it.jsonObject }
        val burst = bits.first { it["t"]?.jsonPrimitive?.content == "burst" }
        assertTrue(bits.none { it["t"]?.jsonPrimitive?.content == "wave" })
        assertEquals(Catalog.app("green").region.id, burst.getValue("row").jsonObject.getValue("region").jsonPrimitive.content)
        assertEquals(Catalog.app("green").tier.toString(), burst.getValue("tierMax").jsonPrimitive.content)
        assertTrue(burst.getValue("effect").jsonArray.any { it.jsonPrimitive.content == "green" })
        assertEquals("region", burst.getValue("synergy").jsonObject.getValue("kind").jsonPrimitive.content)
    }

    @Test fun delayedBestDoubleCreditsTheRecordInsteadOfTheLastSwipe() {
        val e = Engine()
        val level = e.rules.bestDoubleFrom
        val record = 1_000.toBigInteger()
        val w = WebSession(e, e.newGame(t0, 4).copy(level = level, runEarned = e.rules.levelP(level),
            bestSwipe = record, lastEarned = 100.toBigInteger()), t0)
        assertEquals("true", parse(w.watchAd("BestDouble", "ad-record", t0)).getValue("ok").jsonPrimitive.content)
        assertEquals(record, w.state.wallet)
        assertEquals("false", parse(w.watchAd("BestDouble", "ad-record", t0)).getValue("ok").jsonPrimitive.content)
    }

    @Test fun offlineDoubleCreditsOneQuotedSettlementAndNeverConsumesAnEmptyOffer() {
        val e = Engine()
        val w = WebSession(e, e.newGame(t0, 4).copy(earnRate = java.math.BigInteger.valueOf(50_000)), t0)
        assertEquals("false", parse(w.watchAd("OfflineDouble", "ad-empty", t0)).getValue("ok").jsonPrimitive.content)
        val away = 15 * 3_600_000L
        val result = parse(w.offline(away, t0))
        val paid = result.getValue("paid").jsonPrimitive.content.toBigInteger()
        val cap = result.getValue("offlineCapMs").jsonPrimitive.long
        assertTrue(paid.signum() > 0)
        assertEquals(away, result.getValue("awayMs").jsonPrimitive.long)
        assertTrue(cap < away)
        assertEquals(result.getValue("offlineCapMs"), result.getValue("baseOfflineCapMs"))
        val before = w.state.wallet
        val room = e.jackpotRoom(w.state, e.rules.adLevelCap)
        assertEquals("true", parse(w.watchAd("OfflineDouble", "ad-paid", t0)).getValue("ok").jsonPrimitive.content)
        // one ad tops up this return by +70% (not a second full settlement), and leaves no boost for later returns
        val topUp = paid * 70.toBigInteger() / 100.toBigInteger()
        assertEquals(topUp.min(room), w.state.wallet - before)
        assertTrue("adLeftMs" !in parse(w.snapshot(t0)).getValue("offlineBonus").jsonObject)
        assertEquals("false", parse(w.watchAd("OfflineDouble", "ad-paid", t0)).getValue("ok").jsonPrimitive.content)
        assertEquals("false", parse(w.watchAd("OfflineDouble", "ad-other", t0)).getValue("ok").jsonPrimitive.content)
    }

    @Test fun anAdNeverBoostsTheNextReturnAndPassDoesNotDoubleClaim() {
        val e = Engine()
        val w = WebSession(e, e.newGame(t0, 11).copy(earnRate = 50_000.toBigInteger()), t0)
        assertEquals("true", parse(w.watchAd("CreditBox", "ad-credits", t0)).getValue("ok").jsonPrimitive.content)
        val away = 300_000L
        val first = parse(w.offline(away, t0))
        assertEquals("0", first.getValue("bonusPaid").jsonPrimitive.content)
        assertEquals("true", first.getValue("adOfferAvailable").jsonPrimitive.content)
        assertEquals("true", parse(w.watchAd("OfflineDouble", "ad-return", t0)).getValue("ok").jsonPrimitive.content)
        val second = parse(w.offline(away, t0 + away))
        assertEquals("0", second.getValue("bonusPaid").jsonPrimitive.content)
        assertEquals("false", second.getValue("adOfferAvailable").jsonPrimitive.content)
        w.buyPass("month", "test-pass", t0 + away)
        val pass = parse(w.offline(away, t0 + 86_400_000L))
        assertTrue(pass.getValue("bonusPaid").jsonPrimitive.content.toBigInteger().signum() > 0)
        assertEquals("false", pass.getValue("adOfferAvailable").jsonPrimitive.content)
    }

    @Test fun firstSixtyGuideSwipesWorkAtZeroAndChargeFever() {
        val e = Engine()
        val w = WebSession(e, e.newGame(t0, 5).copy(energy = 0), t0)
        repeat(60) {
            val id = parse(w.hint(t0)).getValue("id").jsonPrimitive.long
            assertEquals("true", parse(w.swipe(id, t0)).getValue("ok").jsonPrimitive.content)
        }
        assertEquals(0, w.state.energy)
        assertEquals(60, w.state.swipes)
        assertEquals(10_000, w.state.feverGaugeBp)
        val afterGuide = parse(w.swipe(w.state.rows.first().id, t0))
        assertEquals("battery", afterGuide.getValue("reason").jsonPrimitive.content)
    }

    @Test fun returningBeforeFiveMinutesMakesNoSettlementOrReturnBuff() {
        val e = Engine()
        val w = WebSession(e, e.newGame(t0, 4).copy(earnRate = 50_000.toBigInteger()), t0)
        val early = parse(w.offline(299_999L, t0))
        assertEquals(300_000L, early.getValue("minimumAwayMs").jsonPrimitive.long)
        assertEquals(0L, early.getValue("eligibleMs").jsonPrimitive.long)
        assertEquals("0", early.getValue("paid").jsonPrimitive.content)
        assertEquals(0, w.state.returnSwipes)
        assertEquals("false", early.getValue("adOfferAvailable").jsonPrimitive.content)
        assertEquals("false", parse(w.watchAd("OfflineDouble", "ad-early", t0)).getValue("ok").jsonPrimitive.content)
        assertTrue(w.canSettleOffline(300_000L))
        assertTrue(parse(w.offline(300_000L, t0)).getValue("paid").jsonPrimitive.content.toBigInteger().signum() > 0)
        assertEquals(3, w.state.returnSwipes)

        w.applyTuning("""{"offlineMinimumMinutes":8}""")
        assertEquals(480_000L, w.offlineMinimumMs)
        assertTrue(w.canSettleOffline(480_000L))
        assertEquals(0L, parse(w.offline(479_999L, t0)).getValue("eligibleMs").jsonPrimitive.long)
        w.applyTuning("""{"offlineMinimumMinutes":4}""")
        assertEquals(300_000L, w.offlineMinimumMs)
    }

    @Test fun refusedSwipeSaysWhy() {
        val w = WebSession(state = Engine().newGame(t0, 11), now = t0)
        val o = parse(w.swipe(9_999, t0))
        assertEquals("false", o.getValue("ok").jsonPrimitive.content)
        assertEquals("gone", o.getValue("reason").jsonPrimitive.content)
    }

    @Test fun dailyChallengeSwapsBoardsAndSavesTheMainGame() {
        val w = WebSession(state = Engine().newGame(t0, 11), now = t0)
        val mainSave = w.save()
        val m = parse(w.meta(t0))
        assertEquals(2, m.getValue("l1Keys").jsonPrimitive.content.toInt())
        assertEquals(9, m.getValue("achievements").jsonArray.size)
        val rows = w.state.rows
        assertEquals("true", parse(w.challengeStartV2(t0)).getValue("ok").jsonPrimitive.content)
        assertEquals("active", parse(w.challengeStartV2(t0)).getValue("reason").jsonPrimitive.content)
        assertNotEquals(rows, w.state.rows)                     // the day's board
        assertEquals(rows, SaveCodec.decode(w.save()).rows)     // a save mid-run still writes the main game
        val id = parse(w.snapshot(t0 + 1000)).getValue("rows").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.long
        w.swipe(id, t0 + 1000)
        val e = parse(w.challengeEnd(t0 + 60_000))
        assertEquals("true", e.getValue("ok").jsonPrimitive.content)
        assertEquals(rows, w.state.rows)
        assertTrue(w.state.account.pieces >= 1)
        assertEquals(1, parse(w.meta(t0 + 60_000)).getValue("l1Keys").jsonPrimitive.content.toInt())
        w.challengeStartV2(t0 + 61_000); w.challengeEnd(t0 + 62_000)
        assertEquals("keys", parse(w.challengeStartV2(t0 + 63_000)).getValue("reason").jsonPrimitive.content)
        assertTrue(mainSave.isNotEmpty())
    }

    @Test fun dailyChallengeUsesOnlyItsOwnClockAndLeavesTheMainGameAlone() {
        val e = Engine(RuleSet.growthV1())
        val main = e.newGame(t0, 77).copy(energy = 4, nextChargeAt = t0 + 90_000, feverGaugeBp = 8_250,
            prestigeRhythm = PrestigeRhythm(activeMs = 3_000_000, resetSuggested = true),
            wallet = java.math.BigInteger.TEN, level = 32)
        val a = WebSession(e, main, t0)
        val b = WebSession(e, e.newGame(t0, 78).copy(level = 32), t0 + 1_000)
        a.challengeStartV2(t0)
        b.challengeStartV2(t0 + 1_000)
        assertEquals(a.state.rows, b.state.rows, "the same deck meets the same board, whatever the main game looks like")
        assertTrue(a.state.rows.all { it.app in a.state.active })
        assertEquals("true", parse(a.panel(t0)).getValue("challenge").jsonObject.getValue("batteryUnlimited").jsonPrimitive.content)
        val startEnergy = a.state.energy
        repeat(ChallengeRule.today(t0).swipeLimit) { i ->
            assertEquals("true", parse(a.swipe(a.state.rows.first().id, t0 + (i + 1) * 1_000)).getValue("ok").jsonPrimitive.content)
        }
        assertEquals(startEnergy, a.state.energy)
        assertEquals(0, a.state.feverGaugeBp)
        assertEquals("false", parse(a.upgrade(a.state.active.first(), t0 + 45_000)).getValue("ok").jsonPrimitive.content)
        assertEquals("challenge_limit", parse(a.swipe(a.state.rows.first().id, t0 + 60_000)).getValue("reason").jsonPrimitive.content)
        a.challengeEnd(t0 + 60_000)
        assertEquals(main.level, a.state.level)
        assertEquals(main.wallet, a.state.wallet)
        assertEquals(main.energy, a.state.energy)
        assertEquals(main.feverGaugeBp, a.state.feverGaugeBp)
        assertEquals(main.prestigeRhythm, a.state.prestigeRhythm)
    }

    @Test fun answeringASpamCallKeepsTheRowAndPaysTheGaugePenaltyOnce() {
        val engine = Engine(RuleSet.live())
        val main = engine.newGame(t0, 17)
        val incoming = Row(900, RowKind.Call)
        val w = WebSession(engine, main.copy(rows = listOf(incoming) + main.rows, feverGaugeBp = 2_000), t0)
        val before = w.state
        val response = parse(w.answerCall(900, t0))
        assertEquals("true", response.getValue("ok").jsonPrimitive.content)
        assertEquals("1000", response.getValue("gaugeLostBp").jsonPrimitive.content)
        assertEquals(before.rows, w.state.rows)
        assertEquals(before.energy, w.state.energy)
        assertEquals(before.wallet, w.state.wallet)
        assertEquals("false", parse(w.answerCall(900, t0 + 1)).getValue("ok").jsonPrimitive.content)
        val restored = WebSession(engine, SaveCodec.decode(w.save()), t0 + 1)
        assertEquals("false", parse(restored.answerCall(900, t0 + 1)).getValue("ok").jsonPrimitive.content)
        assertEquals("true", parse(restored.swipe(900, t0 + 2)).getValue("ok").jsonPrimitive.content)
        assertTrue(restored.state.rows.none { it.id == 900L })
    }
}
