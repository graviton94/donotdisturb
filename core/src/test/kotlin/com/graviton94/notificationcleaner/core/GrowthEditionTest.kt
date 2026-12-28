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

    @Test fun firstPairHintCountsRanksNotTicketsAndStopsAtOwnership() {
        val initial = assertNotNull(growthFixture(e,"set",t))
        fun ranked(a: Int,b: Int) = initial.withAccount { it.copy(premium=mapOf("flash" to a,"phone" to b)) }
        val pair=ranked(2,2)
        val session=WebSession.growthV1(pair,t)
        val hint=obj(session.snapshot(t)).getValue("nearStarSet").jsonObject
        assertEquals(JsonPrimitive("firewall"),hint["id"])
        assertEquals(JsonPrimitive(2),hint["stepsLeft"])
        assertEquals(2,hint.getValue("missing").jsonArray.size)
        assertEquals(pair.account.credits,session.state.account.credits)
        assertEquals(pair.active,session.state.active)
        assertEquals(JsonPrimitive(1),nearStarSet(e,ranked(5,2))?.get("stepsLeft"))
        assertNull(nearStarSet(e,ranked(1,2)))
        assertNull(nearStarSet(e,ranked(3,3)))
        assertNull(nearStarSet(e,pair.copy(appLevels=pair.appLevels-"phone")))
        assertNull(nearStarSet(e,pair.copy(challengeBoard=true)))
        assertNull(nearStarSet(Engine(RuleSet.live()),pair))
    }

    @Test fun completedPairOffersPreviewWithoutAutoEquippingOrSpending() {
        val initial = assertNotNull(growthFixture(e,"set",t))
        val w = WebSession.growthV1(initial,t)
        fun ready() = obj(w.snapshot(t)).getValue("readyStarSets").jsonArray
        val clue = ready().single().jsonObject
        assertEquals("firewall",clue.getValue("id").jsonPrimitive.content)
        assertEquals(listOf("flash","phone"),clue.getValue("toEquip").jsonArray.map { it.jsonPrimitive.content })
        val plans = obj(w.deckPreview(initial.active)).getValue("starPlans").jsonArray
        val plan = plans.single { it.jsonObject["id"]==clue["id"] && it.jsonObject["tier"]==clue["tier"] }.jsonObject
        val deck = plan.getValue("preview").jsonObject.getValue("apps").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(initial.active,w.state.active)
        assertTrue(ok(w.setDeck(deck,t)))
        assertTrue(ready().isEmpty())
        assertEquals(1,StarEvolution.phoneGuard.tier(w.state))
        assertEquals(initial.wallet,w.state.wallet)
        assertEquals(initial.account.credits,w.state.account.credits)
        assertTrue(readyStarSets(e,initial.copy(appLevels=initial.appLevels-"phone")).isEmpty())
    }

    @Test fun starterBudgetNeverQuotesPartialRankCost() {
        val start = growthFixture(e,"set",t)!!.withAccount { it.copy(premium=emptyMap(),starVouchers=100) }
        val ids = listOf("phone","flash")
        val s = start.copy(wallet=java.math.BigInteger.ZERO,appLevels=start.appLevels+ids.associateWith { 10 })
        val routes = StarRoute(e)
        fun plan(x: GameState) = routes.preparation(x,routes.quote(x,StarEvolution.set(e.rules,"firewall"),1)!!)
        assertEquals(StarRoute.Gate.Acquire,plan(s.copy(appLevels=s.appLevels-"phone")).blocked)
        val locked = plan(s.copy(level=1))
        assertEquals(StarRoute.Gate.PlayerLevel,locked.blocked)
        assertNull(locked.cost)
        val cost = ids.sumOf { e.upgradeCost(s,it,25) }
        assertEquals(cost,plan(s).cost)
        assertEquals(StarRoute.Gate.AppRank,plan(s).blocked)
        val funded = s.copy(wallet=cost)
        assertNull(plan(funded).blocked)
        val previews = obj(WebSession.growthV1(funded,t).deckPreview(funded.active)).getValue("starPlans").jsonArray
        val prep = previews.map { it.jsonObject }.single { it["id"]==JsonPrimitive("firewall") && it["tier"]==JsonPrimitive(1) }.getValue("preparation").jsonObject
        assertEquals(JsonPrimitive(cost.toString()),prep["costP"])
        assertEquals(JsonPrimitive(true),prep["funded"])
        assertEquals(java.math.BigInteger.ZERO,plan(s.withAccount { it.copy(rankRecords=ids.associateWith { 35 }) }).cost)
    }

    @Test fun phonePairPaysOnlyOnRealObstructionAndPreservesFinalSet() {
        val start = growthFixture(e,"set",t)!!
        val pair = StarEvolution.set(e.rules,"firewall")
        val deck = StarDeck(e,start).pairs(listOf(pair),true)!!
        val s = e.setDeck(start,deck)!!.copy(swipes=120,nextId=10,
            rows=listOf(Row(1,RowKind.App,"flash"),Row(2,RowKind.Spam),Row(3,RowKind.App,"alarm")))
        // One spam stopped is one step of four at tier 1, and nothing goes to the fever gauge any more.
        val hit = e.swipe(s,2,t,true)!!
        assertEquals(1,hit.state.guardWait)
        assertNull(hit.setGaugeAdded["firewall"])
        val old = Engine(RuleSet.oldSets())
        assertEquals(35,old.swipe(s,2,t,true)!!.setGaugeAdded["firewall"])
        assertNull(old.swipe(s.copy(freeSwipes=1),2,t,true)!!.setGaugeAdded["firewall"])
        assertNull(Engine(old.rules.copy(phoneGuard=false)).swipe(s,2,t,true)!!.setGaugeAdded["firewall"])
        assertEquals(0,pair.tier(s.copy(challengeBoard=true)))
        val late = StarEvolution.guard
        assertEquals(late.members.zip(late.targets(2)).toMap(),pair.members.zip(pair.targets(2)).toMap())
        assertNull(StarDeck(e,s).pairs(listOf(pair,StarEvolution.chain),false))
        val prices = StarRoute(e)
        assertEquals(prices.quote(s,pair,1),prices.pairs(s,listOf(pair)))
        assertNull(prices.pairs(s,listOf(late)))
    }

    @Test fun collectionSharesOneWalletAndRequiresManualDeckConfirmation() {
        val initial = growthFixture(e,"set",t)!!
        val ids = listOf("flash","phone","settings","game_arena")
        val s = initial.copy(appLevels=initial.appLevels+ids.associateWith { 35 })
            .withAccount { it.copy(premium=emptyMap(),starVouchers=5,credits=0) }
        val sets = listOf("firewall","ignition").map { StarEvolution.set(e.rules,it) }
        val joint = StarRoute(e).pairs(s,sets)!!
        val total = joint.steps.sumOf { it.data }
        val budget = starCombinations(e,s).single().jsonObject
        assertEquals(JsonPrimitive(joint.shortfall),budget["shortfall"])
        assertTrue(joint.shortfall in 1 until total)
        assertEquals(JsonPrimitive(false),budget["funded"])
        assertNull(budget["apps"])
        val ready = s.withAccount { it.copy(premium=ids.associateWith { 3 }) }
        val w = WebSession.growthV1(ready,t)
        val combo = obj(w.deckPreview(ready.active)).getValue("starCombinations").jsonArray.single().jsonObject
        val deck = combo.getValue("apps").jsonArray.map { it.jsonPrimitive.content }
        assertTrue(deck.containsAll(ids))
        assertEquals(ready.active,w.state.active)
        assertTrue(ok(w.setDeck(deck,t)))
        assertTrue(sets.all { it.tier(w.state)==1 })
        assertTrue(starCombinations(e,s.copy(challengeBoard=true)).isEmpty())
    }

    @Test fun counterRequiresBothSetsAndAPaidObstructionWithTwoPhysicalBursts() {
        val e = Engine(RuleSet.oldSets())
        val ids = listOf("flash","phone","settings","game_arena","memo","alarm","weather","music")
        fun app(id: Long, key: String) = Row(id,RowKind.App,key,count=1,threshold=e.rules.threshold)
        val s = e.newGame(t,3).copy(level=124,runEarned=e.rules.levelP(124),swipes=120,nextId=40,
            active=ids,appLevels=ids.associateWith { 80 },
            rows=listOf(app(1,"memo"),app(2,"alarm"),Row(3,RowKind.Spam),app(4,"alarm"),app(5,"memo")))
            .withAccount { it.copy(premium=ids.take(4).associateWith { 3 }) }
        val hit = e.swipe(s,3,t,true)!!
        val w = oldSession(s,t)
        assertNull(obj(WebSession.growthV1(s,t).snapshot(t))["activeCounterBp"],"one effect a set, none for a pair")
        assertEquals(JsonPrimitive(100),obj(w.snapshot(t))["activeCounterBp"])
        val receipt = obj(w.swipe(3,t)).getValue("effectSources").jsonArray.map { it.jsonObject }
            .single { it["id"]==JsonPrimitive("counter") }
        assertEquals(JsonPrimitive("combination"),receipt["kind"])
        assertEquals(JsonPrimitive(100),receipt["addedGaugeBp"])
        assertTrue(e.rules.counterBp>0)
        assertEquals(e.rules.counterBp,hit.setGaugeAdded["counter"])
        val control = Engine(e.rules.copy(counterBp=0)).swipe(s,3,t,true)!!
        assertEquals(control.earned,hit.earned)
        assertEquals(control.state.feverGaugeBp+e.rules.counterBp,hit.state.feverGaugeBp)
        assertEquals(hit.state,e.swipe(s,3,t)!!.state)
        for (x in listOf(s.copy(freeSwipes=1),s.copy(feverUntil=t+1000),s.copy(challengeBoard=true),
            s.copy(rows=s.rows.map { if (it.id==3L) app(3,"weather") else it }),
            s.copy(active=ids-"phone"),s.copy(active=ids-"settings"),s.copy(feverGaugeBp=9999))) {
            assertNull(e.swipe(x,3,t,true)!!.setGaugeAdded["counter"])
        }
        assertNull(Engine(e.rules.copy(fallBurstLimit=1)).swipe(s,3,t,true)!!.setGaugeAdded["counter"])
    }
}
