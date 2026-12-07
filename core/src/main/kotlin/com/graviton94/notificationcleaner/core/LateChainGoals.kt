@file:kotlinx.serialization.UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO
import kotlinx.serialization.Serializable

@Serializable
data class LateChainGoal(
    val app: String,
    val level: Int,
    val quotedP: BigInteger,
    val qualifyingMoves: Int = 0,
)

internal object LateChainGoals {
    const val minLevel = 90
    const val requiredPhysicalBursts = 3

    private fun gap(engine: Engine, s: GameState): BigInteger =
        engine.rules.levelCeil(s.level + 1, s.backup.lv(BackupItem.FastBoot)) - s.runEarned

    fun current(engine: Engine, s: GameState): LateChainGoal? {
        val rules = engine.rules
        if (rules.lateChainGoalMoves <= 0 || s.challengeBoard || s.backup.cloud.syncs == 0 ||
            s.level < maxOf(minLevel, s.backup.bestLevel)) return null
        val left = gap(engine, s)
        if (left.signum() <= 0) return null
        val stored = s.lateChainGoal
        if (stored != null && stored.level == s.level && stored.quotedP >= left &&
            stored.qualifyingMoves in 0..rules.lateChainGoalMoves && Catalog.hasApp(stored.app) &&
            !engine.unlocked(s, stored.app)) return stored

        val goal = Catalog.forRules(rules).asSequence().filter { app ->
            val gate = rules.appUnlockLevel(app)
            gate > s.level && !engine.unlocked(s, app.id) && engine.unlocked(s.copy(level = gate), app.id)
        }.minByOrNull(rules::appUnlockLevel) ?: return null
        return LateChainGoal(goal.id, s.level, left)
    }

    data class Settlement(val state: GameState, val paid: BigInteger = ZERO)

    fun settle(engine: Engine, before: GameState, after: GameState, room: BigInteger): Settlement {
        // A normal level-up takes precedence and expires the old step without another award.
        if (after.level != before.level)
            return Settlement(if (after.lateChainGoal == null) after else after.copy(lateChainGoal = null))
        val goal = current(engine, before) ?: return Settlement(after)
        val required = engine.rules.lateChainGoalMoves
        val progress = goal.copy(qualifyingMoves = minOf(required, goal.qualifyingMoves + 1))
        val left = gap(engine, after)
        if (progress.qualifyingMoves < required || left > room || left > progress.quotedP || left.signum() <= 0)
            return Settlement(after.copy(lateChainGoal = progress))
        return Settlement(after.copy(wallet = after.wallet + left, runEarned = after.runEarned + left,
            level = after.level + 1, lateChainGoal = null), left)
    }
}
