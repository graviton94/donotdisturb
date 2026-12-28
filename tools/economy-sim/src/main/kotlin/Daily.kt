import com.graviton94.notificationcleaner.core.AppMedals
import com.graviton94.notificationcleaner.core.CommerceTrial
import com.graviton94.notificationcleaner.core.withAccount
import com.graviton94.notificationcleaner.core.Assist
import com.graviton94.notificationcleaner.core.AppEffectPilot
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.CloudItem
import com.graviton94.notificationcleaner.core.CollectionRewards
import com.graviton94.notificationcleaner.core.LiveTuning
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GrowthPath
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.GrowthProgress
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.AdSlot
import com.graviton94.notificationcleaner.core.CreditItem
import com.graviton94.notificationcleaner.core.SpeedPass
import com.graviton94.notificationcleaner.core.account

/*
 * Economy v0.3: weeks of everyday play (docs/economy-v0.3.md).
 * A day is [sessions] sessions of [sessionMin] minutes of direct play spread over 16 waking hours,
 * offline in between and overnight. Offline income is settled on return. Resets follow [ResetPolicy].
 *
 *   ./gradlew -p tools/economy-sim run --args="daily 56 4"   # days, seeds
 */

/** SIM_RULES="overclockPermille=3000,premiumStepPermille=2000": try rule values without touching the engine. */
internal val pathTarget = System.getenv("SIM_PATH_TARGET")?.also {
    require(it == "game_monster" || it == "game_blocks")
}
internal val simLiveRules = System.getenv("SIM_LIVE_RULES") == "1"
internal val jellyGuideFollowPercent = System.getenv("SIM_JELLY_GUIDE_FOLLOW_PERCENT")?.toInt()?.also {
    require(it in 0..100) { "SIM_JELLY_GUIDE_FOLLOW_PERCENT must be 0..100" }
}

internal fun simRules(): com.graviton94.notificationcleaner.core.RuleSet {
    var r = if (System.getenv("SIM_GROWTH_V1") == "1") {
        require(simLiveRules)
        val base = com.graviton94.notificationcleaner.core.RuleSet.growthV1()
        val guard = System.getenv("SIM_PHONE_GUARD") != "0"
        base.copy(setPlay = System.getenv("SIM_FIRST_RESET_LEVEL")?.let {
            requireNotNull(base.setPlay).copy(firstResetLevel = it.toInt())
        } ?: base.setPlay, deepSteps=System.getenv("SIM_DEEP_STEPS") != "0",phoneGuard=guard,
            counterBp=if (guard) base.counterBp else 0,relay=if (guard) base.relay else null)
    } else if (simLiveRules) com.graviton94.notificationcleaner.core.RuleSet.live()
        else com.graviton94.notificationcleaner.core.RuleSet()
    // SIM_SET_BOOK=firewall:battery:4:2,relay:copy:50:100 and SIM_EDIT_SET=camera+edit+dance try replacement set effects.
    System.getenv("SIM_SET_BOOK")?.takeIf { it.isNotEmpty() }?.split(",")?.map { it.split(":") }?.let { list ->
        fun perk(id: String) = list.find { it[0]==id }?.let { com.graviton94.notificationcleaner.core.SetPerk(it[1],it[2].toInt(),it[3].toInt()) }
        r = r.copy(setPlay=com.graviton94.notificationcleaner.core.SetBook(perk("firewall"),perk("ignition"),perk("relay"),perk("cascade")))
    }
    System.getenv("SIM_EDIT_SET")?.let { r = r.copy(relay=com.graviton94.notificationcleaner.core.StarEvolution.relay.copy(members=it.split("+"))) }
    System.getenv("SIM_RULES")?.split(",")?.filter { "=" in it }?.forEach { kv ->
        val (k, v) = kv.split("=")
        r = when (k.trim()) {
            "overclockPermille" -> r.copy(overclockPermille = v.toInt())
            "retainOverclock" -> r.copy(retainOverclock = v.toBooleanStrict())
            "runSpamTreatment" -> r.copy(runSpamTreatment = com.graviton94.notificationcleaner.core.SpamTreatment.valueOf(v))
            "commerceTrial" -> r.copy(commerceTrial = v.toBooleanStrict())
            "starMode" -> r.copy(starMode = com.graviton94.notificationcleaner.core.StarMode.valueOf(v))
            "premiumStepPermille" -> r.copy(premiumStepPermille = v.toInt())
            "passOverclockMinutes" -> r.copy(passOverclockMinutes = v.toInt())
            "boostPermille" -> r.copy(boostPermille = v.toInt())
            "warpMinutes" -> r.copy(warpMinutes = v.toInt())
            "growthReservePermille" -> r.copy(growthReservePermille = v.toInt())
            "progressionV3" -> r.copy(progressionV3 = v.toBooleanStrict())
            "v3FirstSyncMinDays" -> r.copy(v3FirstSyncMinDays = v.toInt())
            "v3GameApps" -> r.copy(v3GameApps = v.toBooleanStrict())
            "v3FirstRunSupport" -> r.copy(v3FirstRunSupport = v.toBooleanStrict())
            "v3StartFundsLevelCap" -> r.copy(v3StartFundsLevelCap = v.toInt())
            "openingRewardStepMs" -> r.copy(openingRewardStepMs = v.toLong())
            "v3ShopPowerSoftcapDigits" -> r.copy(v3ShopPowerSoftcapDigits = v.toInt())
            "v3ShopPowerSyncRampPermille" -> r.copy(v3ShopPowerSyncRampPermille = v.toInt())
            "v3GrowthUnlockLevel" -> r.copy(v3GrowthUnlockLevel = v.toInt())
            "v3FinalTierCurvePermille" -> r.copy(v3FinalTierCurvePermille = v.toInt().also { require(it in 650..1_000) })
            "v3LongUnlockLevel" -> r.copy(v3LongUnlockLevel = v.toInt())
            "v3ShopPowerTailPermille" -> r.copy(v3ShopPowerTailPermille = v.toInt())
            "v3RepeatGbBase" -> r.copy(v3RepeatGbBase = v.toLong())
            "v3AppCurve" -> r.copy(v3AppCurve = v.toBooleanStrict())
            "deckUpgradePilot" -> r.copy(deckUpgradePilot = v.toBooleanStrict())
            "recoveryJobPilot" -> r.copy(recoveryJobPilot = v.toBooleanStrict())
            "megaBurstBonusPilot" -> r.copy(megaBurstBonusPilot = v.toBooleanStrict())
            "megaBurstBonusPermille" -> r.copy(megaBurstBonusPermille = v.toInt().also { require(it >= 0) })
            "megaIncomeIsolationPilot" -> r.copy(megaIncomeIsolationPilot = v.toBooleanStrict())
            "megaRateFeedbackPermille" -> r.copy(megaRateFeedbackPermille = v.toInt())
            "megaRateFeedbackFromBursts" -> r.copy(megaRateFeedbackFromBursts = v.toInt())
            "appEffectRefresh" -> r.copy(appEffectRefresh = com.graviton94.notificationcleaner.core.AppEffectPilot.parse(v))
            "lateChainGoalMoves" -> r.copy(lateChainGoalMoves = v.toInt().also { require(it in 0..500) })
            "lateChainGoalSyncs" -> r.copy(lateChainGoalSyncs = v.toInt())
            "latePurchaseGoalMoves" -> r.copy(latePurchaseGoalMoves = v.toInt().also { require(it == 0 || it in 3..60) })
            "lateProgressionPilot" -> r.copy(lateProgressionPilot = v.toBooleanStrict())
            "prestigeCarryPilot" -> r.copy(prestigeCarryPilot = v.toBooleanStrict())
            "appDecadeJumpPermille" -> r.copy(appDecadeJumpPermille = v.toInt().also { require(it in 0..1_000) })
            "appDecadeTailOnly" -> r.copy(appDecadeTailOnly = v.toBooleanStrict())
            "appLocalStepPermille" -> r.copy(appLocalStepPermille = v.toInt().also { require(it in 0..500) })
            "v3AppSlopePermille" -> r.copy(v3AppSlopePermille = v.toInt())
            "syncMinResets" -> r.copy(syncMinResets = v.toInt())
            "wallWindowMinutes" -> r.copy(wallWindowMinutes = v.toInt())
            "shallowWallRatioPermille" -> r.copy(shallowWallRatioPermille = v.toInt())
            "syncFileImprovementPermille" -> r.copy(syncFileImprovementPermille = v.toInt())
            "syncLevelImprovement" -> r.copy(syncLevelImprovement = v.toInt())
            "v3RepeatSyncBoundaryGrace" -> r.copy(v3RepeatSyncBoundaryGrace = v.toBooleanStrict())
            "v3ManualOverflowPermille" -> r.copy(v3ManualOverflowPermille = v.toInt())
            "replayTimePermille" -> r.copy(replayTimePermille = v.toInt())
            "v3BackupAlphaPermille" -> r.copy(v3BackupAlphaPermille = v.toInt())
            "v3GbAlphaPermille" -> r.copy(v3GbAlphaPermille = v.toInt())
            "v3SoftcapGammaPermille" -> r.copy(v3SoftcapGammaPermille = v.toInt())
            "levelRatioPermille" -> r.copy(levelRatioPermille = v.toInt())
            "foodPricePermille", "aiPricePermille" -> r.copy(appPurchaseScalePermille = r.appPurchaseScalePermille +
                (k.trim().removeSuffix("PricePermille") to v.toInt().also { require(it in 1..1_000) }))
            "passOfflinePermille" -> r.copy(passOfflinePermille = v.toInt())
            "ultraOfflinePermille" -> r.copy(ultraOfflinePermille = v.toInt())
            "offlineEfficiencyPercent" -> r.copy(offlineEfficiencyPercent = v.toInt())
            "boostMinutes" -> r.copy(boostMinutes = v.toInt())
            "upgradeGrowthPerTierPermille" -> r.copy(upgradeGrowthPerTierPermille = v.toInt())
            "majorEventCooldownMs" -> r.copy(majorEventCooldownMs = v.toLong())
            "resetLevel" -> r.copy(resetLevel = v.toInt())
            "secondEventSlotResets" -> r.copy(secondEventSlotResets = v.toInt())
            "syncLevel" -> r.copy(syncLevel = v.toInt())
            "fallingChains" -> r.copy(fallingChains = v.toBooleanStrict())
            "fallMatchPermille" -> r.copy(fallMatchPermille = v.toInt())
            "fallSpamStepPermille" -> r.copy(fallSpamStepPermille = v.toInt())
            "fallSpamFrom" -> r.copy(fallSpamFrom = v.toInt())
            "lateSwipeCapSteps" -> r.copy(lateSwipeCapSteps = v.toInt())
            "swipeLevelCap" -> r.copy(swipeLevelCap = v.toInt())
            "offlineLevelCap" -> r.copy(offlineLevelCap = v.toInt())
            "sandwichPercent" -> r.copy(sandwichPercent = v.toInt())
            "sandwichPerAssist" -> r.copy(sandwichPerAssist = v.toInt())
            "wildPerAssist" -> r.copy(wildPerAssist = v.toInt())
            "recentIncomeWindow" -> r.copy(recentIncomeWindow = v.toInt())
            "passiveYieldPermille" -> r.copy(passiveYieldPermille = v.toInt())
            "activeSpeedIncomePermille" -> r.copy(activeSpeedIncomePermille = v.toInt())
            "manualIncomeRampPermille" -> r.copy(manualIncomeRampPermille = v.toInt())
            "manualIncomePermille" -> r.copy(manualIncomePermille = v.toInt())
            "referenceClearsPerMinute" -> r.copy(referenceClearsPerMinute = v.toInt())
            "batteryAdCells" -> r.copy(batteryAdCells = v.toInt())
            "powerBankCells" -> r.copy(powerBankCells = v.toInt())
            "firstRunEarlyPro" -> r.copy(firstRunEarlyPro = v.toBooleanStrict())
            "v3OpeningManualPermille" -> r.copy(v3OpeningManualPermille = v.toInt())
            "firstRunPace" -> r.copy(firstRunPace = v.split("|").filter(String::isNotBlank).map(String::toInt))
            "deckCatchUp" -> r.copy(deckCatchUp = v.toBooleanStrict())
            "firstRunMinSlots" -> r.copy(firstRunMinSlots = v.toInt())
            "firstRunLatePermille" -> r.copy(firstRunLatePermille = v.toInt())
            "firstRunStartPermille" -> r.copy(firstRunStartPermille = v.toInt())
            "deckSizePermille" -> r.copy(deckSizePermille = v.split("|").filter(String::isNotBlank).map(String::toInt))
            "adviceChangePermille" -> r.copy(adviceChangePermille = v.toInt())
            "appPriceLevelPermille" -> r.copy(appPriceLevelPermille = v.toInt())
            "tierBase" -> r.copy(tierBase = v.toLong())
            "callEverySwipes" -> r.copy(callEverySwipes = v.toInt())
            "firstCycleFileWallFrom" -> r.copy(firstCycleFileWallFrom = v.toInt())
            "firstCycleFileWallPermille" -> r.copy(firstCycleFileWallPermille = v.toInt())
            "backupExponentPermille" -> r.copy(backupExponentPermille = v.toInt())
            "postSyncBackupExponentPermille" -> r.copy(postSyncBackupExponentPermille = v.toInt())
            "cloudExponentPermille" -> r.copy(cloudExponentPermille = v.toInt())
            "lateGrowthFrom" -> r.copy(lateGrowthFrom = v.toInt())
            "lateGrowthPermille" -> r.copy(lateGrowthPermille = v.toInt())
            "levelLateFrom" -> r.copy(levelLateFrom = v.toInt())
            "levelRatioStepPermille" -> r.copy(levelRatioStepPermille = v.toInt())
            else -> error("unknown rule $k")
        }
    }
    return r
}
internal val simTuningJson = System.getenv("SIM_LIVE_TUNING").orEmpty()
internal val syncAfterReset = System.getenv("SIM_SYNC_AFTER_RESET") == "1"
/** The screen team will wire the new claim button. Model that version as an explicit comparison. */
internal val claimBookRewards = System.getenv("SIM_BOOK_CLAIMS") == "on"
internal val derivativeReset = System.getenv("SIM_RESET_POLICY") == "derivative"
private val engine = Engine(simRules(), LiveTuning.parse(simTuningJson))
private val shop = com.graviton94.notificationcleaner.core.Shop(engine)
private val meta = Meta(engine)
/** An alternate visible ad policy for comparison against the historical opportunistic policy. */
internal val scheduledAds = screenOnly && System.getenv("SIM_AD_PLAN") == "scheduled"
internal val splitAdBoosts = screenOnly && System.getenv("SIM_AD_PLAN") == "split"
private val traceDays = System.getenv("SIM_TRACE") != null
private val traceResets = System.getenv("SIM_RESETS") != null
private val traceSeed = System.getenv("SIM_SEED")?.toLongOrNull() ?: 1L

