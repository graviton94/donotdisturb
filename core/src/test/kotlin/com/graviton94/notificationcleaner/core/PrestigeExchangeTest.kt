package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrestigeExchangeTest {
    private val live = RuleSet.live()
    private val rules = live.copy(prestigeExchangePilot = true, mutationTrialPilot = true)
    private val engine = Engine(rules)
    private val now = 45 * DAY_MS
    private val blocks = "game_blocks"
    private val monster = "game_monster"
    private val wallet = 5_000L
    private val level = 125
    private val deck = listOf(blocks, monster, "ott", "maps")

    private fun prepare() = engine.newGame(now, 701, Backup(
        resets = maxOf(5, rules.syncMinResets), lifetime = 100_000, cloud = Cloud(syncs = 2),
    )).copy(
        level = level, runEarned = rules.levelP(level), active = deck, appLevels = deck.associateWith { 2 },
        prestigeRhythm = PrestigeRhythm(cycleStartedAt = now - 21 * DAY_MS, paidResets = 10,
            previousRun = PrestigeRun(115, BigInteger.valueOf(600)), latestRun = PrestigeRun(116, BigInteger.valueOf(650))),
    ).withAccount {
        it.copy(premium = mapOf(blocks to 5, monster to 5, "chat" to 2), credits = wallet, starVouchers = 3)
    }

    private fun roundTrip(state: GameState) = SaveCodec.decode(SaveCodec.encode(state, checked = true))

    @Test
    fun paidResetMovesOneBundleAndRetriesCannotDuplicateOrUpgradeIt() {
        val before = prepare()
        val release = PrestigeExchangeSelection(0, setOf(blocks))
        assertNull(engine.factoryReset(before, now, release.copy(stars = setOf(blocks, monster))))
        assertNull(engine.factoryReset(before.copy(level = 1), now, release))
        val reset = assertNotNull(engine.factoryReset(before, now, release))
        val saved = roundTrip(reset)
        val inventory = assertNotNull(saved.account.prestigeExchange)
        val voucher = inventory.starVouchers.single()
        assertEquals(8 to 5, voucher.tier to voucher.stars)
        assertEquals(0, saved.account.stars(blocks))
        assertEquals(2, saved.account.stars("chat"))
        assertNull(PrestigeExchange.assignStar(engine, saved, 0, voucher.id, "dance"))
        assertNull(PrestigeExchange.assignStar(engine, saved, 1, voucher.id, "ott"))
        assertNull(PrestigeExchange.assignStar(engine, saved, 1, voucher.id, "chat"))
        assertNull(PrestigeExchange.assignStar(engine, saved.copy(backup = Backup(cloud = saved.backup.cloud)), 1, voucher.id, "dance"))
        val assigned = assertNotNull(PrestigeExchange.assignStar(engine, saved, 1, voucher.id, "dance"))
        assertEquals(5, assigned.account.stars("dance"))
        assertFalse("dance" in assigned.appLevels)
        assertEquals(wallet, assigned.account.credits)
        assertEquals(before.account.starVouchers, assigned.account.starVouchers)
        assertNull(PrestigeExchange.assignStar(engine, roundTrip(assigned), 1, voucher.id, "grab"))

        val nextRun = assigned.copy(level = level + 1, runEarned = rules.levelP(level + 1))
        assertNull(engine.factoryReset(nextRun, now, release))
        val second = assertNotNull(engine.factoryReset(nextRun, now, PrestigeExchangeSelection(1, setOf("dance"))))
        assertEquals(voucher, second.account.prestigeExchange?.starVouchers?.single())
        assertNull(PrestigeExchange.assignStar(engine, second, 1, voucher.id, "dance"))
        assertEquals(5, assertNotNull(PrestigeExchange.assignStar(engine, second, 2, voucher.id, "dance")).account.stars("dance"))
    }

    @Test
    fun keepSelectionPreservesLegacyGameplayAndUnpaidResetCannotRelease() {
        val before = prepare()
        val legacy = assertNotNull(Engine(live).factoryReset(before, now))
        val kept = assertNotNull(engine.factoryReset(before, now))
        assertEquals(legacy, kept.withAccount { it.copy(prestigeExchange = null) })
        assertEquals(1, kept.account.prestigeExchange?.generation)
        val noFiles = before.copy(runEarned = BigInteger.ZERO,
            backup = before.backup.copy(lifetimeWide = BigInteger.TEN.pow(100)))
        assertEquals(BigInteger.ZERO, engine.backupFilesExact(noFiles))
        assertNull(engine.factoryReset(noFiles, now, PrestigeExchangeSelection(0, setOf(blocks))))
        assertNull(Engine(live).factoryReset(before, now, PrestigeExchangeSelection(0, setOf(blocks))))
    }

    @Test
    fun syncReleasesMultipleRightsAndMutationAppliesOnlyToTheNewEligibleDeck() {
        val before = prepare()
        val shop = Shop(engine)
        assertNull(shop.researchMutation(before.withAccount { it.copy(credits = 1_999) }, blocks))
        assertNull(shop.researchMutation(assertNotNull(MutationTrials.start(rules, before, blocks)), blocks))
        val owned = assertNotNull(shop.researchMutation(before, blocks))
        assertEquals(wallet - 2_000, owned.account.credits)
        assertNull(shop.researchMutation(owned, monster))
        assertEquals(Category.Media, PrestigeExchange.activeMutation(rules, owned)?.category)
        assertTrue(engine.synergy(owned, "ott").second > engine.synergy(before, "ott").second)
        assertNull(PrestigeExchange.activeMutation(rules, owned.copy(challengeBoard = true)))

        val expectedGb = assertNotNull(Engine(live).sync(owned, now)).backup.cloud.gbExact
        val reset = assertNotNull(engine.sync(owned, now, PrestigeExchangeSelection(0, setOf(blocks, "chat"), mutation = true)))
        assertEquals(expectedGb, reset.backup.cloud.gbExact)
        assertEquals(0, reset.backup.resets)
        assertEquals(setOf(8 to 5, 8 to 2), reset.account.prestigeExchange!!.starVouchers.map { it.tier to it.stars }.toSet())
        val saved = roundTrip(reset)
        assertNull(saved.account.prestigeExchange?.mutation?.app)
        assertEquals(1, saved.account.prestigeExchange?.mutation?.grade)
        assertNull(PrestigeExchange.assignMutation(engine, saved, 1, 2, monster))
        assertNull(PrestigeExchange.assignMutation(engine, saved, 1, 1, blocks))
        val assigned = assertNotNull(PrestigeExchange.assignMutation(engine, saved, 1, 1, monster))
        assertNull(PrestigeExchange.activeMutation(rules, assigned))
        assertNull(PrestigeExchange.assignMutation(engine, roundTrip(assigned), 1, 1, monster))
        val rebought = assigned.copy(active = deck, appLevels = before.appLevels)
        assertEquals(Category.Daily, PrestigeExchange.activeMutation(rules, rebought)?.category)
        val baseline = rebought.withAccount { it.copy(prestigeExchange = null) }
        assertTrue(engine.synergy(rebought, "maps").second > engine.synergy(baseline, "maps").second)
        assertEquals(engine.synergy(baseline, "ott"), engine.synergy(rebought, "ott"))
        assertEquals(owned.account.credits, rebought.account.credits)
    }

    @Test
    fun mutationVoucherAloneUsesTheFactoryResetSlot() {
        val before = assertNotNull(Shop(engine).researchMutation(prepare(), blocks))
        assertNull(engine.factoryReset(before, now, PrestigeExchangeSelection(0, setOf(blocks), mutation = true)))
        val reset = assertNotNull(engine.factoryReset(before, now, PrestigeExchangeSelection(0, mutation = true)))
        assertEquals(before.account.premium, reset.account.premium)
        assertNull(reset.account.prestigeExchange?.mutation?.app)
        assertNotNull(PrestigeExchange.assignMutation(engine, reset, 1, 1, monster))
    }

    @Test
    fun webSessionReturnsTheCommittedInventoryAndLeavesDefaultContractAlone() {
        val before = prepare()
        fun json(text: String) = Json.parseToJsonElement(text).jsonObject
        val normal = WebSession(Engine(live), before, now)
        assertNull(json(normal.snapshot(now))["prestigeExchange"])
        val session = WebSession(engine, before, now)
        val reset = json(session.reset(now, PrestigeExchangeSelection(0, setOf(blocks))))
        assertTrue(reset.getValue("ok").jsonPrimitive.boolean)
        assertNotNull(reset.getValue("state").jsonObject["prestigeExchange"])
        val voucher = session.saveState().account.prestigeExchange!!.starVouchers.single()
        assertTrue(json(session.assignPrestigeStar(1, voucher.id, "dance", now)).getValue("ok").jsonPrimitive.boolean)
        assertFalse(json(session.assignPrestigeStar(1, voucher.id, "grab", now)).getValue("ok").jsonPrimitive.boolean)
    }
}
