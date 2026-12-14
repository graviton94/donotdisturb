package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class ItemContractTest {
    private val now=100*DAY_MS
    private val e=Engine(RuleSet.growthV1())
    private val base=e.newGame(now,5).withAccount { it.copy(credits=1000,creditsFree=1000) }
    private fun obj(body: String)=Json.parseToJsonElement(body).jsonObject
    private fun offer(w: WebSession,id: String,at: Long=now)=obj(w.bm(at))["items"]!!.jsonArray
        .single { it.jsonObject["id"]==JsonPrimitive(id) }.jsonObject["itemOffer"]!!.jsonObject
    private fun quote(w: WebSession,id: String)=offer(w,id)["quoteId"]!!.jsonPrimitive.content
    private fun refused(response: String) {
        val x=obj(response)
        assertEquals(JsonPrimitive(false),x["ok"])
        assertEquals(JsonPrimitive("item_requote"),x["reason"])
        assertNull(x["itemReceipt"])
    }

    @Test fun lastTicketReplayCannotFallThroughToData() {
        val w=WebSession.growthV1(base.withAccount { it.copy(tickets=mapOf(CreditItem.Battery to 1)) },now)
        val key=quote(w,"Battery")
        assertEquals(JsonPrimitive("ticket"),offer(w,"Battery")["payment"])
        refused(w.buyItem("Battery",now))
        refused(w.buyItem("Boost",now,key))
        val receipt=obj(w.buyItem("Battery",now,key))["itemReceipt"]!!.jsonObject
        assertEquals(JsonPrimitive(1),receipt["ticketsPaid"])
        assertEquals(JsonPrimitive(0),receipt["dataPaid"])
        assertEquals(JsonPrimitive(e.rules.powerBankCells),receipt["cells"])
        val reload=WebSession.growthV1(SaveCodec.decode(w.saveChecked()),now)
        refused(reload.buyItem("Battery",now,key))
        assertEquals(1000L,reload.state.account.credits)
        val next=quote(reload,"Battery")
        assertNotEquals(key,next)
        val paid=obj(reload.buyItem("Battery",now,next))["itemReceipt"]!!.jsonObject
        assertEquals(JsonPrimitive(CreditItem.Battery.price),paid["dataPaid"])
        refused(reload.buyItem("Battery",now,next))
        assertEquals(1000L-CreditItem.Battery.price,reload.state.account.credits)
    }

    @Test fun paidQuoteCannotConsumeFreshTicketOrCrossDayOrReset() {
        val w=WebSession.growthV1(base,now)
        val key=quote(w,"Boost")
        val withTicket=WebSession.growthV1(base.withAccount { it.copy(tickets=mapOf(CreditItem.Boost to 1)) },now)
        refused(withTicket.buyItem("Boost",now,key))
        assertEquals(1,withTicket.state.account.tickets[CreditItem.Boost])
        val newRun=WebSession.growthV1(base.withAccount { it.copy(prestigeExchange=PrestigeExchangeInventory(generation=1)) },now)
        refused(newRun.buyItem("Boost",now,key))
        refused(w.buyItem("Boost",now+DAY_MS,key))
        assertEquals(1000L,w.state.account.credits)
    }

    @Test fun receiptsMatchAllFiveActualGrants() {
        for (item in CreditItem.entries) {
            val w=WebSession.growthV1(base.copy(earnRate=1000.toBigInteger()),now)
            val q=offer(w,item.name)
            assertEquals(JsonPrimitive(true),q["canUse"],item.name)
            val applied=obj(w.buyItem(item.name,now,q.getValue("quoteId").jsonPrimitive.content))
            val receipt=applied.getValue("itemReceipt").jsonObject
            assertEquals(JsonPrimitive(item.price),receipt["dataPaid"])
            assertEquals(1000-item.price,w.state.account.credits)
            when(item) {
                CreditItem.Warp -> assertEquals(q["amount"],receipt["paidP"])
                CreditItem.Battery -> assertEquals(e.rules.powerBankCells,w.state.energy-base.energy)
                CreditItem.BackupBoost -> assertTrue(w.state.account.backupBoost)
                CreditItem.Boost -> assertEquals(now+e.rules.boostMinutes*60_000L,w.state.account.boostUntil)
                CreditItem.Overclock -> assertEquals(now+3_600_000L,w.state.account.overclockUntil)
            }
            refused(w.buyItem(item.name,now,q.getValue("quoteId").jsonPrimitive.content))
            assertEquals(1L,w.state.account.itemSerial)
        }
    }

    @Test fun emptyWarpIsBlockedAndChangingValueRequiresANewQuote() {
        val empty=WebSession.growthV1(base.copy(earnRate=java.math.BigInteger.ZERO),now)
        assertEquals(JsonPrimitive("no_gain"),offer(empty,"Warp")["reason"])
        refused(empty.buyItem("Warp",now,quote(empty,"Warp")))
        val a=WebSession.growthV1(base.copy(earnRate=1.toBigInteger()),now)
        val b=WebSession.growthV1(base.copy(earnRate=2.toBigInteger()),now)
        assertNotEquals(quote(a,"Warp"),quote(b,"Warp"))
        refused(b.buyItem("Warp",now,quote(a,"Warp")))
        assertEquals(base.wallet,b.state.wallet)
        assertEquals(1000L,b.state.account.credits)
    }

    @Test fun sameTicketCountAfterReplenishmentCannotReviveOldOffer() {
        val initial=base.withAccount { it.copy(tickets=mapOf(CreditItem.Overclock to 1)) }
        val w=WebSession.growthV1(initial,now)
        val key=quote(w,"Overclock")
        assertTrue(obj(w.buyItem("Overclock",now,key))["ok"]!!.jsonPrimitive.boolean)
        val restored=SaveCodec.decode(w.saveChecked()).withAccount { it.copy(tickets=initial.account.tickets) }
        val again=WebSession.growthV1(restored,now)
        refused(again.buyItem("Overclock",now,key))
        assertEquals(1,again.state.account.tickets[CreditItem.Overclock])
    }

    @Test fun strongerPassCannotSellACompletelyOverlappedHourOrCountItTwice() {
        val shop=Shop(e)
        val values=obj(WebSession.growthV1(base,now).bm(now))["passValues"]!!.jsonObject
        val monthly=values.getValue("month").jsonObject
        assertEquals(JsonPrimitive(true),monthly["overclockCounted"])
        assertTrue(monthly["dataEquivalent"]!!.jsonPrimitive.long>monthly["dataTotal"]!!.jsonPrimitive.long)
        for (pass in SpeedPass.entries) {
            val row=values.getValue(pass.name).jsonObject
            assertEquals(JsonPrimitive(false),row["overclockCounted"])
            assertEquals(row["dataTotal"],row["dataEquivalent"])
            assertEquals(row["valueXDataOnly"],row["valueX"])
            val active=shop.buySpeedPass(base,now,pass)
            for (n in 0..1) {
                val w=WebSession.growthV1(active.withAccount { it.copy(tickets=mapOf(CreditItem.Overclock to n)) },now)
                val q=offer(w,"Overclock")
                val before=w.state.account
                assertEquals(JsonPrimitive("speed_covered"),q["reason"])
                refused(w.buyItem("Overclock",now,q["quoteId"]!!.jsonPrimitive.content))
                assertEquals(before.credits,w.state.account.credits)
                assertEquals(before.tickets,w.state.account.tickets)
                assertEquals(JsonPrimitive(true),offer(w,"Overclock",active.account.speedPassUntil)["canUse"])
            }
        }
    }

    @Test fun legacyStillWorksAndGrowthHonorsLimitsAndChallenge() {
        val old=WebSession(Engine(RuleSet.live()),base,now)
        assertTrue(obj(old.buyItem("Battery",now))["ok"]!!.jsonPrimitive.boolean)
        val item=CreditItem.Battery
        val capped=base.withAccount { it.copy(shopDay=dayOf(now),shopUses=mapOf(item to item.daily)) }
        val w=WebSession.growthV1(capped,now)
        assertEquals(JsonPrimitive("daily_limit"),offer(w,item.name)["reason"])
        refused(w.buyItem(item.name,now,quote(w,item.name)))
        val ticket=WebSession.growthV1(capped.withAccount { it.copy(tickets=mapOf(item to 1)) },now)
        assertTrue(offer(ticket,item.name)["canUse"]!!.jsonPrimitive.boolean)
        val q=quote(ticket,item.name)
        assertTrue(obj(ticket.challengeStartV2(now))["ok"]!!.jsonPrimitive.boolean)
        refused(ticket.buyItem(item.name,now,q))
    }
}