/** Spending profiles (docs/bible/17-monetization.md). */
/** [adsPerDay]: rewarded ads watched a day; [speed]: speed subscription kept up; [monthlyData]: data bought each 30 days. */
enum class Payer(val label: String, val adsPerDay: Int, val pass: Boolean, val monthlyData: Long, val speed: SpeedPass? = null) {
    Free("무과금·무광고", 0, false, 0),
    Ads("광고 꾸준히 (하루 5회)", 5, false, 0),
    Pass("월간 패스 ₩5,500", 99, true, 0),
    Spend30("터보 패스 ₩33,000", 99, true, 0, SpeedPass.Turbo),
    Spend100("울트라 패스 ₩99,000", 99, true, 0, SpeedPass.Ultra),
}

/** A spending profile; [slots] limits which ad placements it uses (for one-at-a-time ablation). */
data class Profile(val label: String, val payer: Payer, val slots: Set<AdSlot> = AdSlot.entries.toSet())
/** The app with the highest unlock level: "last app" in the reports. */
internal val lastApp get() = Catalog.apps.maxBy { it.unlockLevel }
private val LAST_APP get() = lastApp.id
private const val LATE_PRESTIGE_MIN_LEVEL = 100
internal fun savingForLastApp(s: GameState): Boolean =
    screenOnly && s.level >= lastApp.unlockLevel && LAST_APP !in s.appLevels
private const val START = 1_000_000L
private const val DAY = 86_400_000L

data class DayPlan(val sessions: Int = 4, val sessionMin: Int = 15, val manualFloorMs: Long = 0)

enum class InputPolicy { Best, Random, Novice }

internal fun manualTarget(engine: Engine, s: GameState, now: Long, input: InputPolicy,
    random: kotlin.random.Random, prioritizeCall: Boolean): Long? = when {
    input == InputPolicy.Random -> s.rows.randomOrNull(random)?.id
    input == InputPolicy.Novice && random.nextInt(4) != 0 ->
        s.rows.firstOrNull { it.kind == RowKind.Call }?.id ?:
            s.rows.filter { it.kind == RowKind.App || it.kind == RowKind.Wild }.randomOrNull(random)?.id ?:
            engine.bestTarget(s, now)
    prioritizeCall -> s.rows.firstOrNull { it.kind == RowKind.Call }?.id ?: engine.bestTarget(s, now)
    else -> engine.bestTarget(s, now)
}

/** Allow screens to settle between taps and skip the time spent in a sheet. */
internal class SessionControls(private val start: Long, private val end: Long) {
    private var boardReady = start

    fun next(t: Long, interval: Long, waitForEnergy: Long): Long? {
        val first = maxOf(t + interval, boardReady, waitForEnergy)
        val inBlock = (first - start) % 100_000
        val available = if (inBlock < 90_000) first else first + (100_000 - inBlock)
        return available.takeIf { it <= end }
    }

