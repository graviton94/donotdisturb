package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShopOrderTest {
    @Test fun `an affordable app that lifts the deck is named before any other`() {
        val e = Engine(RuleSet.growthV1()); val now = 100 * DAY_MS
        var seen = 0
        for (level in listOf(8, 14, 20, 30)) for (money in listOf("5000", "900000", "90000000")) {
            val s = e.newGame(now, 7, Backup()).copy(level = level, wallet = money.toBigInteger())
            val order = e.shopOrder(s)
            fun lift(id: String) = if (s.wallet < e.appPrice(s, id)) 0 else e.asBought(s, id)?.let { e.deckOffer(it, id) }?.permille ?: 0
            val lifts = order.map { lift(it.id) }
            val good = lifts.count { it > 0 }
            assertTrue(lifts.take(good).all { it > 0 }, "Lv $level, $money P: $lifts")
            assertEquals(lifts.take(good).sortedDescending(), lifts.take(good))
            assertEquals(order.size, order.toSet().size)
            seen += good
        }
        assertTrue(seen > 0)
    }
}
