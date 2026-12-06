import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger
import kotlin.random.Random

private const val QUOTE_COST = 45L
private const val ACCOUNT_DAYS = 84
private const val WINDOW_DAYS = 28
private const val DAY_MS = 86_400_000L

private data class GoalKey(val app: String, val milestone: Int)
private data class UpgradeQuote(val key: GoalKey, val steps: Int, val price: BigInteger, val discount: BigInteger)
private data class Opportunity(val quote: UpgradeQuote, val state: GameState, val now: Long, val day: Int, val run: Int)

private class OpportunityWindow {
    var all = 0
    var funded = 0
    var fundedOnStarFive = 0
    var fundedOnMaxDeck = 0
    var maxDeckSeen = false
    var sample: Opportunity? = null
    var maxDeckSample: Opportunity? = null
}

private class QuoteCensus(seed: Long) : DailyAudit {
    override val throughDay = ACCOUNT_DAYS
    val windows = List(ACCOUNT_DAYS / WINDOW_DAYS) { OpportunityWindow() }
    private val random = Random(seed xor 0x51554f5445L)
    private val maxDeckRandom = Random(seed xor 0x4d41584445434bL)
    private var start: Long? = null
    private var run = 0
    private val seen = mutableSetOf<GoalKey>()
    private val paid = mutableSetOf<GoalKey>()
    private var quotedLevels: Map<String, Int>? = null
    private var quotedDeck: List<String>? = null
    private var quotedLevel = -1
    private var quotedOpeningScale: Int? = null
    private var quote: UpgradeQuote? = null

    override fun observe(engine: Engine, state: GameState, now: Long) {
        val began = start ?: now.also { start = it }
        val day = ((now - began) / DAY_MS).toInt() + 1
        val window = windows.getOrNull((day - 1) / WINDOW_DAYS) ?: return
        val maxDeck = state.active.all { state.account.stars(it) == engine.rules.premiumMaxStars }
        window.maxDeckSeen = window.maxDeckSeen || maxDeck
        // Core rank prices depend on the app's rank, equipped price effects and the opening rule.
        if (quotedLevels !== state.appLevels || quotedDeck !== state.active || quotedLevel != state.level ||
            quotedOpeningScale != state.openingUpgradeScalePermille) {
            quotedLevels = state.appLevels
            quotedDeck = state.active
            quotedLevel = state.level
            quotedOpeningScale = state.openingUpgradeScalePermille
            quote = calculateQuote(engine, state)
        }
        val q = quote ?: return
        if (state.wallet >= q.price || state.wallet < q.price - q.discount) return
        if (seen.add(q.key)) window.all++
        if (state.account.credits < QUOTE_COST || !paid.add(q.key)) return
        val opportunity = Opportunity(q, state, now, day, run)
        window.funded++
        if (state.account.stars(q.key.app) == engine.rules.premiumMaxStars) window.fundedOnStarFive++
        if (random.nextInt(window.funded) == 0) window.sample = opportunity
        if (maxDeck) {
            window.fundedOnMaxDeck++
            if (maxDeckRandom.nextInt(window.fundedOnMaxDeck) == 0) window.maxDeckSample = opportunity
        }
    }

    private fun calculateQuote(engine: Engine, s: GameState): UpgradeQuote? {
        val app = engine.bestApp(s)
        val rank = s.appLevels.getValue(app)
        val goal = engine.rules.nextAppMilestone(rank, Catalog.app(app)) ?: return null
        val steps = goal - rank
        // Quote only upgrades which actually reach their next milestone within the five-rank limit.
        if (steps !in 1..5) return null
        val price = engine.upgradeCost(s, app, steps)
        val discount = price / 10.toBigInteger()
        return UpgradeQuote(GoalKey(app, goal), steps, price, discount)
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) {
        run++
        seen.clear()
        paid.clear()
        quotedLevels = null
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

private data class QuoteRun(val payer: Payer, val seed: Long, val windows: List<OpportunityWindow>)

fun upgradeQuoteCensus(directory: File, seeds: Int) {
    require(screenOnly && simLiveRules && System.getenv().keys.none {
        it.startsWith("SIM_") && it !in setOf("SIM_SCREEN_ONLY", "SIM_LIVE_RULES")
    })
    require(seeds > 0)
    val engine = Engine(RuleSet.live())
    val runs = Payer.entries.flatMap { payer -> (1L..seeds.toLong()).map { payer to it } }
        .parallelStream().map { (payer, seed) ->
            val audit = QuoteCensus(seed)
            playDays(seed, audit.throughDay, DayPlan(), true, payer = payer, audit = audit)
            QuoteRun(payer, seed, audit.windows)
        }.toList()
    directory.mkdirs()
    csv(File(directory, "upgrade-quote-opportunities.csv"),
        listOf("profile", "seed", "period", "affordable_with_discount", "funded", "funded_app_star5", "funded_deck_star5", "deck_star5_seen"),
        runs.asSequence().flatMap { case ->
            case.windows.asSequence().mapIndexed { index, w -> listOf(case.payer, case.seed, index + 1,
                w.all, w.funded, w.fundedOnStarFive, w.fundedOnMaxDeck, w.maxDeckSeen) }
        })
    csv(File(directory, "upgrade-quote-opportunity-replays.csv"),
        listOf("profile", "seed", "period", "sample", "day", "run", "app", "milestone", "steps", "wallet_p",
            "quote_p", "discount_p", "funds_data", "app_stars", "deck_star5", "regular_end", "regular_active_ms",
            "regular_elapsed_ms", "data_spent", "current_earn_rate_p"), runs.asSequence().flatMap { case ->
            case.windows.asSequence().flatMapIndexed { index, w ->
                listOf("all" to w.sample, "star5_deck" to w.maxDeckSample).mapNotNull { (sample, o) ->
                    if (o == null) return@mapNotNull null
                    val (q, s) = o
                    val buy = prototypeUpgradePurchase(engine, s, q.key.app, q.steps, QUOTE_COST)
                    check(buy.appLevels.getValue(q.key.app) == q.key.milestone)
                    check(s.account.credits - buy.account.credits == QUOTE_COST && s.runEarned == buy.runEarned)
                    val before = replayPurchase(engine, s, o.now,
                        goalMet = { it.appLevels.getValue(q.key.app) >= q.key.milestone }) { state ->
                        val remaining = q.key.milestone - state.appLevels.getValue(q.key.app)
                        prototypeUpgradePurchase(engine, state, q.key.app, remaining, 0)
                    }
                    listOf(case.payer, case.seed, index + 1, sample, o.day, o.run, q.key.app,
                        q.key.milestone, q.steps, s.wallet, q.price, q.discount, s.account.credits, s.account.stars(q.key.app),
                        s.active.all { s.account.stars(it) == engine.rules.premiumMaxStars },
                        before.reason, before.activeMs, before.elapsedMs, s.account.credits - buy.account.credits, s.earnRate)
                }.asSequence()
            }
        })
}
