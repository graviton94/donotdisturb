package com.graviton94.notificationcleaner.core

private val FIVE = java.math.BigInteger.valueOf(5)

/**
 * The strongest deck the owned apps can make: the deck in play and the strongest single apps are each improved by swaps
 * and removals until none helps. One swap at a time (what ▲ shows) stops far earlier. Sets and a mutation at work stay.
 * An app only leaves an empty place behind when that is worth a fifth more: a level or two would have made it fit.
 * Null when it beats the deck in play by less than half a percent.
 */
internal fun Engine.bestDeck(s: GameState): Engine.DeckOffer? {
    if (s.challengeBoard || s.active.isEmpty() || s.appLevels.size <= 1) return null
    val value = deckValuation(s, java.math.BigInteger.valueOf(rules.referenceClearsPerMinute.toLong()))
    val guard = StarDeck(this, s)
    val sets = if (rules.starMode.hasSets) StarEvolution.setsFor(rules).filter { it.tier(s) > 0 } else emptyList()
    fun allowed(deck: List<String>) = canSetDeck(s, deck) && guard.lostMutation(deck) == null &&
        sets.none { it.tier(s.copy(active = deck)) < it.tier(s) }
    fun power(deck: List<String>) = deckIncome(s, value(deck), deck.size)
    val before = power(s.active)
    val strong = s.appLevels.keys.sortedByDescending { appIncomePerMinute(s, it) }
    val pool = (strong.take(maxSlots(s) + 8) + s.active).distinct()
    var best = s.active; var bestPower = before
    for (start in listOf(s.active, strong.take(maxSlots(s)))) {
        if (start !== s.active && !allowed(start)) continue
        var deck = start; var now = power(deck)
        for (pass in 0 until 4) {
            val was = now
            for (id in pool) {
                if (id in deck) continue
                for (i in 0..deck.size) {
                    val next = if (i == deck.size) deck + id else deck.toMutableList().also { it[i] = id }
                    val p = power(next)
                    if (p > now && allowed(next)) { deck = next; now = p; break }
                }
            }
            for (id in deck) { val next = deck - id; if (next.isEmpty()) break; val p = power(next); if (p > now + now / FIVE && allowed(next)) { deck = next; now = p } }
            if (now == was) break
        }
        if (now > bestPower) { best = deck; bestPower = now }
    }
    return Engine.DeckOffer(best, null, before, bestPower).takeIf { it.permille >= 5 }
}
