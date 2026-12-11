@file:kotlinx.serialization.UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO
import kotlinx.serialization.Serializable

@Serializable
data class LatePurchaseGoal(
    val app: String,
    val targetRank: Int? = null,
    val quotedP: BigInteger,
    val qualifyingMoves: Int = 0,
    val paidP: BigInteger = ZERO,
)

internal object LatePurchaseGoals {
    private const val milestones = 3
    private val lastApp = Catalog.apps.maxBy { it.unlockLevel }
    private val lateApps = Catalog.apps.filter { it.unlockLevel >= LateChainGoals.minLevel }

    fun current(engine: Engine, s: GameState): LatePurchaseGoal? {
        val rules = engine.rules
        if (rules.latePurchaseGoalMoves <= 0 || !rules.progressionV3 || s.challengeBoard || s.backup.cloud.syncs == 0 ||
            s.level < maxOf(LateChainGoals.minLevel, s.backup.bestLevel)) return null
        val stored = s.latePurchaseGoal
        if (stored != null && Catalog.hasApp(stored.app) && stored.quotedP.signum() > 0 &&
            stored.paidP in ZERO..stored.quotedP && stored.qualifyingMoves >= 0 && !reached(s, stored)) return stored

        val appGoal = if (lastApp.id in s.appLevels) null else lateApps.asSequence()
            .filter { it.id !in s.appLevels && engine.unlocked(s.copy(level = maxOf(s.level, rules.appUnlockLevel(it))), it.id) }
            .minByOrNull(rules::appUnlockLevel)
        val goal = if (appGoal != null) LatePurchaseGoal(appGoal.id, quotedP = ZERO) else {
            if (lastApp.id !in s.appLevels) return null
            val rankGoal = s.active.asSequence().filter { it != "mega" }.mapNotNull { id ->
                val rank = s.appLevels[id] ?: return@mapNotNull null
                val nextStep = 10 - rank % 10
                if (rank > Int.MAX_VALUE - nextStep) null else LatePurchaseGoal(id, rank + nextStep, ZERO)
            }.maxByOrNull { Catalog.app(it.app).tier } ?: return null
            rankGoal
        }
        val due = remaining(engine, s, goal)
        return if (due.signum() > 0) goal.copy(quotedP = due) else null
    }

    private fun reached(s: GameState, goal: LatePurchaseGoal): Boolean {
        val rank = s.appLevels[goal.app]
        return if (goal.targetRank == null) rank != null else rank == null || rank >= goal.targetRank
    }

    fun remaining(engine: Engine, s: GameState, goal: LatePurchaseGoal): BigInteger {
        if (reached(s, goal)) return ZERO
        val target = goal.targetRank
        return if (target == null) {
            val gate = engine.rules.appUnlockLevel(Catalog.app(goal.app))
            // The same P enters both yield and wallet, so the larger deficit sets the quote.
            val unlockDeficit = if (engine.unlocked(s, goal.app)) ZERO else LateChainGoals.missingP(engine, s, gate)
            unlockDeficit.max(engine.appPrice(s, goal.app) - s.wallet)
        } else {
            (engine.upgradeCost(s, goal.app, target - s.appLevels.getValue(goal.app)) - s.wallet).max(ZERO)
        }
    }

    data class Settlement(val state: GameState, val paid: BigInteger = ZERO, val rankGoal: Boolean = false)

    fun settle(engine: Engine, before: GameState, after: GameState, room: BigInteger): Settlement {
        val goal = current(engine, before) ?: return Settlement(after)
        val required = engine.rules.latePurchaseGoalMoves
        val count = goal.qualifyingMoves.coerceAtMost(required - 1) + 1
        val part = count * milestones / required
        val unlocked = goal.quotedP * BigInteger.valueOf(part.toLong()) / BigInteger.valueOf(milestones.toLong())
        val paid = (unlocked - goal.paidP).min(remaining(engine, after, goal)).min(room).max(ZERO)
        val total = after.runEarned + paid
        val level = if (paid == ZERO) after.level else engine.rules.levelFor(total, after.backup.lv(BackupItem.FastBoot))
        return Settlement(after.copy(wallet = after.wallet + paid, runEarned = total, level = maxOf(after.level, level),
            latePurchaseGoal = goal.copy(qualifyingMoves = count, paidP = goal.paidP + paid)), paid, goal.targetRank != null)
    }
}
