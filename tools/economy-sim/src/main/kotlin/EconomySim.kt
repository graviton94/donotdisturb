import com.graviton94.notificationcleaner.core.Assist
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.CloudItem
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.account
import com.graviton94.notificationcleaner.core.premiumCost
import java.math.BigInteger
import java.math.BigInteger.ZERO

/*
 * Economy v0.2 simulator (docs/economy-v0.2.md). Plays whole runs of the core rules:
 * the reference player swipes every battery charge with Engine.bestTarget, spends P with a greedy
 * policy, rebuilds the deck by a deck policy, factory-resets when backup files per hour peak, and
 * spends backup files on the cheapest useful item.
 *
 *   ./gradlew -p tools/economy-sim run --args="6 8 2"   # hours cap per run, seeds, runs per seed
 */

enum class DeckPolicy(val label: String) { Min("최소 덱"), Max("최대 덱 (가치순)"), Synergy("최대 덱 (시너지)") }

/** Require the shipped screen actions and reward eligibility in launch simulations. */
internal val screenOnly = System.getenv("SIM_SCREEN_ONLY") == "1"
internal val noMega = System.getenv("SIM_NO_MEGA") == "1"

private val e = Engine(simRules())  // same rules as Daily.kt, so SIM_RULES reaches prices too
private const val T0 = 1_000_000L

class RunLog {
    val buys = mutableListOf<Pair<Double, String>>()
    val levelAt = sortedMapOf<Int, Double>()
    val digitsAt = sortedMapOf<Int, Int>()
    var resetAt: Double? = null
    var files = 0L
    var swipes = 0
    var maxChain = 0
    var runDigits = 0
}

private fun digits(n: BigInteger) = if (n.signum() <= 0) 1 else n.toString().length
internal enum class UpgradePolicy { cheap, roi, payback }
internal val upgradePolicy = System.getenv("SIM_PLAYER")?.let(UpgradePolicy::valueOf) ?: UpgradePolicy.roi

private fun upgradePriority(state: GameState, id: String, gain: Double, price: BigInteger): Double =
    when (upgradePolicy) {
        UpgradePolicy.cheap -> -com.graviton94.notificationcleaner.core.RuleSet.log10(price)
        UpgradePolicy.roi -> gain
        UpgradePolicy.payback -> gain * state.rows.count { it.app == id }.coerceAtLeast(1)
    }

private val valuationCount = BigInteger.valueOf(1_000)
private fun perNotification(s: GameState, app: String): BigInteger = e.earn(s, app, valuationCount, 0)
private val appPrices = java.util.concurrent.ConcurrentHashMap<com.graviton94.notificationcleaner.core.AppDef, BigInteger>()

// Prefer AllHands sandwiches, then Drill, record events, and permanent upgrade cards.
private val cardPriority = listOf(
    EventCard.AllHands, EventCard.Drill, EventCard.Lotto, EventCard.Otp, EventCard.Birthday,
    EventCard.Firmware, EventCard.GroupText, EventCard.Update, EventCard.Sale, EventCard.Dnd,
)

/** Rebuild the app deck and the event deck by policy. */
fun chooseDeck(s: GameState, policy: DeckPolicy): GameState {
    val owned = s.appLevels.keys.filter { !noMega || it != "mega" }
    val size = when (policy) {
        DeckPolicy.Min -> maxOf(2, e.minSlots(s))
        else -> e.maxSlots(s)
    }.coerceAtMost(owned.size)
    val deck: List<String> = when (policy) {
        DeckPolicy.Synergy -> {
            val picked = mutableListOf<String>()
            val value = e.deckValuation(s, valuationCount)
            if (starOwner != null) picked.addAll(starDeck.take(3).filter { it in owned }.take(size))
            repeat(size - picked.size) {
                val best = owned.asSequence().filter { it !in picked }.maxBy { cand -> value(picked + cand) }
                picked += best
            }
            picked
        }
        else -> owned.sortedByDescending { perNotification(s.copy(active = listOf(it)), it) }.take(size)
    }
    val cards = cardPriority.filter { it in s.events }.take(e.eventSlots(s))
    if (!screenOnly) return e.setDeck(s, deck, cards) ?: s
    // The app deck and the cards are separate actions in WebSession.
    val withApps = if (s.active == deck) s else e.setDeck(s, deck) ?: s
    return if (withApps.equipped == cards) withApps else e.setDeck(withApps, withApps.active, cards) ?: withApps
}

