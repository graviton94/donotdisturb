package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*

class AppMedalsTest {
    private val engine = Engine(RuleSet.growthV1())
    private val shop = Shop(engine)
    private val fresh = engine.newGame(0, 3)
    private val app = fresh.active.first()

    private fun burst(s: GameState, times: Int): SwipeOutcome {
        val row = Row(1, RowKind.App, app)
        return engine.swipe(fresh, fresh.rows.first().id, 1)!!.copy(state = s, beats = List(times) { Beat.Burst(row, 1, BigInteger.ONE, app) })
    }

    @Test fun medalsComeAtTheirCountsAndPayOnce() {
        val before = fresh.withAccount { it.copy(appBursts = mapOf(app to 48)) }
        val (one, none) = AppMedals.record(before, burst(before, 1), shop)
        assertTrue(none.isEmpty()); assertEquals(49, one.account.appBursts[app])
        val (two, bronze) = AppMedals.record(one, burst(one, 2), shop)
        assertEquals(listOf(1), bronze.map { it.tier })
        assertEquals(before.account.pieces + 1, two.account.pieces)
        val (three, again) = AppMedals.record(two, burst(two, 1), shop)
        assertTrue(again.isEmpty()); assertEquals(two.account.pieces, three.account.pieces)
        val near = fresh.withAccount { it.copy(appBursts = mapOf(app to 999)) }
        val gold = AppMedals.record(near, burst(near, 1), shop).first
        assertEquals(near.account.credits + 10, gold.account.credits)
        assertEquals(gold, SaveCodec.decode(SaveCodec.encode(gold)))
    }

    @Test fun afterTheLastMedalStarsNeverEnd() {
        assertEquals(listOf(0, 1, 2, 3, 4, 4, 5, 14), listOf(49L, 50L, 300L, 1_000L, 3_000L, 5_999L, 6_000L, 33_000L).map(AppMedals::tier))
        (1..30).forEach { assertEquals(it, AppMedals.tier(AppMedals.goal(it))); assertEquals(it - 1, AppMedals.tier(AppMedals.goal(it) - 1)) }
        assertEquals(CollectionReward(pieces = 1), AppMedals.prize(5))
        assertEquals(5, AppMedals.total(fresh.withAccount { it.copy(appBursts = mapOf(app to 6_000L, "gone" to 9_000L)) }))
    }

    @Test fun aBorrowedBoardCountsNothing() {
        val lent = fresh.copy(challengeBoard = true)
        assertSame(lent, AppMedals.record(lent, burst(lent, 4), shop).first)
    }

    @Test fun ultraGivesItsLookForGoodAndTheOthersDoNot() {
        val turbo = shop.buySpeedPass(fresh, 0, SpeedPass.Turbo)
        assertFalse(Profiles.ownsFrame(turbo, Profiles.ULTRA_FRAME)); assertTrue(Cosmetics.offer(turbo, 0).none { it.item.id == Cosmetics.ULTRA_BURST })
        val ultra = shop.buySpeedPass(fresh, 0, SpeedPass.Ultra)
        val late = 40 * DAY_MS
        assertEquals("ultra", Profiles.wear(ultra, null, "ultra")!!.account.profile.frame)
        assertTrue(Cosmetics.offer(ultra, late).single { it.item.id == Cosmetics.ULTRA_BURST }.item.cost == 0)
        assertNotNull(Cosmetics.equip(ultra, Cosmetics.ULTRA_BURST))
        assertNull(Cosmetics.buy(fresh, Cosmetics.ULTRA_BURST, 0), "never for pieces")
        assertEquals(0, Profiles.progress(ultra, MiruPicture.Trophy), "a bought frame is not a ranking")
        val (play, _) = shop.reconcilePlayPass(fresh, "Ultra", "play:x", late, 0, manageLegacy = false, renews = true)
        assertTrue(play.account.passRenews && Profiles.ownsFrame(play, "ultra"))
        val (over, _) = shop.reconcilePlayPass(play, null, null, 0, late, manageLegacy = false)
        assertTrue(!over.account.passRenews && Profiles.ownsFrame(over, "ultra"))
    }
}
