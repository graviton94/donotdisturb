package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LaunchOperationsTest {
    private val now = 100 * DAY_MS
    private val engine = Engine()

    private fun ok(json: String) = Json.parseToJsonElement(json).jsonObject.getValue("ok").jsonPrimitive.boolean

    @Test
    fun switchingAccountsRequiresTheirOwnSaveAndRejectsLateResults() {
        val a = WebSession(now = now)
        val board = "2026-W48-L0"
        assertTrue(a.bindWeeklyAccount("test-a"))
        assertTrue(ok(a.grantWeekly(board, "first", now, "test-a")))
        assertTrue(a.bindWeeklyAccount(null))
        assertFalse(ok(a.grantWeekly("2026-W49-L0", "first", now, "test-a")))
        assertFalse(a.bindWeeklyAccount("test-b"))
        assertFalse(ok(a.grantWeekly(board, "first", now, "test-b")))
        assertEquals(8, a.state.account.pieces)

        val b = WebSession(now = now)
        assertTrue(b.bindWeeklyAccount("test-b"))
        assertFalse(ok(b.grantWeekly(board, "first", now, "test-a")))
        assertTrue(ok(b.grantWeekly(board, "participant", now, "test-b")))
        assertFalse(ok(b.grantWeekly("2026-W48-L2", "first", now, "test-b")))
        val reload = WebSession(state = SaveCodec.decode(a.save()), now = now)
        assertTrue(reload.bindWeeklyAccount("test-a"))
        assertFalse(ok(reload.grantWeekly(board, "first", now, "test-a")))
        assertEquals(1, b.state.account.pieces)
        assertFalse("test-a" in a.save())
    }

    @Test
    fun oldBoardReceiptPreventsASecondWeeklyPayment() {
        val s = engine.newGame(now, 1).withAccount {
            it.copy(pieces = 8, processedClaims = listOf("weekly:${rewardKey("2026-W48-L0")}"))
        }
        val session = WebSession(state = s, now = now)
        assertTrue(session.bindWeeklyAccount("test-a"))
        assertFalse(ok(session.grantWeekly("2026-W48-L0", "first", now, "test-a")))
        assertEquals(8, session.state.account.pieces)
    }

    @Test
    fun cosmeticsAreOneTimeAccountPurchasesWithOneSelectionPerKind() {
        val s = engine.newGame(now, 2).withAccount { it.copy(pieces = 28) }
        val session = WebSession(state = s, now = now)
        assertFalse(ok(session.equipCosmetic("mint_shade", now)))
        assertFalse(ok(session.buyCosmetic("violet_chain", now)))
        assertFalse(ok(session.buyCosmetic("unlisted", now)))
        assertTrue(ok(session.buyCosmetic("mint_shade", now)))
        assertFalse(ok(session.buyCosmetic("mint_shade", now)))
        assertTrue(ok(session.equipCosmetic("mint_shade", now)))
        assertTrue(ok(session.buyCosmetic("midnight_shade", now)))
        assertTrue(ok(session.equipCosmetic("midnight_shade", now)))
        assertFalse(ok(session.equipCosmetic("midnight_shade", now)))
        assertEquals(mapOf("theme" to "midnight_shade"), session.state.account.equippedCosmetics)
        assertEquals(2, session.state.account.pieces)
        assertEquals(s.wallet, session.state.wallet)
        val originalSwipe = engine.swipe(s, 4, now)!!
        val styledSwipe = engine.swipe(session.state, 4, now)!!
        assertEquals(originalSwipe.earned, styledSwipe.earned)
        assertEquals(originalSwipe.beats, styledSwipe.beats)
        assertEquals(originalSwipe.state.rows, styledSwipe.state.rows)
        val saved = SaveCodec.decode(session.save())
        val loaded = saved.copy(level = engine.rules.syncLevel, backup = saved.backup.copy(resets = engine.rules.syncMinResets))
        for (next in listOf(engine.factoryReset(loaded, now)!!, engine.sync(loaded, now)!!)) {
            assertEquals(loaded.account.ownedCosmetics, next.account.ownedCosmetics)
            assertEquals(loaded.account.equippedCosmetics, next.account.equippedCosmetics)
        }
    }

    @Test
    fun displayOnlyCosmeticSlotsStayEmptyUntilOwnedAndDoNotChangeTheSeasonShop() {
        val classic = Cosmetics.items.filter { it.season == 0 }.map { it.id }.toSet()
        val s = engine.newGame(now, 5).withAccount { it.copy(pieces = 100, ownedCosmetics = classic) }
        fun loadout(session: WebSession) =
            Json.parseToJsonElement(session.snapshot(now)).jsonObject.getValue("cosmeticLoadout").jsonObject
        val session = WebSession(engine, s, now)
        val samples = Cosmetics.expansionExamples
        assertEquals(setOf("title_bg", "miru_outfit"), samples.map { it.kind.id }.toSet())
        for (item in samples) {
            assertEquals(JsonNull, loadout(session)[item.kind.id])
            assertNull(Cosmetics.equip(s, item.id))
            val seasonStart = LocalDate.of(2026, 12, 7).toEpochDay() * DAY_MS
            val premiere = seasonStart + 28 * (item.season - 1) * DAY_MS
            for (date in listOf(premiere, premiere + 8 * DAY_MS, premiere + 90 * DAY_MS)) {
                assertNull(Cosmetics.buy(s, item.id, date))
                assertTrue(Cosmetics.offer(s, date).none { it.item.id == item.id })
            }
        }
        val owned = s.withAccount { it.copy(ownedCosmetics = samples.map { item -> item.id }.toSet() + "mint_shade") }
        val equipped = (samples.map { it.id } + "mint_shade").fold(owned) { prev, id ->
            assertNotNull(Cosmetics.equip(prev, id))
        }
        val restored = SaveCodec.decode(SaveCodec.encode(equipped))
        val selected = loadout(WebSession(engine, restored, now))
        samples.forEach { assertEquals(it.id, selected.getValue(it.kind.id).jsonPrimitive.content) }
        assertEquals("mint_shade", selected.getValue("theme").jsonPrimitive.content)
        val ready = restored.copy(level = engine.rules.syncLevel, backup = restored.backup.copy(resets = engine.rules.syncMinResets))
        for (next in listOf(engine.factoryReset(ready, now)!!, engine.sync(ready, now)!!)) {
            assertEquals(restored.account.equippedCosmetics, next.account.equippedCosmetics)
        }
        assertEquals(100, restored.account.pieces)
        assertEquals(engine.swipe(s, 4, now)?.earned, engine.swipe(restored, 4, now)?.earned)
    }

    @Test
    fun challengeLeagueSwitchesAtDecember14UtcBoundary() {
        val start = LocalDate.of(2026, 12, 14).toEpochDay() * DAY_MS
        assertEquals("L0", ChallengeLeague.at(start - 7 * DAY_MS))
        assertEquals("L0", ChallengeLeague.at(start - 1))
        assertEquals("L1", ChallengeLeague.at(start))
    }

    @Test
    fun seasonalCosmeticsRotateAndKeepArchivedOffers() {
        val start = LocalDate.of(2026, 12, 7).toEpochDay() * DAY_MS
        val s = engine.newGame(start, 12).withAccount { it.copy(pieces = 60) }
        assertTrue(Cosmetics.offer(s, start - 1).none { it.item.season > 0 })
        assertEquals(setOf("firework_burst", "office_desk", "type_keys"),
            Cosmetics.offer(s, start).filter { it.featured }.map { it.item.id }.toSet())
        assertNull(Cosmetics.buy(s, "firework_burst", start))
        val classic = Cosmetics.items.filter { it.season == 0 }.map { it.id }.toSet()
        val eligible = s.withAccount { it.copy(ownedCosmetics = classic) }
        assertNull(Cosmetics.buy(eligible, "pixel_burst", start + 7 * DAY_MS - 1))
        assertNotNull(Cosmetics.buy(eligible, "pixel_burst", start + 7 * DAY_MS))
        val bought = assertNotNull(Cosmetics.buy(eligible, "firework_burst", start))
        assertEquals(44, bought.account.pieces)
        assertNull(Cosmetics.buy(bought, "firework_burst", start))
        val archive = Cosmetics.offer(eligible, start + 28 * DAY_MS).single { it.item.id == "firework_burst" }
        assertEquals(18, archive.cost)
        assertTrue(archive.archive && !archive.featured && archive.available)
        val rotation = Cosmetics.offer(eligible, start + 84 * DAY_MS)
        assertEquals(4, rotation.count { it.featured && it.archive })
        val worn = assertNotNull(Cosmetics.equip(bought, "firework_burst"))
        assertEquals("firework_burst", SaveCodec.decode(SaveCodec.encode(worn)).account.equippedCosmetics["burst"])
        assertEquals(engine.swipe(s, s.rows.first().id, start)?.earned,
            engine.swipe(worn, worn.rows.first().id, start)?.earned)
    }

    @Test
    fun openingQuoteIsFixedBeforePlayAndPreservedOnReload() {
        val session = WebSession(now = now)
        session.applyTuning("""{"openingUpgradeScalePermille":990}""")
        session.panel(now)
        val initial = session.engine.upgradePrice(session.state, "memo")
        assertEquals(990, session.state.openingUpgradeScalePermille)
        assertEquals(BigInteger.valueOf(61), initial)
        assertEquals(engine.upgradePrice(engine.newGame(now, 1), "alarm"), session.engine.upgradePrice(session.state, "alarm"))
        session.applyTuning("""{"openingUpgradeScalePermille":1000}""")
        session.panel(now)
        assertEquals(initial, session.engine.upgradePrice(session.state, "memo"))
        val loaded = WebSession(state = SaveCodec.decode(session.save()), now = now)
        assertEquals(initial, loaded.engine.upgradePrice(loaded.state, "memo"))
        val old = WebSession(state = engine.newGame(now, 1), now = now)
        old.applyTuning("""{"openingUpgradeScalePermille":990}""")
        old.panel(now)
        assertEquals(engine.upgradePrice(engine.newGame(now, 1), "memo"), old.engine.upgradePrice(old.state, "memo"))
        assertEquals(1_000, LiveTuning.parse("""{"openingUpgradeScalePermille":975}""").openingUpgradeScalePermille)
        assertEquals(1_000, LiveTuning.parse("""{"openingUpgradeScalePermille":995}""").openingUpgradeScalePermille)
        val restarted = session.engine.factoryReset(session.state.copy(level = 25), now)!!
        assertEquals(engine.upgradePrice(engine.newGame(now, 1), "memo"), session.engine.upgradePrice(restarted, "memo"))
        assertEquals(990, restarted.openingUpgradeScalePermille)
    }

    @Test
    fun returnWeekendPaysOnlyVeteransAndReportsTheActualP() {
        assertNull(LiveTuning.parse("""{"event":{"id":"return_weekend","startAt":0,"endAt":172800001}}""").event)
        val window = LiveEventWindow(LiveEvent.ReturnWeekend, now, now + DAY_MS)
        val tuned = Engine(tuning = LiveTuning(event = window))
        val veteran = engine.newGame(now, 7).copy(level = 124, earnRate = BigInteger.valueOf(10_000))
        val away = 300_000L
        val regular = engine.settleOfflineWithBonus(veteran, away, now)
        val live = tuned.settleOfflineWithBonus(veteran, away, now)
        assertTrue(live.liveEventExtra.signum() > 0)
        assertEquals(live.paid - regular.paid, live.liveEventExtra)
        assertEquals(BigInteger.ZERO, tuned.settleOfflineWithBonus(veteran.copy(level = 123), away, now).liveEventExtra)
        assertEquals(BigInteger.ZERO, tuned.settleOfflineWithBonus(veteran, away, window.endAt).liveEventExtra)
        val noStack = Engine(tuning = LiveTuning(veteranOfflinePercentDelta = 1, event = window))
        assertEquals(live.paid, noStack.settleOfflineWithBonus(veteran, away, now).paid)
    }
}
