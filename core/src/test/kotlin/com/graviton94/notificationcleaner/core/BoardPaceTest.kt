package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class BoardPaceTest {
    private val t = DAY_MS * 100
    private val engine = Engine(RuleSet.growthV1())
    private fun fixture(kind: String) = WebSession.growthV1(checkNotNull(growthFixture(engine,kind,t)),t)
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun yes(s: String) = obj(s).getValue("ok").jsonPrimitive.boolean

    @Test fun fixturesPayOnceAndMatchActualActions() {
        val shop = Shop(engine)
        val ticket = fixture("ticket").state
        val spent = assertNotNull(shop.useTicket(ticket,CreditItem.Battery,t))
        assertNull(shop.useTicket(spent,CreditItem.Battery,t))
        val trial = fixture("trial")
        assertEquals(1,MutationTrials.offers(engine.rules,trial.state).size)
        assertTrue(yes(trial.startMutationTrial("game_blocks",t)))
        val research = fixture("research")
        assertEquals(1,PrestigeExchange.researchOffers(engine,research.state).size)
        assertTrue(yes(research.researchMutation("game_blocks",t)))
        val voucher = fixture("voucher").state
        val inv = voucher.account.prestigeExchange!!
        val target = PrestigeExchange.starTargets(engine,voucher,inv.starVouchers.single()).first()
        assertNotNull(PrestigeExchange.assignStar(engine,voucher,inv.generation,"star-1",target))
        val sync = obj(fixture("syncRelease").snapshot(t))
        assertTrue(sync.getValue("prestigeExchange").jsonObject.getValue("syncReleaseLimit").jsonPrimitive.int > 0)
        val fire = obj(fixture("setFire").swipe(2,t))
        assertTrue(fire.toString().contains("\"kind\":\"set\""))
        val game = fixture("challenge")
        assertTrue(yes(game.challengeStartV2(t)))
        assertFalse("boardGoal" in obj(game.snapshot(t)))
        assertFalse(yes(game.claimMiruDare(t)))
    }

    @Test fun accountCapsAndCooldownSurviveSave() {
        var s = engine.newGame(t,5).copy(level=3, energy=4)
        for (n in 1..4) {
            val now = t+n*480000
            val w = WebSession.growthV1(s.copy(lastActiveSwipeAt=now),now)
            assertEquals(n<=3,yes(w.claimMiruDare(now)))
            assertFalse(yes(w.claimMiruDare(now)))
            s = SaveCodec.decode(w.saveChecked())
        }
        assertEquals(9,s.account.miruBond.hearts)
        assertEquals(0,s.account.miruBond.left(t+2000000))
        assertEquals(3,s.account.miruBond.left(t+DAY_MS))
        assertEquals(9,engine.factoryReset(s.copy(level=30),t+DAY_MS)!!.account.miruBond.hearts)
    }

    @Test fun previewAndGoalUseRealBursts() {
        val s = engine.newGame(t,1).copy(boardGoal=BoardGoal(1,21))
        assertEquals(9,s.rows.size)
        val o = engine.swipe(s,4,t,true)!!
        assertEquals(engine.forecast(s),o.beats.filterIsInstance<Beat.Spawn>().first().row.app)
        assertEquals(2,o.state.boardGoal.id)
        assertEquals(1,o.state.powerBankReserve)
        val w = WebSession.growthV1(s,t)
        val snap = obj(w.snapshot(t))
        assertEquals(5,snap.getValue("nextRefill").jsonArray.size)
        assertEquals(21,snap.getValue("boardGoal").jsonObject.getValue("progress").jsonPrimitive.int)
        assertEquals(1,engine.assistMax(s.copy(level=50),Assist.Board))
        assertEquals(1,engine.backupMax(s,BackupItem.Board))
    }

    @Test fun extendedLeagueIsMonotonic() {
        for (rule in ChallengeRule.entries) {
            val small = 1000.toBigInteger(); val big = small*10.toBigInteger()
            assertEquals(3000,rule.points(0.toBigInteger(),small))
            for (raw in listOf(5L,50L,500L)) assertTrue(rule.points(raw.toBigInteger(),small) < rule.points(raw.toBigInteger(),big))
            assertTrue(rule.points(900.toBigInteger(),small) > rule.points(90.toBigInteger(),small))
        }
    }

    /** A strong deck played well must earn something under every rule of the week, not only its growth. */
    @Test fun everyDailyRulePaysGoodPlay() {
        for (day in 0L until 14L) {
            var now = t + day*DAY_MS
            val w = WebSession.growthV1(checkNotNull(growthFixture(engine,"mutation",now)),now)
            var v = obj(w.challengeStartV2(now)).getValue("state").jsonObject.getValue("challengeV2").jsonObject
            val rule = v.getValue("rule").jsonObject.getValue("id").jsonPrimitive.content
            repeat(minOf(28,v.getValue("swipesLeft").jsonPrimitive.int)) {
                now += 2000
                val id = obj(w.hint(now)).getValue("id").jsonPrimitive.longOrNull ?: obj(w.snapshot(now)).getValue("rows").jsonArray.first().jsonObject.getValue("id").jsonPrimitive.long
                v = obj(w.swipe(id,now)).getValue("state").jsonObject.getValue("challengeV2").jsonObject
            }
            val gain = v.getValue("weeklyPoints").jsonPrimitive.int - v.getValue("power").jsonPrimitive.int
            assertTrue(gain >= 500,"$rule on day $day pays $gain")
        }
    }

    @Test fun rankReceiptAndGuide() {
        val w = fixture("first")
        val q = RankGoal.quote(engine,w.state,"alarm")!!
        val receipt = obj(w.rankForStar("alarm",q.quoteId,t))
        assertEquals(1,receipt.getValue("fromRank").jsonPrimitive.int)
        assertEquals(q.toRank,receipt.getValue("toRank").jsonPrimitive.int)
        assertEquals(q.cost.toString(),receipt.getValue("paidP").jsonPrimitive.content)
        val snap = obj(w.snapshot(t))
        assertTrue("bestUpgrade" in snap && "setProgress" in snap && "resetAdvice" in snap)
    }

    @Test fun batchQuoteMatchesSingleStepPurchases() {
        val start = fixture("set").state
        for (budget in listOf(1L, 500L, 200000L, 500000000000L)) {
            val input = start.copy(wallet=budget.toBigInteger())
            var expected = input
            var count = 0
            while (true) {
                val id = engine.upgradeOrder(expected).filter { engine.canRank(expected,it) &&
                    engine.upgradePrice(expected,it)<=expected.wallet }.minWithOrNull(
                        compareBy({ expected.appLevels.getValue(it) },{ engine.upgradePrice(expected,it) })) ?: break
                expected = engine.upgrade(expected,id)
                count++
            }
            assertEquals(expected to count,engine.upgradeAll(input))
        }
    }

    @Test fun passDisplayAndStarChanceAreExplicit() {
        val bm = obj(fixture("first").bm(t))
        val passes = bm.getValue("passValues").jsonObject
        for ((id,mult) in mapOf("month" to 1000,"Turbo" to 3500,"Ultra" to 8000)) {
            val p = passes.getValue(id).jsonObject
            assertEquals(mult,p.getValue("offlineTimePermille").jsonPrimitive.int)
            assertEquals(if (id=="month") 0 else 800,p.getValue("activeIncomeBonusPermille").jsonPrimitive.int)
        }
        fun chance(id:String) = bm.getValue("premium").jsonArray.single {
            it.jsonObject["id"]==JsonPrimitive(id)
        }.jsonObject.getValue("starDisplay").jsonObject.getValue("chance").jsonPrimitive.boolean
        assertTrue(chance("alarm"))
        assertFalse(chance("memo"))
    }

    @Test fun miruInteractionsAreBoundedAndSaved() {
        val w = fixture("first")
        repeat(4) { assertEquals(it<3,yes(w.recordMiruBond("pat",t))) }
        assertFalse(yes(w.recordMiruBond("invalid",t)))
        val restored = WebSession.growthV1(SaveCodec.decode(w.saveChecked()),t)
        assertFalse(yes(restored.recordMiruBond("pat",t)))
        assertTrue(yes(restored.recordMiruBond("pat",t+DAY_MS)))
        assertEquals(4,restored.state.account.miruBond.hearts)
    }

    @Test fun heatDoesNotTaxSpamRemovalAndRecoveryRetainsHistory() {
        val start = engine.newGame(t,4)
        val spam = (1L..3).map { Row(it,RowKind.Spam,copyAt=100) }
        val s = start.copy(rows=spam+start.rows.drop(3),level=25,swipes=90,runEarned=engine.rules.levelP(25),
            prestigeRhythm=PrestigeRhythm(activeMs=48000))
        val w = WebSession.growthV1(s,t)
        assertEquals(100,obj(w.snapshot(t)).getValue("spamHeatPermille").jsonPrimitive.int)
        val out = engine.swipe(s,1,t)!!
        assertTrue(out.state.rows.none { it.id==1L })
        val fresh = engine.factoryReset(out.state,t)!!
        assertEquals(out.state.runTimes,fresh.previousTimes)
        assertEquals(48000L,fresh.previousTimes?.lv25)
        assertNull(fresh.runTimes.lv25)
    }
}
