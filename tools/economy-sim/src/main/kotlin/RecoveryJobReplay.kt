import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.BoardTools
import com.graviton94.notificationcleaner.core.ChainEndReason
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.LateChainGoals
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.RecoveryJobKind
import com.graviton94.notificationcleaner.core.RecoveryJobs
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SaveCodec
import com.graviton94.notificationcleaner.core.account
import java.io.File
import java.math.BigInteger

/** Chase visible missing categories/apps rather than inspecting the stream of falling rows. */
private fun recoveryTarget(engine: Engine, s: GameState, now: Long): Long? {
    val job = s.recoveryJob ?: return null
    if (RecoveryJobs.goalsMet(job)) return null
    val fever = engine.feverActive(s, now)
    if (fever != (job.kind == RecoveryJobKind.Fever)) return null
    val seenThisFever = job.feverApps.takeIf { s.feverUntil == job.feverUntil }.orEmpty()
    return (1 until s.rows.lastIndex).firstNotNullOfOrNull { position ->
        val above = s.rows[position - 1]
        val below = s.rows[position + 1]
        val app = above.app ?: return@firstNotNullOfOrNull null
        if (above.kind != RowKind.App || below.kind != RowKind.App || below.app != app ||
            above.count + below.count < engine.rules.threshold) return@firstNotNullOfOrNull null
        val advances = when (job.kind) {
            RecoveryJobKind.Mixed -> Catalog.app(app).category !in job.categories
            RecoveryJobKind.Fever -> app !in seenThisFever
        }
        s.rows[position].id.takeIf { advances }
    }
}

private enum class ShieldTiming { Off, Immediate, Playable }

private data class RecoveryReplayArm(
    val name: String,
    val engine: Engine,
    val initial: GameState,
    val focus: Boolean = false,
    val swap: Boolean = false,
    val shield: ShieldTiming = ShieldTiming.Off,
)

/** Fixed-input policy for comparing the reward with an equally long stay in the same run. */
fun recoveryJobReplay(input: File, output: File, minutes: Int) {
    require(simLiveRules && screenOnly && minutes > 0)
    val engine = Engine(simRules())
    val meta = Meta(engine)
    val save = SaveCodec.decode(input.readText())
    val start = save.lastActiveSwipeAt
    require(start >= 0)
    val offer = checkNotNull(RecoveryJobs.offer(engine, save, start)) { "The save has no eligible recovery job" }
    val kind = if (RecoveryJobKind.Mixed in offer.kinds) RecoveryJobKind.Mixed else offer.kinds.first()
    val jobState = checkNotNull(RecoveryJobs.start(engine, save, kind, start))
    val arms = listOf(
        RecoveryReplayArm("reset", engine, chooseDeck(spendBackup(spendCloud(checkNotNull(meta.reset(save, start)))), DeckPolicy.Synergy)),
        RecoveryReplayArm("stay", engine, save),
        RecoveryReplayArm("job", engine, jobState),
        RecoveryReplayArm("job_focus", engine, jobState, focus = true),
    )
    runRecoveryReplay(arms, output, start, minutes, offer.target, kind)
}

fun boardToolsReplay(input: File, output: File, minutes: Int, filledBattery: Boolean) {
    require(simLiveRules && screenOnly && minutes > 0)
    val rules = simRules()
    val charge = Engine(rules)
    val original = SaveCodec.decode(input.readText())
    val save = if (filledBattery) original.copy(energy = charge.energyCap(original), nextChargeAt = 0, powerBankReserve = 0)
        else original
    val start = save.lastActiveSwipeAt
    require(start >= 0)
    val control = Engine(rules.copy(recoveryJobPilot = false))
    val swap = Engine(rules.copy(notificationSwapPilot = true))
    val shield = Engine(rules.copy(spamShieldPilot = true))
    val both = Engine(rules.copy(notificationSwapPilot = true, spamShieldPilot = true))
    val offer = checkNotNull(RecoveryJobs.offer(swap, save, start))
    val kind = if (RecoveryJobKind.Mixed in offer.kinds) RecoveryJobKind.Mixed else offer.kinds.first()
    fun job(engine: Engine) = checkNotNull(RecoveryJobs.start(engine, save, kind, start))
    val arms = listOf(
        RecoveryReplayArm("stay", control, save),
        RecoveryReplayArm("swap", swap, job(swap), swap = true),
        RecoveryReplayArm("shield_now", shield, job(shield), shield = ShieldTiming.Immediate),
        RecoveryReplayArm("shield_ready", shield, job(shield), shield = ShieldTiming.Playable),
        RecoveryReplayArm("both_ready", both, job(both), swap = true, shield = ShieldTiming.Playable),
    )
    runRecoveryReplay(arms, output, start, minutes, offer.target, kind)
}

