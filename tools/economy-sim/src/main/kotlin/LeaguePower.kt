import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RankedBuild
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import java.io.File

/** Growth score at the end of each day, the spread the weekly leagues are cut from. Counted as the rankings count it: on the ranked rules, with the strongest growth so far, so a reset costs nothing. */
private class LeaguePowerAudit(private val payer: Payer, private val seed: Int) : DailyAudit {
    private val ranked = RankedBuild.engine()
    private var best: GameState? = null
    private var power = -1
    val rows = mutableListOf<List<Any?>>()
    val builds = mutableListOf<String>()
    override val throughDay = 0

    private fun keep(state: GameState) {
        // Through the server's own check: it refuses growth the game could not hold, and must never refuse a real account.
        val build = RankedBuild.decode(RankedBuild.encode(RankedBuild.of(state)))
        val now = RankedBuild.power(ranked, build)
        if (now > power) { power = now; best = build }
    }
    override fun endDay(day: Int, state: GameState) {
        keep(state)
        rows += listOf(payer, seed, day, state.level, power)
        if (day in BUILD_DAYS) builds += listOf(payer, seed, day, RankedBuild.encode(best!!)).joinToString("\t")
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = keep(before)

    private companion object { val BUILD_DAYS = setOf(1, 3, 7, 14, 28, 56, 84) }
}

/**
 * power.csv for league_thresholds.py and the builds of a few days for contest-fairness. A case is written when its last
 * day is played and an earlier output is continued, so a long run can be stopped and started again. Output of another
 * build is refused: its accounts grew on other rules.
 */
fun leaguePower(directory: File, seeds: Int, days: Int, payers: List<Payer>) {
    require(simRules() == RuleSet.growthV1()) { "Ranked play knows the growth rules only: use league-power.sh" }
    directory.mkdirs()
    val code = File(Engine::class.java.protectionDomain.codeSource.location.toURI())
    val stamp = "days=$days;code=" + java.security.MessageDigest.getInstance("SHA-256").digest(code.readBytes()).joinToString("") { "%02x".format(it) }
    val parameters = File(directory, "parameters.txt")
    if (!parameters.exists()) parameters.writeText(stamp)
    require(parameters.readText() == stamp) { "$directory holds another build or number of days: choose a new directory" }
    val power = File(directory, "power.csv")
    val builds = File(directory, "builds.tsv")
    if (!power.exists()) power.writeText("profile,seed,day,level,power\n")
    val done = power.readLines().drop(1).map { it.split(",") }.filter { it[2].toInt() == days }.map { it[0] to it[1].toInt() }.toSet()
    val cases = (1..seeds).flatMap { seed -> payers.map { it to seed } }.filter { (payer, seed) -> payer.name to seed !in done }
    cases.parallelStream().forEach { (payer, seed) ->
        val began = System.nanoTime()
        val audit = LeaguePowerAudit(payer, seed)
        playDays(seed.toLong(), days, DayPlan(), resets = true, payer = payer, audit = audit)
        synchronized(power) {
            builds.appendText(audit.builds.joinToString("") { "$it\n" })
            power.appendText(audit.rows.joinToString("") { it.joinToString(",") + "\n" })
            println("$payer seed $seed: day $days at ${audit.rows.last()[4]} points, ${(System.nanoTime() - began) / 1_000_000_000}s")
        }
    }
}
