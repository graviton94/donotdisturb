import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

private enum class SwipeStage { Lv1_18, Lv19_57, Lv58_99, Lv100Plus }
private enum class SwipeEnergy { Battery, Guide, FreeEffect, Fever }
private enum class SwipeCycle { FirstRun, AfterReset, AfterSync }

private data class SwipeGroup(val stage: SwipeStage, val cycle: SwipeCycle, val energy: SwipeEnergy)
private class SwipeTotals {
    var swipes = 0
    var zeroP = 0
    var paid: BigInteger = BigInteger.ZERO
    var lost: BigInteger = BigInteger.ZERO
    var valuedSwipes = 0
    var equivalentData = BigDecimal.ZERO

    fun add(before: GameState, outcome: SwipeOutcome, engine: Engine) {
        val applied = outcome.earned - outcome.reserveAdded
        swipes++
        if (applied.signum() == 0) zeroP++
        paid += applied
        lost += outcome.capped
        // The reference varies with this specific state. Sample evenly to keep the audit cheap.
        if ((swipes - 1) % 16 != 0 || before.earnRate.signum() <= 0) return
        val reference = IncomeRewards.amount(before, engine.rules.warpMinutes * engine.rules.passiveYieldPermille)
        if (reference.signum() > 0) {
            valuedSwipes++
            equivalentData += (applied * CreditItem.Warp.price.toBigInteger()).toBigDecimal()
                .divide(reference.toBigDecimal(), MathContext.DECIMAL64)
        }
    }
}

private class SwipeValueTrace : DailyAudit {
    override val throughDay = 84
    val groups = linkedMapOf<SwipeGroup, SwipeTotals>()
    private var waitMs = 0L
    override fun batteryWait(from: Long, to: Long) { waitMs += to - from }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        val stage = when (before.level) {
            in 1..18 -> SwipeStage.Lv1_18
            in 19..57 -> SwipeStage.Lv19_57
            in 58..99 -> SwipeStage.Lv58_99
            else -> SwipeStage.Lv100Plus
        }
        val cycle = when {
            before.backup.cloud.syncs > 0 -> SwipeCycle.AfterSync
            before.backup.resets > 0 || before.backup.bestLevel > 0 -> SwipeCycle.AfterReset
            else -> SwipeCycle.FirstRun
        }
        val energy = when {
            outcome.fever -> SwipeEnergy.Fever
            engine.guideSwipe(before) -> SwipeEnergy.Guide
            before.freeSwipes > 0 -> SwipeEnergy.FreeEffect
            else -> SwipeEnergy.Battery
        }
        groups.getOrPut(SwipeGroup(stage, cycle, energy), ::SwipeTotals).add(before, outcome, engine)
    }
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
    fun waitingMs() = waitMs
}

fun swipeValueAudit(directory: File, seeds: Int) {
    require(screenOnly && simLiveRules && System.getenv().keys.none {
        it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES")
    })
    require(seeds > 0)
    val cases = Payer.entries.flatMap { payer -> (1L..seeds.toLong()).map { payer to it } }
    val rows = cases.parallelStream().map { (payer, seed) ->
        val trace = SwipeValueTrace()
        val timeline = playDays(seed, trace.throughDay, DayPlan(), true, payer = payer, audit = trace)
        val values = trace.groups.entries.sortedWith(compareBy({ it.key.stage }, { it.key.cycle }, { it.key.energy })).map { (key, totals) ->
            listOf(payer, seed, key.stage, key.cycle, key.energy, totals.swipes, totals.zeroP, totals.paid, totals.lost,
                totals.valuedSwipes, totals.equivalentData.toPlainString())
        }
        val activity = listOf(payer, seed, trace.waitingMs(), timeline.activeMin)
        values to activity
    }.toList()
    directory.mkdirs()
    csv(File(directory, "swipe-value.csv"),
        listOf("profile", "seed", "stage", "cycle", "energy", "swipes", "zero_p", "paid_p", "capped_p",
            "valued_swipes", "total_equivalent_data"), rows.asSequence().flatMap { it.first.asSequence() })
    csv(File(directory, "swipe-value-wait.csv"),
        listOf("profile", "seed", "battery_wait_ms", "active_min"), rows.asSequence().map { it.second })
}
