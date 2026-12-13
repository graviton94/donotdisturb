package com.graviton94.notificationcleaner.core

/** Opt-in single-action experiments. A rejected offer never advances the board or debits data. */
internal class RunSpend(private val engine: Engine) {
    enum class Action(val cost: Long) { Rescue(10), Surge(5), Boost(CreditItem.Boost.price) }

    companion object {
        const val feverBonusPermille = 500L
    }

    private val shop = Shop(engine)
    private fun enabled(s: GameState) = engine.rules.commerceTrial && !s.challengeBoard
    private fun physical(o: SwipeOutcome) = o.beats.count { it is Beat.Burst }

    // Both branches start from the exact same state, row, RNG and timestamp.
    // The caller commits only this outcome, or performs an ordinary swipe on rejection.
    fun trySwipe(s: GameState, row: Long, now: Long, action: Action, visuals: Boolean = false): SwipeOutcome? {
        if (!enabled(s) || s.account.credits < action.cost || engine.guideSwipe(s)) return null
        when (action) {
            Action.Rescue -> if (BoardTools.shieldActive(engine.rules,s,now) ||
                BoardTools.shieldAvailable(engine.rules,s,now) || now < s.dndUntil) return null
            Action.Surge -> if (!engine.feverActive(s,now) || s.feverSurge || shop.boostActive(s,now)) return null
            Action.Boost -> if (shop.boostActive(s,now) || (s.feverSurge && engine.feverActive(s,now)) ||
                (s.account.tickets[CreditItem.Boost] ?: 0) > 0) return null
        }
        val ordinary = engine.swipe(s,row,now,visuals) ?: return null
        val paid = when (action) {
            Action.Rescue -> {
                if (ordinary.beats.none { it is Beat.ChainEnd && it.reason == ChainEndReason.Spam }) return null
                shop.spend(s,action.cost)?.copy(runShieldUntil=now + BoardTools.shieldDurationMs)
            }
            Action.Surge -> shop.spend(s,action.cost)?.copy(feverSurge=true)
            Action.Boost -> shop.buyItem(s,CreditItem.Boost,now)
        } ?: return null
        val better = engine.swipe(paid,row,now,visuals) ?: return null
        if (better.state.wallet <= ordinary.state.wallet) return null
        if (action == Action.Rescue) {
            if (physical(better) <= physical(ordinary)) return null
        }
        return better
    }

    /** Only exchange data if the named goal actually becomes affordable and is purchased. */
    fun warpToApp(s: GameState, app: String, now: Long): GameState? {
        if (!enabled(s) || !engine.isOpenShopApp(s,app) || engine.canBuy(s,app) ||
            (s.account.tickets[CreditItem.Warp] ?: 0) > 0) return null
        val warped = shop.buyItem(s,CreditItem.Warp,now) ?: return null
        if (warped.wallet <= s.wallet || !engine.canBuy(warped,app)) return null
        return engine.buy(warped,app).takeIf { app in it.appLevels }
    }

    /** This offer only applies to the immediately confirmed factory reset. */
    fun resetWithBoost(s: GameState, now: Long): GameState? {
        if (!enabled(s) || s.account.backupBoost || (s.account.tickets[CreditItem.BackupBoost] ?: 0) > 0) return null
        val base = engine.backupFilesExact(s)
        if (base.signum() <= 0) return null
        val paid = shop.buyItem(s,CreditItem.BackupBoost,now) ?: return null
        val reset = Meta(engine).reset(paid,now) ?: return null
        return reset.takeIf { it.backup.filesExact > s.backup.filesExact + engine.applyPrestigePass(s,now,base) }
    }
}
