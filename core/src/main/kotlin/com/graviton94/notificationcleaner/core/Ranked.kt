package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ZERO

/**
 * What a ranked run takes from the player's game: everything grown (levels, stars, cards, assists, deck research,
 * backup and cloud items), nothing timed, spendable or personal. The server rebuilds the same board from it.
 */
object RankedBuild {
    const val MAX_BYTES = 48_000
    /** Not swiped as rows, or paid by taps and visits a move list does not hold. */
    private val offBoard = setOf(EventCard.Drill, EventCard.Birthday, EventCard.Dnd)
    private const val RUN_SWIPES = 100
    /** Sold past their maximum late in the game; they add growth and leave the board alone. */
    private val endless = setOf(BackupItem.Value, BackupItem.Offline)

    fun of(s: GameState): GameState {
        val b = s.backup
        val c = b.cloud
        val a = c.account
        return GameState(rulesVersion = s.rulesVersion, rows = listOf(Row(1, RowKind.App, s.active.first())), rng = 0, nextId = 2,
            energy = 1, level = s.level, appLevels = countable(s.appLevels), active = s.active,
            events = s.events, equipped = s.equipped.filter { it !in offBoard }, assists = s.assists, pro = s.pro,
            deckUpgrades = s.deckUpgrades,
            backup = Backup(items = countable(b.items), resets = b.resets, lifetime = b.lifetime, lifetimeWide = b.lifetimeWide,
                bestLevel = b.bestLevel, legacyAppUnlockLevel = b.legacyAppUnlockLevel,
                cloud = Cloud(items = sold(c.items), syncs = c.syncs, lifetime = c.lifetime, lifetimeWide = c.lifetimeWide,
                    packResets = c.packResets, account = Account(premium = a.premium, streak = a.streak,
                        collectedApps = a.collectedApps, rankRecords = a.rankRecords,
                        prestigeExchange = a.prestigeExchange?.let { PrestigeExchangeInventory(generation = it.generation, mutation = it.mutation) }))))
    }

    fun encode(build: GameState): String = SaveCodec.encode(build)

    fun decode(text: String): GameState {
        require(text.length <= MAX_BYTES)
        val b = of(SaveCodec.decode(text))
        require(b.appLevels.all { (id, level) -> Catalog.hasApp(id) && level > 0 })
        // Only what the game could hold at this level: fewer apps, more cards or more wilds would make every swipe match.
        val e = engine()
        require(e.canSetDeck(b, b.active) && b.equipped.size <= e.eventSlots(b))
        require(b.assists.all { (item, n) -> n <= e.assistMax(b, item) })
        require(b.backup.items.all { (item, n) -> item in endless || n <= e.backupMax(b, item) })
        require(b.account.premium.all { (id, stars) -> Catalog.hasApp(id) && stars in 0..5 })
        require(b.equipped.distinct().size == b.equipped.size && b.events.containsAll(b.equipped))
        return b
    }

    /** What the whole deck pays when every app is cleared once: the size of the player's growth. */
    fun strength(engine: Engine, build: GameState): BigInteger =
        build.active.fold(ZERO) { sum, id -> sum + engine.earn(build, id, BigInteger.TWO, 0, EarnCtx(direct = true)) }.max(BigInteger.ONE)

    fun power(engine: Engine, build: GameState): Int = points(strength(engine, build))

    /** The deck's three best apps with their stars, "phone:3,flash:1": what other players see beside a score. */
    fun face(build: GameState): String = build.active.sortedWith(compareByDescending<String> { build.account.stars(it) }
        .thenByDescending { build.appLevels.getValue(it) }).take(3).joinToString(",") { "$it:${build.account.stars(it)}" }

    /** Ten times the amount is 1,000 more points, however large growth gets. */
    fun points(amount: BigInteger): Int {
        if (amount <= BigInteger.ONE) return 0
        val digits = amount.toString()
        val head = digits.take(15)
        val log = StrictMath.log10(head.toDouble()) + (digits.length - head.length)
        return StrictMath.floor(1_000 * log + 1e-6).toInt().coerceAtMost(ChallengeRule.MAX_WEEKLY_POINTS)
    }

    private val engines = java.util.concurrent.ConcurrentHashMap<Triple<Int, Int, Boolean>, Engine>()
    /**
     * Ranked runs know one set of rules, on the phone and on the server. [spamEverySwipes] is the spam week's own pace.
     * [anyPlan]: the two-move week, where every pair two swipes can join counts.
     * [kinds]: apps on a board of a fixed size; a swipe would else fill it up to the level's smallest deck.
     */
    fun engine(spamEverySwipes: Int = 0, kinds: Int = 0, anyPlan: Boolean = false): Engine = engines.getOrPut(Triple(spamEverySwipes, kinds, anyPlan)) {
        // The level stays as it is, so nothing that helps a player to the next one may count or pay here.
        var r = RuleSet.growthV1().copy(firstRunFreeSwipes = 0, lateChainGoalMoves = 0, firstRunPace = emptyList())
        if (spamEverySwipes > 0) r = r.copy(spamEverySwipes = spamEverySwipes)
        if (kinds > 0) r = r.copy(minSlotSteps = listOf(1 to kinds), firstRunMinSlots = 0, planReachKinds = if (anyPlan) 0 else kinds)
        Engine(r)
    }