/** SIM_HOARD=60: levels up the cheap apps first and buys nothing above tier 2 until the best five average that level. A bought app starts at that mean, so this asks how much waiting pays. */
private val hoardLevel = System.getenv("SIM_HOARD")?.toInt() ?: 0
private fun hoarding(s: GameState) = hoardLevel > 0 && s.appLevels.values.sortedDescending().take(5).let { it.sum() / it.size } < hoardLevel

/** Greedy spending. Returns the new state and what was bought. */
fun spend(input: GameState, policy: DeckPolicy): Pair<GameState, List<String>> {
    if (savingForLastApp(input)) {
        val bought = e.buy(input, lastApp.id, equip = true)
        return bought to if (bought === input) emptyList() else listOf("앱:${lastApp.name}")
    }
    var s = input
    var scopeBudget = pilotScopeBatchBudget(input.wallet)
    val bought = mutableListOf<String>()
    while (true) {
        val bestTier = s.appLevels.keys.maxOf { Catalog.app(it).tier }
        val nextApp = Catalog.forRules(e.rules).asSequence()
            .filter { (!noMega || it.id != "mega") && it.id !in s.appLevels && e.unlocked(s, it.id) && !(it.tier > 2 && hoarding(s)) }
            .minByOrNull { appPrices.computeIfAbsent(it, e.rules::appPrice) }
        val appPrice = nextApp?.let {
            if (e.rules.deckUpgradePilot) e.appPrice(s, it.id) else appPrices.computeIfAbsent(it, e.rules::appPrice)
        }
        // 1. A new app: always for a new tier, otherwise only while the deck has room or the policy wants options.
        if (nextApp != null && s.wallet >= e.appPrice(s, nextApp.id) &&
            (nextApp.tier > bestTier || s.active.size < e.maxSlots(s) || policy != DeckPolicy.Min)) {
            s = e.buy(s, nextApp.id, equip = screenOnly); bought += "앱:${nextApp.name}"; continue
        }
        // 2. Event cards, board assists and Pro versions when they cost at most half the wallet.
        val half = s.wallet / BigInteger.TWO
        val card = EventCard.entries.firstOrNull { it !in s.events && s.level >= it.unlockLevel && e.rules.cardPrice(it) <= half }
        if (card != null) { s = e.buyEvent(s, card); bought += "카드:${card.label}"; continue }
        val assist = Assist.entries.firstOrNull { s.level >= it.unlockLevel && s.assist(it) < e.assistMax(s, it) && e.rules.assistPrice(it, s.assist(it)) <= half }
        if (assist != null) { s = e.buyAssist(s, assist); bought += "판:${assist.label}"; continue }
        val pro = s.active.firstOrNull { it !in s.pro && s.level >= e.proLevel(s, it) && e.proPrice(s, it) <= half }
        if (pro != null) { s = e.buyPro(s, pro); bought += "프로:${Catalog.app(pro).name}"; continue }
        // 3. The upgrade with the best value gain per P, unless saving for an app it would delay a lot.
        if (s.account.dailyGoals != null) return spendVeteranUpgrades(s, appPrice, bought, scopeBudget)
        val ups = s.active.asSequence().filter { e.canRank(s,it) }.map { id -> id to e.upgradePrice(s, id) }
            .filter { (_, price) -> s.wallet >= price }
            .map { (id, price) ->
                val gain = e.upgradeEarnGain(s, id, valuationCount)
                val n = gain.toDouble()
                val d = price.toDouble()
                val ratio = if (n.isFinite() && d.isFinite()) n / d
                    else gain.toBigDecimal().divide(price.toBigDecimal(), java.math.MathContext.DECIMAL64).toDouble()
                Triple(id, price, upgradePriority(s, id, ratio, price))
            }
        val up = ups.maxByOrNull { it.third }
        val scope = bestPilotScope(e, s, appPrice, scopeBudget)
        if (scope != null && (up == null || scope.ratio > up.third)) {
            s = scope.next
            scopeBudget = scopeBudget?.minus(scope.cost)
            bought += "pilot:${scope.id}"
            continue
        }
        if (up == null) break
        if (appPrice != null && up.second * BigInteger.TEN > appPrice && s.wallet < appPrice) break
        s = e.upgrade(s, up.first); bought += "강화"
    }
    return s to bought
}