    fun dispatched(at: Long, outcome: SwipeOutcome?) {
        if (outcome == null) return
        // Simulate a bounded board replay. The same board must be free before the next touch or auto swipe.
        val animations = outcome.beats.count { it is Beat.Merged || it is Beat.Burst || it is Beat.Spawn }
        val replayMs = minOf(6_000L, 250L + animations * 85L)
        val eventMs = if (!screenOnly) 0L else {
            val row = outcome.beats.filterIsInstance<Beat.Swiped>().firstOrNull()?.row
            when {
                row?.event == EventCard.Drill -> 12_400L // Ten seconds to tap, then the result overlay.
                row?.event == EventCard.Lotto -> 3_600L
                row?.kind == RowKind.Call -> 1_300L
                else -> 0L
            }
        }
        boardReady = at + maxOf(replayMs, eventMs)
    }
}

enum class PrestigeChoice { Hold, Reset, Sync }

interface DailyAudit {
    val throughDay: Int
    fun startSession(day: Int, state: GameState, now: Long) = Unit
    fun batteryWait(from: Long, to: Long) = Unit
    fun reward(kind: String, now: Long) = Unit
    fun endSession() = Unit
    fun settledSession(state: GameState, now: Long) = Unit
    fun offlineEvent(credited: java.math.BigInteger) = Unit
    fun adAward(slot: AdSlot, credited: java.math.BigInteger) = Unit
    fun payment(source: String, before: GameState, after: GameState, now: Long) = Unit
    fun activeTime(elapsedMs: Long) = Unit
    fun untilInput(engine: Engine, state: GameState, from: Long, to: Long) = Unit
    fun observe(engine: Engine, state: GameState, now: Long) = Unit
    fun screenAction(action: String, item: String = "") = Unit
    fun jellyGuide(offered: Boolean, followed: Boolean, burst: Boolean) = Unit
    fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long)
    fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int)
    fun startNextRun(kind: String, before: GameState, after: GameState): GameState = after
    fun prestigeAt(sessionIndex: Int): PrestigeChoice? = null
    fun deferPrestige(choice: PrestigeChoice, engine: Engine, state: GameState, now: Long): Boolean = false
    fun alternativeToSync(engine: Engine, state: GameState, now: Long): PrestigeChoice? = null
    fun finished(): Boolean = false
    fun missedPrestige(sessionIndex: Int, action: PrestigeChoice) = Unit
    fun latePrestigeChoice(action: String, state: GameState, day: Double, activeMin: Double) = Unit
    fun endDay(day: Int, state: GameState)
    fun shopSpend(before: GameState, after: GameState) = Unit
    fun ticketUsed(item: CreditItem) = Unit
    fun voucherUsed() = Unit
    fun starBought(cost: Long) = Unit
    fun dayEconomy(day: Int, state: GameState, timeline: Timeline) = Unit
}

// Offline sensitivity only. All defaults keep the existing launch policy.
internal val pace = System.getenv("SIM_PACE").orEmpty()
private val holdLimit = System.getenv("SIM_LAST_HOLD_SESSIONS")?.toInt()?.also { require(it > 0) }
private val minMoves = System.getenv("SIM_FIRST_MOVES")?.toInt() ?: 0
private fun trialAttendance(state: GameState, t: Long): GameState {
    val next = shop.claimAttendance(state, t)
    if (System.getenv("SIM_ONE_STAR") != "1" || next.account.attendDay == state.account.attendDay) return next
    return next.withAccount { it.copy(starVouchers = state.account.starVouchers + if (it.streak == 30) 1 else 0) }
}

class Timeline {
    val dungeonRows = mutableListOf<String>()
    val pacingRows = mutableListOf<String>()
    var firstUnits: Double? = null
    var firstVoucher: Double? = null
    var unitsUsed = 0
    var unitSavings = 0L
    var voucherSteps = 0
    var cappedDeck = 0
    var cappedAll = 0
    var cappedAny = 0
    var pathChecks = 0
    var firstFive: Double? = null
    var mutationReady: Double? = null
    var starData = 0L
    var targetRank = 0
    var targetSpend = java.math.BigInteger.ZERO
    /** (active minutes, day, label) of every first-time unlock. */
    val unlocks = mutableListOf<Triple<Double, Double, String>>()
    val tierDay = sortedMapOf<Int, Double>()
    var lastAppDay: Double? = null
    val levelDays = sortedMapOf<Int, Double>()
    val level124Day get() = levelDays[124]
    var bestSwipeP = java.math.BigInteger.ZERO
    val appBuys = sortedMapOf<String, Double>()
    val appLevels = sortedMapOf<String, MutableMap<Int, Double>>()
    val premiumByApp = sortedMapOf<String, Int>()
    var dataSpent = 0L
    var dataBalance = 0L
    var vouchers = 0
    var vouchersEarned = 0
    val resetDays = mutableListOf<Double>()
    var credits = 0L
    var bought = 0L
    val stars = mutableMapOf<Int, Int>()
    var ads = 0
    val syncDays = mutableListOf<Double>()
    /** Best level when the update arrived (update mode). */
    var updateLevel = 0
    val bestLevelByWeek = sortedMapOf<Int, Int>()
    val runPeakByWeek = sortedMapOf<Int, Int>()
    var finalLevel = 1
    var lastResetLevel: Int? = null
    var lastSyncLevel: Int? = null
    val digitsByWeek = sortedMapOf<Int, Int>()
    var activeMin = 0.0
    var lifetimeFiles = 0L
    var offlineP = java.math.BigInteger.ZERO
    var activeP = java.math.BigInteger.ZERO
    val lifetimeByWeek = sortedMapOf<Int, Long>()
    val runDigitsByDay = sortedMapOf<Int, Int>()
}

/** Every level that opens something: apps, cards, assists, deck slots, event slots, reset, calls. */
fun unlockLevels(): Map<Int, List<String>> {
    val r = engine.rules
    val m = sortedMapOf<Int, MutableList<String>>()
    fun add(l: Int, s: String) { m.getOrPut(l) { mutableListOf() } += s }
    Catalog.forRules(r).filter { r.appUnlockLevel(it) > 1 && !it.gameExpansion }.forEach { add(r.appUnlockLevel(it), "앱 ${it.name}") }
    EventCard.entries.forEach { add(it.unlockLevel, "카드 ${it.label}") }
    Assist.entries.forEach { a -> add(a.unlockLevel, "판 강화 ${a.label}"); a.caps.drop(1).forEach { add(it.first, "${a.label} 최대 ${it.second}") } }
    Catalog.proLevel.forEach { (id, l) -> add(l, "${Catalog.app(id).name} 프로") }
    r.offlineCapSteps.drop(1).forEach { add(it.first, "오프라인 ${it.second}시간") }
    r.maxSlotSteps.drop(1).forEach { add(it.first, "덱 최대 ${it.second}") }
    r.minSlotSteps.drop(1).forEach { add(it.first, "덱 최소 ${it.second}") }
    r.eventSlotSteps.forEach { add(it.first, "이벤트 슬롯 ${it.second}") }
    add(r.setPlay?.firstResetLevel ?: r.resetLevel, "공장 초기화")
    add(r.syncLevel, "클라우드 동기화")
    add(r.callUnlockLevel, "스팸 전화")
    return m
}

