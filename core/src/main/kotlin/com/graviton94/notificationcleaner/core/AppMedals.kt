package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/**
 * A medal for every app, by how often it burst on the main board: the long goal after the first month (12-25).
 * It adds no rule and no strength. Four medals, then a star for every further [STAR_STEP] bursts, so it never runs out.
 */
object AppMedals {
    val goals = listOf(50L, 300L, 1_000L, 3_000L)
    private const val STAR_STEP = 3_000L
    private val prizes = listOf(CollectionReward(pieces = 1), CollectionReward(pieces = 1), CollectionReward(data = 10, pieces = 2), CollectionReward(data = 30, pieces = 3))
    private val starPrize = CollectionReward(pieces = 1)

    fun tier(bursts: Long): Int = if (bursts < goals.last()) goals.count { bursts >= it }
        else (goals.size + (bursts - goals.last()) / STAR_STEP).coerceAtMost(Mastery.MAX_TIER).toInt()
    /** The count that earns the [tier]th medal or star. */
    fun goal(tier: Int): Long = if (tier <= goals.size) goals[tier - 1] else goals.last() + STAR_STEP * (tier - goals.size)
    fun prize(tier: Int): CollectionReward = prizes.getOrElse(tier - 1) { starPrize }
    fun total(s: GameState): Int = s.account.appBursts.entries.sumOf { if (Catalog.hasApp(it.key)) tier(it.value) else 0 }

    data class Up(val app: String, val tier: Int, val prize: CollectionReward)

    /** Counts one main-board swipe and pays the medals it earned at once: there is nothing to go and collect. */
    fun record(s: GameState, o: SwipeOutcome, shop: Shop): Pair<GameState, List<Up>> {
        if (s.challengeBoard) return s to emptyList()
        val hits = o.beats.filterIsInstance<Beat.Burst>().groupingBy { it.valueApp }.eachCount()
        if (hits.isEmpty()) return s to emptyList()
        val old = s.account.appBursts
        val next = old + hits.mapValues { (app, n) -> (old[app] ?: 0L).let { if (Long.MAX_VALUE - it < n) Long.MAX_VALUE else it + n } }
        val ups = hits.keys.flatMap { app -> (tier(old[app] ?: 0L) + 1..tier(next.getValue(app))).map { Up(app, it, prize(it)) } }
        return ups.fold(s.withAccount { it.copy(appBursts = next) }) { paid, up -> up.prize.grant(paid, shop) } to ups
    }

    fun ups(list: List<Up>) = buildJsonArray {
        list.forEach { add(buildJsonObject { put("app", it.app); put("tier", it.tier); put("pieces", it.prize.pieces); put("data", it.prize.data) }) }
    }

    fun json(s: GameState) = buildJsonObject {
        CollectionRewards.owned(s).filter(Catalog::hasApp).forEach { app ->
            val now = s.account.appBursts[app] ?: 0L
            val t = tier(now)
            val prize = prize(t + 1)
            putJsonObject(app) {
                put("now", now); put("tier", t); put("goal", goal(t + 1)); put("from", if (t == 0) 0L else goal(t))
                put("pieces", prize.pieces); put("data", prize.data)
            }
        }
    }
}
