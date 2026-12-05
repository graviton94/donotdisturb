package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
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

        assertTrue(read(session.challengeStart(now + 1)).getValue("ok").jsonPrimitive.boolean)
        assertNull(read(session.snapshot(now + 1))["batteryRecovery"])
        val challenge = read(session.swipe(session.state.rows.first().id, now + 2))
        assertNull(challenge["telemetryEvent"])
        assertEquals(1, session.mainBatteryStatus(now + 2).energy)
        assertNull(session.mainBatteryStatus(now + 2).firstDepletedAtMs)
    }
}