/** Rank purchases only change the chosen app's quote. The wallet declines, so earlier-priority items stay unaffordable. */
private fun spendVeteranUpgrades(input: GameState, appPrice: BigInteger?, bought: MutableList<String>, budget: BigInteger?): Pair<GameState, List<String>> {
    data class Quote(val id: String, val price: BigInteger, val ratio: Double)
    var state = input
    var scopeBudget = budget
    fun quote(id: String): Quote? {
        if (!e.canRank(state,id)) return null
        val price = e.upgradePrice(state, id)
        if (price > state.wallet) return null
        val gain = e.upgradeEarnGain(state, id, valuationCount)
        val n = gain.toDouble()
        val d = price.toDouble()
        val ratio = if (n.isFinite() && d.isFinite()) n / d
            else gain.toBigDecimal().divide(price.toBigDecimal(), java.math.MathContext.DECIMAL64).toDouble()
        return Quote(id, price, upgradePriority(state, id, ratio, price))
    }
    val quotes = state.active.map { quote(it) }.toMutableList()
    while (true) {
        var chosen = -1
        var best = Double.NEGATIVE_INFINITY
        for ((index, candidate) in quotes.withIndex()) {
            if (candidate != null && candidate.price <= state.wallet && (chosen == -1 || candidate.ratio > best)) {
                chosen = index
                best = candidate.ratio
            }
        }
        val scope = bestPilotScope(e, state, appPrice, scopeBudget)
        if (scope != null && (chosen < 0 || scope.ratio > best)) {
            state = scope.next
            scopeBudget = scopeBudget?.minus(scope.cost)
            bought += "pilot:${scope.id}"
            // A scope may affect several native app ranks at once.
            for (i in quotes.indices) quotes[i] = quote(state.active[i])
            continue
        }
        if (chosen == -1) break
        val next = checkNotNull(quotes[chosen])
        if (appPrice != null && next.price * BigInteger.TEN > appPrice && state.wallet < appPrice) break
        state = e.upgrade(state, next.id)
        bought += "강화"
        quotes[chosen] = quote(next.id)
    }
    return state to bought
}

private val backupOrder = listOf(
    BackupItem.Value, BackupItem.FastBoot, BackupItem.StartFunds, BackupItem.Sandwich, BackupItem.ChainBoost,
    BackupItem.Milestone, BackupItem.Synergy, BackupItem.RememberedApps, BackupItem.DeepOverload, BackupItem.Battery,
    BackupItem.Fever, BackupItem.ExtraSlot, BackupItem.Board, BackupItem.Wild, BackupItem.EventSlot,
)

fun spendBackup(input: GameState): GameState {
    var s = input
    while (true) {
        val open = BackupItem.entries.filter { e.backupOpen(s, it) }
        // The infinite value sink first whenever it costs no more than twice the cheapest other item.
        val cheapest = open.minByOrNull { e.backupPriceExact(s, it) } ?: break
        val value = open.firstOrNull { it == BackupItem.Value }
        val item = if (value != null && e.backupPriceExact(s, value) <= BigInteger.TWO * e.backupPriceExact(s, cheapest)) value else cheapest
        val next = e.buyBackup(s, item)
        if (next == s) break
        s = next
    }
    return s
}

/** Cloud shop: cheapest open item first. */
fun spendCloud(input: GameState): GameState {
    var s = input
    while (true) {
        val item = CloudItem.entries
            .filter { e.cloudOpen(s, it) }
            .minByOrNull { e.cloudPriceExact(s, it) } ?: break
        val next = e.buyCloud(s, item)
        if (next == s) break
        s = next
    }
    return s
}