/** [update]: on this day (0-based) the pack is switched on, as a content update reaching a veteran save. */
fun playDays(seed: Long, days: Int, plan: DayPlan, resets: Boolean, spam: Boolean = false, update: Pair<Int, com.graviton94.notificationcleaner.core.ContentPack>? = null, payer: Payer = Payer.Free, slots: Set<AdSlot> = AdSlot.entries.toSet(), stopAtLv124: Boolean = false, stopPaidAfterDay: Int? = null, audit: DailyAudit? = null, input: InputPolicy = InputPolicy.Best, deckPolicy: DeckPolicy = DeckPolicy.Synergy, stopAtFirstReset: Boolean = false, holdLateReset: Boolean = false, stopAtLastApp: Boolean = false): Timeline {
    if (Catalog.packs.isNotEmpty()) Catalog.packs = emptySet()  // shared global: only touch it when needed (parallel runs)
    require(!screenOnly || payer.monthlyData == 0L) { "Screen profiles must use a Play product for data purchases" }
    val followPercent = jellyGuideFollowPercent
    require(followPercent == null || (screenOnly && engine.rules.appEffectRefresh == AppEffectPilot.JellyGuide)) {
        "SIM_JELLY_GUIDE_FOLLOW_PERCENT requires screen play with JellyGuide"
    }
    val trial = audit as? ChoiceStudy
    val tl = Timeline()
    val planBatteryAds = screenOnly && payer == Payer.Ads && !scheduledAds
    var levels = unlockLevels()
    fun refreshDeck(state: GameState): GameState {
        val next = chooseDeck(state, deckPolicy).let { trial?.equip(it) ?: it }
        if (screenOnly && state.equipped != next.equipped) audit?.screenAction("setCards", next.equipped.joinToString("|") { it.name })
        return next
    }
    var s = refreshDeck(GrowthProgress.begin(inheritedStars(engine.newGame(START, seed), engine.rules), START))
    var t = START
    var everLevel = 1
    var everResets = 0
    var stallSessions = 0
    var sinceReset = 0
    var resetClock = 0.0
    var bestResetSlope = 0.0
    var heldResetThisRun = false
    var everSyncs = 0
    val gap = (16 * 60 / plan.sessions) * 60_000L
    val ads = AdBudget(payer.adsPerDay)
    val inputRandom = kotlin.random.Random(seed xor 0x52554c4542L)
    val guideRandom = followPercent?.let { kotlin.random.Random(seed xor 0x4A454C4C59L) }
    fun dayOf(ms: Long) = (ms - START) / DAY.toDouble()
    fun note(label: String) { tl.unlocks += Triple(tl.activeMin, dayOf(t), label) }
    fun syncCurrent(gain: Double, gb: Long) {
        if (traceResets && seed == traceSeed) println("  동기화 d${"%.1f".format(dayOf(t))} Lv${s.level} +$gb GB 평생 ${s.backup.cloud.lifetime + gb} 이번 주기 파일 ${s.backup.lifetime}")
        tl.lastSyncLevel = s.level
        val synced = checkNotNull(if (screenOnly) meta.sync(s, t) else engine.sync(s, t))
        audit?.prestige("sync", s, synced, t, gain, stallSessions, sinceReset)
        s = audit?.startNextRun("sync", s, synced) ?: synced
        tl.syncDays += dayOf(t)
        everSyncs++
        CloudItem.entries.filter { it.minSyncs == everSyncs && engine.cloudVisible(it) }.forEach { note("클라우드 ${it.label}") }
        val stocked = spendBackup(spendCloud(s))
        audit?.shopSpend(s, stocked)
        s = refreshDeck(stocked)
        stallSessions = 0
        sinceReset = 0
        bestResetSlope = 0.0
        resetClock = tl.activeMin
        heldResetThisRun = false
    }
    val gameApps = if (engine.rules.gameExpansion) Catalog.forRules(engine.rules).filter { it.gameExpansion } else emptyList()
    val gameUnlocks = mutableSetOf<String>()
    var evaluatedGameLevel = 0
    var evaluatedGameResets = -1L
    var seenLevels: Map<String, Int>? = null
    var highestLevel = 0
    var weekRunPeak = 1
    val milestonesToRecord = listOf(1, 3, 5, 8, 12)
    fun reachedTarget(day: Int) = stopAtLv124 && day >= (audit?.throughDay ?: 0) && tl.level124Day != null
    val playDeck = System.getenv("SIM_DUNGEON")?.takeIf { it.startsWith("play-") }?.let { DungeonPlayStudy(it) }
    val trialDeck = System.getenv("SIM_DUNGEON")?.takeIf { playDeck==null }?.let { DungeonSensitivity(it) }
    var moves = 0
    var previousLevel = 1
    var since = 0.0
    var plateau = 0.0
    var tenLevel = 0
    var tenMoves = 0
    fun observe() {
        if (pace.isNotEmpty()) {
            if (tl.activeMin <= 10.0) { tenLevel = s.level; tenMoves = moves }
            plateau = maxOf(plateau, tl.activeMin - since)
            if (s.level != previousLevel) { previousLevel = s.level; since = tl.activeMin }
        }
        audit?.observe(engine, s, t)
        if (gameApps.isNotEmpty()) {
            val level = maxOf(s.level, s.backup.bestLevel)
            val resets = engine.paidFactoryResets(s)
            if (level != evaluatedGameLevel || resets != evaluatedGameResets) {
                evaluatedGameLevel = level
                evaluatedGameResets = resets
                gameApps.filter { it.id !in gameUnlocks && engine.unlocked(s, it.id) }.forEach {
                    gameUnlocks.add(it.id)
                    note("앱 ${it.name}")
                }
            }
        }
        weekRunPeak = maxOf(weekRunPeak, s.level)
        while (highestLevel < s.level) tl.levelDays[++highestLevel] = dayOf(t)
        if (s.appLevels === seenLevels) return
        trialDeck?.record(s)
        playDeck?.record(s)
        seenLevels = s.appLevels
        for ((app, level) in s.appLevels) {
            tl.appBuys.putIfAbsent(app, dayOf(t))
            tl.tierDay.putIfAbsent(Catalog.app(app).tier, dayOf(t))
            val milestones = tl.appLevels.getOrPut(app) { sortedMapOf() }
            for (tier in milestonesToRecord) if (level >= tier) milestones.putIfAbsent(tier, dayOf(t))
        }
    }
    observe()

    play@ for (day in 0 until days) {
        if (update != null && day == update.first) {
            Catalog.packs = setOf(update.second)
            levels = unlockLevels()
            tl.updateLevel = maxOf(s.backup.bestLevel, s.level)
            tl.lastAppDay = null  // from now on the pack's top app is the last app
        }
        for (session in 0 until plan.sessions) {
            val previousAttendance = s.account.streak
            val begin = START + day * DAY + session * gap
            if (screenOnly) s = GrowthProgress.lockPeriodAtEntry(s, begin, engine.rules)
            if (t < begin) {
                val settlement = engine.settleOfflineWithBonus(s, begin - t, begin)
                val back = settlement.state
                val got = settlement.paid
                audit?.payment("offline", s, back, begin)
                if (settlement.liveEventExtra.signum() > 0) audit?.offlineEvent(settlement.liveEventExtra)
                s = if (screenOnly && engine.rules.commerceTrial) trialAttendance(back, begin)
                    else if (screenOnly) shop.claimPassDaily(trialAttendance(back, begin), begin) else back
                tl.vouchersEarned += s.account.starVouchers - back.account.starVouchers
                tl.offlineP += got
                t = begin
                observe()
                if (reachedTarget(day)) break@play
                // Save one of the five ads for the longest return; reserve the others for the planned boosts.
                val takeReturnAd = if (planBatteryAds) session == 0 else !scheduledAds || payer != Payer.Ads ||
                    session == if (day == 0) plan.sessions / 2 else 0
                if (!payer.pass && takeReturnAd && AdSlot.OfflineDouble in slots && got.signum() > 0 && ads.take(t)) {
                    shop.watchAd(s, AdSlot.OfflineDouble, t, got)?.let {
                        val credited = it.runEarned - s.runEarned
                        audit?.payment("ad_offline_double", s, it, t)
                        s = it
                        tl.offlineP += credited
                        tl.ads++
                        audit?.adAward(AdSlot.OfflineDouble, credited)
                    } ?: ads.refund()
                }
            }
            val beforeEconomy = s.runEarned
            s = economy(s, t, session, payer, tl, slots, ads, audit)
            tl.activeP += (s.runEarned - beforeEconomy).max(java.math.BigInteger.ZERO)
            observe()
            if (reachedTarget(day)) break@play
            val quiet = engine.activateDnd(s, t)  // 방해 금지 at the start of a session
            if (screenOnly && quiet !== s) audit?.screenAction("dnd")
            s = quiet
            if (traceDays && seed == traceSeed && day in 4..5) println("  세션 d$day s$session lv=${s.level} levelFor=${engine.rules.levelFor(s.runEarned, s.backup.lv(BackupItem.FastBoot))} room=${engine.jackpotRoom(s, 3)} run=${s.runEarned} rows=" + s.rows.joinToString(" ") { "${it.kind}:${it.app}:${it.count}${it.alert ?: ""}" } + " deck=${s.active} drill=${s.drillUntil - t} dnd=${s.dndUntil - t} crash=${s.crashBoost}")
            audit?.startSession(day + 1, s, t)
            if (s.account.streak > previousAttendance) audit?.reward("attendance", t)
            val levelAtStart = s.level
            val end = t + (if (day == 0 && pace == "long") 45 else plan.sessionMin) * 60_000L
            val controls = SessionControls(t, end)
            var pendingJellyGuide: Beat.AppSetup? = null
            while (t < end) {
                val canStartFever = s.feverGaugeBp >= 10_000
                val hasEnergy = engine.canSwipe(s, t) || canStartFever
                val waitForEnergy = if (hasEnergy) t else maxOf(s.nextChargeAt, t + 1)
                val move = controls.next(t, maxOf(plan.manualFloorMs, 3_000L), waitForEnergy)
                val step = (move ?: end) - t
                check(step > 0) { "${input.name} clock must advance at Lv${s.level}" }
                audit?.activeTime(minOf(step, end - t))
                audit?.untilInput(engine, s, t, t + step)
                if (!hasEnergy) audit?.batteryWait(t, minOf(t + step, waitForEnergy, end))
                t += step
                tl.activeMin += step / 60_000.0
                if (move == null) break
                s = engine.tick(s, t)
                observe()
                val started = engine.startFever(s, t)
                if (started !== s) audit?.screenAction("fever")
                s = started
                val ordinaryTarget = manualTarget(engine, s, t, input, inputRandom, prioritizeCall = screenOnly)
                val cue = pendingJellyGuide?.takeIf { it.availableOn(s) }
                val follows = cue != null && guideRandom != null && guideRandom.nextInt(100) < followPercent
                val target = if (follows) cue?.nextId else ordinaryTarget
                pendingJellyGuide = null
                val o0 = target?.let { trial?.rescue(s,it,t) ?: engine.swipe(s, it, t) }
                if (engine.rules.fallingChains) controls.dispatched(move, o0)
                if (o0 == null && traceDays && seed == traceSeed && day == 5 && session == 0 && t < begin + 20_000) println("  막힘 target=$target energy=${s.energy} rows=" + s.rows.joinToString(" ") { "${it.kind}:${it.app}:${it.count}${it.alert ?: ""}" })
                val best = s.bestSwipe
                val o = o0 ?: continue
                if (followPercent != null) {
                    pendingJellyGuide = o.beats.filterIsInstance<Beat.AppSetup>().singleOrNull { it.app == "game_jelly" && it.row == null }
                    audit?.jellyGuide(pendingJellyGuide != null, follows, follows && cue?.pairBurst(o.beats) == true)
                }
                audit?.swipe(engine, s, o, t)
                s = if (screenOnly) meta.record(o.state, o, t) else o.state
                if (engine.rules.growthEdition == 1) s = AppMedals.record(s, o, shop).first   // after meta, as WebSession does: meta starts again from o.state
                if (stopAtLv124) tl.bestSwipeP = tl.bestSwipeP.max(o.earned)
                observe()
                if (reachedTarget(day)) break@play
                // 최고 기록 ×2: offered when a swipe beats the run's best (only worth it once the run is going).
                val takeRecordAd = if (planBatteryAds) shop.adsLeft(s, AdSlot.Battery, t) == 0 else
                    !scheduledAds || payer != Payer.Ads || session == plan.sessions - 1
                val record = o.state.bestSwipe
                if (takeRecordAd && AdSlot.BestDouble in slots && s.level >= engine.rules.bestDoubleFrom && record > best &&
                    shop.adsLeft(s, AdSlot.BestDouble, t) > 0 && ads.take(t)) {
                    shop.watchAd(s, AdSlot.BestDouble, t, record)?.let {
                        val credited = it.runEarned - s.runEarned
                        audit?.payment("ad_best_double", s, it, t)
                        s = it
                        tl.activeP += credited
                        tl.ads++
                        audit?.adAward(AdSlot.BestDouble, credited)
                    } ?: ads.refund()
                }
                if (s.energy == 0) shop.useTicket(s, CreditItem.Battery, t)?.let { audit?.ticketUsed(CreditItem.Battery); s = it }
                val takeBatteryAd = !scheduledAds || payer != Payer.Ads || session == plan.sessions - 1
                if (takeBatteryAd && AdSlot.Battery in slots && s.energy == 0 && !engine.feverActive(s, t) &&
                    shop.adsLeft(s, AdSlot.Battery, t) > 0 && ads.take(t)) {
                    shop.watchAd(s, AdSlot.Battery, t)?.let {
                        s = it
                        tl.ads++
                        audit?.adAward(AdSlot.Battery, java.math.BigInteger.ZERO)
                    } ?: ads.refund()
                }
                // A pass holder can spend the data received with the pass on a fixed-size power bank.
                if (trial != null) {
                    if (s.energy == 0) s = trial.bank(s,t)
                } else if (payer.pass && s.energy == 0 && !engine.feverActive(s, t)) {
                    shop.buyItem(s, CreditItem.Battery, t)?.let { s = it }
                }
                // Five taps per second while the drill overlay has the board locked.
                if (o.beats.any { it is Beat.Swiped && it.row.event == EventCard.Drill }) {
                    repeat(50) { i ->
                        val tapAt = if (screenOnly) t + (i + 1) * 200L else t
                        if (!screenOnly || tapAt <= end) s = engine.tapDrill(s, tapAt)
                    }
                }
                moves++
                tl.activeP += o.walletPaid
                if (engine.rules.starMode.path) {
                    tl.pathChecks++
                    val cap = engine.rankCap(s)
                    if (s.active.any { s.appLevels.getValue(it) >= cap }) {
                        tl.cappedAny++
                        if (s.active.all { s.appLevels.getValue(it) >= cap }) {
                            tl.cappedDeck++
                            if (s.appLevels.values.all { it >= cap }) tl.cappedAll++
                        }
                    }
                }
                val priorSteps = trial?.focusedSteps ?: 0
                val prepared = trial?.prepare(s) ?: s
                val (spent, bought) = spend(prepared, deckPolicy)
                val targeted = (trial?.focusedSteps ?: 0) - priorSteps
                if (spent !== s) audit?.shopSpend(s, spent)
                s = spent
                if (screenOnly) {
                    val upgrades = bought.count { it == "강화" }
                    if (upgrades + targeted > 0) s = meta.upgraded(s, upgrades + targeted, t)
                    for (purchase in bought) {
                        val action = when (purchase.substringBefore(':')) {
                            "앱" -> "buy"
                            "강화" -> "upgrade"
                            "카드" -> "buyEvent"
                            "판" -> "buyAssist"
                            "프로" -> "buyPro"
                            else -> continue
                        }
                        audit?.screenAction(action, purchase.substringAfter(':'))
                    }
                }
                if (targeted > 0 || bought.isNotEmpty() || o.beats.any { it is Beat.LevelUp }) s = refreshDeck(s)
                while (s.level > everLevel) {
                    everLevel++
                    levels[everLevel]?.forEach { note(it) }
                }
                observe()
                if (reachedTarget(day)) break@play
                if (tl.lastAppDay == null && LAST_APP in s.appLevels) {
                    tl.lastAppDay = dayOf(t)
                    if (stopAtLastApp) break@play
                }
                // Exploit probe: from week 2, reset the moment Lv25 is reached.
                if (spam && day >= 7 && s.level >= engine.resetLevelFor(s) && engine.backupFilesNow(s) > 0) {
                    s = chooseDeck(spendBackup(engine.factoryReset(s, t)!!), deckPolicy)
                    tl.resetDays += dayOf(t)
                }
            }
            if (screenOnly && s.level >= 13 && System.getenv("SIM_RUN_PAY") != "0") for (run in com.graviton94.notificationcleaner.core.RunPay.Run.entries) {   // one weekly contest and one daily challenge a day
                if (com.graviton94.notificationcleaner.core.RunPay.left(s, run, t) < 1_000) continue
                val limit = if (run == com.graviton94.notificationcleaner.core.RunPay.Run.Contest) 30 else 20
                val paid = com.graviton94.notificationcleaner.core.RunPay.finish(meta, shop, s, run, com.graviton94.notificationcleaner.core.RunTally(limit, limit, 1, 0, 5), limit, t)
                audit?.payment("run_pay:${run.id}", s, paid.state, t)
                tl.activeP += paid.p
                s = paid.state
                if (System.getenv("SIM_RUN_ALL") == "1") repeat(run.counted - 1) { s = com.graviton94.notificationcleaner.core.RunPay.finish(meta, shop, s, run, com.graviton94.notificationcleaner.core.RunTally(limit, limit, 1, 0, 5), limit, t).state }
            }
            if (screenOnly && s.account.missionDay < com.graviton94.notificationcleaner.core.dayOf(t)) {
                val claimed = meta.claimMissions(shop, s, t) ?: s
                if (claimed !== s) {
                    audit?.screenAction("claimMissions")
                    audit?.reward("mission", t)
                }
                s = claimed
            }
            if (screenOnly && GrowthProgress.active(s, t, engine.rules)) {
                val before = s
                fun recordGrowth(source: String, next: GameState?) {
                    if (next == null) return
                    audit?.payment(source, s, next, t)
                    s = next
                }
                recordGrowth("growth_daily", GrowthProgress.claimMission(shop, s, t, false))
                recordGrowth("growth_weekly", GrowthProgress.claimMission(shop, s, t, true))
                for (achievement in com.graviton94.notificationcleaner.core.Achievement.entries) {
                    recordGrowth("achievement:${achievement.name}", GrowthProgress.claimAchievement(shop, s, achievement, t))
                }
                if (s !== before) audit?.reward("growth", t)
                tl.activeP += s.runEarned - before.runEarned
            }
            if (screenOnly && claimBookRewards && s.account.claimedBook.size < CollectionRewards.milestones.keys.count { it <= Catalog.apps.size }) {
                for (at in CollectionRewards.milestones.keys) {
                    val claimed = CollectionRewards.claimBook(s, at, shop) ?: continue
                    tl.vouchersEarned += claimed.account.starVouchers - s.account.starVouchers
                    s = claimed
                    audit?.screenAction("claimBook", at.toString())
                }
            }
            if (trial != null) s = trial.invest(s)
            audit?.endSession()
            audit?.settledSession(s, t)
            stallSessions = if (s.level > levelAtStart) 0 else stallSessions + 1
            if (traceDays && seed == traceSeed && resets && day in 4..6) println("  d$day s$session lv ${s.level} P ${s.runEarned.toString().length}자리 지갑 ${s.wallet.toString().length} 덱 ${s.active.size} 백업 ${s.backup.files}/${s.backup.lifetime} 초기화 ${s.backup.resets} 배터리 ${s.energy} 속도 ${s.earnRate} 부스트 ${s.account.boostUntil - t} 레벨P ${s.runEarned}")
            // Reset when it raises the lifetime-file bonus by 60% or more, or when the run has stalled for 3 sessions.
            val offer = engine.backupFilesNow(s)
            val pct = engine.rules.lifetimeFilePercent
            val gain = if (s.backup.lifetimeWide == null && offer < Long.MAX_VALUE - s.backup.lifetime)
                (100.0 + pct * (s.backup.lifetime + offer)) / (100.0 + pct * s.backup.lifetime)
            else {
                val base = java.math.BigInteger.valueOf(100) + java.math.BigInteger.valueOf(pct.toLong()) * s.backup.lifetimeExact
                val add = java.math.BigInteger.valueOf(pct.toLong()) * engine.backupFilesExact(s)
                (base + add).toBigDecimal().divide(base.toBigDecimal(), java.math.MathContext.DECIMAL64).toDouble()
            }
            sinceReset++
            val sessionIndex = day * plan.sessions + session
            val scripted = audit?.prestigeAt(sessionIndex)
            if (scripted == PrestigeChoice.Hold || (scripted == null && savingForLastApp(s) && (holdLimit == null || stallSessions < holdLimit))) continue
            val nearLastApp = screenOnly && engine.rules.progressionV3 && tl.lastAppDay == null &&
                s.level in LATE_PRESTIGE_MIN_LEVEL until lastApp.unlockLevel
            // 2nd prestige: sync at the wall, when resets have stopped paying for a while.
            val gb = engine.cloudGbNow(s, t)
            val syncChoice = if (scripted != null) scripted == PrestigeChoice.Sync else if (engine.rules.progressionV3)
                engine.syncWall(s, t) else (sinceReset >= 4 && stallSessions >= 2) || engine.syncCadenceReady(s, t)
            var resetInstead = false
            if (resets && gb > 0 && syncChoice) {
                if (scripted == null && audit?.deferPrestige(PrestigeChoice.Sync, engine, s, t) == true) continue
                val alternative = if (scripted == null) audit?.alternativeToSync(engine, s, t) else null
                if (alternative == PrestigeChoice.Hold) continue
                resetInstead = alternative == PrestigeChoice.Reset && s.level >= engine.resetLevelFor(s) && offer > 0
                if (!resetInstead) {
                    if (nearLastApp) audit?.latePrestigeChoice("sync", s, dayOf(t), tl.activeMin)
                    syncCurrent(gain, gb)
                    continue
                }
            }
            if (scripted == PrestigeChoice.Sync) {
                audit?.missedPrestige(sessionIndex, scripted)
                continue
            }
            val resetSlope = Math.log(gain) / (tl.activeMin - resetClock).coerceAtLeast(1.0)
            val resetByPolicy = if (derivativeReset) bestResetSlope > 0 && resetSlope < 0.95 * bestResetSlope else gain >= 1.6
            bestResetSlope = maxOf(bestResetSlope, resetSlope)
            val resetChoice = if (resetInstead || scripted == PrestigeChoice.Reset) true else if (engine.rules.progressionV3)
                engine.resetCadenceReady(s) else resetByPolicy || stallSessions >= 3 || engine.resetCadenceReady(s)
            if (resets && s.level >= engine.resetLevelFor(s) && offer > 0 && resetChoice && (tl.resetDays.isNotEmpty() || moves >= minMoves)) {
                if (scripted == null && audit?.deferPrestige(PrestigeChoice.Reset, engine, s, t) == true) continue
                if (nearLastApp && holdLateReset && !heldResetThisRun && s.level >= s.backup.bestLevel - 1) {
                    heldResetThisRun = true
                    audit?.latePrestigeChoice("wait", s, dayOf(t), tl.activeMin)
                    continue
                }
                if (nearLastApp) audit?.latePrestigeChoice("reset", s, dayOf(t), tl.activeMin)
                if (traceResets && seed == traceSeed) println("  초기화 d${"%.1f".format(dayOf(t))} Lv${s.level} P${s.runEarned.toString().length}자리 +$offer 파일 평생 ${s.backup.lifetime + offer} 가치Lv${s.backup.lv(com.graviton94.notificationcleaner.core.BackupItem.Value)} 유효초기화 ${s.backup.resets} 덱 ${s.active.size} 최고티어 ${s.appLevels.keys.maxOf { com.graviton94.notificationcleaner.core.Catalog.app(it).tier }} 정체 $stallSessions")
                tl.lastResetLevel = s.level
                s = shop.useTicket(s, CreditItem.BackupBoost, t)?.also { audit?.ticketUsed(CreditItem.BackupBoost) } ?: if (payer.monthlyData > 0) shop.buyItem(s, CreditItem.BackupBoost, t) ?: s else s
                val beforeReset = s
                val reset = (if (screenOnly) meta.reset(s, t) else engine.factoryReset(s, t))!!
                audit?.prestige("reset", s, reset, t, gain, stallSessions, sinceReset)
                s = audit?.startNextRun("reset", s, reset) ?: reset
                tl.resetDays += dayOf(t)
                if (stopAtFirstReset) break@play
                everResets++
                if (s.backup.cloud.syncs == 0) BackupItem.entries
                    .filter { it.minResets == everResets && engine.backupVisible(it) }
                    .forEach { note("백업 ${it.label}") }
                if (s.backup.cloud.syncs == 0 && s.backup.resets == engine.rules.secondEventSlotResets) {
                    note("백업 두 번째 이벤트 슬롯 +1")
                }
                // Test the player choosing the newly available action before buying upgrades for another run.
                if (syncAfterReset && !resetInstead && screenOnly && scripted == null && tl.lastAppDay != null &&
                    engine.repeatSyncOfferAfterReset(beforeReset, s, t).signum() > 0 &&
                    audit?.deferPrestige(PrestigeChoice.Sync, engine, s, t) != true &&
                    audit?.alternativeToSync(engine, s, t) == null) {
                    stallSessions = 0
                    sinceReset = 0
                    syncCurrent(1.0, engine.cloudGbNow(s, t))
                    continue
                }
                val stocked = spendBackup(spendCloud(s))
                audit?.shopSpend(s, stocked)
                s = refreshDeck(stocked)
                stallSessions = 0
                sinceReset = 0
                bestResetSlope = 0.0
                resetClock = tl.activeMin
                heldResetThisRun = false
            } else if (scripted == PrestigeChoice.Reset) {
                audit?.missedPrestige(sessionIndex, scripted)
            }
        }
        if (pace.isNotEmpty()) {
            val left = engine.rules.levelCeil(s.level + 1, s.backup.lv(BackupItem.FastBoot)) - s.runEarned
            tl.pacingRows += listOf(day+1, highestLevel, s.level, moves, s.wallet, left, plateau, tenLevel, tenMoves,
                s.account.starVouchers, tl.resetDays.size).joinToString(",")
        }
        if (trialDeck != null) s = trialDeck.end(engine,s,day+1,tl)
        if (playDeck != null) s = playDeck.end(engine,s,day+1,tl)
        tl.runDigitsByDay[day + 1] = s.runEarned.toString().length
        val week = day / 7 + 1
        tl.bestLevelByWeek[week] = maxOf(s.backup.bestLevel, s.level, tl.bestLevelByWeek[week] ?: 0)
        tl.runPeakByWeek[week] = weekRunPeak
        if (day % 7 == 6) weekRunPeak = 1
        tl.digitsByWeek[week] = s.bestSwipe.toString().length
        tl.lifetimeByWeek[week] = s.backup.lifetime
        audit?.endDay(day + 1, s)
        audit?.dayEconomy(day + 1, s, tl)
        if (audit?.finished() == true) break
        if (audit != null && reachedTarget(day + 1)) break
        if (stopPaidAfterDay != null && payer != Payer.Free && day + 1 >= stopPaidAfterDay && tl.lastAppDay != null) break
    }
    tl.finalLevel = s.level
    tl.credits = s.account.creditsFree
    tl.bought = s.account.creditsBought
    tl.dataSpent = s.account.creditsSpent
    tl.dataBalance = s.account.credits
    tl.vouchers = s.account.starVouchers
    tl.premiumByApp.putAll(s.account.premium)
    s.account.premium.forEach { (id, n) -> tl.stars.merge(Catalog.app(id).tier, n, Int::plus) }
    return tl
}

