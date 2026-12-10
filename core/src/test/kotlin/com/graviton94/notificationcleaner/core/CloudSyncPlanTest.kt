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
    private fun JsonObject.effect(key: String) = getValue("effects").jsonObject.getValue(key).jsonObject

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
        assertEquals("3", resetLayer.text("apps"))
        assertEquals("3", resetLayer.text("appRanks"))
        val item = CloudItem.CloudEventSlot
        val slots = plan.offer(item).effect("eventSlots")
        assertEquals("6", slots.text("atLevel"))
        assertEquals("1", slots.text("before"))
        assertEquals("2", slots.text("after"))
        assertFalse(plan.offer(item).flag("canBuyNow"))
        assertTrue(plan.offer(item).flag("canBuyAfter"))
        val selected = plan.select(item)
        assertEquals(4, session.state.backup.cloud.syncs)
        val plain = parse(WebSession(engine, withPass, now).sync(now))
        assertNull(plain.getValue("prestigeReceipt").jsonObject["cloudUpgrade"])
        val result = parse(session.sync(now, upgrade = selected, quoteId = plan.text("quoteId")))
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
        assertEquals(slots.text("after").toInt(), engine.eventSlots(restored.state.copy(level = 6)))
        assertEquals(upgrade.n("gbLeft"), restored.state.backup.cloud.gbExact)
        assertFalse(parse(restored.sync(now, upgrade = selected, quoteId = plan.text("quoteId"))).flag("ok"))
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
            assertFalse(parse(session.sync(now, upgrade = invalid, quoteId = plan.text("quoteId"))).flag("ok"))
            assertEquals(before, session.state.backup)
        }
        assertTrue(parse(session.sync(now)).flag("ok"))
    }

    @Test fun lockedCloudSyncDoesNotQuoteAnUpgrade() {
        val locked = ready.copy(backup = ready.backup.copy(resets = engine.rules.syncMinResets - 1))
        assertEquals("""{"ok":false}""", WebSession(engine, locked, now).syncPlan(now))
    }

    @Test fun aCloudQuoteShowsTheOtherActualResetAndChecksWhetherSyncStaysOpen() {
        val start = ready.copy(level = 80, runEarned = engine.rules.levelP(80), backup = ready.backup.copy(files = 0))
        val session = WebSession(engine, start, now)
        val saved = session.save()
        val plan = parse(session.syncPlan(now))
        assertTrue(plan.flag("ok"))
        assertTrue(plan.flag("canResetForFilesNow"))
        assertEquals(engine.rules.repeatGbCeiling(4) - plan.n("paidGb"), plan.n("maxAdditionalGbThisCycle"))
        val alternative = plan.getValue("backupAlternative").jsonObject
        assertEquals(saved, session.save())
        assertTrue(parse(session.reset(now)).flag("ok"))
        val reset = session.state
        assertEquals(reset.backup.filesExact, alternative.n("filesAfterReset"))
        assertEquals(reset.backup.filesExact - start.backup.filesExact, alternative.n("paidFiles"))
        assertFalse(alternative.flag("canSyncAfterReset"))
        assertNull(alternative["paidGbAfterReset"])
        assertFalse(engine.canSync(reset, now))
        val offers = alternative.getValue("newlyAffordable").jsonArray.map { it.jsonObject }
        assertTrue(offers.isNotEmpty())
        for (offer in offers) {
            val item = BackupItem.valueOf(offer.text("id"))
            assertEquals(engine.backupPriceExact(reset, item), offer.n("costFiles"))
            assertEquals(reset.backup.lv(item) + 1, offer.text("rankAfter").toInt())
            assertTrue(engine.buyBackup(reset, item).backup.lv(item) > reset.backup.lv(item))
        }
        val justReset = parse(WebSession(engine, ready, now).syncPlan(now))
        assertFalse(justReset.flag("canResetForFilesNow"))
        assertNull(justReset["backupAlternative"])
        val available = justReset.getValue("backupInvestmentsNow").jsonArray.map { it.jsonObject }
        assertTrue(available.any { it.text("id") == BackupItem.Value.name && it.n("costFiles") <= ready.backup.filesExact })
    }

    @Test fun staleConfirmationCannotClearNewAppOrBackupProgressEvenWithTheSameGbQuote() {
        val session = WebSession(engine, ready, now)
        val old = parse(session.syncPlan(now))
        val item = CloudItem.CloudEventSlot
        assertTrue(parse(session.upgrade("alarm", now)).flag("ok"))
        assertTrue(parse(session.buyBackup(BackupItem.Value.name, now)).flag("ok"))
        val current = parse(session.syncPlan(now))
        assertEquals(old.text("paidGb"), current.text("paidGb"))
        assertEquals(old.text("gbAfterSync"), current.text("gbAfterSync"))
        assertEquals(old.offer(item), current.offer(item))
        val progress = session.state
        for (upgrade in listOf(null, old.select(item))) {
            val stale = parse(session.sync(now, upgrade = upgrade, quoteId = old.text("quoteId")))
            assertFalse(stale.flag("ok"))
            assertEquals("sync_requote", stale.text("reason"))
            assertNull(stale["prestigeReceipt"])
            assertEquals(progress.wallet, session.state.wallet)
            assertEquals(progress.appLevels, session.state.appLevels)
            assertEquals(progress.backup, session.state.backup)
        }
        assertTrue(parse(session.sync(now, quoteId = current.text("quoteId"))).flag("ok"))
        assertEquals(0, session.state.backup.cloud.lv(item))
    }

    @Test fun aConfirmedUpgradeRequiresTheQuoteEvenWhenItsPriceAndWalletMatch() {
        val session = WebSession(engine, ready, now)
        val plan = parse(session.syncPlan(now))
        val item = plan.select(CloudItem.CloudEventSlot)
        assertEquals("sync_requote", parse(session.sync(now, upgrade = item)).text("reason"))
        assertEquals(4, session.state.backup.cloud.syncs)
    }

    @Test fun aBatteryTickAndRestoringTheSameSaveDoNotInvalidateTheQuote() {
        val session = WebSession(engine, ready.copy(energy = 5, nextChargeAt = now + 1_000), now)
        val quote = parse(session.syncPlan(now)).text("quoteId")
        val later = now + 2_000
        val restored = WebSession(engine, SaveCodec.decode(session.save()), later)
        assertEquals(quote, parse(restored.syncPlan(later)).text("quoteId"))
        assertTrue(restored.state.energy > 5)
        assertTrue(parse(restored.sync(later, quoteId = quote)).flag("ok"))
    }

    @Test fun snapshotRecoversAnUnansweredSyncWithOrWithoutTheBundledUpgrade() {
        fun cloud(session: WebSession) = parse(session.snapshot(now)).getValue("cloudSync").jsonObject
        for (withUpgrade in listOf(false, true)) {
            val session = WebSession(engine, syncOfferFixture(engine, now), now)
            assertTrue(parse(session.reset(now)).flag("ok"))
            val before = cloud(session)
            assertEquals("4", before.text("count"))
            assertEquals("75", before.text("gb"))
            val plan = parse(session.syncPlan(now))
            assertEquals(before, cloud(session))
            val upgrade = if (withUpgrade) plan.select(CloudItem.Compression) else null

            val quoteId = plan.text("quoteId")
            session.sync(now, upgrade = upgrade, quoteId = quoteId) // A client that never receives this response.
            val restored = WebSession(engine, SaveCodec.decode(session.save()), now)
            val after = cloud(restored)
            assertEquals("5", after.text("count"))
            assertEquals(if (withUpgrade) "3274" else "3275", after.text("gb"))
            assertEquals(if (withUpgrade) 1 else 0, restored.state.backup.cloud.lv(CloudItem.Compression))
            assertFalse(parse(restored.sync(now, upgrade = upgrade, quoteId = quoteId)).flag("ok"))
            assertEquals(after, cloud(restored))
        }
    }

    @Test fun cloudRechargePreviewIncludesTheTenthRankStepAndMatchesThePurchasedEffect() {
        val item = CloudItem.Recharge
        val start = ready.copy(backup = ready.backup.copy(cloud = ready.backup.cloud.copy(gb = 1_000,
            items = ready.backup.cloud.items + (item to 9))))
        val session = WebSession(engine, start, now)
        val plan = parse(session.syncPlan(now))
        val offer = plan.offer(item).effect("batteryChargeMs")
        val currentShop = parse(session.panel(now)).getValue("cloudShop").jsonArray.map { it.jsonObject }
        assertEquals(offer, currentShop.single { it.text("id") == item.name }.effect("batteryChargeMs"))
        assertEquals("55500", offer.text("before"))
        assertEquals("53000", offer.text("after"))
        assertEquals(9, session.state.backup.cloud.lv(item))
        assertTrue(parse(session.sync(now, upgrade = plan.select(item), quoteId = plan.text("quoteId"))).flag("ok"))
        assertEquals(offer.text("after").toLong(), engine.chargeMs(session.state))

        val exhausted = start.copy(backup = start.backup.copy(cloud = start.backup.cloud.copy(items = mapOf(item to item.max))))
        val shop = parse(WebSession(engine, exhausted, now).panel(now)).getValue("cloudShop").jsonArray.map { it.jsonObject }
        assertFalse(shop.single { it.text("id") == item.name }.containsKey("effects"))
    }

    @Test fun repeatableBackupValueMarksTheLegacyCapAsHavingNoEffect() {
        val legacyPlan = parse(WebSession(engine, ready, now).syncPlan(now))
        assertEquals("60", legacyPlan.offer(CloudItem.ValueCap).effect("backupValueMaxRank").text("after"))

        val repeatable = ready.copy(backup = ready.backup.copy(bestLevel = 401))
        val plan = parse(WebSession(engine, repeatable, now).syncPlan(now))
        val cap = plan.offer(CloudItem.ValueCap)
        assertEquals("backup_value_repeatable", cap.text("effectUnavailable"))
        assertNull(cap["effects"])
    }

    @Test fun powerPreviewsUseTheSoftenedMultiplierEvenWithoutEnoughGbToBuy() {
        val tuned = Engine(engine.rules.copy(v3ShopPowerSoftcapDigits = 0, v3ShopPowerSyncRampPermille = 0))
        val session = WebSession(tuned, ready, now)
        val plan = parse(session.syncPlan(now))
        val value = plan.offer(CloudItem.SyncValue)
        assertFalse(value.flag("canBuyAfter"))
        val power = value.effect("notificationValuePermille")
        assertTrue(power.n("after") > power.n("before"))
        assertTrue(power.n("after") < power.n("before") * BigInteger.TWO)

        val files = plan.offer(CloudItem.Compression).effect("backupFileMultiplierPermille")
        assertTrue(files.n("after") > files.n("before"))
        assertTrue(files.n("after") * BigInteger.TWO < files.n("before") * BigInteger.valueOf(3))
        assertEquals(10, session.state.backup.cloud.lv(CloudItem.SyncValue))
    }
}
