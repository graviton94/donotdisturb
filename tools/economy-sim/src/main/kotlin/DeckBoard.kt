import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

private const val BLOCK = 40            // swipes summed into one sample, long enough to outlive a chain's echo
private const val WARM_UP = 60
private val reference = BigInteger.valueOf(20)

/**
 * What a build really earns: hint swipes on a board of its own while level, ranks, wallet, battery and records stand still.
 * Fever starts whenever it is ready. Two decks of one build share the seed, so equal boards cancel out.
 */
internal class FrozenBoard(private val engine: Engine, build: GameState, seed: Long) {
    private var now = 20_797L * 86_400_000L + 9 * 3_600_000L
    private val still = build.copy(prestigeRhythm = PrestigeRhythm(), runActiveMs = 0, energy = engine.energyCap(build), powerBankReserve = 0,
        nextChargeAt = 0, saleNext = false, boostNext = false, batteryGoalApp = null)
    private var s = engine.restoreBoard(still.copy(rows = engine.newGame(now, seed).rows, rng = seed, nextId = 100, pattern = emptyList(),
        feverGaugeBp = 0, feverUntil = 0, rhythm = Rhythm(), swipes = maxOf(build.swipes, 60), lastBurstP = BigInteger.ZERO, echoSwipes = 0))
    val blocks = mutableListOf<Double>()

    init { repeat(WARM_UP) { step() } }

    fun run(swipes: Int): FrozenBoard { repeat(swipes / BLOCK) { blocks += (1..BLOCK).sumOf { step() } / BLOCK }; return this }
    val mean get() = blocks.average()

    private fun step(): Double {
        if (s.feverGaugeBp >= 10_000 && !engine.feverActive(s, now)) s = engine.startFever(s, now)
        val outcome = checkNotNull(engine.swipe(s, checkNotNull(engine.playHint(s, now).id), now))
        now += if (engine.feverActive(outcome.state, now)) 2_000L else 4_000L
        s = outcome.state.copy(level = still.level, runEarned = still.runEarned, wallet = still.wallet, appLevels = still.appLevels, active = still.active,
            energy = still.energy, powerBankReserve = 0, nextChargeAt = 0, earnRate = still.earnRate, bestSwipe = still.bestSwipe,
            prestigeRhythm = still.prestigeRhythm, runActiveMs = 0, regionCleared = still.regionCleared, categoryCleared = still.categoryCleared,
            whyStacks = still.whyStacks, saleNext = false)
        return outcome.earned.toDouble()
    }
}

/** Real change of P per swipe from deck [a] to deck [b] of one build, and its standard error, both as a share of [a]. */
internal fun realChange(engine: Engine, build: GameState, a: List<String>, b: List<String>, seed: Long, most: Int): Pair<Double, Double> {
    val before = FrozenBoard(engine, build.copy(active = a), seed)
    val after = FrozenBoard(engine, build.copy(active = b), seed)
    var swipes = 2_000
    while (true) {
        before.run(swipes); after.run(swipes)
        val ratio = after.mean / before.mean
        val gaps = before.blocks.zip(after.blocks) { x, y -> y - ratio * x }
        val error = sqrt(gaps.sumOf { it * it } / gaps.size / gaps.size) / before.mean
        val change = ratio - 1
        // Stop when it is clear on which side of the 5% line the change lies.
        if (abs(abs(change) - .05) > 2.5 * error || before.blocks.size * BLOCK >= most) return change to error
        swipes = before.blocks.size * BLOCK
    }
}

/** Mean of the apps' values at the reference pace, without any correction for size. */
private fun plainMean(engine: Engine, build: GameState, deck: List<String>): Double =
    engine.manualP(build, engine.deckValuation(build, reference)(deck)).toDouble() / deck.size

/** Builds a first day leaves behind, from every way of playing it. */
internal fun firstDayBuilds(rules: RuleSet, seeds: Int): List<Pair<String, GameState>> =
    listOf(DayStyle.Novice, DayStyle.Careful, DayStyle.Collector).flatMap { style -> (1L..seeds).map { style to it } }.parallelStream()
        .map { (style, seed) ->
            val run = FirstDayRun(rules, style, seed).play(171)
            listOf(20, 50, 90, 130, 170).map { at -> "$style-$seed-$at" to run.states[at] }
        }.toList().flatten()

