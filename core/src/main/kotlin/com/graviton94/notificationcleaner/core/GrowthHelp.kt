package com.graviton94.notificationcleaner.core

import java.math.BigInteger

/** Helpers for the buttons that do many things at once. They never pay for something the player would not pick by hand. */

/** The app worth saving for: the first one in the shop that makes the deck stronger as bought. None on the first run, which has its own guide. */
internal fun Engine.wantedApp(s: GameState): AppDef? =
    if (s.challengeBoard || s.backup.resets == 0 && s.backup.cloud.syncs == 0) null
    else shopOrder(s).firstOrNull()?.takeIf { helpsAtOnce(s, it.id) }

/**
 * [Engine.upgradeAll] that does not eat the P meant for [wantedApp]: with enough in hand it spends only what is over the
 * price, otherwise it buys the levels that bring the app closer (they pay for themselves before the app would be reached).
 */
internal fun Engine.upgradeSaving(s: GameState): Pair<GameState, Int> {
    val price = wantedApp(s)?.let { appPrice(s, it.id) } ?: return upgradeAll(s)
    if (s.wallet >= price) {
        val (next, n) = upgradeAll(s.copy(wallet = s.wallet - price))
        return if (n == 0) s to 0 else next.copy(wallet = next.wallet + price) to n
    }
    fun sooner(from: GameState, to: GameState) = (price - to.wallet) * deckPower(from) < (price - from.wallet) * deckPower(to)
    val (all, n) = upgradeAll(s)
    if (n == 0 || sooner(s, all)) return all to n
    var at = s; var count = 0
    val open = s.active.toMutableList()
    while (open.isNotEmpty() && count < 500) {
        val id = open.minWith(compareBy({ at.appLevels.getValue(it) }, { upgradePrice(at, it) }))
        val next = upgrade(at, id)
        if (next === at || !sooner(at, next)) open -= id else { at = next; count++ }
    }
    return at to count
}

/** Nothing bought in this run beats a reset now: the first one, a run that has slowed down, or half as many files again as ever earned. */
internal fun Engine.resetFirst(s: GameState, filesNow: BigInteger): Boolean = !s.challengeBoard && s.level >= rules.resetLevel && filesNow.signum() > 0 &&
    (s.backup.resets == 0 || resetSuggested(s) || filesNow * BigInteger.TWO >= s.backup.lifetimeExact)

/** Apps this player had before, open and paid for from what is in hand: the ones that help now, and any that cost next to nothing. */
internal fun Engine.appsToRebuy(s: GameState): List<String> {
    if (s.challengeBoard || s.backup.resets == 0 && s.backup.cloud.syncs == 0) return emptyList()
    val had = CollectionRewards.owned(s)
    var left = s.wallet
    return openShopApps(s).filter { it.id in had }.map { it.id to appPrice(s, it.id) }.sortedBy { it.second }.filter { (id, price) ->
        (price <= left && (price * BigInteger.valueOf(50) <= s.wallet || helpsAtOnce(s, id))).also { if (it) left -= price }
    }.map { it.first }
}

internal fun Engine.rebuyApps(s: GameState): GameState = appsToRebuy(s).fold(s) { at, id -> buy(at, id, true) }

/** Factory resets of the whole account: `backup.resets` starts again at 0 with every cloud sync. */
internal fun everResets(s: GameState): Long = maxOf(s.prestigeRhythm.paidResets.toLong(), s.backup.resets.toLong(),
    s.account.achievementWideCounts[Achievement.FirstReset.name]?.min(BigInteger.valueOf(Int.MAX_VALUE.toLong()))?.toLong()
        ?: s.account.achievementCounts[Achievement.FirstReset.name] ?: 0L)
