package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.*
import kotlin.test.*

class GrowthPathTest {
    private val now = 1_700_000_000_000L
    private val rules = RuleSet.live().copy(starMode = StarMode.Path)
    private val e = Engine(rules)
    private val shop = Shop(e)
    private val start = e.newGame(now, 3).copy(wallet = BigInteger.TEN.pow(50))
    private fun json(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun rankGateCoversAllBulkPathsAndQuotes() {
        val cap = e.rankCap(start)
        assertEquals(13,cap)
        val almost = start.copy(appLevels = start.appLevels.mapValues { cap - 1 })
        val one = e.upgrade(almost,"alarm")
        assertEquals(one,e.upgradeMax(almost,"alarm").first)
        assertEquals(almost.wallet - one.wallet,e.upgradeCost(almost,"alarm",10))
        assertSame(one,e.upgrade(one,"alarm"))
        val (all,n) = e.upgradeAll(almost)
        assertEquals(almost.appLevels.size,n)
        assertTrue(all.appLevels.values.all { it == cap })
        assertEquals(0,e.upgradeAll(all).second)
        assertEquals(BigInteger.ZERO,e.upgradeCost(all,"alarm",10))
        assertEquals(3,e.upgradeMax(all.copy(level = 2),"alarm").second)
        val session = WebSession(e,all,now)
        assertEquals(13,json(session.snapshot(now)).getValue("appRankCap").jsonPrimitive.int)
        assertFalse(json(session.panel(now)).getValue("upgradeAll").jsonObject.getValue("canBuy").jsonPrimitive.boolean)
    }

    @Test fun continuationCapAndAboveCapImportsAreSafe() {
        val s = start.copy(level = 200, wallet = BigInteger.TEN.pow(1500))
        val high = s.copy(appLevels = mapOf("alarm" to e.rankCap(s)-2))
        val (buy,n) = e.upgradeMax(high,"alarm")
        assertEquals(2,n)
        assertEquals(e.upgradeCost(high,"alarm",10),high.wallet - buy.wallet)
        assertEquals(0,e.upgradeMax(buy.copy(level = 1),"alarm").second)
        assertEquals(0,e.upgradeAll(buy.copy(level = 1)).second)
    }

    @Test fun freeRanksRespectCapAndDoNotWasteAnAd() {
        val cap = e.rankCap(start)
        val full = start.copy(appLevels = start.appLevels.mapValues { cap })
        assertEquals(0,shop.adsLeft(full, AdSlot.FreeUpgrade,now))
        assertNull(shop.watchAd(full,AdSlot.FreeUpgrade,now))
        val almost = full.copy(appLevels = full.appLevels + ("memo" to cap-1))
        assertEquals(full.appLevels,shop.watchAd(almost,AdSlot.FreeUpgrade,now)!!.appLevels)
        for (card in listOf(EventCard.Update,EventCard.Firmware)) {
            val board = almost.copy(rows = listOf(Row(99,RowKind.Event,event = card)))
            assertEquals(full.appLevels,e.swipe(board,99,now)!!.state.appLevels)
        }
    }

    @Test fun tenUnitsCanGoWideOrTall() {
        val apps = Catalog.forRules(rules)
        val a = apps.filter { it.tier == 1 }.take(5)
        val b = apps.first { it.tier == 10 }
        val s = start.copy(appLevels = (a+b).associate { it.id to 10 }).withAccount { it.copy(starVouchers=10) }
        val tall = shop.useStarVoucher(s,b.id)!!
        val wide = a.fold(s) { x, app -> shop.useStarVoucher(x,app.id)!! }
        assertEquals(1,tall.account.premium.size)
        assertEquals(5,wide.account.premium.size)
        for (x in listOf(tall,wide)) {
            assertEquals(0,x.account.starVouchers)
            assertEquals(s.account.credits,x.account.credits)
            assertNull(shop.useStarVoucher(x,"alarm"))
        }
    }

    @Test fun allPricesAndGatesAgreeAcrossPaymentMethods() {
        for (app in Catalog.forRules(rules)) for (n in 1..5) {
            val rank = GrowthPath.required(n)
            val cost = GrowthPath.units(app.tier,n)
            val s = shop.credit(start.copy(appLevels = mapOf(app.id to rank)),10000)
                .withAccount { it.copy(premium = mapOf(app.id to n-1),starVouchers=cost) }
            val locked = s.copy(appLevels = mapOf(app.id to rank-1))
            assertNull(shop.upgradePremium(locked,app.id))
            assertNull(shop.useStarVoucher(locked,app.id))
            assertNull(shop.useStarVoucher(s.withAccount { it.copy(starVouchers=cost-1) },app.id))
            val next = shop.useStarVoucher(s,app.id)!!
            assertEquals(0,next.account.starVouchers)
            assertEquals(n,next.account.stars(app.id))
            assertEquals(n,shop.upgradePremium(s,app.id)!!.account.stars(app.id))
            assertNull(shop.useStarVoucher(s.copy(challengeBoard = true),app.id))
        }
    }

    @Test fun targetStarMakesRetriedRequestsHarmless() {
        val s = start.copy(appLevels = start.appLevels.mapValues { 20 }).withAccount { it.copy(starVouchers=20) }
        val w = WebSession(e,s,now)
        val offer = json(w.bm(now)).getValue("premium").jsonArray.first().jsonObject.getValue("rankPath").jsonObject
        assertEquals(2,offer.getValue("voucherCost").jsonPrimitive.int)
        fun use(target: Int?) = json(w.premium("alarm",true,now,target)).getValue("ok").jsonPrimitive.boolean
        assertFalse(use(null))
        assertTrue(use(1))
        assertFalse(use(1))
        assertEquals(18,w.state.account.starVouchers)
        assertTrue(use(2))
        assertEquals(14,w.state.account.starVouchers)
    }

    @Test fun attendanceSupplyIsIdempotent() {
        var s = start
        for (i in 1..84) {
            val t = now + (i-1)*DAY_MS
            s = shop.claimAttendance(s,t)
            assertSame(s,shop.claimAttendance(s,t))
            if (i == 30) assertEquals(15,s.account.starVouchers)
        }
        assertEquals(40,s.account.starVouchers)
        assertEquals(3,RuleSet.live().attendanceBoard.sumOf { it.starVouchers })
    }

    @Test fun earnedRankQualificationSurvivesBothPrestigesAndSave() {
        val before = syncOfferFixture(e,now).copy(appLevels=start.appLevels.mapValues { 80 })
        val reset = e.factoryReset(before,now)!!
        val synced = e.sync(reset,now)!!
        val after = SaveCodec.decode(SaveCodec.encode(synced))
        assertEquals(80,GrowthPath.peak(after,"alarm"))
        assertTrue(shop.premiumOpen(after,"alarm"))
        assertFalse(shop.premiumOpen(after,"tube"))
        assertTrue(SaveCodec.decode(SaveCodec.encode(start)).account.rankRecords.isEmpty())
    }

    @Test fun mutationAndReassignmentDoNotBypassRankGate() {
        val trial = rules.copy(mutationTrialPilot=true,prestigeExchangePilot=true)
        val engine = Engine(trial)
        val id = "game_blocks"
        val s = syncOfferFixture(engine,now).copy(active = start.active + id,
            appLevels = start.appLevels + (id to 99)).withAccount { it.copy(premium=mapOf(id to 5)) }
        assertNull(MutationTrials.start(trial,s,id))
        assertTrue(PrestigeExchange.researchOffers(engine,s).isEmpty())
        val open = s.copy(appLevels = s.appLevels + (id to 100))
        assertNotNull(MutationTrials.start(trial,open,id))
        assertTrue(id in PrestigeExchange.researchOffers(engine,open))
        val voucher = StarExchangeVoucher("v",1,5)
        assertTrue(PrestigeExchange.starTargets(engine,s,voucher).isEmpty())
        assertTrue("memo" in PrestigeExchange.starTargets(engine,s.copy(appLevels=s.appLevels + ("memo" to 80)),voucher))
    }

    @Test fun decadeAndCarryMakeTheFirstStarReachableWithoutBypassingTheNextGate() {
        val ten = rules.copy(starMode = StarMode.PathTen)
        val engine = Engine(ten)
        val store = Shop(engine)
        val withUnits = store.claimAttendance(start,now)
        assertEquals(2,withUnits.account.starVouchers)
        assertEquals(12,engine.rankCap(withUnits))
        val capped = engine.upgradeMax(withUnits,"alarm").first
        val one = assertNotNull(store.useStarVoucher(capped,"alarm"))
        assertEquals(1,one.account.stars("alarm"))
        assertFalse(store.premiumOpen(one,"alarm"))
        assertEquals(20,ten.nextAppMilestone(12,Catalog.app("alarm")))
        assertEquals(20,engine.rankCap(one.copy(level=5)))
        assertEquals(42,engine.rankCap(one.copy(backup=Backup(resets=20))))
        for (rank in 10..510 step 10) {
            assertEquals(rank,ten.nextAppMilestone(rank - 1))
            assertTrue(ten.appMilestonePermille(Catalog.app("alarm"),rank,Backup()) > 1000)
        }
        assertEquals(30,rules.nextAppMilestone(25))
        assertEquals(1500,rules.appMilestonePermille(Catalog.app("alarm"),30,Backup()))
    }

    @Test fun matchedTicketBundlesHavePredictableCostsAcrossAllStages() {
        for (star in 1..5) {
            val costs = (1..10).map { GrowthPath.units(it,star) }
            assertTrue(costs.zipWithNext().all { (a,b) -> a <= b })
        }
        assertEquals(38, (1..5).sumOf { GrowthPath.units(1,it) })
        assertEquals(190,(1..5).sumOf { GrowthPath.units(10,it) })
        val s = WebSession(e,start,now)
        assertEquals(28,json(s.bm(now)).getValue("voucherData").jsonPrimitive.int)
    }

    @Test fun directDataPurchaseRequiresTheQuotedTargetAsWell() {
        val s = start.copy(appLevels=start.appLevels.mapValues { 20 })
        val session = WebSession(e,shop.credit(s,10000),now)
        val first = json(session.premium("alarm",false,now,1))
        assertTrue(first.getValue("ok").jsonPrimitive.boolean)
        val after = session.state.account.credits
        assertFalse(json(session.premium("alarm",false,now,1)).getValue("ok").jsonPrimitive.boolean)
        assertEquals(after,session.state.account.credits)
        val old = WebSession(Engine(RuleSet.live()),shop.credit(start,10000),now)
        assertTrue(json(old.premium("alarm",false,now)).getValue("ok").jsonPrimitive.boolean)
        assertNull(json(old.snapshot(now))["appRankCap"])
    }

    @Test fun intentionalAbsencesCannotFarmDayOne() {
        val store = Shop(Engine(rules.copy(starMode=StarMode.PathTen)))
        fun run(days: Iterable<Int>): GameState = days.fold(start) { s, d ->
            val t = now + d*DAY_MS
            val preview = store.attendanceReward(s,t,store.attendanceDay(s,t))
            val next = store.claimAttendance(s,t)
            assertEquals(preview.starVouchers,next.account.starVouchers - s.account.starVouchers)
            next
        }
        assertEquals(40,run(0..83).account.starVouchers)
        assertEquals(2,run(0..83 step 2).account.starVouchers)   // one forgiven day a week never reaches the big days
        assertEquals(2,run(0..83 step 3).account.starVouchers)
        assertEquals(17,run(0..30).account.starVouchers)
        val broken = SaveCodec.decode(SaveCodec.encode(run(listOf(0,3,4))))
        assertEquals(2,broken.account.starVouchers)
        assertEquals(4,store.claimAttendance(broken,now + 5*DAY_MS).account.starVouchers)
    }

    @Test fun mutationRouteReportsAlternativeCostsWithoutCharging() {
        val id = "game_monster"
        val s = start.copy(appLevels=start.appLevels + (id to 20)).withAccount {
            it.copy(premium = mapOf(id to 1), starVouchers=3)
        }
        val w = WebSession(e,s,now)
        val app = json(w.panel(now)).getValue("apps").jsonArray.first {
            it.jsonObject.getValue("id").jsonPrimitive.content == id
        }.jsonObject.getValue("rankPath").jsonObject
        assertEquals(108,app.getValue("unitsToFive").jsonPrimitive.int)
        assertEquals(3595,app.getValue("dataToFive").jsonPrimitive.int)
        assertEquals(9,app.getValue("voucherShort").jsonPrimitive.int)
        assertEquals(2,app.getValue("mutationSyncsLeft").jsonPrimitive.int)
        assertEquals(3,w.state.account.starVouchers)
    }

    @Test fun protectedGaugeSeparatesOnlyTheStarDeltaAndStopsAtFull() {
        val engine = Engine(rules.copy(starMode = StarMode.PathTen, starGaugeOverflow = true))
        val ids = listOf("search","ai","alarm")
        fun app(id: Long) = Row(id,RowKind.App,"alarm",count = 1, threshold = rules.threshold)
        val s = start.copy(level=124,runEarned=rules.levelP(124),active=ids,appLevels=ids.associateWith { 80 },
            rows=listOf(app(1),Row(2,RowKind.Spam),app(3)),swipes=5,nextId=40)
        val base = engine.swipe(s,2,now,true)!!.state.feverGaugeBp
        val hot = s.withAccount { it.copy(premium=mapOf("search" to 1,"ai" to 1)) }
        val swipe = engine.swipe(hot,2,now,true)!!
        assertEquals(base + 4,swipe.state.feverGaugeBp)
        assertEquals(2,swipe.setGaugeAdded["search"])
        assertEquals(2,swipe.setGaugeAdded["ai"])
        val full = engine.swipe(hot.copy(feverGaugeBp=10000-base-1),2,now,true)!!
        assertEquals(10000,full.state.feverGaugeBp)
        assertEquals(1,full.setGaugeAdded.values.sum())
        assertEquals(swipe.state,engine.swipe(hot,2,now,false)!!.state)
    }
}
