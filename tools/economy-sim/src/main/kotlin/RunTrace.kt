import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.math.BigInteger
import java.math.BigInteger.ZERO
import java.util.Locale

/**
 * One row per run between prestiges: its P, the best of every earlier run, and the share each source paid.
 * The last payouts decide a run's P, so the shares name what made a late jump.
 */
internal class RunTrace {
    private val paid = mutableMapOf<String, BigInteger>()
    private var number = 0
    private var startedAt = START_MS
    private var best = 0.0
    val rows = mutableListOf<String>()

    private fun add(source: String, p: BigInteger) {
        if (p.signum() > 0) paid.merge(source, p, BigInteger::add)
    }

    fun swipe(outcome: SwipeOutcome) {
        add("chain_goal", outcome.lateChainPaid)
        add("frontier", outcome.frontierChainPaid)
        add("catch_up", outcome.catchUpPaid)
        val direct = outcome.earned - outcome.catchUpPaid
        // The beats hold what each part offered before the whole-swipe multipliers. Split the final pay by the same shares.
        var removed: Beat.Swiped? = null
        var bursts = ZERO
        for (beat in outcome.beats) when (beat) {
            is Beat.Swiped -> removed = beat
            is Beat.Burst -> bursts += beat.earned
            else -> Unit
        }
        val row = removed?.row
        val special = when {
            row?.event == EventCard.Otp -> "otp"
            row?.event == EventCard.Lotto -> "lotto"
            row?.event == EventCard.Birthday -> "birthday"
            row?.kind == RowKind.Call -> "call"
            else -> null
        }
        val card = if (special == null) ZERO else checkNotNull(removed).earned
        val offered = bursts + outcome.megaBonusOffered + (removed?.earned ?: ZERO)
        if (offered.signum() <= 0) return add("board", direct)
        val mega = direct * outcome.megaBonusOffered / offered
        val drawn = direct * card / offered
        add("mega", mega)
        if (special != null) add(special, drawn)
        add("board", direct - mega - drawn)
    }

    fun payment(source: String, before: GameState, after: GameState) = add(when {
        source == "offline" -> "offline"
        source.startsWith("ad") -> "ad"
        source.endsWith("warp") -> "warp"
        else -> "claims"
    }, after.runEarned - before.runEarned)

    /** [state] is the last one of the run: a prestige has not cleared it yet. */
    fun close(ending: String, state: GameState, now: Long) {
        number++
        val p = if (state.runEarned.signum() > 0) RuleSet.log10(state.runEarned) else 0.0
        fun n(value: Double) = String.format(Locale.ROOT, "%.3f", value)
        fun day(ms: Long) = n((ms - START_MS) / 86_400_000.0)
        val shares = sources.map { source ->
            val amount = paid[source] ?: ZERO
            if (state.runEarned.signum() <= 0) "0" else (amount * BigInteger.valueOf(1_000) / state.runEarned).toString()
        }
        rows += (listOf(number, ending, day(startedAt), day(now), n(state.runActiveMs / 60_000.0), state.level, n(p), n(best),
            n(if (number == 1) 0.0 else p - best), n(if (state.earnRate.signum() > 0) RuleSet.log10(state.earnRate) else 0.0),
            n(if (state.bestSwipe.signum() > 0) RuleSet.log10(state.bestSwipe) else 0.0)) + shares).joinToString(",")
        best = maxOf(best, p)
        paid.clear()
        startedAt = now
    }

    companion object {
        private const val START_MS = 1_000_000L
        private val sources = listOf("board", "mega", "otp", "lotto", "birthday", "call", "catch_up", "offline", "ad", "warp",
            "claims", "chain_goal", "frontier")
        val header = "run,ending,start_day,end_day,active_minutes,level,p_log10,earlier_best_log10,jump_digits,rate_log10," +
            "best_swipe_log10," + sources.joinToString(",") { "${it}_permille" }
    }
}