/** One run from [start] until the reset policy fires or [capHours]. */
fun playRun(start: GameState, policy: DeckPolicy, capHours: Double): Pair<GameState, RunLog> {
    val log = RunLog()
    var s = chooseDeck(start, policy)
    var t = T0
    var bestFilesRate = 0.0
    var lv25At: Long? = null
    val marks = listOf(1, 5, 15, 30, 60, 120, 240, 360, 480, 720)
    var mark = 0
    while (t < T0 + (capHours * 3_600_000).toLong()) {
        t += e.chargeMs()
        val min = (t - T0) / 60_000.0
        while (mark < marks.size && min >= marks[mark]) { log.digitsAt[marks[mark]] = digits(s.bestSwipe); mark++ }
        s = e.tick(s, t)
        val target = e.bestTarget(s, t) ?: continue
        val o = e.swipe(s, target, t) ?: continue
        val levelUp = o.beats.any { it is Beat.LevelUp }
        s = o.state
        log.swipes++
        log.maxChain = maxOf(log.maxChain, o.chain)
        if (levelUp) log.levelAt.putIfAbsent(s.level, min)
        val (spent, bought) = spend(s, policy)
        s = spent
        bought.filter { !it.startsWith("강화") }.forEach { log.buys += min to it }
        bought.filter { it == "강화" }.forEach { log.buys += min to it }
        if (bought.isNotEmpty() || levelUp) s = chooseDeck(s, policy)
        if (s.level >= e.rules.resetLevel) {
            if (lv25At == null) lv25At = t
            val rate = e.backupFilesNow(s) / ((t - T0) / 3_600_000.0)
            bestFilesRate = maxOf(bestFilesRate, rate)
            if (t - lv25At >= 600_000 && rate < bestFilesRate * 0.97) {
                log.resetAt = min
                log.files = e.backupFilesNow(s)
                log.runDigits = digits(s.runEarned)
                break
            }
        }
    }
    if (log.resetAt == null && s.level >= e.rules.resetLevel) { log.resetAt = (t - T0) / 60_000.0; log.files = e.backupFilesNow(s); log.runDigits = digits(s.runEarned) }
    return s to log
}

fun pct(xs: List<Double>, p: Double) = if (xs.isEmpty()) Double.NaN else xs.sorted()[((xs.size - 1) * p).toInt()]
fun p50(xs: List<Double>) = pct(xs, .5)
fun fmtMin(m: Double) = when { m.isNaN() -> "-"; m < 2 -> "%.0f초".format(m * 60); m < 60 -> "%.0f분".format(m); else -> "%.1f시간".format(m / 60) }

