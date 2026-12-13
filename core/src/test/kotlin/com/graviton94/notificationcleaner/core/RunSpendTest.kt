package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.*
import com.graviton94.notificationcleaner.core.RunSpend.Action

class RunSpendTest {
    private val now = 60 * DAY_MS
    private val r = RuleSet.live().copy(commerceTrial=true, starMode=StarMode.PathTen,
        fallMatchPermille=0, lateFallMatchBonusPermille=0)
    private val e = Engine(r)
    private val offers = RunSpend(e)
    private val start = e.newGame(now,18,Backup(resets=5,cloud=Cloud(syncs=2))).let { s ->
        val ids = listOf("memo","alarm","weather","dance")
        val rows = listOf("alarm","memo","weather","memo","spam","alarm").mapIndexed { i,id ->
            if (id=="spam") Row(i+1L,RowKind.Spam) else Row(i+1L,RowKind.App,id,count=1,threshold=r.threshold)
        }
        Shop(e).credit(s.copy(active=ids,appLevels=ids.associateWith { 5 },rows=rows,
            nextId=7,level=90,runEarned=r.levelP(90),swipes=20),200)
    }

    @Test fun shieldChargesOnlyOnARescuedBurstAndDoesNotCarry() {
        val ordinary = e.swipe(start,3,now)!!
        val paid = assertNotNull(offers.trySwipe(start,3,now,Action.Rescue))
        assertTrue(paid.state.wallet > ordinary.state.wallet)
        assertTrue(paid.beats.count { it is Beat.Burst } > ordinary.beats.count { it is Beat.Burst })
        assertTrue(Beat.SpamBlocked(5) in paid.beats)
        assertEquals(190L,paid.state.account.credits)
        val saved = SaveCodec.decode(SaveCodec.encode(paid.state))
        assertEquals(10L,saved.account.creditsSpent)
        assertTrue(BoardTools.shieldActive(r,saved,now+179999))
        assertFalse(BoardTools.shieldActive(r,saved,now+180000))
        assertFalse(BoardTools.shieldActive(RuleSet.live(),saved,now))
        assertNull(offers.trySwipe(saved,3,now,Action.Rescue))
        assertEquals(0L,e.factoryReset(saved,now)!!.runShieldUntil)
        assertNull(offers.trySwipe(start,5,now,Action.Rescue))
        assertNull(offers.trySwipe(start.copy(dndUntil=now+10),3,now,Action.Rescue))
    }

    @Test fun surgeEndsWithFeverAndCannotStack() {
        assertNull(offers.trySwipe(start,3,now,Action.Surge))
        val hot = e.startFever(start.copy(feverGaugeBp=10000),now)
        val paid = assertNotNull(offers.trySwipe(hot,3,now,Action.Surge))
        assertTrue(paid.walletPaid > e.swipe(hot,3,now)!!.walletPaid)
        assertEquals(195L,paid.state.account.credits)
        assertEquals(hot.energy,paid.state.energy)
        assertNull(offers.trySwipe(hot,3,hot.feverUntil,Action.Surge))
        val saved = SaveCodec.decode(SaveCodec.encode(paid.state))
        assertNull(offers.trySwipe(saved,saved.rows.first().id,now,Action.Surge))
        assertNull(offers.trySwipe(saved,saved.rows.first().id,now,Action.Boost))
        assertFalse(e.startFever(saved.copy(feverGaugeBp=10000),hot.feverUntil).feverSurge)
        assertNull(offers.trySwipe(hot.withAccount { it.copy(boostUntil=now+1000) },3,now,Action.Surge))
    }

    @Test fun rejectUnfundedInvalidOrCappedSwipes() {
        val hot = e.startFever(start.copy(feverGaugeBp=10000),now)
        for (a in Action.entries) {
            assertNull(offers.trySwipe(hot.withAccount { it.copy(credits=0) },3,now,a))
            assertNull(offers.trySwipe(hot.copy(challengeBoard=true),3,now,a))
            assertNull(offers.trySwipe(hot,9000,now,a))
            assertNull(RunSpend(Engine(RuleSet.live())).trySwipe(hot,3,now,a))
        }
        val capped = hot.copy(runEarned=r.levelP(150))
        assertNull(offers.trySwipe(capped,3,now,Action.Surge))
        assertNull(offers.trySwipe(capped,3,now,Action.Boost))
    }

    @Test fun boostUsesShopLimitAndHonorsFreeAlternative() {
        val free = start.withAccount { it.copy(tickets=mapOf(CreditItem.Boost to 1)) }
        assertNull(offers.trySwipe(free,3,now,Action.Boost))
        val paid = assertNotNull(offers.trySwipe(start,3,now,Action.Boost))
        assertEquals(40L,paid.state.account.creditsSpent)
        assertEquals(1,paid.state.account.shopUses[CreditItem.Boost])
        assertNull(offers.trySwipe(paid.state,paid.state.rows.first().id,now,Action.Boost))
    }