fun lateChainReplay(input: File, output: File, minutes: Int) {
    require(simLiveRules && screenOnly && minutes > 0)
    val save = SaveCodec.decode(input.readText())
    val rules = simRules().copy(megaBurstBonusPilot = true)
    val legacy = rules.copy(lateProgressionPilot = false)
    val fast = Engine(legacy.copy(lateChainGoalMoves = 12))
    val goal = checkNotNull(LateChainGoals.current(fast, save))
    val arms = listOf(
        RecoveryReplayArm("bounded", Engine(legacy.copy(lateChainGoalMoves = 0)), save),
        RecoveryReplayArm("goal_12", fast, save),
        RecoveryReplayArm("goal_24", Engine(legacy.copy(lateChainGoalMoves = 24)), save),
    ) + if (rules.lateProgressionPilot)
        listOf(RecoveryReplayArm("app_gates", Engine(rules.copy(lateChainGoalMoves = 24)), save)) else emptyList()
    runRecoveryReplay(arms, output, save.lastActiveSwipeAt, minutes, goal.app, kind = null)
}

fun prestigeCarryReplay(input: File, output: File, minutes: Int) {
    require(simLiveRules && screenOnly && minutes > 0)
    val save = SaveCodec.decode(input.readText())
    val start = save.lastActiveSwipeAt
    require(start >= 0)
    val rules = simRules()
    require(rules.lateProgressionPilot)
    val arms = listOf(false, true).map { carry ->
        val engine = Engine(rules.copy(prestigeCarryPilot = carry))
        val reset = checkNotNull(engine.factoryReset(save, start))
        val next = chooseDeck(spendBackup(spendCloud(reset)), DeckPolicy.Synergy)
        RecoveryReplayArm(if (carry) "carry" else "control", engine, next)
    }
    check(arms.last().initial.prestigeRhythm.replayCarryP.signum() > 0)
    runRecoveryReplay(arms, output, start, minutes, lastApp.id, kind = null, carryAudit = true)
}