fun main(args: Array<String>) {
    if (args.firstOrNull() == "first-day") return firstDay(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 10,
        args.getOrNull(3)?.toInt() ?: 240)
    if (args.firstOrNull() == "first-day-trace") return firstDayTrace(args[1], args[2].toLong(), args[3].toInt())
    if (args.firstOrNull() == "deck-sizes") return deckSizes(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 4_000,
        args.getOrNull(3)?.toInt() ?: 2, args.getOrNull(4)?.toInt() ?: 0)
    if (args.firstOrNull() == "deck-changes") return deckChanges(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 8,
        args.getOrNull(3)?.toInt() ?: 16_000, args.getOrNull(4)?.toInt() ?: 2, args.getOrNull(5)?.toInt() ?: 0)
    if (args.firstOrNull() == "deck-study") return deckStudy(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull() == "play-choice") return playChoiceStudy(java.io.File(args[1]),args[2].toInt(),args[3].toInt(),args.getOrNull(4))
    if (args.firstOrNull() == "choice-study") return choiceStudy(java.io.File(args[1]),args[2].toInt(),args[3].toInt(),args[4])
    if (args.firstOrNull() == "spend-advice") return adviceComparison(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull() == "spam-compare") return spamComparison(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull() == "run-compare") return runComparison(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull() == "run-samples") return runSamples(java.io.File(args[1]))
    if (args.firstOrNull() == "commerce-catalog") return commerceCatalog(java.io.File(args[1]))
    if (args.firstOrNull() == "voucher-study") return voucherStudy(java.io.File(args[1]), args.getOrNull(2) == "protect", args.getOrNull(2)?.toIntOrNull())
    if (args.firstOrNull()=="collection-cost") return collectionCost(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="second-sources") return secondSources(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="copy-audit") return copyAudit(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="relay-forecast") return relayForecastStudy(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="forecast-choice") return forecastChoice(java.io.File(args[1]),args[2].toInt(),args[3].toInt())
    if (args.firstOrNull()=="set-pairs") return setPairStudy(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="set-perks") return setPerkStudy(java.io.File(args[1]),java.io.File(args[2]),args.getOrNull(3))
    if (args.firstOrNull()=="set-play") return setPlayStudy(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull()=="second-deck") return secondDeck(java.io.File(args[1]),java.io.File(args[2]))
    if (args.firstOrNull() in listOf("integrated","mastery")) return integrated(java.io.File(args[1]),args[2].toInt(),args[3].toInt(),args[0]=="mastery",args.getOrNull(4)?.let { java.io.File(it) })
    if (args.firstOrNull() == "relay-routes") return setRoutes(java.io.File(args[1]),java.io.File(args[2]),java.io.File(args[3]),true)
    if (args.firstOrNull() == "set-routes") return setRoutes(java.io.File(args[1]),java.io.File(args[2]),java.io.File(args[3]))
    if (args.firstOrNull() == "deep-steps") return deepSteps(java.io.File(args[1]))
    if (args.firstOrNull() == "star-study") return starStudy(java.io.File(args[1]))
    if (args.firstOrNull() == "app-effect-replay") return appEffectReplay(java.io.File(args[1]),
        args.drop(2).map { java.io.File(it) })
    if (args.firstOrNull() == "app-effect-slot-replay") return appEffectSlotReplay(java.io.File(args[1]),
        args[2].toInt(), args.drop(3).map { java.io.File(it) })
    if (args.firstOrNull() == "jelly-rescue-replay") return jellyRescueReplay(java.io.File(args[1]),
        args[2].toInt(), args.drop(3).map { java.io.File(it) })
    if (args.firstOrNull() == "sync-or-reset") return syncOrResetAudit(java.io.File(args[1]),
        args.getOrNull(2)?.toInt() ?: 84, args.getOrNull(3)?.toInt() ?: 3)
    if (args.firstOrNull() == "pass-choice-audit") return passChoiceAudit(java.io.File(args[1]), java.io.File(args[2]),
        args.getOrNull(3)?.toInt() ?: 4)
    if (args.firstOrNull() == "board-tools-audit") return boardToolsAudit(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 24)
    if (args.firstOrNull() == "board-tools-replay") return boardToolsReplay(java.io.File(args[1]), java.io.File(args[2]),
        args.getOrNull(3)?.toInt() ?: 30, args.getOrNull(4) == "full")
    if (args.firstOrNull() == "deck-scope-calibration") return deckScopeCalibration(java.io.File(args[1]), args[2].toInt(),
        args[3].toInt(), args.getOrNull(4))
    if (args.firstOrNull() == "recovery-job") return recoveryJobReplay(java.io.File(args[1]), java.io.File(args[2]),
        args.getOrNull(3)?.toInt() ?: 15)
    if (args.firstOrNull() == "late-chain-replay") return lateChainReplay(java.io.File(args[1]), java.io.File(args[2]),
        args.getOrNull(3)?.toInt() ?: 30)
    if (args.firstOrNull() == "prestige-carry-replay") return prestigeCarryReplay(java.io.File(args[1]), java.io.File(args[2]),
        args.getOrNull(3)?.toInt() ?: 60)
    if (args.firstOrNull() == "prestige-crossover") return prestigeCrossover(java.io.File(args[1]), args[2].toInt(), args[3].toInt(),
        args.getOrNull(4) == "rebuy")
    if (args.firstOrNull() == "app-scope-budget") return appScopeBudget(java.io.File(args[1]))
    if (args.firstOrNull() == "mutation-trial") return mutationTrial(java.io.File(args[1]), args.getOrNull(2)?.let { java.io.File(it) })
    if (args.firstOrNull() == "app-upgrade-pilot") return appUpgradePilot(java.io.File(args[1]), args[2].toInt(), args[3].toInt(),
        args.getOrNull(4)?.split(',')?.map(Payer::valueOf) ?: Payer.entries)
    if (args.firstOrNull() == "app-exchange-fixture") return appExchangeFixture(java.io.File(args[1]))
    if (args.firstOrNull() == "swipe-value") return swipeValueAudit(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 8)
    if (args.firstOrNull() == "economy-stall-battery") return economyStallBatteryProbe(java.io.File(args[1]))
    if (args.firstOrNull() == "economy-stalls") return economyStalls(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 8)
    if (args.firstOrNull() == "upgrade-quote-census") return upgradeQuoteCensus(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 8)
    if (args.firstOrNull() == "upgrade-quote-purchase") return upgradeQuotePurchaseAudit(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 3)
    if (args.firstOrNull() == "warp-purchase") return warpPurchaseAudit(java.io.File(args[1]), args.getOrNull(2)?.toInt() ?: 8)
    if (args.firstOrNull() == "data-content-inventory") {
        val rules = RuleSet.live()
        val stars = 1..rules.premiumMaxStars
        csv(java.io.File(args[1]), listOf("app", "tier") + stars.map { "star_${it}_data" } +
            listOf("full_data", "after_two_vouchers_data"), Catalog.forRules(rules).asSequence().map { app ->
            val prices = stars.map { rules.premiumCost(app, it) }
            listOf(app.id, app.tier) + prices + listOf(prices.sum(), prices.drop(2).sum())
        })
        return
    }
    if (args.firstOrNull() == "economy-ledger") return economyLedger(java.io.File(args[1]))
    if (args.firstOrNull() == "league-power")
        return leaguePower(java.io.File(args[1]), args[2].toInt(), args[3].toInt(), args.getOrNull(4)?.split(',')?.map(Payer::valueOf) ?: Payer.entries)
    if (args.firstOrNull() == "contest-fairness") return contestFairness(java.io.File(args[1]), java.io.File(args[2]), args[3].toInt(),
        args[4].split(',').map(String::toInt).toSet(), args[5].split(',').map(String::toInt), args.getOrNull(6)?.toInt() ?: 0)
    if (args.firstOrNull() == "lent-decks") return lentDeckStudy(java.io.File(args[1]), args[2].toInt())
    if (args.firstOrNull() == "season-pieces")
        return seasonPieces(java.io.File(args[1]), args[2].toInt(), args[3].toInt())
    if (args.firstOrNull() == "opening-presentation")
        return openingPresentation(java.io.File(args[1]), args[2].toInt())
    if (args.firstOrNull() == "game-app-values") {
        val rules = simRules()
        val games = Catalog.forRules(rules).filter { it.gameExpansion }
        require(games.isNotEmpty())
        val out = java.io.File(args[1]).apply { mkdirs() }
        csv(java.io.File(out, "game-app-values.csv"), listOf("id", "tier", "region", "level", "paid_resets", "price_p"),
            games.asSequence().map { listOf(it.id, it.tier, it.region.id, it.unlockLevel, it.minResets, rules.appPrice(it)) })
        return
    }
    if (args.firstOrNull() == "first-wall") return firstWall(java.io.File(args[1]), args[2].toInt(), InputPolicy.valueOf(args[3]))
    if (args.firstOrNull() == "progression-audit") return progressionAudit(java.io.File(args[1]))
    if (args.firstOrNull() == "fever-audit") return feverAudit(java.io.File(args[1]))
    if (args.firstOrNull() == "long-growth") return longGrowth(java.io.File(args[1]), args[2].toInt(), args[3].toInt(),
        profilesFor(args.getOrNull(4)), args.getOrNull(5)?.toInt() ?: 4, args.getOrNull(6)?.toInt() ?: 15,
        args.getOrNull(7)?.let(InputPolicy::valueOf) ?: InputPolicy.Best,
        args.getOrNull(8)?.let(DeckPolicy::valueOf) ?: DeckPolicy.Synergy,
        args.getOrNull(9)?.split(',')?.map(String::toInt) ?: (1..args[3].toInt()).toList())
    if (args.firstOrNull() == "live-ops") {
        val seeds = args.getOrNull(4)?.split(',')?.map(String::toInt) ?: (1..args[2].toInt()).toList()
        return liveOperationsAudit(java.io.File(args[1]), seeds, args.getOrNull(3)?.toInt() ?: 84)
    }
    if (args.firstOrNull() == "opening") return opening(java.io.File(args[1]), args[2].toInt(),
        args.getOrNull(3)?.toInt() ?: 60, args.getOrNull(4)?.let(InputPolicy::valueOf) ?: InputPolicy.Best)
    if (args.firstOrNull() == "feel-audit") return feelAudit(java.io.File(args[1]), args[2].toInt(),
        args[3].toInt(), profilesFor(args.getOrNull(4)), args.getOrNull(5)?.let(InputPolicy::valueOf) ?: InputPolicy.Best)
    if (args.firstOrNull() == "battery-return-audit") return batteryReturnAudit(java.io.File(args[1]), args[2].toInt())
    if (args.firstOrNull() == "launch-v1") return launchV1(java.io.File(args[1]), args[2].toInt(), args[3].toInt(),
        profilesFor(args.getOrNull(4)), (args.getOrNull(5) ?: "Best").split(',').toSet())
    if (args.firstOrNull() == "late-reset-audit") return lateResetAudit(
        java.io.File(args[1]), args[2].toInt(), args[3], args.getOrNull(4))
    if (args.firstOrNull() == "offline-upgrade-audit") return offlineUpgradeAudit(java.io.File(args.getOrNull(1) ?: error("Choose an output directory")))
    if (args.firstOrNull() == "growth-tail-audit") return growthTailAudit(java.io.File(args.getOrNull(1) ?: error("Choose an output directory")))
    if (args.firstOrNull() == "balance-commerce") return balanceCommerce(java.io.File(args.getOrNull(1) ?: error("Choose an output directory")))
    if (args.firstOrNull() in setOf("balance-report", "balance-audit")) return balanceAudit(
        java.io.File(args.getOrNull(1) ?: error("Choose an output directory")),
        args.getOrNull(2), args.getOrNull(3) == "available-rewards")
    if (args.firstOrNull() == "balance-detail") return balanceDetail(java.io.File(args.getOrNull(1) ?: error("Choose an output directory")))
    if (args.firstOrNull() == "debug") return debugRun()
    if (args.firstOrNull() == "money") return monetization(args.getOrNull(1)?.toInt() ?: 84, args.getOrNull(2)?.toLong() ?: 4L, profilesFor(args.getOrNull(3)))
    if (args.firstOrNull() == "daily") return daily(args.getOrNull(1)?.toInt() ?: 56, args.getOrNull(2)?.toLong() ?: 4L)
    if (args.firstOrNull() == "update") return updateCheck(args.getOrNull(1)?.toInt() ?: 84, args.getOrNull(2)?.toInt() ?: 56,
        args.getOrNull(3)?.toLong() ?: 4L, com.graviton94.notificationcleaner.core.ContentPack.valueOf(args.getOrNull(4) ?: "AiTier"))
    val cap = args.getOrNull(0)?.toDouble() ?: 6.0
    val seeds = args.getOrNull(1)?.toLong() ?: 8L
    val runs = args.getOrNull(2)?.toInt() ?: 2
    for (policy in DeckPolicy.entries) {
        val perRun = List(runs) { mutableListOf<RunLog>() }
        var sample: List<Pair<Double, String>> = emptyList()
        for (seed in 1L..seeds) {
            var s = e.newGame(T0, seed)
            for (r in 0 until runs) {
                val (end, log) = playRun(s, policy, cap)
                perRun[r] += log
                if (seed == 1L && r == 0) sample = log.buys
                val reset = e.factoryReset(end, T0) ?: break
                s = spendBackup(reset)
            }
        }
        println("\n=== ${policy.label} · 회차 상한 ${cap}시간 · 시드 $seeds")
        perRun.forEachIndexed { r, logs ->
            if (logs.isEmpty()) return@forEachIndexed
            val first = logs.mapNotNull { it.buys.firstOrNull()?.first }
            val firstApp = logs.mapNotNull { l -> l.buys.firstOrNull { it.second.startsWith("앱") }?.first }
            println("[회차 ${r + 1}] 첫 구매 ${fmtMin(p50(first))} · 첫 앱 ${fmtMin(p50(firstApp))} · " +
                listOf(5, 10, 15, 20, 25).joinToString(" · ") { lv -> "Lv$lv ${fmtMin(p50(logs.mapNotNull { it.levelAt[lv] }))}" } +
                " · 초기화 ${fmtMin(p50(logs.mapNotNull { it.resetAt }))} (${logs.count { it.resetAt != null }}/${logs.size}) · 백업파일 ${p50(logs.map { it.files.toDouble() }).toLong()} · 누적 P ${p50(logs.map { it.runDigits.toDouble() }).toInt()}자리")
            println("         최고점 자릿수 " + listOf(1, 5, 15, 30, 60, 120, 240).joinToString(" · ") { m ->
                "${fmtMin(m.toDouble())} ${p50(logs.mapNotNull { it.digitsAt[m]?.toDouble() }).let { if (it.isNaN()) "-" else it.toInt().toString() }}"
            } + " · 최대 연쇄 ${p50(logs.map { it.maxChain.toDouble() }).toInt()}")
        }
        // Sawtooth: minutes between non-upgrade purchases for seed 1, run 1.
        val big = sample.filter { !it.second.startsWith("강화") }
        println("  시드1 주요 구매: " + big.joinToString(" ") { "${fmtMin(it.first)}:${it.second.substringAfter(':')}" })
        val ups = sample.filter { it.second == "강화" }.map { it.first }
        val perHour = (0 until 6).map { h -> ups.count { it >= h * 60 && it < (h + 1) * 60 } }
        println("  시드1 강화 횟수/시간: $perHour")
    }
}
