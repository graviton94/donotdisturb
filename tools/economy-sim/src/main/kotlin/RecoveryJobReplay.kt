import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.RecoveryJobKind
import com.graviton94.notificationcleaner.core.RecoveryJobs
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SaveCodec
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
    val initial = listOf(
        "reset" to chooseDeck(spendBackup(spendCloud(checkNotNull(meta.reset(save, start)))), DeckPolicy.Synergy),
        "stay" to save,
        "job" to jobState,
        "job_focus" to jobState,
    )
    val rows = initial.map { (arm, initialState) ->
        var state = initialState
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
        while (t < end) {
            val nextCharge = if (engine.canSwipe(state, t) || state.feverGaugeBp >= 10_000) t
                else maxOf(state.nextChargeAt, t + 1)
            t = controls.next(t, 3_000L, nextCharge) ?: break
            state = engine.startFever(engine.tick(state, t), t)
            val call = state.rows.firstOrNull { it.kind == RowKind.Call }
            val standard = call?.id ?: engine.bestTarget(state, t) ?: continue
            val target = if (arm == "job_focus" && call == null) recoveryTarget(engine, state, t) ?: standard else standard
            val result = engine.swipe(state, target, t) ?: continue
            if (target != standard) goalSwipes++
            controls.dispatched(t, result)
            swipes++
            paid += result.recoveryPaid
            earned += result.walletPaid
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
            if (targetAppBuyMs == null && offer.target in after.appLevels) targetAppBuyMs = t - start
            if (purchases.isNotEmpty() || result.beats.any { it is Beat.LevelUp }) {
                val refreshed = chooseDeck(after, DeckPolicy.Synergy)
                if (refreshed.active != state.active) deckChanges++
                state = refreshed
            } else state = after
        }
        val gap = engine.rules.levelCeil(state.level + 1, state.backup.lv(BackupItem.FastBoot)) - state.runEarned
        listOf(arm, initialState.level, state.level, minutes, swipes, earned, clipped, kind.id, paid, doneMs, goalSwipes,
            offer.target, targetAppBuyMs, firstBuy, firstBuyMs, lastAppBuyMs, deckChanges, state.active.joinToString("|"),
            engine.unlocked(state, lastApp.id), lastApp.id in state.appLevels, initialState.earnRate, state.runEarned, gap)
    }
    csv(output, listOf("arm", "start_level", "end_level", "minutes", "swipes", "paid_p", "clipped_p", "offered_job", "job_p",
        "job_completed_ms", "goal_swipes", "target_app", "target_app_bought_ms", "first_app_bought", "first_app_bought_ms",
        "last_app_bought_ms", "deck_changes", "end_deck",
        "last_app_unlocked", "last_app_owned", "starting_rate_p_per_min", "ending_run_p", "next_level_gap_p"), rows.asSequence())
}