private fun runRecoveryReplay(arms: List<RecoveryReplayArm>, output: File, start: Long, minutes: Int,
    goal: String, kind: RecoveryJobKind?, carryAudit: Boolean = false) {
    val rows = arms.map { arm ->
        val engine = arm.engine
        val meta = Meta(engine)
        var state = arm.initial
        var t = start
        val end = start + 60_000L * minutes
        val controls = SessionControls(start, end)
        var swipes = 0
        var firstBuy: String? = null
        var firstBuyMs: Long? = null
        var doneMs: Long? = null
        var paid = BigInteger.ZERO
        var earned = BigInteger.ZERO
        var clipped = BigInteger.ZERO
        var deckChanges = 0
        var lastAppBuyMs: Long? = null
        var targetAppBuyMs: Long? = null
        var goalSwipes = 0
        var swaps = 0
        var swapMs: Long? = null
        var shieldMs: Long? = null
        var shieldActions = 0
        var physical3Plus = 0
        var spamEnds = 0
        var lateGoalPaid = BigInteger.ZERO
        var lateGoalPayments = 0
        var firstLateGoalMs: Long? = null
        var carryPaid = BigInteger.ZERO
        var wallReachedMs: Long? = null
        while (t < end) {
            val pairBeforeWait = if (arm.swap) engine.notificationSwapOptions(state).firstOrNull { it.burstContacts >= 2 } else null
            val nextCharge = if (pairBeforeWait != null || engine.canSwipe(state, t) || state.feverGaugeBp >= 10_000) t
                else maxOf(state.nextChargeAt, t + 1)
            t = controls.next(t, 3_000L, nextCharge) ?: break
            state = engine.startFever(engine.tick(state, t), t)
            if (arm.shield != ShieldTiming.Off &&
                (arm.shield == ShieldTiming.Immediate || BoardTools.shieldMoveEstimate(engine, state, t) >= BoardTools.shieldRecommendedMoves)) {
                BoardTools.startShield(engine.rules, state, t)?.let {
                    state = it
                    shieldMs = t - start
                }
            }
            val call = state.rows.firstOrNull { it.kind == RowKind.Call }
            val pair = if (arm.swap && call == null) engine.notificationSwapOptions(state).firstOrNull { it.burstContacts >= 2 } else null
            val exchange = pair?.let { engine.swapNotifications(state, it.first, it.second, t) }
            val result = if (exchange != null) {
                swaps++
                swapMs = t - start
                exchange
            } else {
                val standard = call?.id ?: engine.bestTarget(state, t) ?: continue
                val target = if (arm.focus && call == null) recoveryTarget(engine, state, t) ?: standard else standard
                if (target != standard) goalSwipes++
                engine.swipe(state, target, t) ?: continue
            }
            controls.dispatched(t, result)
            swipes++
            if (BoardTools.shieldActive(engine.rules, state, t)) shieldActions++
            if (result.beats.count { it is Beat.Burst } >= 3) physical3Plus++
            if (result.beats.filterIsInstance<Beat.ChainEnd>().lastOrNull()?.reason == ChainEndReason.Spam) spamEnds++
            paid += result.recoveryPaid
            if (result.lateChainPaid.signum() > 0) {
                lateGoalPaid += result.lateChainPaid
                lateGoalPayments++
                if (firstLateGoalMs == null) firstLateGoalMs = t - start
            }
            earned += result.walletPaid
            carryPaid += result.prestigeCarryPaid
            if (wallReachedMs == null && result.state.prestigeRhythm.wallReachedMs > 0)
                wallReachedMs = result.state.prestigeRhythm.wallReachedMs
            clipped += result.capped
            if (state.recoveryJob?.paid == null && result.state.recoveryJob?.paid != null) doneMs = t - start
            state = meta.record(result.state, result, t)
            val (after, purchases) = spend(state, DeckPolicy.Synergy)
            val firstAdded = (after.appLevels.keys - state.appLevels.keys).firstOrNull()
            if (firstBuy == null && firstAdded != null) {
                firstBuy = firstAdded
                firstBuyMs = t - start
            }
            if (lastAppBuyMs == null && lastApp.id in after.appLevels) lastAppBuyMs = t - start
            if (targetAppBuyMs == null && goal in after.appLevels) targetAppBuyMs = t - start
            if (purchases.isNotEmpty() || result.beats.any { it is Beat.LevelUp }) {
                val refreshed = chooseDeck(after, DeckPolicy.Synergy)
                if (refreshed.active != state.active) deckChanges++
                state = refreshed
            } else state = after
        }
        val gap = engine.rules.levelCeil(state.level + 1, state.backup.lv(BackupItem.FastBoot)) - state.runEarned
        val common = listOf(arm.name, arm.initial.level, state.level, minutes, swipes, earned, clipped, kind?.id, paid, doneMs, goalSwipes,
            goal, targetAppBuyMs, firstBuy, firstBuyMs, lastAppBuyMs, deckChanges, state.active.joinToString("|"),
            engine.unlocked(state, lastApp.id), lastApp.id in state.appLevels, arm.initial.earnRate, state.runEarned, gap,
            arm.initial.energy, swaps, swapMs, shieldMs, shieldActions, physical3Plus, spamEnds, state.account.notificationSwapUnlocked)
        when {
            carryAudit -> common + listOf(arm.initial.prestigeRhythm.wallLevel, wallReachedMs,
                arm.initial.prestigeRhythm.replayCarryP, carryPaid, state.prestigeRhythm.replayCarryP)
            kind == null -> common + listOf(lateGoalPayments, lateGoalPaid, firstLateGoalMs, engine.unlocked(state, goal))
            else -> common
        }
    }
    val fields = listOf("arm", "start_level", "end_level", "minutes", "swipes", "paid_p", "clipped_p", "offered_job", "job_p",
        "job_completed_ms", "goal_swipes", "target_app", "target_app_bought_ms", "first_app_bought", "first_app_bought_ms",
        "last_app_bought_ms", "deck_changes", "end_deck",
        "last_app_unlocked", "last_app_owned", "starting_rate_p_per_min", "ending_run_p", "next_level_gap_p", "starting_energy",
        "swap_count", "swap_ms", "shield_ms", "shield_actions", "physical_3_plus", "spam_ends", "swap_unlocked")
    val extras = when {
        carryAudit -> listOf("wall_level", "wall_reached_active_ms", "initial_carry_p", "carry_p", "carry_remaining_p")
        kind == null -> listOf("late_goal_payments", "late_goal_p", "first_late_goal_ms", "target_app_unlocked")
        else -> emptyList()
    }
    csv(output, fields + extras, rows.asSequence())
}