    @Test fun warpOnlyWhenItBuysTheExactTarget() {
        val app = e.openShopApps(start).minBy { e.appPrice(start,it.id) }.id
        val price = e.appPrice(start,app)
        val s = start.copy(wallet=BigInteger.ZERO,earnRate=price)
        assertNull(offers.warpToApp(s.copy(earnRate=BigInteger.ZERO),app,now))
        assertNull(offers.warpToApp(s.copy(wallet=price),app,now))
        assertNull(offers.warpToApp(s,"unknown",now))
        val bought = assertNotNull(offers.warpToApp(s,app,now))
        assertEquals(80L,bought.account.creditsSpent)
        assertEquals(Shop(e).warpQuote(s).paid-price,bought.wallet)
        assertTrue(app in bought.appLevels)
        assertNull(offers.warpToApp(bought,app,now))
    }

    @Test fun boostFilesOnlyOnRealReset() {
        assertNull(offers.resetWithBoost(start.copy(level=1),now))
        val free = start.withAccount { it.copy(tickets=mapOf(CreditItem.BackupBoost to 1)) }
        assertNull(offers.resetWithBoost(free,now))
        val reset = assertNotNull(offers.resetWithBoost(start,now))
        assertTrue(reset.backup.filesExact > e.factoryReset(start,now)!!.backup.filesExact)
        assertEquals(150L,reset.account.creditsSpent)
        assertFalse(reset.account.backupBoost)
        assertNull(offers.resetWithBoost(reset,now))
    }

    @Test fun generatedSpamIsRemovedOnceAndOnlyRealBurstsEarnCombo() {
        val forced = r.copy(fallSpamFrom=1,fallSpamStepPermille=1000,fallSpamMaxPermille=1000,
            fallMatchPermille=1000,fallBurstLimit=6,fallWorkLimit=40)
        val s = start.copy(backup=start.backup.copy(items=emptyMap()),rows=start.rows.filter { it.kind!=RowKind.Spam },
            runShieldUntil=now+180000)
        fun play(mode: SpamTreatment) = Engine(forced.copy(runSpamTreatment=mode)).swipe(s,3,now)!!
        val clear = play(SpamTreatment.Clear)
        val combo = play(SpamTreatment.Combo)
        for (o in listOf(clear,combo)) {
            val ids = o.beats.filterIsInstance<Beat.Spawn>().map { it.row }.filter { it.kind==RowKind.Spam }.map { it.id }
            val removed = o.beats.filterIsInstance<Beat.SpamBlocked>().map { it.rowId }
            assertTrue(ids.size>=2)
            assertTrue(removed.containsAll(ids))
            assertEquals(removed.distinct(),removed)
            assertTrue(o.state.rows.none { it.kind==RowKind.Spam })
            assertEquals(1,o.beats.count { it is Beat.Swiped })
            assertEquals(s.swipes+1,o.state.swipes)
            assertEquals(s.energy-1,o.state.energy)
            assertTrue(o.beats.filterIsInstance<Beat.ChainEnd>().single().steps<=forced.fallWorkLimit)
        }
        assertEquals(clear.state.feverGaugeBp,combo.state.feverGaugeBp)
        assertEquals(clear.beats.count { it is Beat.Burst },combo.beats.count { it is Beat.Burst })
        assertEquals(clear.chain+1,combo.chain)
        assertEquals(1,combo.beats.filterIsInstance<Beat.Burst>().first().chain)
        assertTrue(combo.walletPaid>clear.walletPaid)
    }

    @Test fun finalSpamSpawnIsClearedWithoutMintingRewardsOrAnotherMove() {
        val config = r.copy(spamEverySwipes=1,runSpamTreatment=SpamTreatment.Combo)
        val engine = Engine(config)
        val s = start.copy(rows=start.rows.filter { it.kind!=RowKind.Spam },swipes=24)
        val plain = engine.swipe(s,1,now)!!
        val active = s.copy(runShieldUntil=now+1)
        val o = engine.swipe(active,1,now)!!
        assertTrue(o.beats.any { it is Beat.Spawned && it.row.kind==RowKind.Spam })
        assertEquals(1,o.beats.count { it is Beat.SpamBlocked })
        assertEquals(0,o.chain)
        assertEquals(plain.state.feverGaugeBp,o.state.feverGaugeBp)
        assertEquals(plain.walletPaid,o.walletPaid)
        assertEquals(plain.state.energy,o.state.energy)
        assertEquals(plain.beats,engine.swipe(active,1,now+1)!!.beats)
        assertFalse(BoardTools.autoClear(config,active.copy(challengeBoard=true),now))
        assertFalse(BoardTools.autoClear(config.copy(commerceTrial=false),active,now))
    }

    @Test fun automaticSeamCostsOneActionAndResumesAfterSave() {
        for (mode in listOf(SpamTreatment.Clear,SpamTreatment.Combo)) {
            val engine = Engine(r.copy(runSpamTreatment=mode,fallBurstLimit=2))
            val o = assertNotNull(RunSpend(engine).trySwipe(start,3,now,Action.Rescue))
            assertTrue(Beat.SpamBlocked(5) in o.beats)
            assertEquals(190L,o.state.account.credits)
            assertEquals(start.energy-1,o.state.energy)
            assertEquals(2,o.beats.count { it is Beat.Burst })
            assertEquals(if (mode==SpamTreatment.Combo) 3 else 2,o.chain)
            val restored = SaveCodec.decode(SaveCodec.encode(o.state))
            assertTrue(BoardTools.autoClear(engine.rules,restored,now+179999))
            assertFalse(BoardTools.autoClear(engine.rules,restored,now+180000))
        }
    }
}