/** Builds of a daily player on the same rules, the first time a session starts at or above each level. */
internal fun laterBuilds(seeds: Int, days: Int, levels: List<Int>): List<Pair<String, GameState>> = (1L..seeds).toList().parallelStream().map { seed ->
    val found = mutableListOf<Pair<String, GameState>>()
    val waiting = levels.toMutableList()
    playDays(seed, days, DayPlan(), resets = true, audit = object : DailyAudit {
        override val throughDay = days
        override fun settledSession(state: GameState, now: Long) {
            if (waiting.isNotEmpty() && state.level >= waiting.first()) {
                found += "day-$seed-Lv${state.level}" to state
                waiting.removeAll { it <= state.level }
            }
        }
        override fun finished() = waiting.isEmpty()
        override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
        override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
        override fun endDay(day: Int, state: GameState) = Unit
    })
    found
}.toList().flatten()

/** `deck-sizes <csv> [swipes] [seeds] [days]`: single clears a swipe is worth, by deck size and stage. */
fun deckSizes(out: File, swipes: Int, seeds: Int, days: Int) {
    val rules = simRules()
    require(screenOnly && rules.growthEdition == 1)
    // P stands still here, so the first run's floor would pay on every swipe.
    val engine = Engine(rules.copy(firstRunPace = emptyList()))
    val builds = firstDayBuilds(rules, seeds).filter { it.second.appLevels.size >= 5 } +
        (if (days > 0) laterBuilds(seeds, days, listOf(20, 26, 32, 40, 50, 60)) else emptyList())
    val rows = builds.withIndex().toList().parallelStream().map { (index, named) ->
        val (name, build) = named
        val random = Random(index)
        (3..minOf(10, build.appLevels.size)).map { size ->
            val deck = build.appLevels.keys.shuffled(random).take(size)
            val real = FrozenBoard(engine, build.copy(active = deck), index + 1L).run(swipes).mean
            listOf(name, build.level, engine.sandwichPercent(build.copy(active = deck)), size, real * 20 / plainMean(engine, build, deck), deck.joinToString("+"))
        }
    }.toList().flatten()
    out.absoluteFile.parentFile.mkdirs()
    csv(out, listOf("build", "level", "sandwich", "size", "clears_a_swipe", "deck"), rows.asSequence())
    println("builds ${builds.size}, swipes $swipes a deck")
    for ((stage, group) in rows.groupBy { val level = it[1] as Int; if (level < 20) "Lv <20" else if (level < 40) "Lv 20~39" else "Lv 40+" })
        println("$stage | " + group.groupBy { it[3] as Int }.toSortedMap().map { (size, all) ->
            "$size: %.2f (%d)".format(exp(all.map { ln(it[4] as Double) }.average()), all.size) }.joinToString(" | "))

    // The player's question: every owned app at one rank, synergy included. What does a wider deck really earn?
    val level = builds.filter { it.second.appLevels.size >= 10 && it.second.level >= 20 }.map { (name, build) ->
        val rank = build.active.map { build.appLevels.getValue(it) }.sorted()[build.active.size / 2]
        name to build.copy(appLevels = build.appLevels.mapValues { rank })
    }
    val equal = level.withIndex().toList().parallelStream().map { (index, named) ->
        val (name, build) = named
        val random = Random(3_000 + index)
        val value = engine.deckValuation(build, reference)
        (3..10).flatMap { size ->
            val decks = List(300) { build.appLevels.keys.shuffled(random).take(size) }
            val best = decks.maxBy { value(it) }
            listOf(true to listOf(best), false to decks.take(3)).map { (strongest, some) ->
                listOf(name, build.level, size, strongest, exp(some.map { ln(FrozenBoard(engine, build.copy(active = it), index + 1L).run(swipes).mean) }.average()))
            }
        }
    }.toList().flatten()
    for (strongest in listOf(false, true)) {
        val three = equal.filter { it[3] == strongest && it[2] == 3 }.associate { it[0] to it[4] as Double }
        println((if (strongest) "strongest deck" else "random decks") + ", equal ranks, P a swipe of 3 apps = 1 (${three.size} builds) | " + (3..10).joinToString(" | ") { size ->
            "$size: %.2f".format(exp(equal.filter { it[3] == strongest && it[2] == size }.map { ln(it[4] as Double / three.getValue(it[0])) }.average())) })
    }
}

private class DeckChange(val build: String, val kind: String, val a: List<String>, val b: List<String>, val shown: Double)