    /** The player's own deck on a fresh board. The arrangement and the random order come from [seed], the same for everyone. */
    fun board(engine: Engine, build: GameState, at: Long, seed: Long, spamRows: Int = 0, fever: Boolean = false): GameState {
        val rows = engine.rules.baseRows
        val spam = (1..spamRows).map { it * rows / (spamRows + 1) }
        val rng = Rng(seed xor 0x7B0A2D00L)
        val list = List(rows) { i ->
            val row = Row(i + 1L, RowKind.App, build.active[rng.next(build.active.size)], count = 1 + rng.next(2), threshold = engine.rules.threshold)
            if (i in spam) Row(row.id, RowKind.Spam, copyAt = RUN_SWIPES + 1 + engine.rules.spamCopyAfterSwipes) else row
        }
        return engine.restoreBoard(build.copy(rulesVersion = engine.rules.version, rows = list, nextId = list.size + 1L, rng = seed,
            energy = engine.energyCap(build), freeSwipes = 300, swipes = RUN_SWIPES,
            prestigeRhythm = PrestigeRhythm(cycleStartedAt = at.takeIf { engine.rules.progressionV3 }),
            feverGaugeBp = if (fever) 10_000 else 0))
    }
}

/**
 * Players meet others who grew about as far. The league comes from the growth score of the first accepted run of the
 * week and holds until Monday, so growing during the week is an advantage in it. Above the named leagues they go on.
 */
object RankLeague {
    /** Growth score each league opens at: about a third of the players of any day in one league (docs/balance/league-power.md). */
    val opens = listOf(0, 4_500, 5_500, 7_000, 13_000, 18_500, 19_500)
    /** Past the last named league, one more every this many points. */
    const val STEP = 900
    /** The server keeps three digits. */
    const val LAST = 999

    fun of(power: Int): Int = opens.indexOfLast { power >= it }.let { if (it < opens.lastIndex) it else it + ((power - opens.last()) / STEP).coerceAtMost(LAST - opens.lastIndex) }
    fun opensAt(league: Int): Int = opens.getOrNull(league) ?: (opens.last() + (league - opens.lastIndex) * STEP)
}

/**
 * One ranked run, live or replayed. It runs on its own clock ([startAt] + elapsed), so the server plays the moves
 * back to the same score. Growth stays what it was at the start: P earned here never raises the level.
 */
abstract class RankedPlay(val engine: Engine, val build: GameState, board: GameState,
    private val startAt: Long, val swipeLimit: Int, val runMs: Long, val hasFever: Boolean) {
    var state: GameState = board
        private set
    val moves = mutableListOf<RankMove>()
    var swipes = 0
        private set
    val strength: BigInteger = RankedBuild.strength(engine, build)
    /** Points the player's growth is worth before the first swipe. */
    val power: Int = RankedBuild.points(strength)
    abstract val points: Int
    protected abstract fun score(o: SwipeOutcome)
    protected open fun gauge(o: SwipeOutcome): Int = if (hasFever) o.state.feverGaugeBp else 0

    fun at(ms: Long) = startAt + ms
    fun over(ms: Long) = swipes >= swipeLimit || ms >= runMs

    fun swipe(rowId: Long, ms: Long, visuals: Boolean = false): SwipeOutcome? {
        if (rowId <= 0 || over(ms)) return null
        val o = engine.swipe(state, rowId, at(ms), visuals = visuals) ?: return null
        val out = o.copy(beats = o.beats.filter { it !is Beat.LevelUp }, state = o.state.copy(level = build.level, runEarned = ZERO,
            feverGaugeBp = gauge(o)))
        state = out.state
        moves += RankMove(rowId, ms)
        swipes++
        score(out)
        return out
    }

    fun fever(ms: Long): Boolean {
        if (!hasFever || ms >= runMs) return false
        val next = engine.startFever(state, at(ms))
        if (next === state) return false
        state = next
        moves += RankMove(Contest.FEVER_ROW, ms)
        return true
    }

    fun replay(list: List<RankMove>): Int {
        var last = 0L
        for ((id, ms) in list) {
            require(ms in last until runMs)
            last = ms
            require(if (id == Contest.FEVER_ROW) fever(ms) else swipe(id, ms) != null)
        }
        require(swipes > 0)
        return points
    }
}
