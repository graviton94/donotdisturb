import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File
import java.math.BigInteger.ZERO

private class SyncDecisionAudit(private val through: Int, private val resetInstead: Boolean) : DailyAudit {
    override val throughDay = 0
    var decision: Pair<GameState, Long>? = null
        private set
    private var day = 0
    private var decisionDay = 0
    private var capped = false
    private var canResetNow = false
    private var firstSyncDay: Int? = null
    private var triedSyncs = 0
    private var resetsBeforeSync = 0
    private var activeMs = 0L
    private var firstWallMs: Long? = null
    private var firstAppMs: Long? = null
    private var firstUpgradeMs: Long? = null
    private var firstSyncMs: Long? = null
    private var firstResetFiles = ZERO
    private var firstBackupRanks: Int? = null
    private var closedP = ZERO
    private var earnedGb = ZERO
    private var action: String? = null
    var summary: List<Any?>? = null
        private set

    override fun startSession(day: Int, state: GameState, now: Long) { this.day = day }

    override fun alternativeToSync(engine: Engine, state: GameState, now: Long): PrestigeChoice? {
        if (decision == null) {
            if (state.backup.cloud.syncs == 0 || day + 7 > through) return null
            decision = state to now
            decisionDay = day
            capped = engine.cloudGbExact(state, now) == engine.rules.repeatGbCeiling(state.backup.cloud.syncs)
            canResetNow = state.level >= engine.rules.resetLevel && engine.backupFilesExact(state).signum() > 0
        }
        if (!resetInstead || resetsBeforeSync > 0) return null
        return if (state.level >= engine.rules.resetLevel && engine.backupFilesExact(state).signum() > 0)
            PrestigeChoice.Reset else PrestigeChoice.Hold
    }

    override fun activeTime(elapsedMs: Long) {
        if (decision != null && summary == null) activeMs += elapsedMs
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        val source = decision?.first ?: return
        if (action == null || summary != null) return
        if (firstWallMs == null && state.level >= maxOf(source.backup.bestLevel, source.level)) firstWallMs = activeMs
    }

    override fun shopSpend(before: GameState, after: GameState) {
        if (decision == null || summary != null) return
        val ranksBought = after.backup.items.values.sum() - before.backup.items.values.sum()
        if (firstBackupRanks == null && ranksBought > 0) firstBackupRanks = ranksBought
        if (firstAppMs == null && after.appLevels.keys.any { it !in before.appLevels }) firstAppMs = activeMs
        if (firstUpgradeMs == null && before.appLevels.any { (id, level) -> (after.appLevels[id] ?: 0) > level })
            firstUpgradeMs = activeMs
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        if (kind == "sync") {
            triedSyncs++
            if (firstSyncDay == null) firstSyncDay = day
        }
        val source = decision ?: return
        if (summary != null) return
        if (action == null) {
            check(kind == if (resetInstead) "reset" else "sync")
            action = kind
            if (kind == "reset") firstResetFiles = after.backup.filesExact - before.backup.filesExact
        }
        closedP += before.runEarned
        if (kind == "reset" && firstSyncMs == null) resetsBeforeSync++
        if (kind != "sync") return
        if (firstSyncMs == null) firstSyncMs = now - source.second
        earnedGb += after.backup.cloud.gbExact - before.backup.cloud.gbExact
    }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit

    override fun endDay(day: Int, state: GameState) {
        val source = decision ?: return
        if (summary != null || day != decisionDay + 7) return
        val points = closedP + state.runEarned - source.first.runEarned
        summary = listOf(decisionDay, source.first.backup.bestLevel.coerceAtLeast(source.first.level),
            source.first.backup.cloud.syncs, capped, canResetNow,
            firstResetFiles, firstBackupRanks ?: 0, firstAppMs, firstUpgradeMs, firstWallMs, firstSyncMs, earnedGb,
            if (points.signum() > 0) RuleSet.log10(points) else 0.0)
    }

    override fun finished() = summary != null
    fun scope(): List<Any?> = listOf(firstSyncDay, triedSyncs)
}

fun syncOrResetAudit(output: File, days: Int, seeds: Int) {
    require(screenOnly && simLiveRules && simRules().progressionV3 && days > 7 && seeds > 0)
    val cases = Payer.entries.flatMap { profile -> (1..seeds).map { profile to it } }
    val results = cases.parallelStream().map { (profile, seed) ->
        val sync = SyncDecisionAudit(days, false)
        val reset = SyncDecisionAudit(days, true)
        playDays(seed.toLong(), days, DayPlan(), resets = true, payer = profile, audit = sync)
        playDays(seed.toLong(), days, DayPlan(), resets = true, payer = profile, audit = reset)
        check(sync.decision == reset.decision) { "Unpaired source save: $profile/$seed" }
        listOf("sync_now" to sync, "reset_and_invest" to reset).map { (policy, audit) ->
            listOf(profile.name, seed, policy, audit.decision != null) + audit.scope() + (audit.summary ?: List(13) { null })
        }
    }.toList()
    csv(output, listOf("profile", "seed", "policy", "opportunity", "first_sync_day", "syncs_observed", "decision_day",
        "wall_level", "syncs_before", "capped", "can_reset_now",
        "reset_files", "first_backup_ranks", "first_app_active_ms", "first_app_upgrade_active_ms", "wall_active_ms",
        "first_sync_elapsed_ms", "seven_day_paid_gb", "seven_day_log10_new_p"), results.asSequence().flatten())
}
