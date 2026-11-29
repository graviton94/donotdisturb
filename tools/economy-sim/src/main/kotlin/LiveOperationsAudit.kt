import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

private class CosmeticCohort(val cadence: String, val daysOfWeek: Set<Int>, val signedIn: Boolean) {
    var account = Account()
    var challenges = 0
    var recordFinishes = 0
    var weekly = 0
    var enteredThisWeek = false
    var firstExchange: Int? = null
}

private class LiveOperationsAudit(val seed: Long, private val engine: Engine) : DailyAudit {
    override val throughDay = 84
    val daily = mutableListOf<String>()
    val prestiges = mutableListOf<String>()
    val pieces = mutableListOf<String>()
    private val meta = Meta(engine)
    private val shop = Shop(engine)
    private val cohorts = listOf(
        CosmeticCohort("guest_3", setOf(1, 3, 5), false),
        CosmeticCohort("signed_3", setOf(1, 3, 5), true),
        CosmeticCohort("signed_5", setOf(1, 2, 3, 4, 5), true),
        CosmeticCohort("signed_7", (1..7).toSet(), true),
    )
    private var epoch = 0L
    private var previousPieces = 0
    private var achievementPieces = 0
    private var bookPieces = 0
    private var claimedBook = emptySet<Int>()
    private var physical3 = 0
    private var swipes = 0
    private var waveSwipes = 0
    private var actor = Actor.Player

    override fun startSession(day: Int, state: GameState, now: Long) {
        if (epoch == 0L) epoch = now
    }

    override fun input(actor: Actor) { this.actor = actor }

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        if (actor != Actor.Player) return
        swipes++
        if (outcome.beats.count { it is Beat.Burst } >= 3) physical3++
        if (outcome.overload) waveSwipes++
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        prestiges += "$seed,${(now - epoch) / 86_400_000.0},$kind,${before.level},${before.runEarned}," +
            "${before.backup.lifetime},${engine.backupFilesNow(before)},${after.backup.lifetime}," +
            "${after.backup.resets},${after.backup.cloud.syncs},$gain,$stalls,$sessions"
    }

    override fun endDay(day: Int, state: GameState) {
        val peak = maxOf(state.level, state.backup.bestLevel)
        daily += "$seed,$day,$peak,${state.level},${state.wallet},${state.backup.lifetime},${state.backup.resets}," +
            "${state.backup.cloud.syncs},${state.active.joinToString("|")},$swipes,$physical3,$waveSwipes"
        swipes = 0
        physical3 = 0
        waveSwipes = 0

        val newAchievements = state.account.pieces - previousPieces
        previousPieces = state.account.pieces
        achievementPieces += newAchievements
        var book = state.withAccount { it.copy(pieces = 0, claimedBook = claimedBook) }
        for (at in CollectionRewards.milestones.keys) book = CollectionRewards.claimBook(book, at, shop) ?: book
        claimedBook = book.account.claimedBook
        bookPieces += book.account.pieces

        val weekday = (day - 1) % 7 + 1
        val at = epoch + (day - 1) * 86_400_000L + 64_800_000L
        val challenge = if (peak >= 11) playChallenge(at) else null
        for (cohort in cohorts) {
            var a = cohort.account.copy(pieces = cohort.account.pieces + newAchievements + book.account.pieces)
            // Monday's result refers to the week that already ended. A day-84 snapshot excludes week 12's result.
            if (weekday == 1) {
                if (cohort.signedIn && cohort.enteredThisWeek) {
                    cohort.weekly += WeeklyTier.Participant.pieces
                    a = a.copy(pieces = a.pieces + WeeklyTier.Participant.pieces)
                }
                cohort.enteredThisWeek = false
            }
            if (challenge != null && weekday in cohort.daysOfWeek) {
                cohort.enteredThisWeek = true
                cohort.challenges++
                if (challenge.runEarned > BigInteger(a.challengeBest)) cohort.recordFinishes++
                a = meta.finishChallenge(state.withAccount { a }, challenge).account
            }
            var wallet = state.withAccount { a }
            for (item in Cosmetics.items.filter { it.season == 0 }) {
                val bought = Cosmetics.buy(wallet, item.id) ?: continue
                wallet = bought
                if (cohort.firstExchange == null) cohort.firstExchange = day
            }
            cohort.account = wallet.account
            val challengePieces = cohort.challenges + cohort.recordFinishes
            val total = achievementPieces + bookPieces + challengePieces + cohort.weekly
            check(total - cohort.account.pieces == Cosmetics.items.filter { it.id in cohort.account.ownedCosmetics }.sumOf { it.cost })
            pieces += "$seed,$day,${cohort.cadence},$achievementPieces,$bookPieces,$challengePieces,${cohort.weekly}," +
                "$total,${cohort.account.pieces},${cohort.account.ownedCosmetics.size},${cohort.firstExchange ?: ""}"
        }
    }

    private fun playChallenge(at: Long): GameState {
        var state = meta.challengeBoard(at)
        var now = at
        while (now + 4_500 < at + 60_000) {
            now += 4_500
            val target = engine.bestTarget(state, now) ?: continue
            state = engine.swipe(state, target, now)?.state ?: state
        }
        return state
    }
}

fun liveOperationsAudit(out: File, seeds: List<Int>, days: Int) {
    require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size && days > 0)
    require(screenOnly && !claimBookRewards && simTuningJson.isEmpty()) {
        "Start with the default shipping screen. The reward projection uses its own account."
    }
    val engine = Engine(simRules())
    val results = seeds.parallelStream().map { seed ->
        val audit = LiveOperationsAudit(seed.toLong(), engine)
        val timeline = playDays(seed.toLong(), days, DayPlan(), resets = true, audit = audit)
        audit to timeline
    }.toList()
    out.mkdirs()
    fun write(name: String, header: String, rows: List<String>) {
        File(out, name).printWriter().use { csv ->
            csv.println(header)
            rows.forEach(csv::println)
        }
    }
    write("daily.csv", "seed,day,peak,run_level,wallet,cycle_files,resets,syncs,deck,manual_swipes,physical3,wave_swipes",
        results.flatMap { it.first.daily })
    write("prestige.csv", "seed,day,kind,level,run_p,files_before,files_quote,files_after,resets,syncs,gain,stalls,sessions",
        results.flatMap { it.first.prestiges })
    write("pieces.csv", "seed,day,cadence,achievements,book,challenge,weekly,total,balance,owned,first_exchange_day",
        results.flatMap { it.first.pieces })
    write("unlocks.csv", "seed,active_min,day,unlock", results.flatMap { (audit, tl) ->
        tl.unlocks.map { (active, day, name) -> "${audit.seed},$active,$day,\"$name\"" }
    })
    write("gates.csv", "seed,app,tier,unlock_level,level_day,buy_day", results.flatMap { (audit, tl) ->
        Catalog.apps.filter { it.tier in 5..7 }.map { a ->
            "${audit.seed},${a.id},${a.tier},${a.unlockLevel},${tl.levelDays[a.unlockLevel] ?: ""},${tl.appBuys[a.id] ?: ""}"
        }
    })
}
