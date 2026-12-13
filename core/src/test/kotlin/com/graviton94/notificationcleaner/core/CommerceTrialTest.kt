package com.graviton94.notificationcleaner.core

import kotlin.test.*

class CommerceTrialTest {
    private val offers = CommerceTrial.offers

    @Test fun firstPackOnceAcrossTheCatalog() {
        for (pack in offers.filter { it.family=="pack" }) {
            val initial = TrialLedger().buy("starter")!!.buy("basic")!!
            val after = initial.buy(pack.id)!!
            assertEquals(pack.data*2L,after.data-initial.data)
            assertEquals(100L,after.buy("top100")!!.data-after.data)
        }
    }

    @Test fun levelsPersistAndCannotSellTwice() {
        for (offer in offers.filter { it.family=="level" }) {
            val start = TrialLedger()
            assertNull(start.advance(1,offer.minLevel-1).buy(offer.id))
            val paid = start.advance(2,offer.minLevel).advance(3,1).buy(offer.id)!!
            assertNull(paid.buy(offer.id))
            assertEquals(offer.total().units.toLong(),paid.units)
        }
        assertNull(TrialLedger().buy("starter")!!.buy("starter"))
    }

    @Test fun attendanceAllowsMissedDaysAndStopsAtTwenty() {
        var s = TrialLedger().buy("checkin")!!
        repeat(20) { i ->
            s = s.advance(i+i/2).claim("checkin")!!
            assertNull(s.claim("checkin"))
            assertNull(s.buy("checkin"))
        }
        assertEquals(300L,s.data)
        assertEquals(24L,s.units)
        assertNull(s.advance(29).claim("checkin"))
        assertNull(s.advance(30).claim("checkin"))
        assertNotNull(s.advance(30).buy("checkin")!!.claim("checkin"))
    }

    @Test fun singlePassLaneWithoutDoubleClaimOrSeasonPower() {
        assertEquals(CommerceTrial.base.copy(id="season",won=9900,skin=true),CommerceTrial.season)
        for (plan in offers.filter { it.family=="pass" }) {
            var s = TrialLedger().buy(plan.id)!!
            repeat(30) {
                s = s.advance(it).claim(plan.id)!!
                assertNull(s.claim(plan.id))
                assertNull(s.buy("basic"))
            }
            assertNull(s.advance(30).claim(plan.id))
            assertEquals(plan.total().units.toLong(),s.units)
            assertEquals(plan.total().data.toLong(),s.data)
            assertEquals(plan.total().banks.toLong(),s.banks)
            assertNotNull(s.advance(30).buy("ultra"))
        }
    }

    @Test fun compareSameSwipeAtSameTimestamp() {
        val r = RuleSet.live().copy(starMode=StarMode.PathTen,commerceTrial=true)
        val e = Engine(r)
        val now = 1700000000000L
        val start = e.newGame(now,1).copy(level=60,runEarned=r.levelP(60),swipes=30)
        val target = e.bestTarget(start,now)!!
        val base = e.swipe(start,target,now)!!.earned
        assertTrue(base.signum()>0)
        for (p in offers.filter { it.family=="pass" }) {
            val s = start.withAccount { it.copy(passUntil=now+1000,speedPassUntil=now+1000,speedPass=p.speed) }
            assertEquals(0L,CommerceTrial.directBonus(s.copy(challengeBoard=true),now))
            assertEquals(0L,CommerceTrial.directBonus(s,now+1000))
            assertEquals(base * (1000+p.directBonus).toBigInteger()/1000.toBigInteger(),e.swipe(s,target,now)!!.earned)
            val hot = s.withAccount { it.copy(overclockUntil=now+1000) }
            assertTrue(e.swipe(hot,target,now)!!.earned > e.swipe(s,target,now)!!.earned)
        }
        assertFalse(RuleSet.live().commerceTrial)
    }

    @Test fun catalogUsesDistinctIdsAndIncreasingPackYield() {
        assertEquals(offers.size,offers.distinctBy { it.id }.size)
        assertTrue(offers.all { it.won > 0 && it.units >= 0 && it.banks >= 0 })
        val packs = offers.filter { it.family=="pack" }
        assertTrue(packs.zipWithNext().all { (a,b) -> a.won*b.data.toLong() > b.won*a.data.toLong() })
        assertNull(TrialLedger().buy("unknown"))
    }

    @Test fun ordinaryTopUpsTrailRestrictedBundlesWithoutDoubleCounting() {
        val r = RuleSet.live().copy(starMode=StarMode.PathTen)
        val unit = CommerceOffers().voucherValue(r)
        assertEquals(28L,unit)
        val packs = offers.filter { it.family=="pack" }
        val largest = packs.last()
        for (offer in offers.filter { it.family!="pack" }) {
            val full = offer.total()
            assertTrue(full.equivalent(unit)*largest.won > largest.data.toLong()*offer.won)
            assertTrue(full.data.toLong()*largest.won < largest.data.toLong()*offer.won)
            assertEquals(full,offer.total(first=true))
        }
    }

    @Test fun interruptedAttendanceHasNoCatchUpOrAutomaticRenewal() {
        val s = TrialLedger().buy("checkin")!!.claim("checkin")!!
        val end = s.advance(29).claim("checkin")!!
        assertEquals(120L,end.data)
        assertEquals(6L,end.units)
        assertEquals(4900L,end.won)
        assertNull(end.advance(30).claim("checkin"))
        assertFailsWith<IllegalArgumentException> { end.advance(28) }
    }
}