/** `deck-changes <csv> [changes a build] [most swipes] [seeds] [days]`: does the shown ▲▼ agree with the board? */
fun deckChanges(out: File, perBuild: Int, most: Int, seeds: Int, days: Int) {
    val rules = simRules()
    require(screenOnly && rules.growthEdition == 1)
    // P stands still here, so the first run's floor would pay on every swipe.
    val engine = Engine(rules.copy(firstRunPace = emptyList()))
    val played = (firstDayBuilds(rules, seeds) + if (days > 0) laterBuilds(seeds, days, listOf(20, 26, 32, 40, 50, 60)) else emptyList())
        .filter { it.second.appLevels.size > it.second.active.size }
    // Stored apps are mostly far behind, which any forecast gets right. The second copy gives them ranks like the deck's.
    val builds = played + played.withIndex().map { (index, named) ->
        val (name, build) = named
        val random = Random(2_000 + index)
        val ranks = build.active.map { build.appLevels.getValue(it) }
        "$name-level" to build.copy(appLevels = build.appLevels.mapValues { (id, rank) -> if (id in build.active) rank else random.nextInt(ranks.min(), ranks.max() + 1) })
    }
    val changes = builds.withIndex().flatMap { (index, named) ->
        val (name, build) = named
        val random = Random(1_000 + index)
        val stored = (build.appLevels.keys - build.active.toSet()).toList()
        fun change(kind: String, a: List<String>, b: List<String>): DeckChange {
            val power = engine.deckPower(build.copy(active = a)).toDouble()
            return DeckChange(name, kind, a, b, engine.deckPower(build.copy(active = b)).toDouble() / power - 1)
        }
        val any = (1..perBuild * 4).mapNotNull {
            val a = build.active
            when (random.nextInt(4)) {
                0 -> if (a.size < engine.maxSlots(build)) change("add", a, a + stored.random(random)) else null
                1 -> if (a.size > engine.minSlots(build)) change("remove", a, a - a.random(random)) else null
                else -> { val old = a.random(random); val new = stored.random(random); change("swap", a, a.map { if (it == old) new else it }) }
            }
        }.distinctBy { it.b.toSet() }.take(perBuild)
        // What the game itself puts forward: ▲ on a stored app, the free swap and the deck after a suggested purchase.
        val shown = stored.mapNotNull { engine.deckOffer(build, it) }.filter { it.permille > 0 }.map { change("offer", build.active, it.apps) } +
            listOfNotNull(ActionForecast(engine, build).swap?.let { next -> change("suggested", build.active,
                if (next.replaces == null) build.active + next.id else build.active.map { if (it == next.replaces) next.id else it }) })
        any + shown.distinctBy { it.b.toSet() }
    }
    val states = builds.toMap()
    val rows = changes.withIndex().toList().parallelStream().map { (index, c) ->
        val (real, error) = realChange(engine, states.getValue(c.build), c.a, c.b, index + 1L, most)
        listOf(c.build, states.getValue(c.build).level, c.kind, c.a.size, c.b.size, c.shown, real, error, c.a.joinToString("+"), c.b.joinToString("+"))
    }.toList()
    out.absoluteFile.parentFile.mkdirs()
    csv(out, listOf("build", "level", "kind", "from", "to", "shown", "real", "error", "before", "after"), rows.asSequence())
    fun report(label: String, group: List<List<Any>>) {
        val clear = group.filter { abs(it[6] as Double) > .05 }
        val right = clear.count { (it[5] as Double > 0) == (it[6] as Double > 0) }
        println("$label | ${group.size} | ${clear.size} | $right (${if (clear.isEmpty()) "-" else "%.0f%%".format(100.0 * right / clear.size)}) | " +
            "worst ${"%.0f%%".format(100 * (group.minOfOrNull { it[6] as Double } ?: 0.0))}")
    }
    val (random, own) = rows.partition { it[2] in setOf("add", "remove", "swap") }
    println("kind | changes | real difference above 5% | sign right | worst real change")
    report("all random", random)
    for ((level, group) in random.groupBy { (it[0] as String).endsWith("-level") }) report(if (level) "ranks alike" else "as played", group)
    for ((kind, group) in random.groupBy { it[2] as String }) report(kind, group)
    for ((kind, group) in own.groupBy { it[2] as String }) report("$kind (▲)", group)
    println("suggested changes that lose more than 5%: ${own.count { (it[6] as Double) < -.05 }} of ${own.size}")
}
