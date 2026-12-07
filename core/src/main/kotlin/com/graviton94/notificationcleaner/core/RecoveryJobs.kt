@file:kotlinx.serialization.UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO
import kotlinx.serialization.Serializable

@Serializable
enum class RecoveryJobKind(val id: String) { Mixed("mixed"), Fever("fever") }

@Serializable
enum class RecoveryJobReward(val id: String) { Points("p"), Swap("notification_swap"), Shield("spam_shield") }

@Serializable
data class RecoveryJobProgress(
    val kind: RecoveryJobKind,
    val cycle: Int,
    val targetApp: String,
    val bursts: Int = 0,
    val categories: Set<Category> = emptySet(),
    val feverUntil: Long = 0,
    val feverApps: Set<String> = emptySet(),
    val sampledP: BigInteger = ZERO,
    val sampledMoves: Int = 0,
    val paid: BigInteger? = null,
    val swapGranted: Boolean = false,
    val reward: RecoveryJobReward? = null,
)

internal object RecoveryJobs {
    const val minLevel = 90
    const val requiredBursts = 3
    const val requiredCategories = 2
    const val requiredFeverApps = 3

    data class Offer(val target: String, val kinds: List<RecoveryJobKind>)

    fun enabled(rules: RuleSet): Boolean = rules.recoveryJobPilot || rules.notificationSwapPilot || rules.spamShieldPilot

    fun reward(rules: RuleSet): RecoveryJobReward = when {
        rules.notificationSwapPilot -> RecoveryJobReward.Swap
        rules.spamShieldPilot -> RecoveryJobReward.Shield
        else -> RecoveryJobReward.Points
    }

    private fun spent(s: GameState) = (s.account.recoveryPaidCycle ?: -1) >= s.backup.cloud.syncs

    fun offer(engine: Engine, s: GameState, now: Long): Offer? {
        if (!enabled(engine.rules) || s.challengeBoard || s.recoveryJob != null ||
            s.backup.cloud.syncs < 1 || s.level < minLevel || !engine.resetSuggested(s) || spent(s)) return null
        val bestLevel = maxOf(s.level, s.backup.bestLevel)
        val target = Catalog.forRules(engine.rules).asSequence()
            .filter { engine.rules.appUnlockLevel(it) > bestLevel && !engine.unlocked(s, it.id) }
            .minByOrNull(engine.rules::appUnlockLevel) ?: return null
        val kinds = buildList {
            if (s.active.map { Catalog.app(it).category }.distinct().size >= requiredCategories) add(RecoveryJobKind.Mixed)
            if (s.active.size >= requiredFeverApps &&
                (s.feverGaugeBp >= 10_000 || engine.feverActive(s, now))) add(RecoveryJobKind.Fever)
        }
        return kinds.takeIf { it.isNotEmpty() }?.let { Offer(target.id, it) }
    }

    fun start(engine: Engine, s: GameState, kind: RecoveryJobKind, now: Long): GameState? {
        val offer = offer(engine, s, now) ?: return null
        if (kind !in offer.kinds) return null
        return s.copy(recoveryJob = RecoveryJobProgress(kind, s.backup.cloud.syncs, offer.target, reward = reward(engine.rules)))
    }

    data class Settlement(val state: GameState, val paid: BigInteger = ZERO)

    fun goalsMet(job: RecoveryJobProgress): Boolean = when (job.kind) {
        RecoveryJobKind.Mixed -> job.bursts >= requiredBursts && job.categories.size >= requiredCategories
        RecoveryJobKind.Fever -> job.feverApps.size >= requiredFeverApps
    }

    fun settle(engine: Engine, s: GameState, beats: List<Beat>, fever: Boolean, directP: BigInteger, room: BigInteger): Settlement {
        val job = s.recoveryJob ?: return Settlement(s)
        if (!enabled(engine.rules) || s.challengeBoard || job.paid != null ||
            job.cycle != s.backup.cloud.syncs || spent(s)) return Settlement(s)
        if (goalsMet(job)) return pay(engine, s, job, room)
        val apps = beats.filterIsInstance<Beat.Burst>().mapNotNull { if (it.row.kind == RowKind.App) it.row.app else null }
        if (apps.isEmpty()) return Settlement(s)
        val progressed = when (job.kind) {
            RecoveryJobKind.Mixed -> {
                if (fever) return Settlement(s)
                job.copy(bursts = (job.bursts + apps.size).coerceAtMost(requiredBursts),
                    categories = job.categories + apps.map { Catalog.app(it).category })
            }
            RecoveryJobKind.Fever -> {
                if (!fever) return Settlement(s)
                val window = if (job.feverUntil == s.feverUntil) job else
                    job.copy(feverUntil = s.feverUntil, feverApps = emptySet(), sampledMoves = 0, sampledP = ZERO)
                if (apps.all { it in window.feverApps }) return Settlement(s)
                window.copy(feverApps = window.feverApps + apps)
            }
        }
        if (progressed == job) return Settlement(s)
        val updated = progressed.copy(sampledMoves = progressed.sampledMoves + 1, sampledP = progressed.sampledP + directP)
        if (!goalsMet(updated)) return Settlement(s.copy(recoveryJob = updated))
        return pay(engine, s.copy(recoveryJob = updated), updated, room)
    }

    private fun pay(engine: Engine, s: GameState, job: RecoveryJobProgress, room: BigInteger): Settlement {
        val reward = job.reward ?: reward(engine.rules)
        if (reward != RecoveryJobReward.Points) {
            val swap = reward == RecoveryJobReward.Swap
            return Settlement(s.copy(recoveryJob = job.copy(paid = ZERO, swapGranted = swap, reward = reward)).withAccount {
                val completed = it.copy(recoveryPaidCycle = job.cycle)
                if (swap) completed.copy(notificationSwapUnlocked = true, notificationSwapChargeCycle = job.cycle) else completed
            })
        }
        val fourMinutes = if (job.sampledMoves > 0)
            job.sampledP * BigInteger.valueOf(4L * engine.rules.referenceClearsPerMinute) /
                BigInteger.valueOf(job.sampledMoves.toLong()) else ZERO
        val levelGap = engine.rules.levelCeil(s.level + 1, s.backup.lv(BackupItem.FastBoot)) - s.runEarned
        val paid = fourMinutes.min(levelGap / BigInteger.valueOf(3)).min(room).max(ZERO)
        if (paid.signum() <= 0) return Settlement(s)
        val next = s.copy(wallet = s.wallet + paid, runEarned = s.runEarned + paid, recoveryJob = job.copy(paid = paid))
            .withAccount { it.copy(recoveryPaidCycle = job.cycle) }
        return Settlement(next, paid)
    }
}
