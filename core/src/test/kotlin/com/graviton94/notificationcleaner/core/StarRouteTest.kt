package com.graviton94.notificationcleaner.core

import com.graviton94.notificationcleaner.core.StarRoute.Gate
import kotlin.test.*

class StarRouteTest {
    private val engine=Engine(RuleSet.live().copy(starMode=StarMode.PathTen,commerceTrial=true))
    private val planner=StarRoute(engine)
    private val set=StarEvolution.chain
    private val s=engine.newGame(DAY_MS,5)

    @Test fun oneMissingTicketDoesNotRequireBuyingTheLastStep() {
        val rich=s.withAccount { it.copy(starVouchers=265,credits=8720) }
        val snapshot=SaveCodec.encode(rich)
        val q=planner.quote(rich,set,2)!!
        assertEquals(266,q.steps.sumOf { it.units })
        assertEquals(8720L,q.steps.sumOf { it.data })
        assertEquals(100L,q.keepData.data)
        assertEquals(263,q.keepData.units)
        assertEquals("game_match",q.keepData.dataSteps.single().id)
        assertEquals(1,q.keepData.dataSteps.single().star)
        assertEquals(0,assertNotNull(q.keepTickets).units)
        assertEquals(8720L,assertNotNull(q.keepTickets).data)
        assertTrue(q.members.all { it.gate==Gate.Acquire })
        assertEquals(snapshot,SaveCodec.encode(rich))
    }

    @Test fun quoteOnlyFutureStepsRespectingInheritedRanks() {
        val owned=s.copy(appLevels=s.appLevels+set.members.associateWith { 1 }).withAccount {
            it.copy(premium=mapOf("game_match" to 3,"mail" to 2),starVouchers=27)
        }
        val q=planner.quote(owned,set,1)!!
        assertEquals(listOf(Gate.Equip,Gate.PlayerLevel),q.members.map { it.gate })
        assertEquals(35,q.members.last().nextRank)
        assertEquals(1,q.steps.size)
        assertEquals(0L,q.keepData.data)
        val rank=owned.copy(level=30)
        assertEquals(Gate.AppRank,planner.quote(rank,set,1)!!.members.last().gate)
        val peak=owned.withAccount { it.copy(rankRecords=mapOf("mail" to 35)) }
        assertEquals(Gate.Ready,planner.quote(peak,set,1)!!.members.last().gate)
        assertNotNull(Shop(engine).useStarVoucher(peak,"mail"))
    }

    @Test fun noTrialOrInvalidRequests() {
        assertNull(planner.quote(s.copy(challengeBoard=true),set,1))
        assertNull(planner.quote(s,set,0))
        assertNull(StarRoute(Engine(RuleSet.live())).quote(s,set,1))
    }

    @Test fun replayEachPlanWithActualShopAndCheckExactBalances() {
        val shop=Shop(engine)
        for (target in StarEvolution.sets) for (tier in 1..2) {
            assertNull(planner.quote(s,target,tier)!!.keepTickets)
            for (budget in listOf(0,1,10,40,72,130,265,999)) {
                val ready=s.copy(level=100,active=target.members,appLevels=target.members.associateWith { 80 })
                    .withAccount { it.copy(starVouchers=budget,credits=3000) }
                val q=planner.quote(ready,target,tier)!!
                for (route in listOfNotNull(q.keepData,q.keepTickets)) {
                    assertEquals((q.keepData.data-3000L).coerceAtLeast(0L),q.shortfall)
                    val funded=shop.credit(ready,q.shortfall)
                    val paid=q.steps.fold(funded) { state,step ->
                        assertNotNull(if (step in route.dataSteps) shop.upgradePremium(state,step.id)
                            else shop.useStarVoucher(state,step.id))
                    }
                    assertEquals(tier,target.tier(paid))
                    assertEquals(budget-route.units,paid.account.starVouchers)
                    assertEquals(3000L+q.shortfall-route.data,paid.account.credits)
                    assertTrue(planner.quote(paid,target,tier)!!.steps.isEmpty())
                }
            }
        }
    }
}
