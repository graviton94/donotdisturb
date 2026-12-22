package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.*
import kotlin.test.*

class StarEvolutionTest {
    private val now = 1_700_000_000_000L
    private val live = RuleSet.live()
    private val rules = live.copy(starMode = StarMode.Sets)
    private val e = Engine(rules)
    private val solo = Engine(rules.copy(starMode = StarMode.Evolved))
    private fun app(id: Long, key: String) = Row(id, RowKind.App, key, count = 1, threshold = rules.threshold)
    private fun data(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private fun board(set: StarSet): GameState {
        val ids = (set.members + listOf("memo", "alarm", "weather", "music", "calc")).distinct()
        return e.newGame(now, 3L, Backup(bestLevel = 124, resets = 6, cloud = Cloud(syncs = 2))).copy(
            level = 124, runEarned = rules.levelP(124), active = ids, appLevels = ids.associateWith { 80 },
            rows = listOf(app(1,ids[0]),Row(2,RowKind.Spam),app(3,ids[0])), swipes = 5, nextId = 40
        ).withAccount { it.copy(premium = set.members.zip(listOf(5,4,4)).toMap()) }
    }

    @Test fun allCurvesHaveSixStepsAndKeepPrices() {
        val all = Catalog.forRules(rules)
        assertEquals(68, all.size)
        assertEquals(all.map { it.id }.toSet(), StarEvolution.curves.keys)
        for (app in all) for (rank in 1..5) {
            val c = StarEvolution.curves.getValue(app.id)
            assertTrue(c.values[rank] > c.values[rank-1])
            assertEquals(live.premiumCost(app,rank), rules.premiumCost(app,rank))
        }
        assertEquals(32_000L, live.premiumPermille(5))
        assertEquals(1_000L, rules.premiumPermille(5))
    }

    @Test fun memoStarOnlyChangesDirectSwipes() {
        val s = board(StarEvolution.chain)
        val hot = s.withAccount { it.copy(premium = it.premium + ("memo" to 5)) }
        val n = BigInteger.valueOf(20)
        assertEquals(e.earn(s,"memo",n,1),e.earn(hot,"memo",n,1))
        val ctx = EarnCtx(direct = true)
        assertTrue(e.earn(hot,"memo",n,0,ctx) > e.earn(s,"memo",n,0,ctx))
        assertEquals(e.appIncomePerMinute(s,"memo"),e.appIncomePerMinute(hot,"memo"))
    }

    @Test fun evolutionOpensConditionsWithoutChangingTheBase() {
        val s = board(StarEvolution.chain)
        fun at(id: String, n: Int, link: Int) = e.effectPermille(s.withAccount {
            it.copy(premium = mapOf(id to n))
        }, Catalog.app(id), BigInteger.valueOf(4),link,EarnCtx())
        assertEquals(1000L,at("game_match",2,1))
        assertEquals(1600L,at("game_match",3,1))
        assertEquals(2100L,at("game_match",5,2))
        assertEquals(1000L,at("mail",4,1))
        assertEquals(2500L,at("mail",5,1))
    }

    @Test fun setRequiresRealMembersAndUsesOnlyOneTier() {
        for (set in StarEvolution.sets) {
            val full = board(set)
            val basic = full.withAccount { it.copy(premium = set.members.take(2).associateWith { 3 }) }
            assertEquals(set.high,set.amount(full))
            assertEquals(set.low,set.amount(basic))
            assertEquals(set.low,set.amount(full.copy(active = full.active - set.members.last())))
            assertEquals(0,set.amount(full.copy(active = full.active.drop(1))))
            assertEquals(0,set.amount(full.copy(challengeBoard = true)))
        }
    }

    @Test fun cascadeCountsPhysicalBurstsOnly() {
        val start = board(StarEvolution.chain)
        val row = listOf("memo","alarm","mail","weather","mail","alarm","memo")
        val s = start.copy(rows = row.mapIndexed { index,id -> app(index + 1L,id) })
        val x = e.swipe(s,4,now,true)!!
        val y = solo.swipe(s,4,now,true)!!
        val blasts = y.beats.filterIsInstance<Beat.Burst>()
        assertTrue(blasts.size >= 3)
        val extra = blasts.drop(2).sumOf { it.earned * BigInteger.valueOf(750) / BigInteger.valueOf(1000) }
        assertEquals(extra, x.cascadeAddedBeforeScale)
        assertTrue("cascade" in x.effectSources)
        assertEquals(extra, x.beats.filterIsInstance<Beat.Burst>().sumOf { it.earned } - blasts.sumOf { it.earned })
        val raw = blasts.sumOf { it.earned } + y.beats.filterIsInstance<Beat.Swiped>().single().earned
        assertEquals((raw + extra) * rules.lateDirectIncomePermille.toBigInteger() / 1000.toBigInteger(), x.earned)
        assertEquals(x.state,e.swipe(s,4,now)!!.state)
        val one = Engine(rules.copy(fallBurstLimit = 1)).swipe(start.copy(
            active = start.active + "match", appLevels = start.appLevels + ("match" to 1),
            rows = listOf(app(1,"match"),Row(2,RowKind.Spam),app(3,"match"))),2,now,true)!!
        assertTrue(one.chain >= 3)
        assertFalse("cascade" in one.effectSources)
    }

    @Test fun firewallOnlyAppliesToDirectPaidInputAndCannotRefillFever() {
        val s = board(StarEvolution.guard)
        val hot = e.swipe(s,2,now,true)!!
        val base = solo.swipe(s,2,now,true)!!
        assertEquals(85,hot.state.feverGaugeBp - base.state.feverGaugeBp)
        assertEquals(85,hot.setGaugeAdded["firewall"])
        assertEquals(hot.earned,base.earned)
        assertNull(e.swipe(hot.state,2,now))
        for (blocked in listOf(s.copy(freeSwipes = 1), e.startFever(s.copy(feverGaugeBp = 10_000),now))) {
            val o = e.swipe(blocked,2,now,true)!!
            assertEquals(0,o.state.feverGaugeBp)
            assertFalse("firewall" in o.effectSources)
        }
    }

    @Test fun ignitionTriggersOnceAndStopsAtFull() {
        val normal = board(StarEvolution.fever)
        val s = normal.copy(rows = listOf(app(1,"memo"),app(2,"alarm"),Row(3,RowKind.Spam),app(4,"alarm"),app(5,"memo")))
        val hot = e.swipe(s,3,now,true)!!
        assertTrue("ignition" in hot.effectSources)
        assertEquals(55,hot.state.feverGaugeBp - solo.swipe(s,3,now)!!.state.feverGaugeBp)
        val capped = e.swipe(s.copy(feverGaugeBp = 9999),3,now,true)!!
        assertEquals(10000,capped.state.feverGaugeBp)
        assertFalse("ignition" in capped.effectSources)
    }

    @Test fun starDiscountsUseTheSameShopAndBulkPrices() {
        for ((id,cat) in listOf("paypal" to Category.Money,"glints" to Category.Work)) {
            val s = board(StarEvolution.guard)
            val target = Catalog.forRules(rules).first { it.category == cat && it.id != id }.id
            val base = s.copy(active = s.active + id,appLevels = s.appLevels + (id to 5) + (target to 20))
            val hot = base.withAccount { it.copy(premium = mapOf(id to 5)) }
            assertTrue(e.upgradePrice(hot,target) < e.upgradePrice(base,target))
            assertEquals(e.upgradePrice(hot,target),e.upgradeCost(hot,target,1))
        }
    }

    @Test fun oldSaveResetsAndSyncRetainEntitlements() {
        val legacy = syncOfferFixture(Engine(live),now).withAccount { it.copy(premium = mapOf("mail" to 4,"memo" to 5)) }
        val before = SaveCodec.decode(SaveCodec.encode(legacy))
        val reset = assertNotNull(e.factoryReset(before,now))
        val after = assertNotNull(e.sync(reset,now))
        assertEquals(before.account.premium,after.account.premium)
        assertEquals(before.account.premium,SaveCodec.decode(SaveCodec.encode(after)).account.premium)
    }

    @Test fun pilotContractAndIsolation() {
        val s = board(StarEvolution.guard)
        val session = WebSession(e,s,now)
        val snap = data(session.snapshot(now))
        assertEquals("firewall",snap["deckSynergies"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals(2,snap["deckSynergyProgress"]!!.jsonArray.size)
        val apps = data(session.panel(now))["apps"]!!.jsonArray
        assertTrue(apps.all { it.jsonObject["starEvolution"]!!.jsonArray.size == 2 })
        val flash = apps.first { it.jsonObject["id"]!!.jsonPrimitive.content == "flash" }.jsonObject
        assertEquals(JsonNull,flash["starEffect"]!!.jsonObject["next"])
        assertTrue(data(session.swipe(2,now))["effectSources"]!!.jsonArray.any { it.jsonObject["id"]!!.jsonPrimitive.content == "firewall" })
        assertNull(data(WebSession(Engine(live),s,now).snapshot(now))["deckSynergies"])
        val challenge = WebSession(e,s,now)
        challenge.challengeStartV2(now)
        assertEquals(s.active,challenge.state.active)
        assertEquals(s.account.premium,challenge.state.account.premium)
        assertEquals("true",data(challenge.swipe(challenge.state.rows.first().id,now+1))["ok"]!!.jsonPrimitive.content)
    }

    @Test fun callPremiumWorksOnActualBlockNotAnswer() {
        val start = board(StarEvolution.guard)
        val ids = listOf("meet","game_royale")
        val plain = start.copy(active = start.active + ids, earnRate = 10000.toBigInteger(), energy = 8,
            appLevels = start.appLevels + ids.associateWith { 20 },
            rows = listOf(Row(1,RowKind.Call), app(2,"alarm"), app(3,"memo")))
            .withAccount { it.copy(premium = emptyMap()) }
        val hot = plain.withAccount { it.copy(premium = (ids+"phone").associateWith { 5 }) }
        val a = e.swipe(plain,1,now)!!
        val b = e.swipe(hot,1,now,true)!!
        assertTrue(b.earned > a.earned)
        assertEquals(90,b.state.feverGaugeBp - a.state.feverGaugeBp)
        assertEquals(hot.energy,e.answerCall(hot,1).energy)
        assertTrue((1L..80L).any { e.swipe(hot.copy(rng = it),1,now)!!.state.energy > a.state.energy })
    }

    @Test fun actualStoreQuotesAndFirstPurchaseRankReflectStars() {
        val shopDeck = listOf("shopee","store","travel")
        val base = board(StarEvolution.chain).copy(active = shopDeck, appLevels = shopDeck.associateWith { 10 },
            wallet = BigInteger.TEN.pow(35)).withAccount { it.copy(premium = emptyMap()) }
        val hot = base.withAccount { it.copy(premium = shopDeck.associateWith { 5 }) }
        assertTrue(e.appPrice(hot,"alarm") < e.appPrice(base,"alarm"))
        assertEquals(2,e.buy(base,"alarm").appLevels["alarm"])
        val bought = e.buy(hot,"alarm")
        assertEquals(3,bought.appLevels["alarm"])
        assertEquals(e.appPrice(hot,"alarm"),hot.wallet - bought.wallet)
        val shot = bought.copy(rows = listOf(app(1,"alarm"),app(2,"store"),app(3,"alarm")))
        val old = shot.withAccount { it.copy(premium = emptyMap()) }
        assertTrue(e.swipe(shot,2,now)!!.earned > e.swipe(old,2,now)!!.earned)
    }

    @Test fun membersAndRegionNeedRealPartners() {
        val members = listOf("papago","game_match","career","memo")
        val base = board(StarEvolution.chain).copy(active = members)
        val hot = base.withAccount { it.copy(premium = members.associateWith { 5 }) }
        assertTrue(e.synergy(hot,"game_match").first > e.synergy(base,"game_match").first)
        assertTrue(e.earn(hot,"career",BigInteger.TEN,1) > e.earn(base,"career",BigInteger.TEN,1))
    }

    @Test fun ignitionAppBonusesStillHaveRoomOnSingleBursts() {
        val single = Engine(rules.copy(fallBurstLimit = 1))
        for (id in listOf("zalo","bigo")) {
            val s = board(StarEvolution.chain).copy(active = listOf(id,"alarm","weather"),
                appLevels = mapOf(id to 10, "alarm" to 1, "weather" to 1),
                rows = listOf(app(1,id),app(2,"alarm"),app(3,id)))
            val hot = s.withAccount { it.copy(premium = mapOf(id to 5)) }
            assertTrue(single.swipe(hot,2,now)!!.state.feverGaugeBp > single.swipe(s,2,now)!!.state.feverGaugeBp,id)
        }
    }

    @Test fun rankCandidatePaysOnlyForPLevelsWithIdenticalStarEntitlements() {
        val rank = Engine(rules.copy(starMode = StarMode.RankSets))
        for (level in listOf(9,10,19,20,80,99,500)) {
            val s = board(StarEvolution.guard).copy(appLevels = mapOf("memo" to level))
            val a = e.appIncomePerMinute(s,"memo")
            val b = rank.appIncomePerMinute(s,"memo")
            val ratio = 1 + minOf(8,level/10) * .5
            assertEquals(ratio,b.toDouble()/a.toDouble(),.01)
            val challenged = s.copy(challengeBoard = true)
            assertEquals(e.appIncomePerMinute(challenged,"memo"),rank.appIncomePerMinute(challenged,"memo"))
        }
    }

    @Test fun adaptiveDepositCannotBecomeItsOwnPrincipal() {
        val deck = listOf("mega","alarm","memo")
        val s = GrowthProgress.begin(board(StarEvolution.chain),now).copy(active = deck, appLevels = deck.associateWith { 20 },
            earnRate = BigInteger.TEN.pow(17),
            rows = listOf(app(1,"mega"),app(2,"alarm"),app(3,"mega")))
        val hot = s.withAccount { it.copy(premium = it.premium + ("mega" to 5)) }
        val x = e.swipe(hot,2,now)!!
        val y = e.swipe(s,2,now)!!
        assertTrue(x.earned > y.earned)
        assertEquals(y.state.lastEarned,x.state.lastEarned)
        assertEquals(y.state.lastBurstP,x.state.lastBurstP)
        assertEquals(y.state.earnRate,x.state.earnRate)
    }

    @Test fun naturalBatteryExitOnMaxEnergyDeckWithoutClockRefill() {
        val ids = listOf("food","game_dash","phone","grab","pay","game_arena","settings","game_royale")
        for (seed in 1L..128L) {
            var s = board(StarEvolution.fever).copy(active = ids, rng = seed,
                appLevels = ids.associateWith { 50 },
                rows = ids.mapIndexed { i, id -> app(i + 1L,id) })
                .withAccount { it.copy(premium = ids.associateWith { 5 }) }
            var inputs = 0
            while (inputs < 1000) {
                if (s.feverGaugeBp == 10000) {
                    s = e.startFever(s,now)
                    assertEquals(0,s.feverGaugeBp)
                    // Spend a finite number of fever swipes, without advancing the recharge clock.
                    repeat(4) {
                        val o = e.swipe(s,e.bestTarget(s,now)!!,now)!!
                        assertEquals(0,o.state.feverGaugeBp)
                        s = o.state
                    }
                    s = s.copy(feverUntil = 0)
                }
                val id = e.bestTarget(s,now) ?: break
                s = e.swipe(s,id,now)!!.state
                inputs++
            }
            assertTrue(inputs < 1000, "seed=$seed")
        }
    }

    @Test fun experimentalEffectRewritesCannotMaskStarRanks() {
        assertFailsWith<IllegalArgumentException> { Engine(rules.copy(appEffectRefresh = AppEffectPilot.DailyCarry)) }
    }

    @Test fun visualAndHeadlessSettlementMatchForEveryApp() {
        for (app in Catalog.forRules(rules)) {
            val key = app.id
            val filler = if (key == "memo") "alarm" else "memo"
            val deck = (listOf(key, filler) + StarEvolution.chain.members).distinct()
            val s = board(StarEvolution.chain).copy(active = deck, appLevels = deck.associateWith { 80 },
                rows = listOf(app(1,key), app(2,filler), app(3,key)))
                .withAccount { it.copy(premium = deck.associateWith { 5 }) }
            val screen = assertNotNull(e.swipe(s,2,now,true))
            val sim = assertNotNull(e.swipe(s,2,now,false))
            assertEquals(screen.walletPaid,sim.walletPaid,key)
            assertEquals(screen.state,sim.state,key)
        }
    }
}
