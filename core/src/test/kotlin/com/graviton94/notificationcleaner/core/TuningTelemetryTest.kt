package com.graviton94.notificationcleaner.core

import java.io.File
import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TuningTelemetryTest {
    private val now = 1_800_000_000_000L
    private val engine = Engine(RuleSet.live())
    private fun parse(data: String) = Json.parseToJsonElement(data).jsonObject
    private fun JsonObject.fact(key: String) = getValue(key).jsonPrimitive
    private fun event(data: String) = parse(data).getValue("telemetryEvent").jsonObject

    @Test fun invalidOrReplayedTuningCannotReplaceLastGoodConfig() {
        val session = WebSession(engine, engine.newGame(now, 3), now)
        fun push(data: String, ok: Boolean) =
            assertEquals(ok, parse(session.applyTuning(data)).fact("ok").boolean)
        val save = session.save()
        push("""{"version":2,"generation":1,"values":{"offlineMinimumMinutes":8}}""", true)
        assertEquals(480_000L, session.offlineMinimumMs)
        push("""{"version":2,"generation":2,"values":{"offlineMinimumMinutes":9,"openingUpgradeScalePermille":999}}""", false)
        push("""{"version":2,"generation":2,"values":{"offlineMinimumMinutes":"9"}}""", false)
        push("""{"version":2,"generation":1,"values":{}}""", false)
        push("""{"offlineMinimumMinutes":10}""", false)
        assertEquals(480_000L, session.offlineMinimumMs)
        push("""{"version":2,"generation":2,"values":{"offlineMinimumMinutes":12}}""", true)
        assertEquals(720_000L, session.offlineMinimumMs)
        push("""{"version":2,"generation":3,"rollback":true}""", true)
        assertEquals(480_000L, session.offlineMinimumMs)
        push("""{"version":2,"generation":4,"values":{}}""", true)
        assertEquals(300_000L, session.offlineMinimumMs)
        assertEquals(save, session.save())
    }

    @Test fun purchasedAndClaimedFactsUseDocumentedUnitsOnlyAfterSuccess() {
        val start = engine.newGame(now, 5).copy(level = 25, wallet = BigInteger.TEN.pow(50), feverGaugeBp = 10_000)
        val session = WebSession(engine, start, now)
        val bought = event(session.buy("flash", now))
        assertEquals("app_buy", bought.fact("kind").content)
        assertEquals("flash", bought.fact("id").content)
        assertEquals(1, bought.fact("tier").int)
        assertTrue(bought.fact("firstAppBuy").boolean)
        assertNull(parse(session.buy("flash", now))["telemetryEvent"])
        val rank = event(session.upgrade("flash", now))
        assertEquals("upgrade_buy", rank.fact("kind").content)
        assertEquals(1, rank.fact("n").int)
        val card = event(session.buyEvent(EventCard.entries.first().name, now))
        assertEquals("card_buy", card.fact("kind").content)
        val fever = event(session.fever(now))
        assertEquals(10_000, fever.fact("durationMs").int)
        assertEquals(2_000, fever.fact("multPermille").int)
        assertNull(parse(session.fever(now))["telemetryEvent"])
        val claim = event(session.attend(now))
        assertEquals("attendance", claim.fact("id").content)
        assertEquals("reward", claim.fact("progressClass").content)
        assertNull(parse(session.attend(now))["telemetryEvent"])
    }

    @Test fun prestigeAndChallengeEmitOnlyTheirOwnReceipts() {
        val start = engine.newGame(now, 9).copy(level = 30, runEarned = engine.rules.levelP(30), runActiveMs = 3_600_000)
        val session = WebSession(engine, start, now)
        val reset = parse(session.reset(now))
        assertEquals("reset", reset.getValue("telemetryEvent").jsonObject.fact("kind").content)
        val receipt = reset.getValue("prestigeReceipt").jsonObject
        assertEquals(3_600_000L, receipt.fact("intervalActiveMs").long)
        assertTrue(receipt.fact("lifetimeLog10").double.isFinite())
        assertNull(parse(session.reset(now))["telemetryEvent"])
        session.challengeStartV2(now)
        val played = parse(session.swipe(session.state.rows.first().id, now + 500))
        assertTrue(played.fact("ok").boolean)
        assertNull(played["telemetryEvent"])
    }

    @Test fun documentedEventSchemaCoversReminderAndOmitsPaymentProof() {
        val manifest = parse(File("../docs/balance/telemetry-events.json").readText())
        val events = manifest.getValue("events").jsonObject
        assertEquals(24, events.size)
        assertTrue(events.keys.containsAll(setOf("ct_miru_reminder", "ct_miru_notice_choice", "ct_miru_battery_help", "ct_miru_foreground")))
        for ((name, value) in events) {
            val item = value.jsonObject
            assertEquals(item.getValue("fields").jsonObject.keys, item.getValue("schema").jsonObject.keys, name)
            assertEquals(name != "purchase_granted" && name != "ct_miru_reminder", item.fact("commonFields").boolean, name)
            assertFalse(item.getValue("schema").jsonObject.keys.any { it in setOf("token", "receipt", "uid", "email") })
        }
    }
}
