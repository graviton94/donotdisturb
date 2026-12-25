package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** Experimental read-only choices. No purchase or ad is initiated here. */
internal class SpendAdvice(private val engine: Engine) {
    enum class Pick { Hold, Battery, Rescue, Boost }
    enum class Source { None, Ticket, Included, Ad, Data }
    data class Offer(val pick: Pick, val source: Source, val cost: Long = 0)
    private val shop = Shop(engine)
    private val hold = Offer(Pick.Hold, Source.None)
    private fun enabled(s: GameState) = engine.rules.commerceTrial && !s.challengeBoard && !engine.guideSwipe(s)

    fun choose(input: GameState, now: Long, recentSpamEnds: List<Boolean>, goal: String?,
               allowAd: Boolean, minuteIncome: BigInteger, reserve: Long = 0): Offer {
        if (!enabled(input)) return hold
        val s = engine.tick(input, now)
        val budget = s.account.credits - reserve.coerceIn(0L, s.account.credits.coerceAtLeast(0L))
        fun source(pick: Pick, item: CreditItem, ad: AdSlot): Offer {
            if ((s.account.tickets[item] ?: 0) > 0) return Offer(pick, Source.Ticket)
            if (shop.adsLeft(s,ad,now)>0) {
                if (shop.passActive(s,now)) return Offer(pick, Source.Included)
                if (allowAd) return Offer(pick, Source.Ad)
            }
            return if (budget>=item.price && shop.shopLeft(s,item,now)>0) Offer(pick, Source.Data, item.price) else hold
        }
        if (!engine.canSwipe(s,now)) return if (s.feverGaugeBp>=10000) hold
            else source(Pick.Battery,CreditItem.Battery,AdSlot.Battery)
        if (recentSpamEnds.size<10 || BoardTools.shieldMoveEstimate(engine,s,now)<BoardTools.shieldRecommendedMoves)
            return hold
        if (s.backup.lv(BackupItem.SpamFilter)<10 && recentSpamEnds.takeLast(10).count { it }>=2 &&
            now>=s.dndUntil && !BoardTools.shieldActive(engine.rules,s,now)) {
            if (BoardTools.shieldAvailable(engine.rules,s,now)) return Offer(Pick.Rescue,Source.Included)
            val cost = RunSpend.Action.Rescue.cost
            if (budget>=cost) return Offer(Pick.Rescue, Source.Data, cost)
        }
        if (goal == null || !engine.isOpenShopApp(s,goal) || engine.canBuy(s,goal) ||
            shop.boostActive(s,now) || (engine.feverActive(s,now) && s.feverSurge)) return hold
        val boost = source(Pick.Boost,CreditItem.Boost,AdSlot.Boost)
        if (boost.source == Source.Data && (minuteIncome.signum() <= 0 ||
                engine.appPrice(s,goal)-s.wallet <= minuteIncome)) return hold
        return boost
    }

    /** Only expose ranks unaffordable on the normal reset but immediately reachable with the extra files. */
    fun resetOptions(s: GameState, now: Long): List<BackupItem> {
        if (!enabled(s)) return emptyList()
        val boosted = RunSpend(engine).resetWithBoost(s,now) ?: return emptyList()
        val normal = Meta(engine).reset(s,now) ?: return emptyList()
        return BackupItem.entries.filter {
            engine.backupOpen(boosted,it) && engine.backupPriceExact(boosted,it)<=boosted.backup.filesExact &&
                engine.backupPriceExact(normal,it)>normal.backup.filesExact
        }
    }
}
