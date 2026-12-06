package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO

internal data class NextAction(
    val kind: String,
    val id: String,
    val cost: BigInteger = ZERO,
    val gain: BigInteger = ZERO,
    val reason: String,
    val count: Int = 1,
)

internal class ActionForecast(private val engine: Engine, private val state: GameState) {
    private val clears = BigInteger.valueOf(engine.rules.referenceClearsPerMinute.toLong())
    val power: BigInteger by lazy { deckPower(state) }

    fun deckPower(s: GameState): BigInteger = if (s.active.isEmpty()) ZERO else
        engine.manualP(s, engine.deckValuation(s, clears)(s.active)) / BigInteger.valueOf(s.active.size.toLong())

    fun upgradeGain(id: String): Pair<BigInteger, BigInteger> {
        val rank = state.appLevels.getValue(id)
        if (rank == Int.MAX_VALUE) return ZERO to ZERO
        val after = state.copy(appLevels = state.appLevels + (id to rank + 1))
        val appGain = engine.appIncomePerMinute(after, id) - engine.appIncomePerMinute(state, id)
        val deckGain = if (id in state.active) deckPower(after) - power else ZERO
        return appGain to deckGain
    }

    /** Minimize estimated time to a purchase, including the P spent on the suggested rank. */
    fun upgradeToward(gap: BigInteger): NextAction? {
        var best: NextAction? = null
        var bestRemaining = gap
        var bestRate = power
        for (id in state.active) {
            val upgraded = engine.upgrade(state, id)
            if (upgraded === state) continue
            val cost = state.wallet - upgraded.wallet
            val rate = deckPower(upgraded)
            val remaining = gap + cost
            if (rate > power && remaining * bestRate < bestRemaining * rate) {
                best = NextAction("upgrade", id, cost, rate - power, "shorter_to_goal")
                bestRemaining = remaining
                bestRate = rate
            }
        }
        return best
    }

    fun spending(): List<NextAction> {
        if (state.wallet.signum() <= 0) return emptyList()
        val candidates = mutableListOf<NextAction>()
        fun add(kind: String, id: String, after: GameState, reason: String, count: Int = 1) {
            if (after === state) return
            val gain = deckPower(after) - power
            if (gain.signum() > 0) candidates += NextAction(kind, id, state.wallet - after.wallet, gain, reason, count)
        }
        for (id in state.active) {
            add("upgrade", id, engine.upgrade(state, id), "income_per_p")
            if (state.wallet >= engine.upgradeCost(state, id, 2)) {
                val (after, count) = engine.upgradeMany(state, id, 5)
                if (count > 1) add("upgrade", id, after, "income_per_p", count)
            }
            add("pro", id, engine.buyPro(state, id), "income_per_p")
        }
        for (app in Catalog.forRules(engine.rules)) {
            if (app.id !in state.appLevels) add("buy", app.id, engine.purchaseQuote(state, app.id, equip = true), "equip_on_buy")
        }
        val ranked = candidates.sortedWith { a, b ->
            (b.gain * a.cost).compareTo(a.gain * b.cost).takeIf { it != 0 }
                ?: b.gain.compareTo(a.gain).takeIf { it != 0 }
                ?: a.id.compareTo(b.id)
        }.distinctBy { it.kind to it.id }
        if (ranked.size >= 3) return ranked.take(3)

        // These tools alter board probabilities. The direct-clear model has no reliable P uplift for them.
        val utility = buildList {
            for (card in EventCard.entries) {
                val bought = engine.buyEvent(state, card)
                if (card in bought.equipped && bought !== state)
                    add(NextAction("card", card.name, state.wallet - bought.wallet, reason = "card_slot"))
            }
            for (assist in Assist.entries) {
                val bought = engine.buyAssist(state, assist)
                if (bought !== state) add(NextAction("assist", assist.name, state.wallet - bought.wallet, reason = "board_utility"))
            }
        }
        return (ranked + utility.sortedBy { it.cost }).take(3)
    }
}
