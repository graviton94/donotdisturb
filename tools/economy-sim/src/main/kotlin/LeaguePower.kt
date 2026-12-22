import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RankedBuild
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File

/** Growth score at the end of each day, the spread the weekly leagues are cut from. */
private class LeaguePowerAudit(private val name: String, private val seed: Int, private val engine: Engine) : DailyAudit {
    val rows = mutableListOf<List<Any?>>()
    override val throughDay = 0
    override fun endDay(day: Int, state: GameState) {
        val build = RankedBuild.of(state)
        rows += listOf(name, seed, day, state.level, RankedBuild.points(RankedBuild.strength(engine, build)))
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
}

fun leaguePower(out: File, seeds: Int, days: Int) {
    val cases = listOf(Payer.Free, Payer.Ads, Payer.Pass, Payer.Spend100).flatMap { payer -> (1..seeds).map { payer to it } }
    val results = cases.parallelStream().map { (payer, seed) ->
        val engine = Engine(simRules())
        val audit = LeaguePowerAudit(payer.name, seed, engine)
        playDays(seed.toLong(), days, DayPlan(), resets = true, payer = payer, audit = audit)
        audit.rows
    }.toList()
    csv(out, listOf("profile", "seed", "day", "level", "power"), results.asSequence().flatten())
}
