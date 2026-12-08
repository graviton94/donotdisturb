package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CloudSyncPlanTest {
    private val engine = Engine(RuleSet.live())
    private val now = 200L * DAY_MS + 600_000
    private val ready = engine.newGame(now, 7, Backup(files = 39, resets = engine.rules.syncMinResets,
        lifetime = 100, items = mapOf(BackupItem.Value to 2), cloud = Cloud(syncs = 4, lifetime = 50,
            items = mapOf(CloudItem.SyncValue to 10)))).copy(wallet = BigInteger.valueOf(12_000),
        prestigeRhythm = PrestigeRhythm(previousRun = PrestigeRun(60, BigInteger.TEN),
            latestRun = PrestigeRun(61, BigInteger.TEN), cycleStartedAt = now - 7 * DAY_MS))

    private fun parse(json: String) = Json.parseToJsonElement(json).jsonObject
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.flag(key: String) = getValue(key).jsonPrimitive.boolean
    private fun JsonObject.n(key: String) = text(key).toBigInteger()
    private fun JsonObject.offer(item: CloudItem) = getValue("cloudUpgrades").jsonArray.map { it.jsonObject }
        .single { it.text("id") == item.name }

    private fun JsonObject.select(item: CloudItem): CloudUpgradeSelection {
        val offer = offer(item)
        return CloudUpgradeSelection(text("run"), item, offer.getValue("rankAfter").jsonPrimitive.int,
            n("paidGb"), n("gbAfterSync"), offer.n("costGb"))
    }

    @Test fun syncCanBuyTheNewlyOpenedPermanentRankWithoutChangingTheGrossReceipt() {
        val withPass = Shop(engine).buySpeedPass(ready, now, SpeedPass.Ultra)
        val session = WebSession(engine, withPass, now)
        val plan = parse(session.syncPlan(now))
        assertTrue(plan.flag("ok"))
        val resetLayer = plan.getValue("resetLayer").jsonObject
        assertEquals("12000", resetLayer.text("points"))
        assertEquals("39", resetLayer.text("files"))
        assertEquals("2", resetLayer.text("backupRanks"))
        assertEquals(engine.rules.syncMinResets.toString(), resetLayer.text("resets"))
        val item = CloudItem.CloudEventSlot
        assertFalse(plan.offer(item).flag("canBuyNow"))
        assertTrue(plan.offer(item).flag("canBuyAfter"))
        val selected = plan.select(item)
        assertEquals(4, session.state.backup.cloud.syncs)
        val plain = parse(WebSession(engine, withPass, now).sync(now))
        assertNull(plain.getValue("prestigeReceipt").jsonObject["cloudUpgrade"])
        val result = parse(session.sync(now, upgrade = selected))
        assertTrue(result.flag("ok"))
        val receipt = result.getValue("prestigeReceipt").jsonObject
        assertEquals(plain.getValue("prestigeReceipt").jsonObject.text("paid"), receipt.text("paid"))
        assertEquals(selected.paidGb, receipt.n("paid"))
        val upgrade = receipt.getValue("cloudUpgrade").jsonObject
        assertEquals(item.name, upgrade.text("id"))
        assertEquals("1", upgrade.text("rank"))
        assertEquals(selected.costGb, upgrade.n("costGb"))
        assertEquals(selected.gbAfterSync - selected.costGb, upgrade.n("gbLeft"))
        val restored = WebSession(engine, SaveCodec.decode(session.save()), now)
        assertEquals(5, restored.state.backup.cloud.syncs)
        assertEquals(0, restored.state.backup.resets)
        assertEquals(1, restored.state.backup.cloud.lv(item))
        assertEquals(upgrade.n("gbLeft"), restored.state.backup.cloud.gbExact)
        assertFalse(parse(restored.sync(now, upgrade = selected)).flag("ok"))
    }

    @Test fun staleOrUnaffordableUpgradeLeavesBothLayersUntouched() {
        val session = WebSession(engine, ready, now)
        val plan = parse(session.syncPlan(now))
        val available = plan.select(CloudItem.CloudEventSlot)
        val expensive = CloudItem.SyncValue
        assertFalse(plan.offer(expensive).flag("canBuyAfter"))
        val unaffordable = plan.select(expensive)
        assertEquals(unaffordable.costGb - unaffordable.gbAfterSync, plan.offer(expensive).n("shortfallGb"))
        val before = session.state.backup
        for (invalid in listOf(unaffordable, available.copy(costGb = available.costGb + BigInteger.ONE),
            available.copy(rankAfter = 2), available.copy(gbAfterSync = available.gbAfterSync + BigInteger.ONE),
            available.copy(run = "stale"))) {
            assertFalse(parse(session.sync(now, upgrade = invalid)).flag("ok"))
            assertEquals(before, session.state.backup)
        }
        assertTrue(parse(session.sync(now)).flag("ok"))
    }

    @Test fun lockedCloudSyncDoesNotQuoteAnUpgrade() {
        val locked = ready.copy(backup = ready.backup.copy(resets = engine.rules.syncMinResets - 1))
        assertEquals("""{"ok":false}""", WebSession(engine, locked, now).syncPlan(now))
    }
}