/** Rewarded ads a profile still watches today. */
class AdBudget(private val perDay: Int) {
    private var day = -1L
    private var left = 0
    fun take(t: Long): Boolean {
        val d = (t - START) / DAY
        if (d != day) { day = d; left = perDay }
        if (left <= 0) return false
        left--; return true
    }
    fun refund() { left++ }
}

/** Daily claims, passes, ads, tickets, data spending and premium stars for a [payer] at the start of a session. */
private fun economy(state: GameState, t: Long, session: Int, payer: Payer, tl: Timeline, slots: Set<AdSlot>, ads: AdBudget, audit: DailyAudit?): GameState {
    var s = trialAttendance(state, t)
    if (!screenOnly) s = shop.claimMissions(s, t)
    tl.vouchersEarned += s.account.starVouchers - state.account.starVouchers
    if (payer.pass && engine.rules.commerceTrial) {
        val plan = CommerceTrial.plan(payer.speed)
        val renewal = !shop.passActive(s,t)
        val daily = s.account.passDay < com.graviton94.notificationcleaner.core.dayOf(t)
        if (renewal || daily) {
            val units = if (renewal) plan.units else 0
            val data = (if (renewal) plan.data else 0) + (if (daily) plan.dailyData else 0)
            val banks = if (daily) plan.dailyBanks else 0
            val until = if (renewal) t + plan.claims * 86400000L else s.account.passUntil
            s = shop.credit(s,data.toLong(),bought=true).withAccount { a ->
                a.copy(passUntil=until, speedPass=plan.speed, speedPassUntil=if (plan.speed==null) 0L else until,
                    passDay=com.graviton94.notificationcleaner.core.dayOf(t),starVouchers=a.starVouchers+units,
                    tickets=a.tickets + (CreditItem.Battery to ((a.tickets[CreditItem.Battery] ?: 0)+banks)))
            }
            tl.vouchersEarned += units
        }
    } else if (payer.pass) {
        if (!shop.passActive(s, t)) s = if (payer.speed != null) shop.buySpeedPass(s, t, payer.speed) else shop.buyPass(s, t)
        s = shop.claimPassDaily(s, t)
    }
    if (payer.monthlyData > 0 && session == 0 && dayOf(t).toLong() % 30 == 0L) s = shop.credit(s, payer.monthlyData * if (dayOf(t) < 1) 2 else 1, bought = true)
    fun ad(slot: AdSlot) {
        if (slot !in slots || shop.adsLeft(s, slot, t) <= 0 || !ads.take(t)) return
        shop.watchAd(s, slot, t)?.let {
            audit?.payment("ad:${slot.name}", s, it, t)
            audit?.adAward(slot, it.runEarned - s.runEarned)
            s = it
            tl.ads++
        } ?: ads.refund()
    }
    // A screen-only watcher stacks the income boost and overclock before using refills.
    val planBatteryAds = screenOnly && payer == Payer.Ads && !scheduledAds
    if (session == 0) {
        if (!shop.boostActive(s, t)) ad(AdSlot.Boost)
        if (!planBatteryAds) ad(AdSlot.Warp)
    }
    val overclockSession = if (planBatteryAds && !splitAdBoosts) 0 else 1
    if (session == overclockSession || (session == 3 && !planBatteryAds)) ad(AdSlot.Overclock)
    if (payer.pass && session == 2 && !shop.boostActive(s, t)) ad(AdSlot.Boost)
    if (payer.pass && session == 1) { ad(AdSlot.CreditBox); ad(AdSlot.FreeUpgrade) }
    // Attendance tickets.
    if (!shop.boostActive(s, t)) shop.useTicket(s, CreditItem.Boost, t)?.also { audit?.ticketUsed(CreditItem.Boost) }?.let { s = it }
    while (true) {
        val warped = shop.useTicket(s, CreditItem.Warp, t) ?: break
        audit?.ticketUsed(CreditItem.Warp)
        audit?.payment("ticket_warp", s, warped, t)
        s = warped
    }
    // Spenders: boost every session, then up to a quarter of the daily warp cap each session, stars with the rest.
    if (payer.monthlyData > 0) {
        if (!shop.boostActive(s, t)) shop.buyItem(s, CreditItem.Boost, t)?.let { s = it }
        // Data budget per day goes to 오버클럭 hours (time is what the curve needs), a warp or two with the rest.
        val perDay = payer.monthlyData / 30
        val hours = (perDay * 6 / 10 / shop.price(CreditItem.Overclock)).toInt()
        // Cover the day: buy this session's share of overclock hours, keeping it running into the offline gap.
        repeat((hours + session) / 4) { shop.buyItem(s, CreditItem.Overclock, t)?.let { s = it } }
        if (session == 0) shop.buyItem(s, CreditItem.Warp, t)?.let {
            audit?.payment("credit_warp", s, it, t)
            s = it
        }
    }
    while (true) s = shop.useTicket(s, CreditItem.Overclock, t)?.also { audit?.ticketUsed(CreditItem.Overclock) } ?: break
    if (audit is ChoiceStudy) return audit.open(s,t)
    if (starOwner != null) return s
    if (tl.firstUnits == null && s.account.starVouchers > 0) tl.firstUnits = dayOf(t)
    // A controlled owner tries to finish one mutation instead of spreading
    // every payment over the current deck. Keep the rest of the loop intact.
    val target = pathTarget
    if (target != null) {
        require(engine.rules.starMode.path && screenOnly)
        if (target in s.appLevels) {
            if (s.appLevels.getValue(target) < GrowthPath.mutationRank) {
                val start = s
                val budget = s.wallet / java.math.BigInteger.TEN
                for (step in 1..10) {
                    if (s.appLevels.getValue(target) >= GrowthPath.mutationRank) break
                    val after = engine.upgrade(s,target)
                    if (after === s || start.wallet - after.wallet > budget) break
                    audit?.screenAction("upgrade",target)
                    s = after
                }
                if (s !== start) {
                    tl.targetSpend += start.wallet - s.wallet
                    audit?.shopSpend(start, s)
                }
            }
            tl.targetRank = maxOf(tl.targetRank, s.appLevels.getValue(target))
        }
    }
    val saving = target != null && target in tl.appBuys && s.account.stars(target) < 5
    val candidates = if (saving) listOfNotNull(target) else s.active
    // Star vouchers go to the deck's best app first.
    while (s.account.starVouchers > 0) {
        val id = candidates.filter { (shop.voucherCost(s,it) ?: Int.MAX_VALUE) <= s.account.starVouchers }.maxByOrNull { Catalog.app(it).tier } ?: break
        tl.unitSavings += shop.premiumPrice(s,id)
        val previous = s.account.starVouchers
        s = shop.useStarVoucher(s, id) ?: break
        val spent = previous - s.account.starVouchers
        if (tl.firstVoucher == null) tl.firstVoucher = dayOf(t)
        tl.unitsUsed += spent
        tl.voucherSteps++
        repeat(spent) { audit?.voucherUsed() }
    }
    // Premium: the next star of the deck's best app, as soon as it is affordable.
    while (true) {
        val id = candidates.filter { shop.premiumOpen(s, it) }.maxByOrNull { Catalog.app(it).tier * 10 - s.account.stars(it) } ?: break
        val upgraded = shop.upgradePremium(s, id) ?: break
        tl.starData += s.account.credits - upgraded.account.credits
        audit?.starBought(s.account.credits - upgraded.account.credits)
        s = upgraded
    }
    if (engine.rules.starMode.path) {
        if (tl.firstFive == null && s.account.premium.values.any { it == 5 }) tl.firstFive = dayOf(t)
        if (tl.mutationReady == null && s.backup.cloud.syncs >= 2 && listOf("game_blocks","game_monster").any {
            it in s.appLevels && s.account.stars(it) >= 5 &&
                GrowthPath.peak(s,it) >= GrowthPath.mutationRank
        }) tl.mutationReady = dayOf(t)
    }
    return s
}

