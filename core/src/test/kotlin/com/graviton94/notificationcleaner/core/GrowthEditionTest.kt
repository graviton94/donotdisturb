package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class GrowthEditionTest {
    private val e = Engine(RuleSet.growthV1())
    private val t = 100 * DAY_MS
    private fun obj(body: String) = Json.parseToJsonElement(body).jsonObject
    private fun ok(body: String) = obj(body).getValue("ok").jsonPrimitive.boolean
    private fun reload(w: WebSession) = WebSession.growthV1(SaveCodec.decode(w.saveChecked()),t)
    private fun path(w: WebSession, id: String) = obj(w.bm(t)).getValue("premium").jsonArray
        .single { it.jsonObject.getValue("id").jsonPrimitive.content == id }.jsonObject.getValue("rankPath").jsonObject

    private fun quote(w: WebSession, id: String, vouchers: Boolean) = obj(w.bm(t)).getValue("premium").jsonArray
        .single { it.jsonObject.getValue("id").jsonPrimitive.content == id }.jsonObject
        .getValue("starOffer").jsonObject.getValue(if (vouchers) "vouchers" else "data").jsonObject
        .getValue("quoteId").jsonPrimitive.content

    @Test fun oldSaveFirstTicketRankPriceAndReplay() {
        val start = Engine(RuleSet.live()).newGame(t,4).copy(wallet=e.rules.levelP(25))
        val w = WebSession.growthV1(SaveCodec.decode(SaveCodec.encode(start)), t)
        assertEquals(e.rules,w.engine.rules)
        assertEquals(1,obj(w.snapshot(t)).getValue("growthEdition").jsonPrimitive.int)
        assertTrue(ok(w.attend(t)))
        assertEquals(2,w.state.account.starVouchers)
        assertFalse(ok(w.premium("alarm",true,t,1)))
        val q = path(w,"alarm")
        assertEquals("app_rank",q.getValue("gate").jsonPrimitive.content)
        val goal = q.getValue("rankGoal").jsonObject
        val cost = goal.getValue("costP").jsonPrimitive.content.toBigInteger()
        val quote = goal.getValue("quoteId").jsonPrimitive.content
        val wallet = w.state.wallet
        assertFalse(ok(w.rankForStar("memo",quote,t)))
        assertTrue(ok(w.rankForStar("alarm",quote,t)))
        assertFalse(ok(w.rankForStar("alarm",quote,t)))
        assertEquals(0,w.state.account.stars("alarm"))
        assertEquals(cost,wallet-w.state.wallet)
        assertEquals(true,path(w,"alarm").getValue("canUseVouchers").jsonPrimitive.boolean)
        val agreed = quote(w,"alarm",true)
        val receipt = obj(w.premium("alarm",true,t,1,agreed)).getValue("starReceipt").jsonObject
        assertEquals(2,receipt.getValue("vouchersPaid").jsonPrimitive.int)
        assertEquals(0,receipt.getValue("dataPaid").jsonPrimitive.int)
        val restored = reload(w)
        assertFalse(ok(restored.premium("alarm",true,t,1,agreed)))
        assertFalse(ok(restored.premium("alarm",false,t,null)))
        assertFalse(ok(restored.premium("bad",false,t,1)))
        assertEquals(1,restored.state.account.stars("alarm"))
        assertEquals(0,restored.state.account.starVouchers)
        assertEquals("player_level",path(restored,"alarm").getValue("gate").jsonPrimitive.content)
        assertNull(path(restored,"alarm")["rankGoal"])
    }

    @Test fun deckInvestmentBurnsButPaidStarAndQualificationSurviveBothLayers() {
        val s = syncOfferFixture(e,t)
        val start = Shop(e).credit(s.copy(wallet=e.rules.levelP(55),appLevels=s.appLevels.mapValues { 80 }),5000)
        val w = WebSession.growthV1(start,t)
        val quote = obj(w.snapshot(t)).getValue("deckUpgrades").jsonObject
        val run = quote.getValue("run").jsonPrimitive.content
        assertTrue(ok(w.buyDeckUpgrade("all",0,10,run,t)))
        assertFalse(ok(w.buyDeckUpgrade("all",0,10,run,t)))
        assertEquals(10,w.state.deckUpgrades?.all)
        val price = e.rules.premiumCost(Catalog.app("alarm"),1)
        val receipt = obj(w.premium("alarm",false,t,1,quote(w,"alarm",false))).getValue("starReceipt").jsonObject
        assertEquals(price,receipt.getValue("dataPaid").jsonPrimitive.long)
        val balance = w.state.account.credits
        assertTrue(ok(w.reset(t)))
        assertNull(w.state.deckUpgrades)
        assertFalse(ok(w.buyDeckUpgrade("all",0,10,run,t)))
        val next = reload(w)
        val id = obj(next.syncPlan(t)).getValue("quoteId").jsonPrimitive.content
        assertTrue(ok(next.sync(t,quoteId=id)))
        val fresh = reload(next)
        assertFalse(ok(fresh.sync(t,quoteId=id)))
        assertEquals(0,fresh.state.backup.resets)
        assertEquals(80,GrowthPath.peak(fresh.state,"alarm"))
        assertEquals(1,fresh.state.account.stars("alarm"))
        assertEquals(balance,fresh.state.account.credits)
        assertTrue(ok(fresh.premium("alarm",false,t,2,quote(fresh,"alarm",false))))
        assertEquals(balance-e.rules.premiumCost(Catalog.app("alarm"),2),fresh.state.account.credits)
    }

    @Test fun mutationRequiresWorkingPairAndCannotBeChargedTwice() {
        val id = "game_blocks"
        val s = syncOfferFixture(e,t)
        val deck = s.active+id
        val start = Shop(e).credit(s.copy(active=deck,appLevels=deck.associateWith { 100 })
            .withAccount { it.copy(premium=mapOf(id to 5)) },5000)
        val alone = WebSession.growthV1(start,t)
        assertFalse(ok(alone.startMutationTrial(id,t)))
        assertFalse(ok(alone.researchMutation(id,t)))
        val paired = start.copy(active=deck+"ott",appLevels=start.appLevels+("ott" to 1))
        val trial = WebSession.growthV1(paired,t)
        assertTrue(ok(trial.startMutationTrial(id,t)))
        assertFalse(ok(trial.researchMutation(id,t)))
        val paused = trial.state.copy(active=deck)
        assertNull(MutationTrials.active(e.rules,paused))
        val o = e.swipe(paused,paused.rows.first().id,t)!!
        assertEquals(30,o.state.account.mutationTrial?.remaining)
        val paid = WebSession.growthV1(paired,t)
        paid.snapshot(t)
        val balance = paid.state.account.credits
        assertTrue(ok(paid.researchMutation(id,t)))
        assertTrue(e.synergy(paid.state,"ott").second > e.synergy(paired,"ott").second)
        val saved = reload(paid)
        assertFalse(ok(saved.researchMutation(id,t)))
        assertEquals(balance-PrestigeExchange.researchCost,saved.state.account.credits)
        assertTrue(ok(saved.reset(t)))
        assertTrue(ok(saved.sync(t,quoteId=obj(saved.syncPlan(t)).getValue("quoteId").jsonPrimitive.content)))
        val after = reload(saved).state
        assertEquals(id,after.account.prestigeExchange?.mutation?.app)
        assertNull(PrestigeExchange.activeMutation(e.rules,after))
        val again = after.copy(active=paired.active,appLevels=paired.appLevels.mapValues { 1 })
        assertEquals(id,PrestigeExchange.activeMutation(e.rules,again)?.appId)
    }

    @Test fun rankGoalIsAllOrNothingAndDoesNotRepeatAnInheritedGate() {
        val state = e.newGame(t,5)
        val goal = assertNotNull(RankGoal.quote(e,state,"alarm"))
        val poor = WebSession.growthV1(state.copy(wallet=goal.cost-1.toBigInteger()),t)
        assertFalse(ok(poor.rankForStar("alarm",goal.quoteId,t)))
        assertEquals(1,poor.state.appLevels["alarm"])
        assertEquals(goal.cost-1.toBigInteger(),poor.state.wallet)
        val enough = WebSession.growthV1(state.copy(wallet=goal.cost),t)
        assertTrue(ok(enough.upgrade("alarm",t)))
        assertFalse(ok(enough.rankForStar("alarm",goal.quoteId,t)))
        assertNull(RankGoal.quote(e,state.withAccount { it.copy(rankRecords=mapOf("alarm" to 10)) },"alarm"))
        assertNull(RankGoal.quote(e,state.copy(challengeBoard=true),"alarm"))
    }

    @Test fun mutationGoalStopsAtHundredAndOnlySpendsPoints() {
        val id = "game_monster"
        val start = syncOfferFixture(e,t)
        val s = start.copy(appLevels=start.appLevels+(id to 80),wallet=e.rules.levelP(120))
            .withAccount { it.copy(premium=mapOf(id to 5)) }
        val w = WebSession.growthV1(s,t)
        val goal = path(w,id).getValue("rankGoal").jsonObject
        assertEquals("mutation",goal.getValue("kind").jsonPrimitive.content)
        val credits = w.state.account.credits
        assertTrue(ok(w.rankForStar(id,goal.getValue("quoteId").jsonPrimitive.content,t)))
        assertEquals(100,w.state.appLevels[id])
        assertEquals(credits,w.state.account.credits)
        assertNull(w.state.account.prestigeExchange?.mutation)
        assertNull(path(w,id)["rankGoal"])
    }

    @Test fun introPricesAndReceiptsUseSpendableUnitsAndPreserveFirstPackBonus() {
        val w = WebSession.growthV1(now=t)
        val bm = obj(w.bm(t))
        val offers = e.rules.commerce
        val value = bm.getValue("voucherData").jsonPrimitive.long
        val n = GrowthPath.units(5,1)
        assertEquals(n,bm.getValue("starterVouchers").jsonPrimitive.int)
        assertEquals(n,bm.getValue("rookieVouchers").jsonPrimitive.int)
        assertEquals(offers.starterData + n*value + offers.starterTickets.entries.sumOf { it.key.price*it.value },
            bm.getValue("starterValue").jsonPrimitive.long)
        assertEquals(offers.rookieNow + offers.rookieDaily*offers.rookieDays + n*value,
            bm.getValue("rookieValue").jsonPrimitive.long)
        assertTrue(ok(w.buyStarter("s",t)))
        assertFalse(ok(w.buyStarter("again",t)))
        assertTrue(ok(w.buyRookie("r",t)))
        val saved = reload(w)
        assertFalse(ok(saved.buyRookie("r",t)))
        assertEquals(n*2,saved.state.account.starVouchers)
        val old = saved.state.account.credits
        assertTrue(ok(saved.buyData("data_3700","pack",t)))
        assertEquals(7400L,saved.state.account.credits-old)
        assertTrue(ok(saved.buyData("data_100","second",t)))
        assertEquals(7500L,saved.state.account.credits-old)
    }

    @Test fun challengeDoesNotExposeMainProgressionOrSpend() {
        val main = WebSession.growthV1(syncOfferFixture(e,t),t)
        val inventory = main.state.account.premium
        assertTrue(ok(main.challengeStartV2(t)))
        val snapshot = obj(main.snapshot(t))
        for (key in listOf("growthEdition","readyStarSets","starPlansAvailable","deckUpgrades","prestigeExchange","appRankCap"))
            assertNull(snapshot[key])
        assertFalse(ok(main.premium("alarm",false,t,1)))
        assertEquals(inventory,main.saveState().account.premium)
    }

    @Test fun desktopAccountsNeedSeparateConfirmationAtBothGates() {
        assertNull(growthFixture(Engine(RuleSet.live()),"first",t))
        assertNull(growthFixture(e,"other",t))
        for ((kind,id) in listOf("first" to "alarm","mutation" to "game_blocks")) {
            val s = assertNotNull(growthFixture(e,kind,t))
            val w = WebSession.growthV1(SaveCodec.decode(SaveCodec.encode(s)),t)
            val q = assertNotNull(RankGoal.quote(e,w.state,id))
            assertTrue(ok(w.rankForStar(id,q.quoteId,t)))
            val reloaded = reload(w)
            if (kind == "first") {
                assertEquals(0L,reloaded.state.wallet.toLong())
                assertTrue(ok(reloaded.premium(id,true,t,1,quote(reloaded,id,true))))
            } else {
                assertTrue(ok(reloaded.startMutationTrial(id,t)))
                assertTrue(ok(reload(w).researchMutation(id,t)))
            }
        }
    }

    @Test fun chainBonusIsOncePerMatchingSwipeAndCannotOverfill() {
        val ids = listOf("ai","alarm","memo")
        fun app(n: Long, id: String) = Row(n,RowKind.App,id,count=1,threshold=e.rules.threshold)
        val rows = listOf(app(1,"memo"),app(2,"alarm"),Row(3,RowKind.Spam),app(4,"alarm"),app(5,"memo"))
        val base = e.newGame(t,5).copy(level=124,runEarned=e.rules.levelP(124),active=ids,
            appLevels=ids.associateWith { 80 },rows=rows,swipes=120,nextId=40)
            .withAccount { it.copy(premium=mapOf("ai" to 1)) }
        val control = Engine(e.rules.copy(starChainChargeBp=0))
        val low = control.swipe(base,3,t,true)!!
        val high = e.swipe(base,3,t,true)!!
        assertEquals(2,low.setGaugeAdded["ai"])
        assertEquals(14,high.setGaugeAdded["ai"])
        assertEquals(12,high.state.feverGaugeBp-low.state.feverGaugeBp)
        assertEquals(low.state.rows,high.state.rows)
        val full = e.swipe(base.copy(feverGaugeBp=10000-low.state.feverGaugeBp-1),3,t,true)!!
        assertEquals(10000,full.state.feverGaugeBp)
        assertEquals(3,full.setGaugeAdded["ai"])
        assertEquals(high.state,e.swipe(base,3,t,false)!!.state)
    }

    @Test fun completedPairOffersPreviewWithoutAutoEquippingOrSpending() {
        val initial = assertNotNull(growthFixture(e,"set",t))
        val w = WebSession.growthV1(initial,t)
        fun ready() = obj(w.snapshot(t)).getValue("readyStarSets").jsonArray
        val clue = ready().single().jsonObject
        assertEquals("firewall",clue.getValue("id").jsonPrimitive.content)
        assertEquals(listOf("flash","secret"),clue.getValue("toEquip").jsonArray.map { it.jsonPrimitive.content })
        val plans = obj(w.deckPreview(initial.active)).getValue("starPlans").jsonArray
        val plan = plans.single { it.jsonObject["id"]==clue["id"] && it.jsonObject["tier"]==clue["tier"] }.jsonObject
        val deck = plan.getValue("preview").jsonObject.getValue("apps").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(initial.active,w.state.active)
        assertTrue(ok(w.setDeck(deck,t)))
        assertTrue(ready().isEmpty())
        assertEquals(1,StarEvolution.guard.tier(w.state))
        assertEquals(initial.wallet,w.state.wallet)
        assertEquals(initial.account.credits,w.state.account.credits)
        assertTrue(readyStarSets(e,initial.copy(appLevels=initial.appLevels-"secret")).isEmpty())
    }
}
