package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*

/** The one-tap buttons: they save for the next app, and they buy back what a reset took. */
class GrowthHelpTest {
    private val e = Engine(RuleSet.growthV1())
    private val ids = Catalog.apps.filter { it.unlockLevel <= 24 }.map { it.id }
    private fun game(wallet: BigInteger): GameState {
        val fresh = e.newGame(1_800_000_000_000L, 1)
        return fresh.copy(level = 24, wallet = wallet, appLevels = ids.take(8).associateWith { 20 }, active = ids.take(minOf(8, e.maxSlots(fresh.copy(level = 24)))),
            backup = Backup(bestLevel = 24, resets = 2)).withAccount { it.copy(collectedApps = ids.toSet()) }
    }
    private fun later(price: BigInteger, s: GameState) = (price - s.wallet).max(BigInteger.ZERO) to e.deckPower(s)

    @Test fun raisingTheWholeDeckNeverPushesTheNextAppAway() {
        val wanted = assertNotNull(e.wantedApp(game(BigInteger.ZERO))); val price = e.appPrice(game(BigInteger.ZERO), wanted.id)
        for (percent in listOf(1, 10, 35, 60, 90, 99)) {
            val s = game(price * BigInteger.valueOf(percent.toLong()) / BigInteger.valueOf(100))
            if (e.wantedApp(s)?.id != wanted.id) continue
            val (next, _) = e.upgradeSaving(s)
            val (gap, power) = later(price, s); val (gapNext, powerNext) = later(price, next)
            assertTrue(gapNext * power <= gap * powerNext, "$percent%: $gap/$power -> $gapNext/$powerNext")
        }
        val rich = game(price * BigInteger.TWO); val (spent, n) = e.upgradeSaving(rich)
        val goal = e.wantedApp(rich)!!
        assertTrue(n == 0 || spent.wallet >= e.appPrice(rich, goal.id), "the price stays in hand")
    }

    @Test fun oneTapBuysBackTheAppsHadBefore() {
        val s = game(BigInteger.TEN.pow(30)); val list = e.appsToRebuy(s)
        assertTrue(list.size >= 2 && list.none { it in s.appLevels })
        val next = e.rebuyApps(s)
        assertEquals(s.appLevels.keys + list, next.appLevels.keys)
        assertTrue(e.canSetDeck(next, next.active) && e.deckPower(next) >= e.deckPower(s))
        assertTrue(e.appsToRebuy(s.copy(wallet = BigInteger.ZERO)).isEmpty())
        assertTrue(e.appsToRebuy(e.newGame(1_800_000_000_000L, 1).copy(wallet = BigInteger.TEN.pow(30))).isEmpty(), "nothing on the first run")
    }

    @Test fun theUpgradeAdviceDoesNotEatThePriceOfTheNextApp() {
        val wanted = assertNotNull(e.wantedApp(game(BigInteger.ZERO))); val price = e.appPrice(game(BigInteger.ZERO), wanted.id)
        for (percent in listOf(5, 30, 70, 95, 130)) {
            val s = game(price * BigInteger.valueOf(percent.toLong()) / BigInteger.valueOf(100))
            if (e.wantedApp(s)?.id != wanted.id) continue
            val f = ActionForecast(e, s)
            for (a in f.purchases.filter { it.kind != "buy" }) {
                if (s.wallet >= price) assertTrue(s.wallet - a.cost >= price, "$percent% ${a.kind}")
                else assertTrue((price - s.wallet + a.cost) * f.power < (price - s.wallet) * (f.power + a.gain), "$percent% ${a.kind}")
            }
        }
    }

    @Test fun aResetComesFirstWhenItGivesHalfAsMuchAgain() {
        val s = game(BigInteger.ZERO).let { it.copy(backup = it.backup.copy(lifetime = 100)) }
        assertFalse(e.resetFirst(s, BigInteger.ZERO)); assertFalse(e.resetFirst(s, BigInteger.valueOf(49)))
        assertTrue(e.resetFirst(s, BigInteger.valueOf(50)))
        assertTrue(e.resetFirst(s.copy(backup = Backup()), BigInteger.ONE), "the first one is always worth it")
        assertFalse(e.resetFirst(s.copy(level = 5), BigInteger.valueOf(500)))
    }

    @Test fun theFirstSyncOpensInTheSecondWeekAndLeavesNoBeginnerBehind() {
        val day = 86_400_000L; val start = 20_000L
        val s = game(BigInteger.ZERO).copy(level = 60, backup = Backup(bestLevel = 60, resets = 5, lifetime = 400_000_000L))
            .let { it.copy(prestigeRhythm = it.prestigeRhythm.copy(paidResets = 5, cycleStartedAt = start * day)) }
        assertFalse(e.canSync(s, (start + 11) * day))
        assertTrue(e.canSync(s, (start + 12) * day))
        val full = s.copy(backup = s.backup.copy(items = mapOf(BackupItem.EnergyCap to 30)))
        assertEquals(e.energyCap(full), assertNotNull(e.sync(full, (start + 12) * day)).energy, "one old full battery comes along")
        val next = assertNotNull(e.sync(s, (start + 12) * day))
        assertEquals(0, next.backup.resets)
        assertEquals(5L, everResets(next))
        assertTrue(Profiles.progress(next, MiruPicture.Box) >= MiruPicture.Box.goal, "a picture once won stays")
    }
}
