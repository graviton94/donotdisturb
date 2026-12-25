package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Two saves, one kept: what was paid for in the other one follows, once, and only inside the same account. */
class ReceiptsTest {
    private val now = 1_800_014_400_000L
    private val engine = Engine(RuleSet.growthV1())
    private fun phone(seed: Long) = WebSession(state = engine.newGame(now, seed), now = now)
    private val pack = CommerceOffers().packs.first().id

    @Test fun purchasesFollowTheChosenSaveOnce() {
        val old = phone(1); val kept = phone(2)
        assertTrue(old.grantPurchase(pack, "play:a", now).granted)
        assertTrue(old.grantPurchase("starter_pack", "play:b", now).granted)
        val gave = old.saveState().account.creditsBought
        assertEquals(2, kept.carryPurchases(old.saveState(), "me", now))
        val a = kept.saveState().account
        assertEquals(gave, a.creditsBought); assertEquals(old.saveState().account.starVouchers, a.starVouchers)
        assertEquals(old.saveState().account.tickets, a.tickets); assertEquals(old.saveState().account.firstBuys, a.firstBuys)
        assertEquals(0, kept.carryPurchases(old.saveState(), "me", now))
        val again = kept.grantPurchase(pack, "play:a", now)
        assertFalse(again.granted); assertTrue(again.settled)
        assertEquals(gave, kept.saveState().account.creditsBought)
        assertEquals(kept.saveState(), SaveCodec.decode(SaveCodec.encode(kept.saveState())))
    }

    @Test fun anotherAccountCannotTakeThem() {
        val mine = phone(3); mine.grantPurchase(pack, "play:c", now); mine.ownPurchases("me")
        assertEquals(0, phone(4).carryPurchases(mine.saveState(), "friend", now))
        assertEquals(1, phone(5).carryPurchases(mine.saveState(), "me", now))
        mine.grantPurchase(pack, "play:d", now)   // bought after signing out: still free to go along
        assertEquals(1, phone(6).carryPurchases(mine.saveState(), "friend", now))
        mine.ownPurchases("me"); mine.releaseWeeklyAccount("me")   // that account was deleted
        assertEquals(2, phone(7).carryPurchases(mine.saveState(), "friend", now))
    }

    @Test fun theUltraLookGoesAlong() {
        val old = phone(8); old.buyPass("Ultra", "fake-1", now)
        val kept = phone(9)
        assertEquals(1, kept.carryPurchases(old.saveState(), "me", now))
        assertTrue(Profiles.ownsFrame(kept.saveState(), Profiles.ULTRA_FRAME)); assertTrue(Cosmetics.ULTRA_BURST in kept.saveState().account.ownedCosmetics)
        assertEquals(0L, kept.saveState().account.passUntil)
    }

    @Test fun aRefundTakesBackWhatThePurchaseGaveOnce() {
        val s = phone(10); val before = s.saveState().account
        s.grantPurchase(pack, "play-order:a", now); s.grantPurchase("starter_pack", "play-order:b", now); s.grantPurchase("rookie_pass", "play-order:c", now)
        assertTrue(s.refundable)
        assertEquals(0, s.refundPurchases(listOf("play-order:someone else")))
        assertEquals(3, s.refundPurchases(listOf("play-order:a", "play-order:b", "play-order:c", "play-order:a")))
        val a = s.saveState().account
        assertEquals(before.credits, a.credits); assertEquals(0L, a.creditsBought); assertEquals(before.starVouchers, a.starVouchers)
        assertTrue(a.tickets.values.all { it == 0 }); assertFalse(s.refundable)
        assertEquals(0, s.refundPurchases(listOf("play-order:a")))
        assertTrue(s.grantPurchase(pack, "play-order:a", now).let { !it.granted && it.settled })
        assertTrue("\"rookieCanClaim\":false" in s.bm(now)); assertTrue("\"rookieBought\":true" in s.bm(now))
    }

    @Test fun spentDataGoesBelowZeroAndTheShopWaits() {
        val s = phone(11); s.grantPurchase(pack, "play-order:d", now)
        val rich = s.saveState().account.credits
        val poor = WebSession(state = s.saveState().withAccount { it.copy(credits = 0) }, now = now)
        assertEquals(1, poor.refundPurchases(listOf("play-order:d")))
        assertTrue(poor.saveState().account.credits < 0 && poor.saveState().account.credits >= -rich)
        assertEquals(poor.saveState(), SaveCodec.decode(SaveCodec.encode(poor.saveState())))
        val panel = poor.bm(now); poor.panel(now)   // every screen still opens
        assertTrue("\"data\":-" in panel); poor.hint(now); poor.snapshot(now)
        assertFalse("\"ok\":true" in poor.buyItem(CreditItem.entries.first().name, now))
    }
}
