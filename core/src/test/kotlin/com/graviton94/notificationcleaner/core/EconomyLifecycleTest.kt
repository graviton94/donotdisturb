package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EconomyLifecycleTest {
    @Test
    fun attendanceFundsThreeStarsAcrossBothPrestigesAndReload() {
        val rules = RuleSet.live()
        val engine = Engine(rules)
        val shop = Shop(engine)
        val day = 86_400_000L
        var s = engine.newGame(1, 1)
        repeat(30) { s = shop.claimAttendance(s, day * it + 1) }
        assertEquals(1_520L, s.account.credits)
        assertEquals(3, s.account.starVouchers)
        repeat(2) { s = assertNotNull(shop.useStarVoucher(s, "alarm")) }
        assertNull(shop.useStarVoucher(s, "alarm"))
        assertEquals(255L, shop.premiumPrice(s, "alarm"))
        s = assertNotNull(shop.upgradePremium(s, "alarm"))
        fun checkAccount() {
            assertEquals(3, s.account.stars("alarm"))
            assertEquals(1, s.account.starVouchers)
            assertEquals(1_265L, s.account.credits)
            assertEquals(1_520L, s.account.creditsFree)
            assertEquals(0L, s.account.creditsBought)
            assertEquals(255L, s.account.creditsSpent)
        }
        checkAccount()
        // Supply comparable end-of-run records. All balances, transactions and reset gates use the live engine.
        repeat(rules.syncMinResets) { i ->
            val wall = rules.v3FirstSyncLevel + i
            val earned = rules.levelP(wall)
            s = s.copy(level = wall, wallet = earned, runEarned = earned,
                prestigeRhythm = s.prestigeRhythm.copy(activeMs = 7_200_000, resetReady = true))
            s = assertNotNull(engine.factoryReset(s, day * (30 + i)))
            checkAccount()
        }
        assertTrue(s.backup.filesExact.signum() > 0)
        s = assertNotNull(engine.sync(s, day * 34))
        assertEquals(0, s.backup.resets)
        assertEquals(0, s.backup.filesExact.signum())
        assertTrue(s.backup.cloud.gbExact.signum() > 0)
        s = SaveCodec.decode(SaveCodec.encode(s))
        checkAccount()
    }
}