private fun dayOf(ms: Long) = (ms - START) / DAY.toDouble()

fun monetization(days: Int, seeds: Long, profiles: List<Profile>) {
    val plan = DayPlan()
    println("=== 과금 프로필 ${days}일 · 시드 $seeds · ${profiles.size}개 프로필 병렬")
    fun d(x: Double?) = if (x == null || x.isNaN()) "-" else "%.1f일".format(x)
    // Every (profile, seed) run is independent: spread them over all cores.
    val jobs = profiles.flatMap { p -> (1L..seeds).map { p to it } }
    val done = jobs.parallelStream().map { (p, seed) -> p to playDays(seed, days, plan, true, payer = p.payer, slots = p.slots) }.toList()
    for (p in profiles) {
        val runs = done.filter { it.first == p }.map { it.second }
        val off = p50(runs.map { val tot = it.offlineP + it.activeP; if (tot.signum() == 0) 0.0 else it.offlineP.toBigDecimal().divide(tot.toBigDecimal(), java.math.MathContext.DECIMAL64).toDouble() * 100 })
        println("[${p.label}] 첫 초기화 ${d(p50(runs.mapNotNull { it.resetDays.firstOrNull() }))} · 마지막 앱 ${d(p50(runs.mapNotNull { it.lastAppDay }))} (${runs.count { it.lastAppDay != null }}/$seeds) · 오프라인 ${"%.0f%%".format(off)}" +
            " · 무료 데이터 ${p50(runs.map { it.credits.toDouble() }).toLong()} · 구매 데이터 ${p50(runs.map { it.bought.toDouble() }).toLong()} · 광고/일 ${"%.1f".format(p50(runs.map { it.ads.toDouble() / days }))}")
        println("      주별 최고 레벨 " + runs[0].bestLevelByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(runs.map { (it.bestLevelByWeek[w] ?: 0).toDouble() }).toInt()}" })
    }
}

