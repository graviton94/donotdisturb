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
    val currency: String = "P",
    val units: Long = 0,
    val replaces: String? = null,
)

internal class ActionForecast(private val engine: Engine, private val state: GameState) {
    private val clears = BigInteger.valueOf(engine.rules.referenceClearsPerMinute.toLong())
    val power: BigInteger by lazy { deckPower(state) }
    val deckUpgradeLines by lazy { DeckUpgrades.lines(engine, state) }
    val deckUpgradePilotOpen: Boolean get() = state.level >= 12 && deckUpgradeLines.isNotEmpty()
    private val goalCap by lazy { engine.swipePayoutRoom(state) * clears }

    fun protectedApp(): String? {
        val pinned = state.batteryGoalApp?.takeIf { engine.isBatteryGoal(state, it) }
        if (pinned != null || !deckUpgradePilotOpen) return pinned
        return engine.shopOrder(state).firstOrNull()?.id
    }

    fun deckPower(s: GameState): BigInteger = engine.deckPower(s)

    fun upgradeGain(id: String): Pair<BigInteger, BigInteger> {
        val rank = state.appLevels.getValue(id)
        if (!engine.canRank(state, id)) return ZERO to ZERO
        val after = state.copy(appLevels = state.appLevels + (id to rank + 1))
        val appGain = engine.appIncomePerMinute(after, id) - engine.appIncomePerMinute(state, id)
        val deckGain = if (id in state.active) deckPower(after) - power else ZERO
        return appGain to deckGain
    }

    fun scopeGain(quote: DeckUpgrades.Quote): BigInteger = deckPower(state.copy(deckUpgrades = quote.ranks)) - power

    val scopeActions: List<NextAction> by lazy {
        buildList {
            for (line in deckUpgradeLines) for (count in setOf(1, DeckUpgrades.ranksToStep(line.rank))) {
                val quote = DeckUpgrades.quote(engine, state, line, count) ?: continue
                if (quote.cost > state.wallet) continue
                val gain = scopeGain(quote)
                if (gain.signum() > 0) add(NextAction("deckUpgrade", line.id, quote.cost, gain, "income_per_p", count))
            }
        }
    }

    /** Minimize estimated time to a purchase, including the P spent on the suggested ranks. */
    fun upgradeToward(gap: BigInteger): NextAction? {
        if (gap.signum() <= 0 || power.signum() <= 0) return null
        var best: NextAction? = null
        var bestRemaining = gap
        val cap = if (deckUpgradePilotOpen) goalCap else null
        val baseline = if (cap == null) power else power.min(cap)
        if (baseline.signum() <= 0) return null
        var bestRate = baseline
        fun assess(candidate: NextAction) {
            val rawRate = power + candidate.gain
            val rate = if (cap == null) rawRate else rawRate.min(cap)
            val remaining = gap + candidate.cost
            if (rate > baseline && remaining * bestRate < bestRemaining * rate) {
                best = candidate.copy(gain = rate - baseline, reason = "shorter_to_goal")
                bestRemaining = remaining
                bestRate = rate
            }
        }
        for (id in state.active) {
            val upgraded = engine.upgrade(state, id)
            if (upgraded === state) continue
            assess(NextAction("upgrade", id, state.wallet - upgraded.wallet, deckPower(upgraded) - power, "shorter_to_goal"))
        }
        scopeActions.forEach(::assess)
        return best
    }

    fun scopeAdvancesGoal(action: NextAction, gap: BigInteger): Boolean {
        if (gap.signum() <= 0 || power.signum() <= 0) return false
        val baseline = power.min(goalCap)
        val gain = (power + action.gain).min(goalCap) - baseline
        return baseline.signum() > 0 && gain.signum() > 0 && action.cost * baseline < gap * gain
    }

    private val change = state.wallet * BigInteger.valueOf(engine.rules.adviceChangePermille.toLong()) / BigInteger.valueOf(1_000)

