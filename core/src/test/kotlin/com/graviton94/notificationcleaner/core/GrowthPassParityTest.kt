package com.graviton94.notificationcleaner.core

import kotlin.test.*

class GrowthPassParityTest {
    @Test fun sameBoardAndActionBeforeAndAfterDailySpeedExpires() {
        val e = Engine(RuleSet.growthV1().copy(firstRunPace = emptyList()))  // Lv 1 at swipe 120 would be paid the floor
        val shop = Shop(e)
        val start = 100 * DAY_MS
        for (seed in 1L..8L) {
            val s = e.newGame(start, seed).copy(swipes = 120, earnRate = 1000.toBigInteger())
            val states = listOf(s, shop.buyPass(s, start), shop.buySpeedPass(s, start, SpeedPass.Turbo),
                shop.buySpeedPass(s, start, SpeedPass.Ultra)).map { shop.claimPassDaily(it, start) }
            for (minute in listOf(60, 240)) {
                val at = start + minute * 60_000L
                val id = checkNotNull(e.bestTarget(s, at))
                val direct = states.map { checkNotNull(e.swipe(it, id, at)).walletPaid }
                val away = states.map { e.settleOfflineWithBonus(it, 3_600_000L, at).paid }
                val prestige = states.map { e.applyPrestigePass(it, at, 1000.toBigInteger()).toInt() }
                assertEquals(listOf(1000, 1000, 1750, 4000), prestige)
                for (p in listOf(direct, away)) {
                    assertTrue(p.first().signum() > 0 && p.zipWithNext().all { (a,b) -> b >= a }, p.toString())
                }
                assertEquals(direct[2], direct[3])
                if (minute == 60) assertEquals(direct[1], direct[2])
                else assertTrue(direct[1] < direct[2])
            }
        }
    }
}
