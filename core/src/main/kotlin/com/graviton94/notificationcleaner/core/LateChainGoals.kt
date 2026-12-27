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
    val targetLevel: Int? = null,
)

internal object LateChainGoals {
    const val minLevel = 90
    const val requiredPhysicalBursts = 3
    private const val gateMilestones = 3
    private const val maxExtraSteps = 3
    private const val frontierMovesPerLevel = 120L
    private val finalApp = Catalog.apps.maxBy { it.unlockLevel }

    fun missingP(engine: Engine, s: GameState, targetLevel: Int): BigInteger =
        (engine.rules.levelCeil(targetLevel, s.backup.lv(BackupItem.FastBoot)) - s.runEarned).max(ZERO)

    /** Chains one goal takes: fewer with every cloud sync, so the last levels are not over weeks before the syncs are. */
    fun required(rules: RuleSet, s: GameState): Int = required(rules, s.backup.cloud.syncs)

    /** What a goal will take after the next sync, or null when that sync changes nothing. */
    fun afterSync(rules: RuleSet, s: GameState): Int? =
        required(rules, s.backup.cloud.syncs + 1).takeIf { it < required(rules, s) }

    private fun required(rules: RuleSet, syncs: Int): Int =
        rules.lateChainGoalMoves * (1 + (rules.lateChainGoalSyncs - syncs).coerceIn(0, maxExtraSteps))

    fun current(engine: Engine, s: GameState): LateChainGoal? {
        val rules = engine.rules
        if (rules.lateChainGoalMoves <= 0 || s.challengeBoard || s.backup.cloud.syncs == 0 ||
            s.level < maxOf(minLevel, s.backup.bestLevel)) return null
        val stored = s.lateChainGoal
        if (stored != null && Catalog.hasApp(stored.app) && !engine.unlocked(s, stored.app) &&
            stored.qualifyingMoves in 0..required(rules, s)) {
            val target = stored.targetLevel
            val gate = rules.appUnlockLevel(Catalog.app(stored.app))
            val valid = if (rules.lateProgressionPilot) target == gate && s.level in stored.level until gate
                else target == null && stored.level == s.level && stored.quotedP >= missingP(engine, s, s.level + 1)
            if (valid) return stored
        }

        val goal = nextApp(engine, s) ?: return null
        val target = rules.appUnlockLevel(goal).takeIf { rules.lateProgressionPilot }
        val left = missingP(engine, s, target ?: s.level + 1)
        return if (left.signum() > 0) LateChainGoal(goal.id, s.level, left, targetLevel = target) else null
    }

    private fun nextApp(engine: Engine, s: GameState): AppDef? =
        Catalog.forRules(engine.rules).asSequence().filter { app ->
            val gate = engine.rules.appUnlockLevel(app)
            gate > s.level && !engine.unlocked(s, app.id) && engine.unlocked(s.copy(level = gate), app.id)
        }.minByOrNull(engine.rules::appUnlockLevel)

    /** Level at which goals open in this run, or null when they are open now or no app is left to unlock. */
    fun opensAt(engine: Engine, s: GameState): Int? {
        if (engine.rules.lateChainGoalMoves <= 0 || s.challengeBoard || s.backup.cloud.syncs == 0) return null
        val from = maxOf(minLevel, s.backup.bestLevel)
        return from.takeIf { s.level < it && nextApp(engine, s) != null }
    }

    data class Settlement(val state: GameState, val paid: BigInteger = ZERO)

    fun settle(engine: Engine, before: GameState, after: GameState, room: BigInteger): Settlement {
        if (engine.rules.lateProgressionPilot) return settleGate(engine, before, after, room)
        // A normal level-up takes precedence and expires the old step without another award.
        if (after.level != before.level)
            return Settlement(if (after.lateChainGoal == null) after else after.copy(lateChainGoal = null))
        val goal = current(engine, before) ?: return Settlement(after)
        val required = required(engine.rules, before)
        val progress = goal.copy(qualifyingMoves = minOf(required, goal.qualifyingMoves + 1))
        val left = missingP(engine, after, after.level + 1)
        if (progress.qualifyingMoves < required || left > room || left > progress.quotedP || left.signum() <= 0)
            return Settlement(after.copy(lateChainGoal = progress))
        return Settlement(after.copy(wallet = after.wallet + left, runEarned = after.runEarned + left,
            level = after.level + 1, lateChainGoal = null), left)
    }

    private fun settleGate(engine: Engine, before: GameState, after: GameState, room: BigInteger): Settlement {
        val goal = current(engine, before) ?: return Settlement(after)
        val gate = requireNotNull(goal.targetLevel)
        if (after.level >= gate) return Settlement(after.copy(lateChainGoal = null))
        val needed = required(engine.rules, before)
        val count = minOf(needed, goal.qualifyingMoves + 1)
        val milestone = count * gateMilestones / needed
        val span = gate - goal.level
        val target = goal.level + (span * milestone + gateMilestones - 1) / gateMilestones
        val paid = missingP(engine, after, target).min(room).min(goal.quotedP).max(ZERO)
        val progress = after.copy(lateChainGoal = goal.copy(qualifyingMoves = count))
        val result = credit(engine, progress, paid)
        return if (result.state.level >= gate) result.copy(state = result.state.copy(lateChainGoal = null)) else result
    }

    fun frontier(engine: Engine, s: GameState, room: BigInteger, highestPhysicalRank: Int): Settlement {
        val rules = engine.rules
        val gate = rules.appUnlockLevel(finalApp)
        if (!rules.lateProgressionPilot || s.level < gate || s.backup.cloud.syncs == 0 ||
            (finalApp.id !in s.appLevels && finalApp.id !in s.account.collectedApps)) return Settlement(s)
        val anchor = minOf(s.level, maxOf(gate, s.backup.bestLevel))
        val boot = s.backup.lv(BackupItem.FastBoot)
        val gap = rules.levelCeil(anchor + 1, boot) - rules.levelCeil(anchor, boot)
        val steps = highestPhysicalRank.toLong() / 10
        val award = gap * BigInteger.valueOf(20 + 2 * steps) /
            BigInteger.valueOf(frontierMovesPerLevel * (20 + steps))
        return credit(engine, s, award.min(room).max(ZERO))
    }

    private fun credit(engine: Engine, s: GameState, paid: BigInteger): Settlement {
        if (paid.signum() <= 0) return Settlement(s)
        val total = s.runEarned + paid
        val level = engine.rules.levelFor(total, s.backup.lv(BackupItem.FastBoot))
        return Settlement(s.copy(wallet = s.wallet + paid, runEarned = total, level = maxOf(s.level, level)), paid)
    }
}
