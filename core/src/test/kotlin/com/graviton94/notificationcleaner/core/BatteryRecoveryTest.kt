package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.math.BigInteger
import java.math.BigInteger.ONE
import java.math.BigInteger.ZERO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BatteryRecoveryTest {
    private val now = 1_800_000_000_000L
    private val engine = Engine(RuleSet(firstRunFreeSwipes = 0))

    private fun read(value: String) = Json.parseToJsonElement(value).jsonObject

    @Test fun firstRealDepletionPersistsAcrossReloadAndOnlySignalsOnTheSuccessfulSwipe() {
        val firstCell = now + 30_000
        val original = engine.newGame(now, 5).copy(energy = 1, nextChargeAt = firstCell)
        val session = WebSession(engine, original, now)
        assertEquals(JsonNull, read(session.snapshot(now)).getValue("batteryRecovery").jsonObject["firstDepletedAtMs"])
        assertNull(read(session.swipe(999, now))["telemetryEvent"])

        val paid = read(session.swipe(original.rows.first().id, now))
        assertTrue(paid.getValue("telemetryEvent").jsonObject.getValue("firstBatteryDepleted").jsonPrimitive.boolean)
        val recovery = paid.getValue("state").jsonObject.getValue("batteryRecovery").jsonObject
        assertEquals(now, recovery.getValue("firstDepletedAtMs").jsonPrimitive.long)
        assertEquals(firstCell, recovery.getValue("nextCellAtMs").jsonPrimitive.long)
        assertEquals(firstCell + 29 * 60_000, recovery.getValue("fullAtMs").jsonPrimitive.long)
        assertFalse(recovery.getValue("canSwipeNow").jsonPrimitive.boolean)
        assertNull(read(session.swipe(original.rows.first().id, now + 1))["telemetryEvent"])

        val restored = WebSession(engine, SaveCodec.decode(session.save()), firstCell)
        assertEquals(now, read(restored.snapshot(firstCell)).getValue("batteryRecovery").jsonObject.getValue("firstDepletedAtMs").jsonPrimitive.long)
        val again = read(restored.swipe(restored.state.rows.first().id, firstCell))
        assertFalse(again.getValue("telemetryEvent").jsonObject.getValue("firstBatteryDepleted").jsonPrimitive.boolean)
    }

    @Test fun forecastUsesTheRealChargeCadenceAndOffersNoDeadlineWhenFull() {
        val model = Engine(RuleSet.live())
        val backup = Backup(items = mapOf(BackupItem.EnergyCap to 10),
            cloud = Cloud(items = mapOf(CloudItem.Recharge to 10)))
        val empty = model.newGame(now, 5, backup).copy(energy = 0, nextChargeAt = now + 5_000)
        val status = model.batteryStatus(empty, now)
        assertEquals(42, status.cap)
        assertEquals(53_000L, status.rechargeEveryMs)
        val fullAt = assertNotNull(status.fullAtMs)
        assertEquals(now + 5_000 + 41 * 53_000, fullAt)
        assertEquals(41, model.batteryStatus(empty, fullAt - 1).energy)
        assertEquals(42, model.tick(empty, fullAt).energy)
        assertNull(model.batteryStatus(empty, fullAt).fullAtMs)
        val toppedUp = model.addEnergy(empty, 45, now, allowReserve = true)
        assertNull(model.batteryStatus(toppedUp, now).nextCellAtMs)
    }

    @Test fun freeSwipesAndTheChallengeDoNotCreateAFirstDepletion() {
        val original = engine.newGame(now, 5).copy(energy = 1, freeSwipes = 1)
        val session = WebSession(engine, original, now)
        val free = read(session.swipe(original.rows.first().id, now))
        assertFalse(free.getValue("telemetryEvent").jsonObject.getValue("firstBatteryDepleted").jsonPrimitive.boolean)

        assertTrue(read(session.challengeStartV2(now + 1)).getValue("ok").jsonPrimitive.boolean)
        assertNull(read(session.snapshot(now + 1))["batteryRecovery"])
        val challenge = read(session.swipe(session.state.rows.first().id, now + 2))
        assertNull(challenge["telemetryEvent"])
        assertEquals(1, session.mainBatteryStatus(now + 2).energy)
        assertNull(session.mainBatteryStatus(now + 2).firstDepletedAtMs)
    }

    private fun goal(snapshot: String) = read(snapshot)["batteryRecovery"]?.jsonObject?.get("goal")?.jsonObject

    @Test fun devReturnFixturesProvideAllFourCasesUnderLiveRules() {
        val live = Engine(RuleSet.live())
        val locked = assertNotNull(batteryReturnFixture(live, "locked", now))
        val lockedQuote = read(WebSession(live, locked, now).resumeBatteryGoal(now)).getValue("goal").jsonObject
        assertFalse(lockedQuote.getValue("canBuy").jsonPrimitive.boolean)
        assertEquals("0", lockedQuote.getValue("remainingP").jsonPrimitive.content)
        assertTrue(lockedQuote.getValue("unlock").jsonObject.getValue("remainingRunP").jsonPrimitive.content.toBigInteger() > ZERO)
        for (kind in listOf("purchase_in_one", "burst", "setup")) {
            val fixture = assertNotNull(batteryReturnFixture(live, kind, now))
            val session = WebSession(live, fixture, now)
            val state = session.state
            val cue = read(session.resumeBatteryGoal(now)).getValue("goal").jsonObject.getValue("move").jsonObject
            assertEquals(kind, cue.getValue("kind").jsonPrimitive.content)
            val row = cue.getValue("rowId").jsonPrimitive.long
            assertTrue(state.rows.any { it.id == row })
            assertEquals(state, session.state)
            val result = read(session.swipe(row, now))
            assertTrue(result.getValue("ok").jsonPrimitive.boolean)
            when (kind) {
                "purchase_in_one" -> assertTrue(live.canBuy(session.state, "flash"))
                "burst" -> assertTrue(result.getValue("beats").jsonArray.any { it.jsonObject["t"]?.jsonPrimitive?.content == "burst" })
                "setup" -> assertNotNull(live.immediateBurst(session.state))
            }
        }
        assertNull(batteryReturnFixture(live, "invalid", now))
    }

    @Test fun depletionRemembersTheShopGoalAndCanSaveAnExplicitChoice() {
        val original = engine.newGame(now, 5).copy(level = 7, energy = 1)
        val session = WebSession(engine, original, now)
        val existing = read(session.snapshot(now)).getValue("shopApps").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.content
        assertTrue(read(session.swipe(original.rows.first().id, now)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(existing, goal(session.snapshot(now))?.get("appId")?.jsonPrimitive?.content)
        assertFalse(read(session.setBatteryGoal("missing", now)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(read(session.setBatteryGoal("settings", now)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(read(session.setBatteryGoal("calc", now)).getValue("ok").jsonPrimitive.boolean)

        val restored = WebSession(engine, SaveCodec.decode(session.saveChecked()), now)
        assertEquals("calc", goal(restored.snapshot(now))?.get("appId")?.jsonPrimitive?.content)
        val firstCell = assertNotNull(restored.mainBatteryStatus(now).nextCellAtMs)
        assertFalse(read(restored.setBatteryGoal("flash", firstCell)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(read(restored.setBatteryGoal(null, firstCell)).getValue("ok").jsonPrimitive.boolean)
        assertNull(goal(restored.snapshot(firstCell)))
    }

    @Test fun aSavedGoalUsesThePostSettlementWalletAndClearsOnPurchase() {
        val base = engine.newGame(now, 5).copy(level = 7, energy = 0, batteryGoalApp = "flash",
            runEarned = engine.rules.levelP(7), nextChargeAt = now + 60_000)
        val price = engine.appPrice(base, "flash")
        val original = base.copy(wallet = price - ONE, earnRate = price)
        val save = SaveCodec.encode(original)
        val shortReturn = WebSession(engine, SaveCodec.decode(save), now + 60_000)
        val stillSaving = assertNotNull(goal(shortReturn.snapshot(now + 60_000)))
        assertEquals("play", stillSaving.getValue("nextAction").jsonObject.getValue("kind").jsonPrimitive.content)
        val session = WebSession(engine, SaveCodec.decode(save), now)
        assertFalse(assertNotNull(goal(session.snapshot(now))).getValue("canBuy").jsonPrimitive.boolean)
        val returned = read(session.offline(15 * 60_000, now + 15 * 60_000))
        val ready = assertNotNull(goal(returned.getValue("state").toString()))
        assertEquals(ready, returned.getValue("resumeGoal"))
        assertEquals("flash", ready.getValue("appId").jsonPrimitive.content)
        assertTrue(ready.getValue("canBuy").jsonPrimitive.boolean)
        assertEquals("0", ready.getValue("remainingP").jsonPrimitive.content)
        assertEquals("buy", ready.getValue("nextAction").jsonObject.getValue("kind").jsonPrimitive.content)
        assertTrue(read(session.buy("flash", now + 15 * 60_000)).getValue("ok").jsonPrimitive.boolean)
        assertNull(session.saveState().batteryGoalApp)
        assertNull(goal(session.snapshot(now + 15 * 60_000)))
    }

    @Test fun theLastCellCanSaveTheFirstAppThatOpensOnThatSwipe() {
        val base = engine.newGame(now, 5).copy(energy = 1, nextChargeAt = now + 60_000,
            runEarned = engine.rules.levelP(2) - ONE)
        assertTrue(engine.openShopApps(base).isEmpty())
        val session = WebSession(engine, base, now)
        assertTrue(read(session.swipe(base.rows.first().id, now)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(0, session.state.energy)
        assertEquals("flash", session.state.batteryGoalApp)
    }

    @Test fun anEmptyShopKeepsTheClosestAppThatCanUnlockInThisRun() {
        val fresh = engine.newGame(now, 5).copy(level = 7, energy = 1, nextChargeAt = now + 60_000,
            runEarned = engine.rules.levelP(7))
        val state = fresh.copy(appLevels = fresh.appLevels + engine.openShopApps(fresh).associate { it.id to 1 })
        assertTrue(engine.openShopApps(state).isEmpty())
        val next = assertNotNull(engine.nextLockedShopApp(state))
        val session = WebSession(engine, state, now)
        assertTrue(read(session.swipe(state.rows.first().id, now)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(next.id, session.state.batteryGoalApp)
        val restored = WebSession(engine, SaveCodec.decode(session.save()), now)
        val returned = read(restored.resumeBatteryGoal(now)).getValue("goal").jsonObject
        assertFalse(returned.getValue("canBuy").jsonPrimitive.boolean)
        assertEquals(engine.rules.appUnlockLevel(next).toLong(), returned.getValue("unlock").jsonObject.getValue("level").jsonPrimitive.long)
    }

    @Test fun theReturnQuoteChecksTheRealWalletAndLeavesTheSwipeAndPurchaseToThePlayer() {
        val base = engine.newGame(now, 5).copy(level = 7, energy = 0, batteryGoalApp = "flash",
            runEarned = engine.rules.levelP(7), nextChargeAt = now + 60_000,
            rows = listOf(Row(1, RowKind.App, "alarm", count = 60), Row(2, RowKind.App, "memo", count = 1),
                Row(3, RowKind.App, "weather", count = 1), Row(4, RowKind.App, "memo", count = 1)))
        val returnedAt = now + 60_000
        val normalRow = assertNotNull(engine.tutorialTarget(engine.tick(base, returnedAt), returnedAt))
        val normalPay = assertNotNull(engine.swipe(base, normalRow, returnedAt)).state.wallet
        val session = WebSession(engine, base.copy(wallet = engine.appPrice(base, "flash") - normalPay - ONE), now)
        val plan = read(session.resumeBatteryGoal(returnedAt)).getValue("goal").jsonObject
        val cue = plan.getValue("move").jsonObject
        assertEquals("purchase_in_one", cue.getValue("kind").jsonPrimitive.content)
        assertEquals(1, cue.getValue("rowId").jsonPrimitive.long.toInt())
        assertFalse(engine.canBuy(assertNotNull(engine.swipe(session.state, normalRow, returnedAt)).state, "flash"))
        assertEquals(base.swipes.toLong(), cue.getValue("atSwipe").jsonPrimitive.long)
        assertEquals(base.rng, session.state.rng)
        assertEquals(1, session.state.energy)
        assertFalse("flash" in session.state.appLevels)
        assertTrue(read(session.swipe(cue.getValue("rowId").jsonPrimitive.long, returnedAt)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(BigInteger(cue.getValue("walletAfterP").jsonPrimitive.content), session.state.wallet)
        val actions = read(session.snapshot(returnedAt)).getValue("nextActions").jsonArray
        assertEquals("flash", actions.first().jsonObject.getValue("id").jsonPrimitive.content)
        assertTrue(read(session.buy("flash", returnedAt, equip = true)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(read(session.resumeBatteryGoal(returnedAt)).getValue("ok").jsonPrimitive.boolean)
    }

    @Test fun aReturnBurstCueUsesTheTwoExistingRowsAndStopsWhenTheGoalIsCleared() {
        val apps = listOf("memo", "weather", "memo")
        val base = engine.newGame(now, 5).copy(level = 32, energy = 1, batteryGoalApp = "meet",
            rows = apps.mapIndexed { i, id -> Row((i + 20).toLong(), RowKind.App, id, count = 1) }, nextId = 23)
        val session = WebSession(engine, base, now)
        val cue = read(session.resumeBatteryGoal(now)).getValue("goal").jsonObject.getValue("move").jsonObject
        assertEquals("burst", cue.getValue("kind").jsonPrimitive.content)
        assertEquals(listOf(20L, 22L), cue.getValue("matchIds").jsonArray.map { it.jsonPrimitive.long })
        assertTrue(engine.swipe(session.state, cue.getValue("rowId").jsonPrimitive.long, now)!!.beats.any { it is Beat.Burst })
        assertTrue(read(session.setBatteryGoal(null, now)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(read(session.resumeBatteryGoal(now)).getValue("ok").jsonPrimitive.boolean)
    }

    @Test fun anUpgradeIsSuggestedOnlyWhenItShortensTheEstimatedTimeToTheGoal() {
        val base = engine.newGame(now, 5).copy(level = 32, energy = 0, batteryGoalApp = "meet")
            .withAccount { it.copy(missionDay = dayOf(now)) }
        val wallet = base.active.minOf { engine.upgradePrice(base, it) }
        val state = base.copy(wallet = wallet)
        val quote = assertNotNull(goal(WebSession(engine, state, now).snapshot(now))).getValue("nextAction").jsonObject
        assertEquals("upgrade", quote.getValue("kind").jsonPrimitive.content)
        val forecast = ActionForecast(engine, state)
        val after = engine.upgrade(state, quote.getValue("id").jsonPrimitive.content)
        val cost = state.wallet - after.wallet
        val price = engine.appPrice(state, "meet")
        val gap = price - state.wallet
        assertTrue((gap + cost) * forecast.power < gap * forecast.deckPower(after))

        val close = base.copy(energy = 1, wallet = price - ONE)
        val fallback = assertNotNull(goal(WebSession(engine, close, now).snapshot(now))).getValue("nextAction").jsonObject
        assertEquals("play", fallback.getValue("kind").jsonPrimitive.content)
        assertNull(goal(WebSession(engine, close.copy(energy = 0, wallet = ZERO), now).snapshot(now))?.get("nextAction"))
    }

    @Test fun aClaimablePointRewardOffersAPathWhileTheBatteryIsEmpty() {
        val base = engine.newGame(now, 5).copy(level = 7, energy = 0, batteryGoalApp = "flash",
            runEarned = engine.rules.levelP(7), earnRate = ONE)
        val goals = GrowthProgress.period(base, now, weekly = false)
        val completed = base.withAccount {
            it.copy(growthEpochDay = dayOf(now) - GrowthProgress.LEGACY_DAYS, dailyGoals = goals.copy(progress = goals.goals))
        }
        val session = WebSession(engine, completed, now)
        val action = assertNotNull(goal(session.snapshot(now))).getValue("nextAction").jsonObject
        assertEquals("claimAll", action.getValue("id").jsonPrimitive.content)
        assertEquals(ZERO, session.state.wallet)
        assertTrue(read(session.claimAll(now)).getValue("ok").jsonPrimitive.boolean)
        assertTrue(session.state.wallet > ZERO)
    }

    @Test fun aGoalIsLocalToTheMainRunAndAnOldOrInvalidGoalLoadsCleanly() {
        val base = engine.newGame(now, 5).copy(level = engine.rules.syncLevel, energy = 0,
            runEarned = engine.rules.levelP(engine.rules.syncLevel),
            backup = Backup(resets = engine.rules.syncMinResets))
        val old = SaveCodec.encode(base)
        assertFalse("batteryGoalApp" in old)
        assertNull(goal(WebSession(engine, SaveCodec.decode(old), now).snapshot(now)))
        val stale = WebSession(engine, base.copy(batteryGoalApp = base.active.first()), now)
        assertNull(stale.saveState().batteryGoalApp)

        val chosen = base.copy(batteryGoalApp = "flash")
        val session = WebSession(engine, chosen, now)
        assertTrue(read(session.challengeStartV2(now)).getValue("ok").jsonPrimitive.boolean)
        assertNull(goal(session.snapshot(now)))
        assertFalse(read(session.setBatteryGoal(null, now)).getValue("ok").jsonPrimitive.boolean)
        assertEquals("flash", session.saveState().batteryGoalApp)
        assertNull(assertNotNull(engine.factoryReset(chosen, now)).batteryGoalApp)
        assertNull(assertNotNull(engine.sync(chosen, now)).batteryGoalApp)
    }
}
