package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.security.MessageDigest
import kotlinx.serialization.json.*

/** Local stale-click protection. Not a Play receipt or a server authorization. */
internal object ItemContract {
    data class Offer(val quoteId: String, val payment: String, val cost: Long, val reason: String?,
                     val benefit: BigInteger, val unit: String) {
        fun json() = buildJsonObject {
            put("quoteId",quoteId)
            put("payment",payment)
            put("costData",cost)
            put("canUse",reason==null)
            if (reason!=null) put("reason",reason)
            put("unit",unit)
            put("amount",benefit.toString())
            put("amountShort",short(benefit))
        }
    }

    fun offer(e: Engine, shop: Shop, s: GameState, item: CreditItem, now: Long): Offer? {
        if (e.rules.growthEdition!=1 || s.challengeBoard) return null
        val a=s.account
        val tickets=a.tickets[item] ?: 0
        val left=shop.shopLeft(s,item,now)
        val payment=if (tickets>0) "ticket" else "data"
        val cost=if (tickets>0) 0L else shop.price(item)
        val (benefit,unit)=when (item) {
            CreditItem.Warp -> shop.warpQuote(s).paid to "P"
            CreditItem.Battery -> minOf(e.rules.powerBankCells,Int.MAX_VALUE-s.energy).toBigInteger() to "cells"
            CreditItem.Overclock -> 60.toBigInteger() to "minutes"
            CreditItem.Boost -> e.rules.boostMinutes.toBigInteger() to "minutes"
            CreditItem.BackupBoost -> BigInteger.ONE to "reset"
        }
        val pass=a.speedPass
        val shadowed=item==CreditItem.Overclock && pass!=null && pass.speedPermille>=e.rules.overclockPermille &&
            a.speedPassUntil>now && a.speedPassUntil-maxOf(now,a.overclockUntil)>=60*60_000L
        val reason=when {
            shadowed -> "speed_covered"
            item==CreditItem.BackupBoost && a.backupBoost -> "already_active"
            benefit.signum()<=0 -> "no_gain"
            tickets<=0 && left<=0 -> "daily_limit"
            a.credits<cost -> "insufficient_data"
            else -> null
        }
        val generation=a.prestigeExchange?.generation ?: 0L
        val speedExpiry=if (item==CreditItem.Overclock) a.speedPassUntil else 0L
        val terms="item1:$speedExpiry:${a.itemSerial}:$generation:${dayOf(now)}:$item:$payment:$cost:$tickets:$left:$benefit"
        val id=MessageDigest.getInstance("SHA-256").digest(terms.toByteArray(Charsets.UTF_8)).toHexString()
        return Offer(id,payment,cost,reason,benefit,unit)
    }

    fun confirm(e: Engine,shop: Shop,s: GameState,item: CreditItem,now: Long,quoteId: String?): GameState? {
        val q=offer(e,shop,s,item,now) ?: return null
        if (q.reason!=null || q.quoteId!=quoteId || s.account.itemSerial==Long.MAX_VALUE) return null
        val next=(if (q.payment=="ticket") shop.useTicket(s,item,now) else shop.buyItem(s,item,now)) ?: return null
        return next.withAccount { it.copy(itemSerial=it.itemSerial+1) }
    }
}
