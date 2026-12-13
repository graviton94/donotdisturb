package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*
import com.graviton94.notificationcleaner.core.SpendAdvice.Pick
import com.graviton94.notificationcleaner.core.SpendAdvice.Source

class SpendAdviceTest {
    private val now = DAY_MS * 20
    private val rules = RuleSet.live().copy(commerceTrial=true,starMode=StarMode.PathTen,runSpamTreatment=SpamTreatment.Combo)
    private val e = Engine(rules)
    private val advice = SpendAdvice(e)
    private val s = Shop(e).credit(e.newGame(now,8,Backup(resets=2)).copy(swipes=50,level=20,wallet=BigInteger.ZERO),100)
    private val target = e.openShopApps(s).first().id
    private val recent = List(10) { it<2 }
    private fun offer(state: GameState, reserve: Long = 0, ads: Boolean = false) =
        advice.choose(state,now,recent,target,ads,BigInteger.ONE,reserve)

    @Test fun chooseByCurrentObstacleAndPreserveSavings() {
        val before = SaveCodec.encode(s)
        assertEquals(Pick.Rescue,offer(s).pick)
        assertEquals(Pick.Hold,offer(s,91).pick)
        val filtered = s.copy(backup=s.backup.copy(items=mapOf(BackupItem.SpamFilter to 10)))
        assertEquals(Pick.Boost,offer(filtered).pick)
        assertEquals(Source.Ad,offer(filtered,ads=true).source)
        assertEquals(Pick.Hold,offer(filtered,61).pick)
        assertEquals(Pick.Hold,advice.choose(filtered,now,recent,target,false,e.appPrice(filtered,target)).pick)
        assertEquals(Pick.Hold,offer(filtered.copy(wallet=e.appPrice(filtered,target))).pick)
        assertEquals(before,SaveCodec.encode(s))
    }

    @Test fun preferFreeActionsAtDepletion() {
        val empty=s.copy(energy=0,nextChargeAt=now+50000)
        assertEquals(Pick.Battery,offer(empty).pick)
        assertEquals(Source.Data,offer(empty).source)
        assertEquals(Source.Ad,offer(empty,ads=true).source)
        val pass=empty.withAccount { it.copy(passUntil=now+1000) }
        assertEquals(Source.Included,offer(pass).source)
        assertEquals(Source.Ticket,offer(pass.withAccount { it.copy(tickets=mapOf(CreditItem.Battery to 1)) }).source)
        assertEquals(Pick.Hold,offer(empty.copy(feverGaugeBp=10000)).pick)
        assertEquals(Pick.Hold,offer(empty.copy(freeSwipes=1)).pick)
        assertEquals(Pick.Hold,offer(empty.copy(nextChargeAt=now)).pick)
    }

    @Test fun disabledOutsideTrialAndChallenge() {
        assertEquals(Pick.Hold,offer(s.copy(challengeBoard=true)).pick)
        val live=SpendAdvice(Engine(RuleSet.live()))
        assertEquals(Pick.Hold,live.choose(s,now,recent,target,false,BigInteger.ONE).pick)
        assertTrue(live.resetOptions(s,now).isEmpty())
        assertTrue(advice.resetOptions(s.copy(challengeBoard=true),now).isEmpty())
        assertEquals(Pick.Hold,advice.choose(s,now,recent.take(9),target,false,BigInteger.ONE).pick)
    }
}
