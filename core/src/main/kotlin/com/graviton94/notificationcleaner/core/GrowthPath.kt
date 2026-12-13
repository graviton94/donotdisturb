package com.graviton94.notificationcleaner.core

/** Shared growth rules. Current ranks are monotone within a run.
 * Only seal their high-water marks when a prestige replaces the app map. */
object GrowthPath {
    private val gates = listOf(10, 20, 35, 55, 80)
    private val tierUnits = listOf(2,3,3,4,5,5,6,7,9,10)
    private val weights = listOf(1,2,3,5,8)
    const val mutationRank = 100

    val chargeApps = setOf("search","settings","ai","green")
    fun charge(rules: RuleSet, id: String, stars: Int): Int =
        if (rules.starGaugeOverflow && rules.starMode.path && stars > 0 && id in chargeApps) rules.starChainChargeBp else 0

    fun required(star: Int) = gates[star - 1]
    fun units(tier: Int, star: Int) = tierUnits[tier - 1] * weights[star - 1]
    fun peak(s: GameState, id: String) = maxOf(s.account.rankRecords[id] ?: 0, s.appLevels[id] ?: 0)
    fun qualified(s: GameState, id: String, stars: Int) =
        id in s.appLevels && !s.challengeBoard && stars in 1..5 && peak(s,id) >= required(stars)

    fun cap(r: RuleSet, s: GameState): Int {
        if (!r.starMode.path || s.challengeBoard) return Int.MAX_VALUE
        val inherited = (s.backup.resets * 2L + s.backup.cloud.syncs * 6L).coerceIn(0L, 30L)
        val slope = if (r.starMode == StarMode.PathTen) 2L else 3L
        return (10L + slope * s.level + inherited).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }

    fun seal(r: RuleSet, s: GameState): Account {
        if (!r.starMode.path || s.challengeBoard) return s.account
        val records = s.account.rankRecords.toMutableMap()
        for ((id, rank) in s.appLevels) if (rank >= gates.first()) records[id] = maxOf(records[id] ?: 0, rank)
        return s.account.copy(rankRecords = records)
    }

    fun attendance(r: RuleSet, day: Int, deferred: Boolean): AttendReward {
        val base = r.attendanceBoard[day - 1]
        if (!r.starMode.path) return base
        return base.copy(starVouchers = when (day) {
            (if (r.starMode == StarMode.PathTen && !deferred) 1 else 3) -> 2
            10 -> 3
            20, 30 -> 5
            else -> 0
        })
    }
}