/** Standard profiles, or "ablate": no ads, each ad placement alone, all ads. */
fun profilesFor(arg: String?): List<Profile> = when (arg) {
    null, "all" -> Payer.entries.map { Profile(it.label, it) }
    "ablate" -> listOf(Profile("광고 없음", Payer.Pass, emptySet())) + AdSlot.entries.map { Profile("${it.label}만", Payer.Pass, setOf(it)) } + Profile("광고 전부", Payer.Pass)
    else -> when {
        arg.startsWith("slot:") -> listOf(Profile(arg, Payer.Pass, setOf(AdSlot.valueOf(arg.removePrefix("slot:")))))
        arg == "screen" -> profilesFor("all").map { it.copy(slots = it.slots - AdSlot.OfflineDouble) }
        arg.startsWith("screen:") -> profilesFor(arg.removePrefix("screen:")).map { it.copy(slots = it.slots - AdSlot.OfflineDouble) }
        else -> arg.split(",").map { Payer.valueOf(it) }.map { Profile(it.label, it) }
    }
}

fun daily(days: Int, seeds: Long) {
    val plan = DayPlan()
    println("=== 일상 플레이 ${days}일 · 하루 ${plan.sessions}회 × ${plan.sessionMin}분 직접 + 오프라인 · 시드 $seeds · 시너지 덱")
    val withReset = (1L..seeds).map { playDays(it, days, plan, true) }
    val noReset = (1L..seeds).map { playDays(it, minOf(days, 30), plan, false) }
    fun d(x: Double?) = if (x == null || x.isNaN()) "-" else "%.1f일".format(x)
    println("[환생] 첫 초기화 ${d(p50(withReset.mapNotNull { it.resetDays.firstOrNull() }))} · 초기화 횟수 ${p50(withReset.map { it.resetDays.size.toDouble() }).toInt()}" +
        " · " + (2..10).joinToString(" · ") { tr -> "${tr}티어 ${d(p50(withReset.mapNotNull { it.tierDay[tr] }))}" } +
        " · 마지막 앱 ${d(p50(withReset.mapNotNull { it.lastAppDay }))} (${withReset.count { it.lastAppDay != null }}/$seeds)")
    println("       주별 최고 레벨 " + withReset[0].bestLevelByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(withReset.map { (it.bestLevelByWeek[w] ?: 0).toDouble() }).toInt()}" })
    println("       주별 최고점 자릿수 " + withReset[0].digitsByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(withReset.map { (it.digitsByWeek[w] ?: 0).toDouble() }).toInt()}" })
    println("[환생 없음 30일] 최고 레벨 ${p50(noReset.map { (it.bestLevelByWeek.values.maxOrNull() ?: 0).toDouble() }).toInt()} · " +
        (2..10).joinToString(" · ") { tr -> "${tr}티어 ${d(p50(noReset.mapNotNull { it.tierDay[tr] }))}" } + " · 마지막 앱 ${noReset.count { it.lastAppDay != null }}/$seeds")
    // Unlock density: gaps between first-time unlocks.
    val gapsMin = withReset.flatMap { tl -> tl.unlocks.zipWithNext { a, b -> b.first - a.first } }
    val gapsDay = withReset.flatMap { tl -> tl.unlocks.zipWithNext { a, b -> b.second - a.second } }
    println("[오프라인 몫] P 중 오프라인 비율 중앙값 " + "%.0f%%".format(p50(withReset.map { val tot = it.offlineP + it.activeP; if (tot.signum() == 0) 0.0 else it.offlineP.toBigDecimal().divide(tot.toBigDecimal(), java.math.MathContext.DECIMAL64).toDouble() * 100 })))
    println("[환생 없음] 회차 누적 P 자릿수 " + listOf(1, 2, 3, 5, 7, 10, 14, 21, 30).joinToString(" · ") { d -> "${d}일 ${p50(noReset.mapNotNull { it.runDigitsByDay[d]?.toDouble() }).toInt()}" })
    println("[해금 밀도] 해금 ${p50(withReset.map { it.unlocks.size.toDouble() }).toInt()}개 · 간격(직접 플레이) p50 ${fmtMin(pct(gapsMin, .5))} p90 ${fmtMin(pct(gapsMin, .9))} 최대 ${fmtMin(gapsMin.maxOrNull() ?: 0.0)} · 달력 최대 공백 ${d(gapsDay.maxOrNull())}")
    if (System.getenv("SIM_SPAM") != null) {
        val spamRuns = (1L..seeds).map { playDays(it, days, plan, true, spam = true) }
        println("[단타 탐지] 평생 백업파일 주별 — 일반: " + withReset[0].lifetimeByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(withReset.map { (it.lifetimeByWeek[w] ?: 0).toDouble() }).toLong()}" })
        println("            단타(2주차부터 Lv25 즉시 초기화): " + spamRuns[0].lifetimeByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(spamRuns.map { (it.lifetimeByWeek[w] ?: 0).toDouble() }).toLong()}" })
        println("            단타 최고 레벨: " + spamRuns[0].bestLevelByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(spamRuns.map { (it.bestLevelByWeek[w] ?: 0).toDouble() }).toInt()}" } + " · 초기화 ${p50(spamRuns.map { it.resetDays.size.toDouble() }).toInt()}회 · 마지막 앱 ${spamRuns.count { it.lastAppDay != null }}/$seeds")
    }
    val tl = withReset[0]
    println("  시드1 해금 순서: " + tl.unlocks.joinToString(" | ") { "${d(it.second)} ${it.third}" })
    println("  시드1 초기화: " + tl.resetDays.joinToString(" ") { d(it) })
    println("[동기화] 첫 동기화 ${d(p50(withReset.mapNotNull { it.syncDays.firstOrNull() }))} · 횟수 ${p50(withReset.map { it.syncDays.size.toDouble() }).toInt()} · 시드1 " + tl.syncDays.joinToString(" ") { d(it) })
}


