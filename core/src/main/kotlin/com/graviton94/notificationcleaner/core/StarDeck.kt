package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** Never inspects the upcoming board or the RNG. Only swaps members needed by the chosen set. */
internal class StarDeck(private val engine: Engine, private val state: GameState) {
    private val value by lazy {
        engine.deckValuation(state, BigInteger.valueOf(engine.rules.referenceClearsPerMinute.toLong()))
    }
    fun power(deck: List<String>) = engine.manualP(state, value(deck)) / deck.size.toBigInteger()

    val sustain = state.active.filter { it in listOf("food","pay","phone","game_dash") }
    fun candidate(set: StarSet, tier: Int, keepSustain: Boolean = false): List<String>? {
        if (!engine.rules.starMode.hasSets || state.challengeBoard || tier !in 1..2 || set !in StarEvolution.setsFor(engine.rules)) return null
        val targets = set.targets(tier)
        val required = set.members.take(targets.size)
        if (required.indices.any { state.account.stars(required[it]) < targets[it] || required[it] !in state.appLevels }) return null
        return fit(required,keepSustain)
    }

    fun pairs(sets: List<StarSet>, keepSustain: Boolean): List<String>? {
        if (state.challengeBoard || !engine.rules.starMode.hasSets || sets.isEmpty() ||
            sets.any { it !in StarEvolution.setsFor(engine.rules) }) return null
        val targets = sets.flatMap { it.members.zip(it.targets(1)) }
        if (targets.any { (id,n) -> id !in state.appLevels || state.account.stars(id)<n }) return null
        return fit(targets.map { it.first }.distinct(),keepSustain)
    }

    private fun fit(required: List<String>, keepSustain: Boolean): List<String>? {
        if (required.size > engine.maxSlots(state)) return null
        val active = state.active
        val missing = required - active.toSet()
        val remove = (active.size + missing.size - engine.maxSlots(state)).coerceAtLeast(0)
        val optional = (active - required.toSet()).filterNot { keepSustain && it in sustain }
        var best: List<String>? = null
        var score = BigInteger.valueOf(-1)
        val out = mutableSetOf<String>()
        fun visit(start: Int) {
            if (out.size == remove) {
                val additions = missing.iterator()
                val deck = active.map { if (it in out) additions.next() else it } + additions.asSequence().toList()
                if (!engine.canSetDeck(state, deck)) return
                val v = power(deck)
                if (v > score) { best = deck; score = v }
                return
            }
            for (i in start..optional.size-(remove-out.size)) {
                out.add(optional[i])
                visit(i+1)
                out.remove(optional[i])
            }
        }
        visit(0)
        return best
    }
}

/** Counts opportunities, not promised income or effective gauge after saturation. */
internal class SetHistory {
    private data class Touch(val bursts: Int, val spam: Boolean, val gaugeEligible: Boolean)
    private val recent = ArrayDeque<Touch>()
    private var key = ""
    fun record(run: String, o: SwipeOutcome, free: Boolean) {
        if (key != run) { recent.clear(); key = run }
        if (recent.size == 30) recent.removeFirst()
        val kind = o.beats.filterIsInstance<Beat.Swiped>().firstOrNull()?.row?.kind
        recent.addLast(Touch(o.beats.count { it is Beat.Burst }, kind == RowKind.Spam || kind == RowKind.Call, !free && !o.fever && o.beats.none { it is Beat.Swapped }))
    }
    fun size(run: String) = if (run == key) recent.size else 0
    fun hits(run: String, set: StarSet) = if (key != run) 0 else recent.count {
        when (set) {
            StarEvolution.chain -> it.bursts >= 3
            StarEvolution.fever -> it.gaugeEligible && it.bursts >= 2
            StarEvolution.guard, StarEvolution.phoneGuard -> it.gaugeEligible && it.spam
            else -> false
        }
    }
}
