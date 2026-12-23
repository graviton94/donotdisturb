package com.graviton94.notificationcleaner.core

import java.io.File
import kotlinx.serialization.json.*
import kotlin.test.*

class StarContractTest {
    private val t = DAY_MS * 100
    private val rules = RuleSet.growthV1()
    private val e = Engine(rules)
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun source(file: String) = obj(File("../docs/content/$file.v1.json").readText())
    private fun JsonObject.s(key: String) = getValue(key).jsonPrimitive.content
    private fun row(w: WebSession) = obj(w.bm(t)).getValue("premium").jsonArray
        .single { it.jsonObject.s("id") == "alarm" }.jsonObject
    private fun start() = e.newGame(t,5).copy(appLevels=Catalog.starter.associateWith { 10 })
        .withAccount { it.copy(starVouchers=2,credits=1000) }

    @Test fun everyAbilityStageHasMatchingBilingualCopy() {
        val effects = source("star-effects")
        assertEquals(Catalog.forRules(rules).map { it.id }.toSet(),effects.keys)
        assertEquals(StarEvolution.curves.keys,effects.keys)
        for ((id,conditions) in effects) {
            val stages = (0..rules.premiumMaxStars).map { StarContract.step(rules,id,it) }
            assertEquals(stages.map { it.s("condition") }.toSet(),conditions.jsonObject.keys)
            for (stage in stages) {
                val lines = conditions.jsonObject.getValue(stage.s("condition")).jsonObject
                assertEquals(setOf("ko","en"),lines.keys)
                for (line in lines.values) {
                    val text = line.jsonPrimitive.content
                    assertEquals(1,Regex("\\{amount}").findAll(text).count())
                    assertTrue(text.replace("{amount}",stage.s("amount")).none { it == '{' || it == '}' })
                }
            }
        }
        for (copy in source("star-copy").values) {
            fun tags(lang: String) = Regex("\\{[^}]+}").findAll(copy.jsonObject.s(lang)).map { it.value }.sorted().toList()
            assertEquals(tags("ko"),tags("en"))
        }
    }

    @Test fun changesInConditionsPersistAndUnitsRemainDistinct() {
        fun step(id: String, n: Int) = StarContract.step(rules,id,n)
        assertEquals("any_count",step("game_match",4).s("condition"))
        assertEquals("second_chain",step("game_match",5).s("condition"))
        assertEquals("0.07",step("settings",1).s("amount"))
        assertEquals("0.12",step("settings",1).s("chainPoints"))
        assertEquals("2.2",step("memo",1).s("amount"))
        assertEquals("8",step("alarm",1).s("amount"))
        assertEquals("1.1",step("papago",0).s("amount"))
        assertEquals("0.625",step("robin",1).s("amount"))
    }

    @Test fun quoteLocksAppTargetCurrencyAndGeneration() {
        val s = start()
        val w = WebSession.growthV1(s,t)
        val before = row(w)
        val offer = before.getValue("starOffer").jsonObject
        val cash = offer.getValue("data").jsonObject.s("quoteId")
        val tickets = offer.getValue("vouchers").jsonObject.s("quoteId")
        assertNotEquals(cash,tickets)
        fun rejected(session: WebSession,id: String,star: Int,quote: String?) {
            val balance = session.state.account.credits
            val units = session.state.account.starVouchers
            val result = obj(session.premium(id,false,t,star,quote))
            assertEquals("star_requote",result.s("reason"))
            assertEquals(balance,session.state.account.credits)
            assertEquals(units,session.state.account.starVouchers)
            assertNull(result["starReceipt"])
        }
        rejected(w,"alarm",1,null)
        rejected(w,"alarm",1,tickets)
        rejected(w,"memo",1,cash)
        rejected(w,"alarm",2,cash)
        rejected(WebSession.growthV1(s.withAccount { it.copy(credits=0) },t),"alarm",1,cash)
        rejected(WebSession.growthV1(s.withAccount { it.copy(prestigeExchange=PrestigeExchangeInventory(generation=1)) },t),"alarm",1,cash)
        val r = obj(w.premium("alarm",false,t,1,cash)).getValue("starReceipt").jsonObject
        assertEquals(before.getValue("starDisplay").jsonObject["next"],r.getValue("starDisplay").jsonObject["current"])
        assertEquals(before.getValue("starDisplay").jsonObject["current"],r["previous"])
        assertEquals(offer.getValue("data").jsonObject["cost"],r["dataPaid"])
        assertEquals("0",r.s("vouchersPaid"))
        rejected(w,"alarm",1,cash)
    }

    @Test fun noPaidOfferAtMaxWhileLockedOrOnLegacy() {
        val max = WebSession.growthV1(start().withAccount { it.copy(premium=mapOf("alarm" to 5)) },t)
        assertNull(row(max)["starOffer"])
        assertNull(row(max).getValue("starDisplay").jsonObject["next"])
        assertNull(row(WebSession.growthV1(e.newGame(t,5),t))["starOffer"])
        val old = row(WebSession(Engine(RuleSet.play()),now=t))
        assertNull(old["starDisplay"])
        assertNull(old["starOffer"])
    }

    @Test fun introCountsAndCardPreviewsUseTheSameRulesAsTheShop() {
        val w = WebSession.growthV1(start(),t)
        val offers = rules.commerce
        val m = obj(w.bm(t))
        assertEquals(offers.rookieNow.toString(),m.s("rookieNow"))
        assertEquals(offers.rookieDaily.toString(),m.s("rookieDaily"))
        assertEquals(offers.rookieDays.toString(),m.s("rookieDays"))
        for ((item,n) in offers.starterTickets)
            assertEquals(n.toString(),m.getValue("starterItemCounts").jsonObject.s(item.name))
        val apps = obj(w.panel(t)).getValue("apps").jsonArray.map { it.jsonObject }
        assertTrue(apps.any { !it.getValue("owned").jsonPrimitive.boolean })
        assertTrue(apps.all { it.getValue("starDisplay").jsonObject.s("app")==it.s("id") })
        assertEquals(row(w)["starDisplay"],apps.single { it.s("id")=="alarm" }["starDisplay"])
    }
}