/**
 * Update check: [launchDays] of play on launch content, then [pack] switches on and play continues for
 * [extraDays]. Reports whether growth restarts and when the pack's top app opens.
 */
fun updateCheck(launchDays: Int, extraDays: Int, seeds: Long, pack: com.graviton94.notificationcleaner.core.ContentPack) {
    val plan = DayPlan()
    println("=== 업데이트 검증 · ${pack.label} · 출시 ${launchDays}일 뒤 적용, ${extraDays}일 더 · 시드 $seeds")
    val runs = (1L..seeds).map { playDays(it, launchDays + extraDays, plan, true, update = launchDays to pack) }
    Catalog.packs = setOf(pack)
    val top = Catalog.apps.maxBy { it.unlockLevel }
    if (Catalog.packs.isNotEmpty()) Catalog.packs = emptySet()  // shared global: only touch it when needed (parallel runs)
    fun d(x: Double?) = if (x == null || x.isNaN()) "-" else "%.1f일".format(x)
    println("적용 시점 최고 레벨 ${p50(runs.map { it.updateLevel.toDouble() }).toInt()} · 11티어 첫 앱 ${d(p50(runs.mapNotNull { it.tierDay[11] }))} · 팩 마지막 앱(${top.name} Lv${top.unlockLevel}) ${d(p50(runs.mapNotNull { it.lastAppDay }))} (${runs.count { it.lastAppDay != null }}/$seeds)")
    println("주별 최고 레벨 " + runs[0].bestLevelByWeek.keys.joinToString(" · ") { w -> "${w}주 ${p50(runs.map { (it.bestLevelByWeek[w] ?: 0).toDouble() }).toInt()}" })
    println("동기화 횟수 ${p50(runs.map { it.syncDays.size.toDouble() }).toInt()} · 적용 후 동기화 ${p50(runs.map { tl -> tl.syncDays.count { it >= launchDays }.toDouble() }).toInt()}")
}