    // Only compare costs within the same currency. A free deck improvement is always actionable.
    private fun ranked(candidates: List<NextAction>) = candidates.sortedWith { a,b ->
        (b.gain * a.cost.max(change)).compareTo(a.gain * b.cost.max(change)).takeIf { it != 0 }
            ?: b.gain.compareTo(a.gain).takeIf { it != 0 }
            ?: a.id.compareTo(b.id)
    }.distinctBy { it.kind to it.id }

    val specials by lazy {
        val shop = Shop(engine)
        val options = mutableListOf<NextAction>()
        fun consider(kind: String, id: String, after: GameState?, currency: String, units: Long) {
            if (after == null) return
            val gain = (deckPower(after)-power).max(ZERO)
            options += NextAction(kind,id,gain=gain,reason=if (gain==ZERO) "conditional_effect" else "special_upgrade",
                currency=currency,units=units)
        }
        for (id in state.active) {
            val voucher = shop.useStarVoucher(state,id)
            if (voucher != null) consider("star",id,voucher,"ticket",(state.account.starVouchers-voucher.account.starVouchers).toLong())
            else shop.upgradePremium(state,id)?.let { consider("star",id,it,"data",state.account.credits-it.account.credits) }
            val trial = MutationTrials.start(engine.rules,state,id)
            if (trial != null) consider("mutation",id,trial,"trial",0)
            else consider("mutation",id,shop.researchMutation(state,id),"data",PrestigeExchange.researchCost)
        }
        options.groupBy { it.currency }.values.map { group ->
            group.sortedWith { a,b -> (b.gain * a.units.toBigInteger()).compareTo(a.gain * b.units.toBigInteger()) }.first()
        }.sortedByDescending { it.gain }
    }

    val swap by lazy {
        val value = engine.deckValuation(state,clears)
        val guard = StarDeck(engine,state)
        val sets = if (engine.rules.starMode.hasSets) StarEvolution.setsFor(engine.rules).filter { it.tier(state)>0 } else emptyList()
        var best: NextAction? = null
        for (id in state.appLevels.keys-state.active.toSet()) for (old in state.active + null) {
            val deck = if (old == null) state.active + id else state.active - old + id
            if (!engine.canSetDeck(state,deck) || guard.lostMutation(deck) != null) continue
            if (sets.any { it.tier(state.copy(active=deck)) < it.tier(state) }) continue
            val gain = engine.deckIncome(state,value(deck),deck.size) - power
            if (gain > (best?.gain ?: ZERO)) best = NextAction("deck",id,gain=gain,reason="free_swap",replaces=old)
        }
        best
    }

    val purchases by lazy { spending().filterNot { it.kind != "buy" && delaysApp(it) } }   // one piece of advice at a time: save for the app, or spend

    private val wantedPrice by lazy { engine.wantedApp(state)?.let { engine.appPrice(state, it.id) } }

    /** Would paying for this make the player wait longer for the app the shop puts first? */
    private fun delaysApp(action: NextAction): Boolean {
        val price = wantedPrice ?: return false
        if (state.wallet >= price) return state.wallet - action.cost < price
        val gap = price - state.wallet
        return (gap + action.cost) * power >= gap * (power + action.gain)
    }

    fun bestUpgrade(): NextAction? {
        val levels = purchases.firstOrNull { it.kind == "upgrade" || it.kind == "pro" }   // the most income per P: a cheap PRO comes before levels
        return (specials + listOfNotNull(levels)).maxByOrNull { it.gain }
    }

    fun spending(): List<NextAction> {
        if (state.wallet.signum() <= 0) return emptyList()
        val candidates = scopeActions.toMutableList()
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
        if (engine.rules.choiceBoard) {
            val limit = if (engine.rules.growthEdition == 1) Int.MAX_VALUE else 4096
            val (after,n) = engine.upgradeAll(state,limit)
            // Never advertise a partial batch as the final quote.
            if (n in 2 until limit) add("upgradeAll","all",after,"income_per_p",n)
        }
        val ranked = ranked(candidates)
        if (ranked.size >= 3) return ranked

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
        return (ranked + utility.sortedBy { it.cost })
    }
}
