package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The app can be killed at any moment. What the host wrote after the last call (GameBridge.save) must be the whole game. */
class InterruptedPlayTest {
    private val noon = 1_800_014_400_000L.let { it - it % DAY_MS + DAY_MS / 2 }
    private fun parse(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun JsonObject.ok() = getValue("ok").jsonPrimitive.content == "true"

    /** What the host keeps outside the session: one file, one departure clock, and the receipts Play and AdMob could repeat. */
    private class Phone {
        var file = ""
        val purchases = mutableListOf<Pair<String, String>>()
        val ads = mutableListOf<Pair<String, String>>()
        val did = sortedMapOf<String, Int>()
        fun count(what: String) { did[what] = (did[what] ?: 0) + 1 }
    }

    private fun player(seed: Long): GameState {
        val e = Engine(RuleSet.growthV1())
        val apps = Catalog.apps.filter { it.unlockLevel <= 30 && it.minResets == 0 }.map { it.id }
        val fresh = e.newGame(noon, seed)
        return Shop(e).credit(fresh.copy(feverGaugeBp = 10_000, level = 30, runEarned = e.rules.levelP(30), wallet = e.rules.levelP(30),
            appLevels = apps.take(6).associateWith { 40 }, active = apps.take(6)), 4_000)
            .withAccount { it.copy(rankRecords = apps.associateWith { 60 }) }
    }

    /** One call of the page, decided by the state and [i] alone, so two equal games always do the same. Returns the time after it. */
    private fun step(w: WebSession, i: Int, now: Long, phone: Phone): Long {
        val r = Random(7_000L + i)
        val s = w.state
        fun done(what: String, answer: String) { if (parse(answer).ok()) phone.count(what) }
        fun swipe() {
            val hint = if (r.nextInt(4) == 0) null else parse(w.hint(now)).getValue("id").jsonPrimitive.longOrNull
            val id = hint ?: s.rows[r.nextInt(s.rows.size)].id
            done("swipe", w.swipe(id, now))
        }
        // a slot that is used up today pays nothing, and the host drops that receipt
        fun ad(what: String, slot: String, receipt: String) {
            if (parse(w.watchAd(slot, receipt, now)).ok()) { phone.count(what); phone.ads += slot to receipt }
        }
        when (i % 60) {   // a round of play: board, shop, daily run, contest, a night away
            in 0..17 -> if (s.feverGaugeBp >= 10_000) done("fever", w.fever(now)) else swipe()
            18 -> done("upgrade", w.upgradeN("all", "all", now))
            19 -> done("deck", w.setDeck(s.active.reversed(), now))
            20 -> s.appLevels.keys.firstNotNullOfOrNull { StarContract.offer(w.engine.rules, w.shop, s, it)?.takeIf { o -> s.account.credits >= o.data && w.shop.premiumOpen(s, it) } }
                ?.let { done("star", w.premium(it.app, false, now, it.target, it.quote(false))) }
            21 -> Catalog.apps.firstOrNull { it.id !in s.appLevels && w.engine.unlocked(s, it.id) }?.let { done("buy", w.buy(it.id, now)) }
            22 -> { val receipt = "play:pack-$i"; if (w.grantPurchase("data_540", receipt, now).granted) phone.count("purchase"); phone.purchases += "data_540" to receipt }
            23 -> ad("ad", "CreditBox", "ad-box-$i")
            24 -> CreditItem.entries.firstNotNullOfOrNull { item -> ItemContract.offer(w.engine, w.shop, s, item, now)?.takeIf { it.reason == null }?.let { item to it } }
                ?.let { (item, o) -> done("item", w.buyItem(item.name, now, o.quoteId)) }
            25 -> done("attend", w.attend(now))
            26 -> done("claimAll", w.claimAll(now))
            27 -> done("daily", w.challengeStartV2(now))
            // Play can report a slow payment while the contest is open
            41 -> { val receipt = "play:late-$i"; if (w.grantPurchase("data_100", receipt, now).granted) phone.count("purchaseInRun"); phone.purchases += "data_100" to receipt }
            in 28..34, in 37..48 -> swipe()
            35 -> done("dailyEnd", w.challengeEnd(now))
            36 -> done("contest", w.contestStart(now))
            49 -> done("contestEnd", w.contestEnd(now))
            50 -> {
                val away = 6 * 3_600_000L + r.nextLong(6 * 3_600_000L)
                if (parse(w.offline(away, now + away, departedAt = now)).getValue("paid").jsonPrimitive.content != "0") phone.count("return")
                return now + away
            }
            51 -> ad("returnAd", "OfflineDouble", "ad-return-$i")
            52 -> done("reset", w.reset(now))
            else -> swipe()
        }
        return now + 400 + r.nextLong(2_600)
    }

    @Test fun tenKillsNeverChangeTheGameNorPayTwice() {
        val steps = 420
        val random = Random(20_261_224)
        // ten kills: where the game is, and from which step on. A run given up earlier can shift the later ones, so each waits for its place
        val plan = (List(2) { "daily" to 60 * random.nextInt(6) + random.nextInt(28, 35) } + List(2) { "contest" to 60 * random.nextInt(6) + random.nextInt(37, 49) } +
            List(6) { "board" to random.nextInt(steps - 60) }).toMutableList()
        val cuts = mutableListOf<String>()
        val phone = Phone()
        var whole = WebSession(state = player(11), now = noon)
        var cut = WebSession(state = player(11), now = noon)
        var now = noon
        for (i in 0 until steps) {
            val next = step(cut, i, now, phone)
            phone.file = cut.saveChecked()
            step(whole, i, now, Phone())
            now = next
            val inRun = whole.state !== whole.saveState()
            val place = if (!inRun) "board" else if (i % 60 < 36) "daily" else "contest"
            val kill = plan.firstOrNull { (where, from) -> where == place && from <= i }
            if (kill != null) {
                plan -= kill
                cuts += "$place at $i"
                cut = WebSession(state = SaveCodec.recover(phone.file, null).state, now = now)
                // a run that was open is gone; the uncut game gives it up the same way
                if (inRun) whole = WebSession(state = whole.saveState(), now = now)
                val before = cut.saveState()
                for ((product, receipt) in phone.purchases)
                    assertEquals(WebSession.PurchaseUpdate(granted = false, settled = true), cut.grantPurchase(product, receipt, now), "cut $i $receipt")
                for ((slot, receipt) in phone.ads) assertFalse(parse(cut.watchAd(slot, receipt, now)).ok(), "cut $i $receipt")
                assertEquals(before.account.credits, cut.state.account.credits)
                assertEquals(before.wallet, cut.state.wallet)
                // the first call after a start; it brings the battery of both games up to now
                cut.snapshot(now)
                whole.snapshot(now)
            }
            assertEquals(whole.saveState(), cut.saveState(), "step $i, cuts $cuts")
            assertEquals(whole.mainBatteryStatus(now), cut.mainBatteryStatus(now), "battery at step $i")
        }
        assertEquals(10, cuts.size, "$cuts, left $plan")
        for (what in listOf("swipe", "fever", "upgrade", "deck", "star", "purchase", "purchaseInRun", "ad", "item", "attend", "claimAll",
            "daily", "contest", "reset", "return", "returnAd")) assertTrue((phone.did[what] ?: 0) > 0, "$what never happened: ${phone.did}")
    }

    @Test fun aPaidPurchaseIsHandedOverDuringARunAndAfterItsWindowClosed() {
        val w = WebSession(state = player(3), now = noon)
        assertTrue(parse(w.contestStart(noon)).ok())
        val before = w.saveState().account
        assertEquals(WebSession.PurchaseUpdate(granted = true, settled = true), w.grantPurchase("data_540", "play:run", noon))
        assertTrue(w.saveState().account.credits > before.credits)
        w.contestEnd(noon + 1_000)
        assertEquals(before.credits + 1_080, w.state.account.credits)   // the first pack pays double
        assertTrue("miru_purchase_thanks" in w.snapshot(noon + 2_000))

        val late = noon + 30 * DAY_MS
        assertFalse(parse(w.buyStarter("fake-1", late)).ok())
        assertFalse(parse(w.buyRookie("fake-2", late)).ok())
        assertTrue(w.grantPurchase("starter_pack", "play:starter", late).granted)
        assertTrue(w.grantPurchase("rookie_pass", "play:rookie", late).granted)
        assertEquals(dayOf(late), w.state.account.rookieDay)
        assertEquals(WebSession.PurchaseUpdate(granted = false, settled = true), w.grantPurchase("rookie_pass", "play:rookie", late))
        // unknown or unsigned: the store must keep the purchase open
        assertEquals(WebSession.PurchaseUpdate(granted = false, settled = false), w.grantPurchase("no_such_product", "play:x", late))
        assertEquals(WebSession.PurchaseUpdate(granted = false, settled = false), w.grantPurchase("data_100", "", late))
    }

    @Test fun everyOneTimeProductOfTheStoreHasGoods() {
        val billing = File("../app/src/main/java/com/graviton94/notificationcleaner/platform/Billing.kt").readText()
        val ids = Regex("""Product\("(\w+)", ProductType\.INAPP""").findAll(billing).map { it.groupValues[1] }.toList()
        assertEquals(8, ids.size)
        for (id in ids) {
            val w = WebSession(state = player(5), now = noon)
            val before = w.state.account.creditsBought
            assertTrue(w.grantPurchase(id, "play:$id", noon).granted, id)
            assertTrue(w.state.account.creditsBought > before, id)
        }
    }

    @Test fun aKillBetweenThePayoutAndTheClockNeitherPaysAgainNorLosesTheAd() {
        val left = noon
        val back = noon + 3 * 3_600_000L
        val w = WebSession(state = player(3).copy(earnRate = BigInteger.valueOf(50_000)), now = left)
        assertEquals(back - left, w.unpaidAway(back - left, left, back))
        val paid = parse(w.offline(back - left, back, left))
        assertNotEquals("0", paid.getValue("paid").jsonPrimitive.content)
        // killed here: the save is on disk, the departure clock still says [left]
        val again = WebSession(state = SaveCodec.decode(w.saveChecked()), now = back + 5_000)
        assertEquals(5_000, again.unpaidAway(back + 5_000 - left, left, back + 5_000))
        assertFalse(again.canSettleOffline(5_000))
        // an ad earned before the kill is still worth the same, once, and only on that day
        val restored = SaveCodec.decode(again.saveChecked())
        val wallet = again.state.wallet
        assertTrue(parse(again.watchAd("OfflineDouble", "ad-1", back + 6_000)).ok())
        assertTrue(again.state.wallet > wallet)
        assertFalse(parse(again.watchAd("OfflineDouble", "ad-2", back + 7_000)).ok())
        assertFalse(parse(WebSession(state = restored, now = back).watchAd("OfflineDouble", "ad-3", back + DAY_MS)).ok())
        // the next absence is a new one
        assertEquals(7 * 3_600_000L, again.unpaidAway(7 * 3_600_000L, back + 10_000, back + 7 * 3_600_000L + 10_000))
        assertNull(WebSession(now = noon).state.account.settledReturn)
    }

    /** GameBridge keeps the ad receipt until the save is on disk; the next activity offers whatever is left over again. */
    @Test fun aLeftoverAdReceiptPaysOnceWhetherTheSaveMadeItOrNot() {
        val w = WebSession(state = player(3), now = noon)
        val unsaved = w.saveChecked()
        val credits = w.state.account.credits
        assertTrue(parse(w.watchAd("CreditBox", "ad-left", noon)).ok())
        val paid = w.state.account.credits
        assertTrue(paid > credits)
        for ((what, file) in listOf("paid and saved" to w.saveChecked(), "killed before the save" to unsaved)) {
            val next = WebSession(state = SaveCodec.recover(file, null).state, now = noon + 1_000)
            repeat(2) { next.watchAd("CreditBox", "ad-left", noon + 1_000) }
            assertEquals(paid, next.state.account.credits, what)
        }
    }
}
