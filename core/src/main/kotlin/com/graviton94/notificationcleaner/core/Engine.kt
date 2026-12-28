@file:UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

import java.math.BigInteger
import java.math.BigInteger.ZERO
import kotlin.math.pow

internal fun BigInteger.legacyPrestige(): Long = min(BigInteger.valueOf(Long.MAX_VALUE)).toLong()
internal fun BigInteger.widePrestige(): BigInteger? = takeIf { it > BigInteger.valueOf(Long.MAX_VALUE) }

enum class RowKind { App, Wild, Spam, Call, Event, Alert }

/** System alerts (rules v3.1): they never merge; leaving them costs something, swiping them helps. */
enum class Alert(val label: String) { LowBattery("배터리 부족"), Storage("저장공간 부족"), Crash("앱 충돌") }

/** One notification row on the board. Board counts stay small; value multipliers make P large. */
@Serializable
data class Row(
    val id: Long,
    val kind: RowKind,
    val app: String? = null,
    val event: EventCard? = null,
    val count: Int = 0,
    val threshold: Int = 0,
    /** Spam: swipe number at which it copies itself if still on the board. */
    val copyAt: Int = 0,
    /** Event rows: swipe number at which they leave the board (0 = stays). */
    val expireAt: Int = 0,
    /** Alert rows: which alert. For 앱 충돌, [app] is the app that stopped. */
    val alert: Alert? = null,
) {
    val merges: Boolean get() = kind == RowKind.App || kind == RowKind.Wild
    internal fun expiresOn(swipe: Int): Boolean = kind == RowKind.Event && expireAt in 1..swipe
}

data class ChainSetup(val firstId: Long, val nextId: Long, val matchIds: List<Long>)

/** What survives a factory reset: backup files and what they bought. */
@Serializable
data class Backup(
    val files: Long = 0,
    val items: Map<BackupItem, Int> = emptyMap(),
    val resets: Int = 0,
    /** All backup files ever earned. Each adds RuleSet.lifetimeFilePercent to every notification value. */
    val lifetime: Long = 0,
    /** Deepest level any run reached. */
    val bestLevel: Int = 0,
    /** Best run P ever: backup files pay only for beating it. */
    val bestRunP: BigInteger = BigInteger.ZERO,
    /** 2nd prestige: survives a sync together with the app unlock records. */
    val cloud: Cloud = Cloud(),
    /** Highest level earned before the app unlock gates moved in rules v5. */
    val legacyAppUnlockLevel: Int = 0,
    val filesWide: BigInteger? = null,
    val lifetimeWide: BigInteger? = null,
) {
    val filesExact: BigInteger get() = filesWide ?: BigInteger.valueOf(files)
    val lifetimeExact: BigInteger get() = lifetimeWide ?: BigInteger.valueOf(lifetime)

    fun lv(item: BackupItem): Int = items[item] ?: 0
}

/** What survives a 클라우드 동기화: GB and what they bought. */
@Serializable
data class Cloud(
    val gb: Long = 0,
    val items: Map<CloudItem, Int> = emptyMap(),
    /** Syncs that paid GB. */
    val syncs: Int = 0,
    val lifetime: Long = 0,
    /** Most backup files one cycle earned: GB pay only for beating it. */
    val bestCycleFiles: Long = 0,
    /** Paying factory resets made while a content pack was on: pack items open one level per 3 of them. */
    val packResets: Int = 0,
    /** Credits, premium stars, ads and passes: permanent, survives everything (Monetization.kt). */
    val account: Account = Account(),
    val gbWide: BigInteger? = null,
    val lifetimeWide: BigInteger? = null,
    val bestCycleFilesWide: BigInteger? = null,
) {
    val gbExact: BigInteger get() = gbWide ?: BigInteger.valueOf(gb)
    val lifetimeExact: BigInteger get() = lifetimeWide ?: BigInteger.valueOf(lifetime)
    val bestCycleFilesExact: BigInteger get() = bestCycleFilesWide ?: BigInteger.valueOf(bestCycleFiles)

    fun lv(item: CloudItem): Int = items[item] ?: 0
}

@Serializable
data class GameState(
    val rulesVersion: Int,
    /** Top to bottom. */
    val rows: List<Row>,
    /** Owned apps → upgrade level. */
    val appLevels: Map<String, Int>,
    /** The app deck: owned apps allowed to notify. */
    val active: List<String>,
    val events: Set<EventCard> = emptySet(),
    /** The event deck: owned cards that appear on the board. */
    val equipped: List<EventCard> = emptyList(),
    val assists: Map<Assist, Int> = emptyMap(),
    val feverGaugeBp: Int = 0,
    val feverUntil: Long = 0,
    val feverExtendedMs: Long = 0,
    val feverPlaybackMs: Long = 0,
    val feverDurationAtStart: Long = 0,
    val feverMultAtStart: Int = 0,
    val energy: Int,
    val powerBankReserve: Int = 0,
    val nextChargeAt: Long = 0,
    val wallet: BigInteger = ZERO,
    /** P earned in this run; converts into backup files on a factory reset. */
    val runEarned: BigInteger = ZERO,
    val lastEarned: BigInteger = ZERO,
    val bestSwipe: BigInteger = ZERO,
    val bestChain: Int = 0,
    val level: Int = 1,
    val swipes: Int = 0,
    val nextMajorEventAt: Long = 0,
    val previousMajorEvent: String? = null,
    val regionCleared: Map<Region, BigInteger> = emptyMap(),
    val categoryCleared: Map<Category, BigInteger> = emptyMap(),
    /** Apps queued to arrive next, in order (from @모두 공지). */
    val pattern: List<String> = emptyList(),
    val rng: Long,
    val nextId: Long,
    val backup: Backup = Backup(),
    /** Recent income, for offline settlement: P per minute (moving average over swipes). */
    val earnRate: BigInteger = ZERO,
    /** What one swipe pays lately, everything included: a short average that keeps up with a run growing by the minute. */
    val swipePace: BigInteger = ZERO,
    /** Apps whose pro version was bought this run. */
    val pro: Set<String> = emptySet(),
    /** 앱스토어 세일: the next app bought costs half. */
    val saleNext: Boolean = false,
    // Unique-effect state (docs/bible/15-unique-effects.md)
    /** 배다른민족: swipes left that cost no battery. */
    val freeSwipes: Int = 0,
    /** 트래블로까: the next swipe with a burst after buying an app pays ×3. */
    val boostNext: Boolean = false,
    /** 아고다다: the first burst after an offline settlement pays ×3. */
    val returnBurst: Boolean = false,
    /** 넷플러그: swipes left after returning that pay ×2. */
    val returnSwipes: Int = 0,
    /** 모모모 · 에어방앤방: day number of each app's last daily bonus. */
    val dailyBonusDay: Map<String, Long> = emptyMap(),
    /** 메이버: the trending category (×2) for the current 10 swipes. */
    val trend: Category? = null,
    // Timed cards and alerts (rules v3.1)
    /** 생일 축하: day number it last arrived. */
    val birthdayDay: Long = -1,
    /** 알림훈련: running until this time; taps so far (1% each, up to 100). */
    val drillUntil: Long = 0,
    val drillTaps: Int = 0,
    /** 방해 금지: active until this time; uses today. */
    val dndUntil: Long = 0,
    val dndDay: Long = -1,
    val dndUses: Int = 0,
    /** 앱 충돌: the restarted app's next burst pays ×2. */
    val crashBoost: String? = null,
    // Unique effects, phase 2
    /** P of the last swipe that burst something (음성 녹음 · 갤러리 echoes). */
    val lastBurstP: BigInteger = ZERO,
    /** 음성 녹음: swipes left that echo 10% of [lastBurstP]. */
    val echoSwipes: Int = 0,
    /** 쿠빵: swipes left of the dawn-delivery ×2 after a night return. */
    val nightSwipes: Int = 0,
    /** 와이: stacks this run (+2% to social apps each, max 15). */
    val whyStacks: Int = 0,
    /** First-run price cohort locked at entry. Null is the default price. */
    val openingUpgradeScalePermille: Int? = null,
    val runActiveMs: Long = 0,
    val cycleActiveMs: Long = 0,
    val lastActiveSwipeAt: Long = -1,
    val prestigeRhythm: PrestigeRhythm = PrestigeRhythm(),
    val lastAnsweredCallId: Long = -1,
    val batteryGoalApp: String? = null,
    val deckUpgrades: DeckUpgradeRanks? = null,
    val recoveryJob: RecoveryJobProgress? = null,
    val lateChainGoal: LateChainGoal? = null,
    val latePurchaseGoal: LatePurchaseGoal? = null,
    val runShieldUntil: Long = 0,
    val feverSurge: Boolean = false,
    val guardWait: Int = 0,
    val cascadeReady: Boolean = false,
    val rhythm: Rhythm = Rhythm(),
    val boardGoal: BoardGoal = BoardGoal(),
    val runTimes: RunTimes = RunTimes(),
    val previousTimes: RunTimes? = null,
    @kotlinx.serialization.Transient val challengeBoard: Boolean = false,
    @kotlinx.serialization.Transient val runIncomePilot: RunIncomePilot? = null,
    @kotlinx.serialization.Transient val deckMutationPilot: DeckMutationPilot? = null,
) {
    fun assist(a: Assist): Int = assists[a] ?: 0
}

/** Swipes in the short average behind [GameState.swipePace]. */
internal const val PACE_SWIPES = 30L

/** In-memory inputs for the economy simulator. Production saves and sessions never populate this. */
data class RunIncomePilot(
    val all: Int = 0,
    val regions: Map<Region, Int> = emptyMap(),
    val categories: Map<Category, Int> = emptyMap(),
    val categoryInIncomeBudget: Boolean = false,
    val regionPerRankBp: Int = 105,
    val categoryPerRankBp: Int = 175,
    val categoryThreeMembersBp: Int = 0,
    val incomeScalePermille: Int = 1_000,
    val incomeSoftKneeBp: Int = 0,
) {
    fun basisPoints(rank: Int, perRank: Int): Long = deckUpgradeRawBp(rank, perRank)
    private fun rawIncomeBp(region: Region): Long = basisPoints(all, 45) + basisPoints(regions[region] ?: 0, regionPerRankBp)
    fun incomeBp(region: Region): Long = rawIncomeBp(region) * incomeScalePermille / 1_000
    private fun rawCategoryBp(category: Category, realMembers: Int): Long =
        basisPoints(categories[category] ?: 0, categoryPerRankBp + if (realMembers >= 3) categoryThreeMembersBp else 0)
    fun categoryBp(category: Category, realMembers: Int = 2): Long =
        rawCategoryBp(category, realMembers) * incomeScalePermille / 1_000
    fun categoryPct(category: Category): Int = if (categoryInIncomeBudget) 0 else (categoryBp(category) / 100).toInt()

    /** Shares a soft knee across overlapping sources, retaining one part per million of precision. */
    fun incomePartsPerMillion(region: Region, category: Category, realMembers: Int): Long {
        if (incomeSoftKneeBp == 0) return 100 * (incomeBp(region) +
            if (realMembers >= 2) categoryBp(category, realMembers) else 0L)
        val raw = rawIncomeBp(region) + if (realMembers >= 2) rawCategoryBp(category, realMembers) else 0L
        return softDeckIncomePpm(raw, incomeSoftKneeBp, incomeScalePermille)
    }
}

data class DeckMutationPilot(val appId: String, val category: Category)

/** How a notification was cleared, for value effects. */
data class EarnCtx(
    val direct: Boolean = false,
    val fever: Boolean = false,
    /** 로빈훗훗: the swipe's gamble multiplier in ‰. */
    val gamblePermille: Int = 1_000,
    /** 핀트레스트: rows of this app on the board. */
    val pile: Int = 0,
    /** 수입 부스트 is running. */
    val boosted: Boolean = false,
    val effects: MutableSet<String>? = null,
)

/** What happened, in order. The UI replays these; the state is already final. */
data class BurstSynergy(val kind: String, val key: String, val percent: Int)

enum class ChainEndReason { Natural, Spam, Cap }

sealed interface Beat {
    data class Swiped(val row: Row, val earned: BigInteger) : Beat
    data class Swapped(val upperId: Long, val lowerId: Long) : Beat
    data class SpamBlocked(val rowId: Long) : Beat
    data class Merged(val into: Row, val fromId: Long) : Beat
    data class Burst(
        val row: Row, val chain: Int, val earned: BigInteger,
        val valueApp: String, val synergy: BurstSynergy? = null, val effects: Set<String> = emptySet(),
    ) : Beat
    data class Spawned(val row: Row) : Beat
    data class Spawn(val row: Row, val slot: Int, val chain: Int) : Beat
    data class AppSetup(val app: String, val row: Row?, val nextId: Long, val matchIds: List<Long>) : Beat
    data class ChainEnd(val reason: ChainEndReason, val chain: Int, val bursts: Int, val steps: Int) : Beat
    data class FreeUpgrade(val app: String, val level: Int) : Beat
    data class LevelUp(val level: Int) : Beat
    /** 과열 보호: P past the per-swipe level cap was lost. */
    data class Capped(val lost: BigInteger) : Beat
}

data class SwipeOutcome(
    val state: GameState,
    val beats: List<Beat>,
    val earned: BigInteger,
    /** Scoring chain number, including chain-number effects. */
    val chain: Int,
    val cleared: BigInteger,
    val fever: Boolean,
    /** P lost to the jackpot cap (RuleSet.swipeLevelCap). */
    val capped: BigInteger = ZERO,
    val liveEventExtra: BigInteger = ZERO,
    val reserveAdded: BigInteger = ZERO,
    val reserveReleased: BigInteger = ZERO,
    val recoveryPaid: BigInteger = ZERO,
    /** P credited by the replay/opening floor beyond the capped swipe's own payout. */
    val catchUpPaid: BigInteger = ZERO,
    /** Sum of Mega bonuses before whole-swipe modifiers and the level cap. */
    val megaBonusOffered: BigInteger = ZERO,
    val lateChainPaid: BigInteger = ZERO,
    val frontierChainPaid: BigInteger = ZERO,
    val prestigeCarryPaid: BigInteger = ZERO,
    val effectSources: Set<String> = emptySet(),
    val cascadeAddedBeforeScale: BigInteger = ZERO,
    val setGaugeAdded: Map<String,Int> = emptyMap(),
    val relayAddedBeforeScale: BigInteger = ZERO,
    val guardRefund: Int = 0,
    val relaySteps: Int = 0,
    val followAddedBeforeScale: BigInteger = ZERO,
    val judge: ChoiceJudge? = null,
    val noteCompleted: Boolean = false,
    val stageBonusPermille: Int = 0,
    val forecastHit: Boolean = false,
    val planBonusPermille: Int = 0,
    val mutationLink: MutationLink? = null,
    val relayDrops: Int = 0,
    /** Income each replacement set effect added, before the payout scale. */
    val setShare: Map<String,BigInteger> = emptyMap(),
    /** Spam and calls stopped by this swipe, by hand or by an app. */
    val guarded: Int = 0,
) {
    val walletPaid: BigInteger get() = earned - reserveAdded + reserveReleased + recoveryPaid + lateChainPaid + frontierChainPaid + prestigeCarryPaid
}

/** SplitMix64. The whole state of the generator is one Long kept in GameState. */
internal class Rng(var seed: Long) {
    fun next(bound: Int): Int {
        seed += -0x61c8864680b583ebL
        var z = seed
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        return ((z ushr 1) % bound).toInt()
    }

    fun weighted(weights: List<Int>): Int {
        var r = next(weights.sum())
        weights.forEachIndexed { i, w -> if (r < w) return i; r -= w }
        return weights.lastIndex
    }
}

data class OfflineBonusStatus(
    val rewardBonusPermille: Int,
    val ultraBonusPermille: Int,
    val passLeftMs: Long,
    val ultraLeftMs: Long,
) {
    val rewardActive get() = passLeftMs > 0
    val ultraWithPassMultiplierPermille get() =
        ((1_000L + rewardBonusPermille) * (1_000L + ultraBonusPermille) / 1_000L).toInt()
    val multiplierPermille get() = when {
        ultraLeftMs > 0 -> ultraWithPassMultiplierPermille
        rewardActive -> 1_000 + rewardBonusPermille
        else -> 1_000
    }
}

data class OfflineSettlement(
    val state: GameState,
    val paid: BigInteger,
    val basePaid: BigInteger,
    val bonus: OfflineBonusStatus,
    val liveEventExtra: BigInteger = ZERO,
    val capped: BigInteger = ZERO,
)

data class BatteryStatus(
    val energy: Int,
    val cap: Int,
    val rechargeEveryMs: Long,
    val nextCellAtMs: Long?,
    val fullAtMs: Long?,
    val canSwipeNow: Boolean,
    val firstDepletedAtMs: Long?,
)

class Engine(val rules: RuleSet = RuleSet(), val tuning: LiveTuning = LiveTuning()) {
    init {
        require(rules.starMode == StarMode.Off || rules.appEffectRefresh == AppEffectPilot.Off) {
            "Run the star and app-effect pilots separately"
        }
    }

    private val hundred = BigInteger.valueOf(100)

    // Derived values -------------------------------------------------------------------------

    /** SplitMix64 finaliser: effect rolls that must not touch the board's random sequence. */
    private fun mix(x: Long): Long {
        var z = x + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    private fun evolving(s: GameState) = rules.starMode != StarMode.Off && !s.challengeBoard
    private fun star(s: GameState, id: String, base: Int) =
        if (evolving(s)) StarEvolution.value(s, id) else base
    private fun rollStar(s: GameState, id: String, salt: Int = 0): Boolean =
        evolving(s) && s.account.stars(id) > 0 &&
            Math.floorMod(mix(s.rng xor (s.swipes.toLong() shl 32) xor id.hashCode().toLong() xor salt.toLong()), 100L) <
                StarEvolution.value(s, id)
    private fun setValue(s: GameState, set: StarSet) =
        if (!rules.starMode.hasSets || rules.excludedSetForAudit == set.id) 0
        else when (val perk = rules.setPlay?.of(set.id)) {
            null -> set.amount(s,rules.deepSteps)
            // Same place and time as the shipped gauge, only a different size.
            else -> if (perk.kind == "gauge") perk.at(set.tier(s)) else 0
        }

    /** Unique effects work only while the app is in the deck. */
    fun on(s: GameState, appId: String) = appId in s.active

    fun energyCap() = rules.energyCap
    fun chargeMs() = rules.chargeMs

    private fun capacity(backup: Backup): Int {
        val rank = backup.lv(BackupItem.EnergyCap).coerceIn(0, 30)
        return energyCap() + if (rules.progressionV3) rank + (rank / 10) * 2 else 0
    }

    fun energyCap(s: GameState) = capacity(s.backup)

    fun chargeMs(s: GameState): Long {
        val rank = s.backup.cloud.lv(CloudItem.Recharge).coerceIn(0, 30)
        val cut = if (rules.progressionV3) 500L * rank + 2_000L * (rank / 10) else 0
        return (chargeMs() - cut).coerceAtLeast(chargeMs() / 2)
    }

    private fun beginnerQuiet(s: GameState) = rules.progressionV3 && firstRun(s) && s.level <= 10
    fun spamInterval(s: GameState): Int {
        val base = rules.spamEverySwipes * if (beginnerQuiet(s)) 2 else 1
        val rank = if (rules.progressionV3) s.backup.lv(BackupItem.SpamFilter).coerceIn(0, 30) else 0
        return (base * (100 + 7 * rank) + 50) / 100
    }

    fun spamCap(s: GameState): Int = if (rules.progressionV3)
        (rules.spamMax - s.backup.lv(BackupItem.SpamFilter) / 10).coerceAtLeast(1) else rules.spamMax

    fun interruptionInterval(s: GameState, base: Int): Int {
        val rank = if (rules.progressionV3) s.backup.cloud.lv(CloudItem.QuietHours).coerceIn(0, 30) else 0
        return (base * (100 + 5 * rank + 15 * (rank / 10)) + 50) / 100
    }
    fun alertBatteryGain(s: GameState) = 2 + s.backup.lv(BackupItem.Battery).coerceIn(0, 5) / 2 +
        when { !on(s, "grab") -> 0; rollStar(s, "grab") -> 2; else -> 1 }

    fun addEnergy(s: GameState, amount: Int, now: Long, allowReserve: Boolean = false): GameState {
        val current = tick(s, now)
        val cap = energyCap(current)
        val limit = if (allowReserve) Int.MAX_VALUE else maxOf(cap, current.energy)
        val energy = (current.energy.toLong() + amount).coerceIn(0, limit.toLong()).toInt()
        return current.copy(energy = energy, powerBankReserve = (energy - cap).coerceAtLeast(0),
            nextChargeAt = if (energy >= cap) 0 else current.nextChargeAt)
    }

    /** [x] × [permille] / 1000 without overflowing: late-game backup files reach 10^16 and more. */

    /** 속도 구독 bonus on backup files and GB, ‰. */
    fun prestigePermille(s: GameState, now: Long): Long {
        val a = s.backup.cloud.account
        return if (a.speedPass != null && now < a.speedPassUntil) a.speedPass.prestigePermille.toLong() else 1_000L
    }

    /** 오버클럭 / 속도 구독 (Monetization.kt): the whole game runs this much faster, ‰ (the faster one wins). */
    fun speedPermille(s: GameState, now: Long): Long {
        val a = s.backup.cloud.account
        val oc = if (now < a.overclockUntil) rules.overclockPermille.toLong() else 1_000L
        val sub = if (a.speedPass != null && now < a.speedPassUntil) a.speedPass.speedPermille.toLong() else 1_000L
        return maxOf(oc, sub)
    }
    fun feverLevel(s: GameState) = s.backup.lv(BackupItem.Fever)
    fun feverDurationMs(s: GameState): Long {
        val rank = feverLevel(s).coerceIn(0, if (rules.progressionV3) 50 else 5)
        if (!rules.progressionV3) return 10_000L + 200L * rank
        return 10_000L + 150L * rank + 1_000L * (rank / 10) + SetPlay.read(rules,s).feverExtraMs
    }

    fun feverMultiplier(s: GameState): Int {
        val rank = feverLevel(s).coerceIn(0, if (rules.progressionV3) 50 else 5)
        if (!rules.progressionV3) return 2_000 + 40 * rank
        return 2_000 + 30 * rank + 100 * (rank / 10)
    }
    fun feverActive(s: GameState, now: Long) = s.feverUntil > now
    fun startFever(s: GameState, now: Long): GameState {
        if (s.challengeBoard || s.feverGaugeBp < 10_000 || feverActive(s, now)) return s
        val duration = feverDurationMs(s)
        return s.copy(feverGaugeBp = SetPlay.read(rules,s).perk("carry"), feverUntil = now + duration, feverExtendedMs = 0, feverPlaybackMs = 0, feverSurge = false,
            feverDurationAtStart = duration, feverMultAtStart = feverMultiplier(s))
    }

    fun assistMax(s: GameState, item: Assist) =
        if (rules.choiceBoard && item == Assist.Board) minOf(1, item.max(s.level)) else item.max(s.level)

    fun rowCount(s: GameState) = minOf(
        rules.maxRows,
        if (rhythmOn(s)) rules.baseRows + (if (s.active.size >= 6) 1 else 0)
        else if (rules.choiceBoard && !s.challengeBoard) rules.baseRows + (if (s.active.size >= 6) 1 else 0) +
            s.assist(Assist.Board).coerceAtMost(1) + s.backup.lv(BackupItem.Board).coerceAtMost(1)
        else (if (s.challengeBoard && rules.choiceBoard) 7 else rules.baseRows) + maxOf(0, s.active.size - 4) / rules.appsPerExtraRow + s.assist(Assist.Board) + s.backup.lv(BackupItem.Board),
    ) - if (s.rows.any { it.alert == Alert.Storage }) 1 else 0  // 저장공간 부족 left on the board

    fun sandwichPercent(s: GameState) = rules.sandwichPercent + rules.sandwichPerExtraApp * maxOf(0, s.active.size - 4) +
        rules.sandwichPerAssist * s.assist(Assist.Sandwich) + 2 * s.backup.lv(BackupItem.Sandwich) + if (on(s, "feed")) star(s, "feed", 10) else 0
    fun wildPercent(s: GameState) = rules.wildPerAssist * s.assist(Assist.Wild) + s.backup.lv(BackupItem.Wild)
    fun maxSlots(s: GameState): Int {
        val slots = rules.maxSlots(s.level, s.backup)
        // A saved Lv73 deck may already occupy the slot now earned at Lv74.
        return if (s.level == 73 && s.active.size == slots + 1) slots + 1 else slots
    }
    private fun slotFloor(s: GameState) = if (rules.firstRunMinSlots > 0 && firstRun(s)) minOf(rules.firstRunMinSlots, rules.minSlots(s.level))
        else rules.minSlots(s.level)
    fun minSlots(s: GameState) = minOf(slotFloor(s), s.appLevels.size)
    fun eventSlots(s: GameState) = rules.eventSlots(s.level, s.backup)
    fun bestTier(s: GameState) = s.active.maxOf { Catalog.app(it).tier }
    fun rankCap(s: GameState) = GrowthPath.cap(rules, s)
    fun canRank(s: GameState, id: String) = (s.appLevels[id] ?: Int.MAX_VALUE) < rankCap(s)
    fun bestApp(s: GameState) = s.active.maxBy { Catalog.app(it).tier * 1_000 + (s.appLevels[it] ?: 1) }
    private fun longEconomy(s: GameState): Boolean =
        s.account.dailyGoals != null || maxOf(s.level, s.backup.bestLevel) > 400 || s.backup.lifetimeWide != null ||
            (rules.progressionV3 && rules.v3LongUnlockLevel > 0 && s.backup.cloud.syncs > 0 &&
                maxOf(s.level, s.backup.bestLevel) >= rules.v3LongUnlockLevel)

    fun resetWall(s: GameState, notice: Boolean = false): Boolean {
        val rhythm = s.prestigeRhythm
        if (s.level < resetLevelFor(s) || rhythm.windows < rules.wallMinWindows) return false
        val ratio = rhythm.rateRatioPermille() ?: return false
        if (!rules.progressionV3) return ratio <= rules.shallowWallRatioPermille
        val resets = paidFactoryResets(s)
        if (s.level < rhythm.wallLevel || (s.level == rhythm.wallLevel && (!notice || resets < 4))) return false
        val floor = rules.v3WallStartMinutes + rules.v3WallExtensionMinutes.toLong() * resets / (resets + rules.v3WallRampResets)
        val lead = if (!notice) 0 else if (resets < 4) minOf(2, rules.v3ResetHintLeadMinutes) else rules.v3ResetHintLeadMinutes
        val extraMinutes = rhythm.activeMs / 60_000L - floor + lead
        if (extraMinutes < 0) return false
        val limit = (rules.v3ShallowWallRatioPermille + extraMinutes.coerceAtMost(30) * 16).coerceAtMost(830)
        return ratio <= limit
    }

    fun resetSuggested(s: GameState) = s.prestigeRhythm.resetSuggested

    /** Only eligibility changes. Keep the file curve, opening support and repeat sync independent. */
    fun resetLevelFor(s: GameState): Int {
        val gate = rules.setPlay?.firstResetLevel ?: return rules.resetLevel
        return if (s.backup.cloud.syncs == 0 && everResets(s) == 0L) maxOf(gate, rules.resetLevel) else rules.resetLevel
    }

    private fun dungeonRecord(s: GameState) = if (rules.setPlay?.dungeon != null) Dungeon.remember(s) else s

    fun paidFactoryResets(s: GameState): Long = everResets(s)

    fun resetCadenceReady(s: GameState) =
        if (rules.progressionV3) s.prestigeRhythm.resetReady else longEconomy(s) && resetWall(s)

    private fun repeatSync(s: GameState) = rules.progressionV3 && s.backup.cloud.syncs > 0
    fun syncEntryLevel(s: GameState) = when {
        repeatSync(s) -> rules.resetLevel
        rules.progressionV3 -> rules.v3FirstSyncLevel
        else -> rules.syncLevel
    }

    fun canSync(s: GameState, now: Long = s.lastActiveSwipeAt): Boolean {
        if (s.backup.resets < rules.syncMinResets) return false
        if (!rules.progressionV3) return s.level >= syncEntryLevel(s)
        val rhythm = s.prestigeRhythm
        val level = maxOf(s.level, rhythm.latestRun?.level ?: 0)
        if (level < syncEntryLevel(s)) return false
        val cycleStart = rhythm.cycleStartedAt ?: s.account.growthEpochDay.takeIf { !repeatSync(s) && it >= 0 }?.times(86_400_000L)
        val minDays = if (repeatSync(s)) rules.v3RepeatSyncMinDays else rules.v3FirstSyncMinDays
        return (cycleStart == null || now - cycleStart >= minDays * DAY_MS) &&
            syncStallBlockers(s).isEmpty()
    }

    /** A single near-boundary measurement at the first repeat opportunity need not cost an entire extra run. */
    internal fun syncStallBlockers(s: GameState): List<String> {
        // The first sync does not wait for a wall: the backup shop is bought out by day 11, and with the wall it took a month to get here.
        if (rules.replayShapePermille != 1_000 && s.backup.cloud.syncs == 0) return emptyList()
        val rhythm = s.prestigeRhythm
        val levelDelta = rhythm.levelImprovement() ?: Int.MAX_VALUE
        val yieldDelta = rhythm.fileYieldImprovementPermille() ?: Int.MAX_VALUE
        val levelLimit = rules.syncLevelImprovement
        val yieldLimit = rules.v3SyncYieldImprovementPermille
        val levelStalled = levelDelta <= levelLimit
        val yieldStalled = yieldDelta <= yieldLimit
        val boundary = repeatSync(s) && rules.v3RepeatSyncBoundaryGrace && s.backup.resets == rules.syncMinResets
        return buildList {
            if (!levelStalled && !(boundary && yieldStalled && levelDelta <= levelLimit + 1)) add("level_growth")
            if (!yieldStalled && !(boundary && levelStalled && yieldDelta <= yieldLimit + 100)) add("file_yield")
        }
    }

    private fun stalledCycle(rhythm: PrestigeRhythm): Boolean {
        if ((rhythm.levelImprovement() ?: Int.MAX_VALUE) > rules.syncLevelImprovement) return false
        return if (rules.progressionV3)
            (rhythm.fileYieldImprovementPermille() ?: Int.MAX_VALUE) <= rules.v3SyncYieldImprovementPermille
        else
            (rhythm.fileImprovementPermille() ?: Int.MAX_VALUE) <= rules.syncFileImprovementPermille
    }

    fun syncWall(s: GameState, now: Long = s.lastActiveSwipeAt) =
        canSync(s, now) && (rules.progressionV3 || stalledCycle(s.prestigeRhythm))

    fun syncCadenceReady(s: GameState, now: Long = s.lastActiveSwipeAt) =
        (rules.progressionV3 || longEconomy(s)) && syncWall(s, now)

    fun resetTimeRatio(s: GameState): Int? =
        rules.replayTimePermille.takeIf { rules.progressionV3 &&
            s.level >= maxOf(resetLevelFor(s), s.prestigeRhythm.wallLevel) &&
            s.prestigeRhythm.activeMs > 0 && backupFilesExact(s).signum() > 0 }

    fun backupFilesExact(s: GameState): BigInteger {
        if (!longEconomy(s) && !rules.progressionV3) return BigInteger.valueOf(rules.backupFiles(s.runEarned, s.level, s.backup))
        val record = rules.backupFilesExact(s.runEarned, s.level, s.backup)
        val cadence = if (resetCadenceReady(s)) (s.backup.lifetimeExact / BigInteger.valueOf(5)).max(BigInteger.TEN) else ZERO
        return record.max(cadence)
    }

    fun backupFilesNow(s: GameState) = backupFilesExact(s).legacyPrestige()

    internal fun resetFilesWithBooster(s: GameState, base: BigInteger): BigInteger =
        if (s.account.backupBoost) base * BigInteger.valueOf(100L + rules.backupBoostPercent) / hundred else base

    internal fun applyPrestigePass(s: GameState, now: Long, base: BigInteger): BigInteger {
        val multiplier = prestigePermille(s, now)
        return if (multiplier == 1_000L || base.signum() == 0) base
        else base * BigInteger.valueOf(multiplier) / BigInteger.valueOf(1_000)
    }

    /** The deck's synergy bonus % for an app's region and category (0 when alone). */
    fun synergy(s: GameState, appId: String): Pair<Int, Int> {
        val app = Catalog.app(appId)
        val deck = deckMultiplier(s, app, DeckGroups(s.active))
        return deck.region to deck.category
    }

    /** Regions and categories with 2+ apps in the deck: each multiplies every value by RuleSet.diversityPermille. */
    fun activeSets(s: GameState): Int = DeckGroups(s.active).sets

    private class DeckGroups(active: List<String>) {
        val regions = IntArray(Region.entries.size)
        val categories = IntArray(Category.entries.size)
        init {
            for (id in active) {
                val app = Catalog.app(id)
                regions[app.region.ordinal]++
                categories[app.category.ordinal]++
            }
        }
        val sets = regions.indices.count { it != Region.Stock.ordinal && regions[it] >= 2 } + categories.count { it >= 2 }
    }

    private data class DeckMultiplier(val region: Int, val category: Int, val sets: Int)
    private data class DeckScale(val deck: DeckMultiplier, val numerator: BigInteger, val denominator: BigInteger)

    // This fraction depends only on the three synergy values and immutable rules.
    private val deckScales = ThreadLocal.withInitial { arrayOfNulls<DeckScale>(64) }
    private val thousand = BigInteger.valueOf(1_000)
    private val tenThousand = BigInteger.valueOf(10_000)
    private val scoreDenominator = BigInteger.valueOf(10_000_000_000L)
    private val synergyCap = BigInteger.valueOf(rules.synergyCapPermille.toLong())
    private val diversity = BigInteger.valueOf(rules.diversityPermille.toLong())

    private fun deckScale(deck: DeckMultiplier): DeckScale {
        val cache = deckScales.get()
        val slot = deck.hashCode() and (cache.size - 1)
        cache[slot]?.let { if (it.deck == deck) return it }
        var numerator = BigInteger.valueOf((100L + deck.region) * (100L + deck.category)) * diversity.pow(deck.sets)
        var denominator = tenThousand * thousand.pow(deck.sets)
        if (numerator * thousand > synergyCap * denominator) {
            numerator = synergyCap
            denominator = thousand
        }
        // Reduce before scoring so the payout still has one final integer division.
        denominator *= scoreDenominator
        val common = numerator.gcd(denominator)
        return DeckScale(deck, numerator / common, denominator / common).also { cache[slot] = it }
    }

    private fun categoryPercent(s: GameState, category: Category, count: Int): Int =
        rules.synergyPercent(count, s.backup, rules.categorySynergySteps) +
            if (count >= 2) s.runIncomePilot?.categoryPct(category) ?: 0 else 0

    private fun deckMultiplier(s: GameState, app: AppDef, groups: DeckGroups, rank: Int = s.appLevels[app.id] ?: 1): DeckMultiplier {
        val region = if (app.region == Region.Stock) 0 else groups.regions[app.region.ordinal]
        val rs = rules.synergyPercent(region, s.backup, rules.regionSynergySteps).let { if (on(s, "papago")) it * star(s, "papago", 110) / 100 else it }
        val c = groups.categories[app.category.ordinal]
        val extra = if (c >= 2) rules.earlyAppSynergy(app, rank) else 0
        val mutation = (s.deckMutationPilot ?: PrestigeExchange.activeMutation(rules, s) ?: MutationTrials.active(rules, s))?.takeIf {
            !s.challengeBoard && it.appId in s.active && s.account.stars(it.appId) >= rules.premiumMaxStars
        }
        val pilotMember = if (mutation?.category == app.category && c >= 1) 1 else 0
        val secondary = if (mutation?.appId == app.id) {
            val members = groups.categories[mutation.category.ordinal]
            if (members >= 1) categoryPercent(s, mutation.category, members + 1) else 0
        } else 0
        val cs = maxOf(categoryPercent(s, app.category, c + pilotMember) + extra, secondary)
        return DeckMultiplier(rs, cs, maxOf(0, groups.sets - 1))
    }

    private fun digits(n: BigInteger?) = if (n == null || n.signum() <= 0) 1 else n.toString().length

    internal fun notificationValuePermille(s: GameState) = rules.notificationValuePermille(s.backup, longEconomy(s))

    private fun valueBase(s: GameState, app: AppDef, level: Int = s.appLevels[app.id] ?: 1): Pair<BigInteger, BigInteger> {
        val (num, den) = rules.baseValue(app, level, s.backup, taper = longEconomy(s))
        val rd = rules.regionDigitPercent * (digits(s.regionCleared[app.region]) - 1)
        val cd = rules.categoryDigitPercent * (digits(s.categoryCleared[app.category]) - 1)
        val pro = if (app.id in s.pro) BigInteger.valueOf(rules.proMultiplier) else BigInteger.ONE
        val rankSteps = if (s.challengeBoard) 0 else rules.extraSteps(level)
        val unscaled = num * BigInteger.valueOf((100L + rd) * (100L + cd)) * pro
        val native = if (rankSteps == 0) unscaled else unscaled * BigInteger.valueOf(2L + rankSteps)
        val nativeDen = if (rankSteps == 0) den * tenThousand else den * tenThousand * BIG_TWO
        val incomePpm = if (rules.deckUpgradePilot && !s.challengeBoard && s.deckUpgrades != null) {
            DeckUpgrades.incomePpm(s, s.deckUpgrades, app)
        } else s.runIncomePilot?.let { pilot ->
            val members = if (pilot.categoryInIncomeBudget && (pilot.categories[app.category] ?: 0) > 0)
                s.active.count { Catalog.app(it).category == app.category } else 0
            pilot.incomePartsPerMillion(app.region, app.category, members)
        } ?: 0L
        return applyIncomePpm(native to nativeDen, incomePpm)
    }

    private fun applyIncomePpm(base: Pair<BigInteger, BigInteger>, incomePpm: Long): Pair<BigInteger, BigInteger> =
        if (incomePpm == 0L) base
        else base.first * BigInteger.valueOf(1_000_000 + incomePpm) to base.second * BigInteger.valueOf(1_000_000)

    private fun valueAfterMultipliers(base: Pair<BigInteger, BigInteger>, count: BigInteger, deck: DeckMultiplier,
        chainNum: Long, fx: Long, premium: Long): BigInteger {
        val scale = deckScale(deck)
        val scoreFactor = try {
            BigInteger.valueOf(Math.multiplyExact(Math.multiplyExact(chainNum, fx), premium))
        } catch (_: ArithmeticException) {
            BigInteger.valueOf(chainNum) * BigInteger.valueOf(fx) * BigInteger.valueOf(premium)
        }
        return count * base.first * scale.numerator * scoreFactor /
            (base.second * scale.denominator)
    }

    internal fun chainBonusTenths(s: GameState) = 10L + s.backup.lv(BackupItem.ChainBoost) + 2 * s.backup.cloud.lv(CloudItem.CloudChain)

    /** P for [count] notifications of [appId] at chain number [chain]. */
    fun earn(s: GameState, appId: String, count: BigInteger, chain: Int, ctx: EarnCtx = EarnCtx()): BigInteger {
        val app = Catalog.app(appId)
        val link = if (chain > 0 && on(s, "tube")) {
            ctx.effects?.add("tube")
            chain + if (rollStar(s, "tube", chain)) 2 else 1
        } else chain
        val chainNum = 10L + link * chainBonusTenths(s)
        val premium = rules.premiumPermille(s.account.stars(appId)) * (if (ctx.boosted) rules.boostPermille.toLong() else 1_000L)
        return valueAfterMultipliers(valueBase(s, app), count, deckMultiplier(s, app, DeckGroups(s.active)),
            chainNum, effectPermille(s, app, count, chain, ctx), premium)
    }

    fun deckSizeBonus(size: Int): Int = if (size < 4) 0 else rules.deckFourthPermille + rules.deckSlotPermille * (size - 4)

    /** What the first run adds to direct income before the first factory reset opens, in per mille; 1000 from then on. */
    internal fun openingPermille(s: GameState): Long = if (rules.progressionV3 && firstRun(s) && s.level < rules.resetLevel &&
        s.backup.lifetimeExact.signum() == 0)
        (rules.firstRunStartPermille.takeIf { it > 0 && s.level < 10 } ?: rules.firstRunLatePermille.takeIf { it > 0 && s.level >= 13 } ?: rules.v3OpeningManualPermille).toLong() else 1_000

    /** The deck's power as a screen shows it: the first run's income boost is not the deck's, and its end must not look like the deck getting weaker. */
    internal fun shownPower(s: GameState, power: BigInteger): BigInteger = power * BigInteger.valueOf(1_000) / BigInteger.valueOf(openingPermille(s))

    fun manualP(s: GameState, value: BigInteger, deckSize: Int = s.active.size): BigInteger {
        val stage = (maxOf(s.level, s.backup.bestLevel) - 35).coerceIn(0, 25)
        val scale = rules.manualSourceAfterValve.toLong() * (1_000 + stage * rules.manualIncomeRampPermille) / 1_000 * (1_000 + deckSizeBonus(deckSize)) / 1_000
        val opening = openingPermille(s)
        return if (opening == 1_000L) value * BigInteger.valueOf(scale) / BigInteger.valueOf(1_000)
            else value * BigInteger.valueOf(scale * opening) / BigInteger.valueOf(1_000_000)
    }

    /** P per minute at a common reference of 20 single-notification clears. */
    fun appIncomePerMinute(s: GameState, appId: String): BigInteger {
        val base = valueBase(s, Catalog.app(appId))
        val rate = base.first * BigInteger.valueOf(rules.referenceClearsPerMinute * rules.premiumPermille(s.account.stars(appId))) /
            (base.second * BigInteger.valueOf(1_000))
        return manualP(s, rate)
    }

    /** Difference between the exact rounded values before and after one app rank, holding the deck fixed. */
    fun upgradeEarnGain(s: GameState, appId: String, count: BigInteger): BigInteger {
        val app = Catalog.app(appId)
        val groups = DeckGroups(s.active)
        val effect = effectPermille(s, app, count, 0, EarnCtx())
        val premium = rules.premiumPermille(s.account.stars(appId)) * 1_000L
        val current = s.appLevels.getValue(appId)
        if (current >= rankCap(s)) return ZERO
        val deck = deckMultiplier(s, app, groups, current)
        val nextDeck = if (rules.progressionV3 && rules.v3AppCurve && current + 1 == rules.earlyAppStep(app))
            deckMultiplier(s, app, groups, current + 1) else deck
        fun income(level: Int, multiplier: DeckMultiplier) =
            valueAfterMultipliers(valueBase(s, app, level), count, multiplier, 10L, effect, premium)
        return income(current + 1, nextDeck) - income(current, deck)
    }

    /** Compare many decks at one unchanged progression state with the same per-app rounding as [earn]. */
    fun deckValuation(state: GameState, count: BigInteger): (List<String>) -> BigInteger {
        val ranks = state.deckUpgrades.takeIf { rules.deckUpgradePilot && !state.challengeBoard }
        val baseState = if (ranks == null) state else state.copy(deckUpgrades = null, runIncomePilot = null)
        val bases = mutableMapOf<AppDef, Pair<BigInteger, BigInteger>>()
        data class Quote(val app: AppDef, val deck: DeckMultiplier, val effect: Long, val incomePpm: Long)
        val quotes = mutableMapOf<Quote, BigInteger>()
        val context = EarnCtx()
        return { active ->
            val s = state.copy(active = active)
            val groups = DeckGroups(active)
            active.fold(ZERO) { sum, id ->
                val app = Catalog.app(id)
                val incomePpm = ranks?.let { DeckUpgrades.incomePpm(s, it, app) } ?: 0L
                val quote = Quote(app, deckMultiplier(s, app, groups), effectPermille(s, app, count, 0, context), incomePpm)
                sum + quotes.getOrPut(quote) {
                    val base = applyIncomePpm(bases.getOrPut(app) { valueBase(baseState, app) }, quote.incomePpm)
                    valueAfterMultipliers(base, count, quote.deck,
                        10L, quote.effect, rules.premiumPermille(state.account.stars(id)) * 1_000L)
                }
            }
        }
    }

    /** Value effects of the deck on one clear of [app], in ‰ (1000 = none). */
    fun effectPermille(s: GameState, app: AppDef, count: BigInteger, chain: Int, ctx: EarnCtx): Long {
        var m = 1_000L
        val id = app.id
        fun times(p: Long, source: String = id) {
            if (p != 1_000L) ctx.effects?.add(source)
            m = m * p / 1_000
        }
        fun countCategory(category: Category, excludingSelf: Boolean = false) =
            s.active.count { (!excludingSelf || it != id) && Catalog.app(it).category == category }
        val stage = if (evolving(s)) s.account.stars(id) else 0
        fun magnitude(base: Int, source: String = id) = star(s, source, base).toLong()
        if (id == "memo" && ctx.direct) times(magnitude(2_000))
        if (id == "calc" && on(s, id) && chain > 0 && chain % 2 == 0) times(magnitude(1_500))
        if (id == "pin" && ctx.pile >= (if (stage >= 3) 2 else 3)) times(magnitude(1_200))
        if (id == "contacts") times(1_000L + magnitude(150) * countCategory(Category.Social, excludingSelf = true))
        if (id == "photo") times(1_000L + magnitude(150) * countCategory(Category.Media, excludingSelf = true))
        if (id == "career") times(1_000L + magnitude(100) * s.active.map { Catalog.app(it).category }.distinct().count { it != app.category })
        if (on(s, "jobs") && app.category == Category.Work && countCategory(Category.Work) >= 3) times(magnitude(1_200, "jobs"), "jobs")
        if (id == "joox" && ctx.fever) times(magnitude(1_500))
        if (id == "beat" && ctx.fever && chain > 0) times(magnitude(1_300))
        if (id == "mail" && chain >= (if (stage == 5) 1 else 2)) times(magnitude(1_500))
        if (id == "robin" && chain > 0) times(if (stage > 0) maxOf(magnitude(500), ctx.gamblePermille.toLong()) else ctx.gamblePermille.toLong())
        if (on(s, "portal") && s.trend == app.category) times(magnitude(2_000, "portal"), "portal")
        if (id == "duo") times(1_000L + magnitude(20) * minOf(30, s.backup.cloud.account.streak))
        if (on(s, "why") && app.category == Category.Social) times(1_000L + magnitude(20, "why") * s.whyStacks, "why")
        if (rules.gameExpansion) {
            if (id == "game_match" && (chain == 1 || stage == 5 && chain == 2) &&
                (stage >= 3 || count == BigInteger.valueOf(rules.threshold.toLong()))) times(magnitude(1_300))
            if (id == "game_kingdom" && chain > 0 && s.returnSwipes in 1..(if (stage >= 3) 3 else 2)) times(magnitude(1_250))
            if (id == "game_monster" && s.account.collectedApps.size >= (if (stage >= 3) 12 else 16)) times(magnitude(1_250))
            if (on(s, "game_blocks") && app.category == Category.Game && countCategory(Category.Game) >= (if (evolving(s) && s.account.stars("game_blocks") >= 3) 2 else 3))
                times(magnitude(1_120, "game_blocks"), "game_blocks")
        }
        return m
    }

    private fun rhythmElapsed(s: GameState, now: Long): Long =
        if (s.lastActiveSwipeAt < 0) 0L else (now - s.lastActiveSwipeAt).takeIf { it in 1..(chargeMs(s) + 5_000L) } ?: 0L

    /**
     * When the replay floor steps over the old wall, as a share of the time the run before took. The first resets pass
     * their own record early: standing there with nothing to buy is what a second-day player gave up on.
     */
    private fun passWallAt(s: GameState, atWall: Double): Double {
        if (rules.replayShapePermille == 1_000) return .90
        val early = when (s.backup.resets) { 1 -> .60; 2 -> .70; 3 -> .80; else -> .90 }
        return maxOf(early, minOf(.90, atWall + .05))
    }

    private fun replayFloor(s: GameState, elapsed: Long, carryLeadMs: Long = 0L): BigInteger {
        val r = s.prestigeRhythm
        if (r.wallLevel <= 1 || r.wallActiveMs <= 0 || s.level > r.wallLevel) return ZERO
        val time = (r.activeMs + elapsed + carryLeadMs).toDouble() / r.wallActiveMs
        if (time <= 0) return ZERO
        val atWall = rules.replayTimePermille / 1_000.0
        val oldLevel = if (time >= atWall) r.wallLevel else
            (1 + (r.wallLevel - 1) * (if (rules.replayShapePermille == 1_000) time / atWall else (time / atWall).pow(rules.replayShapePermille / 1_000.0))).toInt().coerceAtLeast(1)
        val target = if (time >= passWallAt(s, atWall)) oldLevel + 1 else oldLevel
        return rules.levelCeil(target, s.backup.lv(BackupItem.FastBoot))
    }

    // Only discount the catch-up portion while replaying an old wall. Crossing it
    // is a real milestone. Keep first-run assistance and earned combos intact.
    private fun cardBase(s: GameState, level: Int, direct: BigInteger, record: BigInteger,
                         bursts: Int, index: Int, swapping: Boolean, judge: ChoiceJudge?): BigInteger {
        if (s.challengeBoard || direct >= record) return record
        if (rules.directCardCopy) return direct
        val wall = s.prestigeRhythm
        if (wall.wallLevel <= 1 || wall.wallActiveMs <= 0 || level > wall.wallLevel) return record
        val share = when (rules.replayCopy) {
            ReplayCopy.Full -> return record
            ReplayCopy.ExitOnly -> return direct
            ReplayCopy.Half -> 500
            ReplayCopy.Tenth -> 100
            ReplayCopy.ProtectPlay -> if (bursts > 0 || swapping || guideSwipe(s) ||
                SkillPlay.setup(s,index,rules.threshold) != null) return record else 100
            ReplayCopy.MissOnly -> if (judge?.skillGrade == "miss") 100 else return record
        }
        return direct + (record - direct) * share.toBigInteger() / BigInteger.valueOf(1000)
    }

    private fun applyReplayCarry(before: GameState, after: GameState, elapsed: Long, room: BigInteger): Pair<GameState, BigInteger> {
        val rhythm = after.prestigeRhythm
        val budget = rhythm.replayCarryP
        if (!rules.prestigeCarryPilot || budget.signum() <= 0 || after.level >= rhythm.wallLevel) return after to ZERO
        val lead = minOf(rhythm.activeMs / 3, rhythm.wallActiveMs / 10)
        if (lead <= 0) return after to ZERO
        // The retained income can advance replay only as far as the old wall. Early levels share a local cap.
        val boot = after.backup.lv(BackupItem.FastBoot)
        val ceiling = rules.levelCeil(minOf(rhythm.wallLevel, after.level + 3), boot)
        val paid = (replayFloor(before, elapsed, lead).min(ceiling) - after.runEarned).min(budget).min(room).max(ZERO)
        if (paid.signum() <= 0) return after to ZERO
        val total = after.runEarned + paid
        val level = maxOf(after.level, rules.levelFor(total, boot))
        return after.copy(wallet = after.wallet + paid, runEarned = total, level = level,
            prestigeRhythm = rhythm.copy(replayCarryP = if (level < rhythm.wallLevel) budget - paid else ZERO)) to paid
    }

    /** The least P the first run holds after its swipe number [swipe] (see [RuleSet.firstRunPace]). */
    internal fun firstRunFloor(s: GameState, swipe: Int): BigInteger {
        val pace = rules.firstRunPace
        val at = pace.indexOfLast { it <= swipe }
        if (at < 0 || s.challengeBoard || !firstRun(s) || s.level >= rules.resetLevel) return ZERO
        fun need(index: Int) = rules.levelCeil(rules.resetLevel - pace.lastIndex + index, s.backup.lv(BackupItem.FastBoot))
        if (at == pace.lastIndex) return need(at)
        return need(at) + (need(at + 1) - need(at)) * BigInteger.valueOf((swipe - pace[at]).toLong()) / BigInteger.valueOf((pace[at + 1] - pace[at]).toLong())
    }

    private fun openingSupport(s: GameState, elapsed: Long): BigInteger {
        if (rules.firstRunPace.isNotEmpty()) return firstRunFloor(s, s.swipes + 1)
        if (!rules.v3FirstRunSupport || !firstRun(s) || s.level >= rules.resetLevel) return ZERO
        val minutes = (s.prestigeRhythm.activeMs + elapsed) / 60_000L
        if (minutes < 42) return ZERO
        val limit = if (minutes < 98) rules.resetLevel - 1 else rules.resetLevel
        val target = (11 + (minutes - 42) / 4).coerceAtMost(limit.toLong()).toInt()
        return if (target > s.level) rules.levelCeil(target, s.backup.lv(BackupItem.FastBoot)) else ZERO
    }

    /** Most P this run can still gain in one go without rising more than [steps] levels. */
    fun jackpotRoom(s: GameState, steps: Int): BigInteger =
        if (s.level < rules.jackpotCapFrom) BigInteger.TEN.pow(400) else (rules.levelCeil(s.level + steps + 1, s.backup.lv(BackupItem.FastBoot)) - BigInteger.ONE - s.runEarned).max(ZERO)

    internal fun swipePayoutRoom(s: GameState): BigInteger =
        jackpotRoom(s, rules.swipeLevelCap + if (s.level >= rules.lateGrowthFrom) rules.lateSwipeCapSteps else 0)

    private fun valueApp(s: GameState, row: Row): String = if (row.kind == RowKind.Wild) bestApp(s) else row.app!!

    // Game lifecycle --------------------------------------------------------------------------

    /**
     * First board of a run. Fixed so the first ten seconds teach one thing: the middle row (날씨) sits
     * between two 메모 rows; removing it makes them touch and burst. Counts set the size of the award.
     */
    fun newGame(now: Long, seed: Long, backup: Backup = Backup()): GameState {
        val layout = listOf("alarm" to 1, "weather" to 2, "memo" to 2, "weather" to 1, "memo" to 2, "alarm" to 1, "weather" to 2)
            .plus(if (rules.baseRows >= 9) listOf("memo" to 1, "alarm" to 1) else emptyList())
        val rows = layout.mapIndexed { i, (app, n) -> Row(i + 1L, RowKind.App, app, count = n, threshold = rules.threshold) }
        val remembered = Catalog.apps.filter { it.id !in Catalog.starter }.take(backup.lv(BackupItem.RememberedApps)).map { it.id }
        val s = GameState(
            rulesVersion = rules.version, rows = rows,
            appLevels = (Catalog.starter + remembered).associateWith { 1 }, active = Catalog.starter,
            energy = capacity(backup),
            wallet = BigInteger.valueOf(1_250L * backup.lv(BackupItem.StartFunds)),
            rng = seed, nextId = rows.size + 1L, backup = backup,
            prestigeRhythm = PrestigeRhythm(cycleStartedAt = now.takeIf { rules.progressionV3 }),
            openingUpgradeScalePermille = tuning.openingUpgradeScalePermille.takeIf { firstRun(backup) && it != 1_000 },
        )
        return seedMoney(GrowthProgress.rollPeriods(s, now, rules))
    }

    /** What 시작 자금 puts in the wallet of a run that has earned nothing yet. */
    private fun seedMoney(next: GameState): GameState {
        val s = next
        if (!longEconomy(next)) return next
        val funds = next.backup.lv(BackupItem.StartFunds)
        if (funds == 0) return next
        // Seed money has no recent swipes yet. Use the starting deck's representative direct P.
        val startingClear = next.active.map { earn(next, it, BIG_TWO, 0, EarnCtx(direct = true)) }.sorted()
        val rate = startingClear[startingClear.size / 2] * BigInteger.valueOf(rules.referenceClearsPerMinute.toLong())
        val grant = rate * BigInteger.valueOf(funds.toLong() * 2)
        if (rules.progressionV3 && rules.v3StartFundsLevelCap > 0) {
            val limit = rules.levelP(rules.v3StartFundsLevelCap + funds) / BigInteger.TEN
            return next.copy(wallet = grant.min(limit).max(s.wallet))
        }
        return next.copy(wallet = grant)
    }

    /** Factory reset: converts this run into backup files. Null below the reset level. */
    fun factoryReset(s: GameState, now: Long, exchange: PrestigeExchangeSelection? = null): GameState? {
        if (s.level < resetLevelFor(s)) return null
        val paid = applyPrestigePass(s, now, resetFilesWithBooster(s, backupFilesExact(s)))
        val account = PrestigeExchange.afterPrestige(rules, GrowthPath.seal(rules, dungeonRecord(s.rememberCollection())).copy(backupBoost = false),
            exchange, factory = true, paid = paid.signum() > 0) ?: return null
        val files = s.backup.filesExact + paid
        val lifetime = s.backup.lifetimeExact + paid
        // Only a reset that pays files counts toward reset-gated content.
        return newGame(now, s.rng, s.backup.copy(
            files = files.legacyPrestige(), filesWide = files.widePrestige(),
            lifetime = lifetime.legacyPrestige(), lifetimeWide = lifetime.widePrestige(),
            resets = s.backup.resets + if (paid.signum() > 0) 1 else 0,
            bestLevel = maxOf(s.backup.bestLevel, s.level),
            bestRunP = s.backup.bestRunP.max(s.runEarned),
            legacyAppUnlockLevel = legacyAppUnlockLevel(s),
            cloud = s.backup.cloud.let { c -> if (paid.signum() > 0 && Catalog.packs.isNotEmpty()) c.copy(packResets = c.packResets + 1) else c }
                .let { c -> c.copy(account = MutationTrials.onPrestige(account)) },
        )).copy(
            nextMajorEventAt = s.nextMajorEventAt,
            previousMajorEvent = s.previousMajorEvent, openingUpgradeScalePermille = s.openingUpgradeScalePermille,
            cycleActiveMs = s.cycleActiveMs,
            prestigeRhythm = afterResetRhythm(s, paid),
            dailyBonusDay = carriedDailyAppBonuses(s), previousTimes = s.runTimes.mark(s),
        )
    }

    private fun carriedDailyAppBonuses(s: GameState): Map<String, Long> =
        if (rules.progressionV3 && rules.appEffectRefresh == AppEffectPilot.DailyCarry && !s.challengeBoard)
            s.dailyBonusDay.filterKeys { it == "momo" || it == "airbnb" }
        else emptyMap()

    private fun afterResetRhythm(s: GameState, paid: BigInteger): PrestigeRhythm {
        val r = s.prestigeRhythm
        val record = paid.signum() > 0
        val useWall = record && s.level >= r.wallLevel && r.activeMs > 0
        return PrestigeRhythm(wallLevel = if (useWall) s.level else r.wallLevel,
            wallActiveMs = if (useWall) r.activeMs else r.wallActiveMs,
            previousRun = if (record) r.latestRun else r.previousRun,
            latestRun = if (record) PrestigeRun(s.level, paid, r.activeMs, s.backup.lifetimeExact) else r.latestRun,
            bigWallLevel = r.bigWallLevel, cycleStartedAt = r.cycleStartedAt,
            paidResets = r.paidResets + if (record) 1 else 0,
            replayCarryP = if (record && rules.prestigeCarryPilot) r.carryAfterPrestige(s.level) else ZERO)
    }

    /** Backup shop price after 클라우드 할인. */
    internal fun backupPriceTenths(s: GameState) = 10L - s.backup.cloud.lv(CloudItem.Discount)

    fun backupPriceExact(s: GameState, item: BackupItem): BigInteger {
        val owned = s.backup.lv(item)
        if (item == BackupItem.Fever) {
            val old = listOf(4L, 7L, 11L, 17L, 27L)
            if (!rules.progressionV3 || owned < old.size) return BigInteger.valueOf(old[owned.coerceAtMost(4)])
            return Progression.repeatPrice(old.last(), owned - 3, item.growthPermille, 1)
        }
        if (rules.progressionV3 && (item == BackupItem.SpamFilter || item == BackupItem.EnergyCap))
            return Progression.repeatPrice(item.base, owned, item.growthPermille, 0)
        if (!longEconomy(s)) {
            val legacy = if (item == BackupItem.EventSlot && owned == 1) rules.secondEventSlotPrice else rules.backupPrice(item, owned)
            return BigInteger.valueOf(maxOf(1L, legacy * backupPriceTenths(s) / 10))
        }
        val price = when {
            item == BackupItem.EventSlot && owned == 1 -> BigInteger.valueOf(rules.secondEventSlotPrice)
            rules.progressionV3 && (item == BackupItem.Value || item == BackupItem.Offline) && owned >= item.max ->
                rules.continuedPrestigePrice(item.base, item.growthPermille, owned, item.max)
            else -> rules.prestigePriceExact(item.base, item.growthPermille, owned)
        }
        return (price * BigInteger.valueOf(backupPriceTenths(s)) / BigInteger.TEN).max(BigInteger.ONE)
    }

    fun backupPrice(s: GameState, item: BackupItem): Long = backupPriceExact(s, item).legacyPrestige()

    fun cloudPriceExact(s: GameState, item: CloudItem): BigInteger {
        val rank = s.backup.cloud.lv(item)
        if (rules.progressionV3 && (item == CloudItem.Recharge || item == CloudItem.QuietHours))
            return Progression.repeatPrice(item.base, rank, item.growthPermille, 0)
        if (rules.progressionV3 && cloudRepeats(s, item) && rank >= item.max)
            return rules.continuedPrestigePrice(item.base, item.growthPermille, rank, item.max)
        return if (longEconomy(s)) rules.prestigePriceExact(item.base, item.growthPermille, rank)
            else BigInteger.valueOf(rules.cloudPrice(item, rank))
    }

    /** Reset count the backup shop gates on: real resets plus 백업 상점 단계 유지. */
    fun shopStage(s: GameState) = s.backup.resets + 3 * s.backup.cloud.lv(CloudItem.KeepShop)

    /** Max level of a backup item; 알림 가치 한도 raises 알림 가치's. */
    fun backupMax(s: GameState, item: BackupItem) = item.max + when {
        rules.choiceBoard && item == BackupItem.Board -> 1 - item.max
        item == BackupItem.Value -> 10 * s.backup.cloud.lv(CloudItem.ValueCap)
        item == BackupItem.EventSlot && s.backup.resets >= rules.secondEventSlotResets -> 1
        item == BackupItem.Fever && rules.progressionV3 -> 45
        item == BackupItem.SpamFilter || item == BackupItem.EnergyCap -> if (rules.progressionV3) 0 else -item.max
        else -> 0
    }

    fun backupRepeats(s: GameState, item: BackupItem): Boolean =
        longEconomy(s) && (item == BackupItem.Value || item == BackupItem.Offline)

    fun cloudRepeats(s: GameState, item: CloudItem): Boolean =
        longEconomy(s) && (item == CloudItem.SyncValue || item == CloudItem.CloudOffline || item == CloudItem.Compression)

    fun backupVisible(item: BackupItem) = rules.progressionV3 || (item != BackupItem.SpamFilter && item != BackupItem.EnergyCap)
    fun cloudVisible(item: CloudItem) = rules.progressionV3 || (item != CloudItem.QuietHours && item != CloudItem.Recharge)

    fun backupOpen(s: GameState, item: BackupItem) =
        (s.backup.lv(item) < backupMax(s, item) || backupRepeats(s, item)) && shopStage(s) >= item.minResets

    fun buyBackup(s: GameState, item: BackupItem): GameState {
        val owned = s.backup.lv(item)
        val price = backupPriceExact(s, item)
        if (!backupOpen(s, item) || s.backup.filesExact < price || owned == Int.MAX_VALUE) return s
        val left = s.backup.filesExact - price
        val next = s.copy(backup = s.backup.copy(files = left.legacyPrestige(), filesWide = left.widePrestige(),
            items = s.backup.items + (item to owned + 1)))
        if (rules.replayShapePermille != 1_000 && item == BackupItem.StartFunds && s.runEarned.signum() == 0 && s.active.isNotEmpty())   // bought right after the reset: it helps this run already
            return seedMoney(next.copy(wallet = BigInteger.valueOf(1_250L * (owned + 1)).max(s.wallet))).let { it.copy(wallet = it.wallet.max(s.wallet)) }
        return if (item == BackupItem.EnergyCap) next.copy(powerBankReserve = (next.energy - energyCap(next)).coerceAtLeast(0)) else next
    }

    /** One of every open upgrade not yet owned, cheapest first, then the cheapest again and again until none is affordable. */
    fun buyBackupAll(s: GameState): GameState {
        var at = s
        while (true) {
            val next = BackupItem.entries.filter { backupOpen(at, it) }.sortedWith(compareBy({ at.backup.lv(it) > 0 }, { backupPriceExact(at, it) })).firstNotNullOfOrNull { item -> buyBackup(at, item).takeIf { it !== at } }
            at = next ?: return at
        }
    }

    /** GB a sync pays now: only what beating the best cycle adds. Includes this run's pending backup files. */
    fun cloudGbExact(s: GameState, now: Long = s.lastActiveSwipeAt): BigInteger {
        if (!canSync(s, now)) return ZERO
        val cycle = s.backup.lifetimeExact + backupFilesExact(s)
        val best = cycle.max(s.backup.cloud.bestCycleFilesExact)
        val total = if (longEconomy(s) || rules.progressionV3) rules.cloudTotalExact(best) else BigInteger.valueOf(rules.cloudTotal(best.toLong()))
        val record = (total - s.backup.cloud.lifetimeExact).max(ZERO)
        if (repeatSync(s)) {
            val ceiling = rules.repeatGbCeiling(s.backup.cloud.syncs)
            return record.coerceIn(ceiling / BigInteger.valueOf(4), ceiling)
        }
        val cadence = if (syncCadenceReady(s, now)) (s.backup.cloud.lifetimeExact / BIG_TWO).max(BigInteger.ONE) else ZERO
        return record.max(cadence)
    }

    fun cloudGbNow(s: GameState, now: Long = s.lastActiveSwipeAt): Long = cloudGbExact(s, now).legacyPrestige()

    /** Spendable GB for a repeat sync newly opened by a paid factory reset in the same cycle. */
    internal fun repeatSyncOfferAfterReset(before: GameState, after: GameState, now: Long): BigInteger {
        if (!repeatSync(after) || before.backup.cloud.syncs != after.backup.cloud.syncs ||
            after.backup.resets <= before.backup.resets || canSync(before, now)) return ZERO
        return applyPrestigePass(after, now, cloudGbExact(after, now))
    }

    /**
     * 클라우드 동기화 (2nd prestige): the run and the whole backup layer (files, shop, resets, best run) restart;
     * GB, the cloud shop and app unlocks (best level) stay. [canSync] controls entry.
     */
    fun sync(s: GameState, now: Long, exchange: PrestigeExchangeSelection? = null): GameState? {
        if (!canSync(s, now)) return null
        val gb = cloudGbExact(s, now)
        val collected = s.rememberCollection()
        val c = collected.backup.cloud
        val account = PrestigeExchange.afterPrestige(rules, GrowthPath.seal(rules, dungeonRecord(collected)), exchange, factory = false, paid = gb.signum() > 0)
            ?: return null
        val spendable = c.gbExact + applyPrestigePass(s, now, gb)
        val lifetime = c.lifetimeExact + gb
        val best = c.bestCycleFilesExact.max(s.backup.lifetimeExact + backupFilesExact(s))
        val cloud = c.copy(
            // 속도 구독 bonus GB is spendable but not counted in lifetime, so later syncs still pay in full.
            gb = spendable.legacyPrestige(), gbWide = spendable.widePrestige(),
            syncs = c.syncs + if (gb.signum() > 0) 1 else 0,
            lifetime = lifetime.legacyPrestige(), lifetimeWide = lifetime.widePrestige(),
            bestCycleFiles = best.legacyPrestige(), bestCycleFilesWide = best.widePrestige(),
            account = MutationTrials.onPrestige(account),
        )
        val rhythm = s.prestigeRhythm
        val last = rhythm.latestRun
        val bigWall = maxOf(s.level, last?.level ?: 0, rhythm.wallLevel)
        val carryTime = when {
            rhythm.wallLevel == bigWall && rhythm.wallActiveMs > 0 -> rhythm.wallActiveMs
            last?.level == bigWall -> last.activeMs
            else -> rhythm.activeMs
        }
        val afterSync = PrestigeRhythm(bigWallLevel = bigWall, cycleStartedAt = now, paidResets = rhythm.paidResets)
            .let { if (rules.progressionV3 && gb.signum() > 0 && carryTime > 0)
                it.copy(wallLevel = bigWall, wallActiveMs = carryTime,
                    replayCarryP = if (rules.prestigeCarryPilot) rhythm.carryAfterPrestige(s.level) else ZERO) else it }
        return newGame(now, s.rng, Backup(bestLevel = maxOf(s.backup.bestLevel, s.level), cloud = cloud,
            legacyAppUnlockLevel = legacyAppUnlockLevel(s)))
            .copy(
                nextMajorEventAt = s.nextMajorEventAt,
                previousMajorEvent = s.previousMajorEvent, openingUpgradeScalePermille = s.openingUpgradeScalePermille,
                prestigeRhythm = afterSync,
                dailyBonusDay = carriedDailyAppBonuses(s), previousTimes = s.runTimes.mark(s),
            ).let {
                // The battery upgrades go with the backup shop. One old full battery comes along, so the new start is not over after 30 swipes.
                if (rules.replayShapePermille == 1_000 || gb.signum() == 0) it else it.copy(energy = maxOf(it.energy, capacity(s.backup)))
            }
    }

    /** A cloud item can be bought now: below max, enough syncs; pack items open one level per 3 resets after the update. */
    fun cloudOpen(s: GameState, item: CloudItem): Boolean {
        val c = s.backup.cloud
        val owned = c.lv(item)
        if (!cloudVisible(item)) return false
        if ((owned >= item.max && !cloudRepeats(s, item)) || c.syncs < item.minSyncs) return false
        if (item.pack != null) return item.pack in Catalog.packs && owned < c.packResets / 3
        return true
    }

    fun buyCloud(s: GameState, item: CloudItem): GameState {
        val c = s.backup.cloud
        val owned = c.lv(item)
        val price = cloudPriceExact(s, item)
        if (!cloudOpen(s, item) || c.gbExact < price || owned == Int.MAX_VALUE) return s
        val left = c.gbExact - price
        return raiseCloudRank(s, item, left)
    }

    internal fun raiseCloudRank(s: GameState, item: CloudItem, gb: BigInteger = s.backup.cloud.gbExact): GameState {
        val cloud = s.backup.cloud
        return s.copy(backup = s.backup.copy(cloud = cloud.copy(gb = gb.legacyPrestige(), gbWide = gb.widePrestige(),
            items = cloud.items + (item to cloud.lv(item) + 1))))
    }

    /** The save's board can be returned to the player before the clock ticks. */
    internal fun restoreBoard(input: GameState): GameState {
        val migrated = if (input.rulesVersion < rules.version) input.copy(
            rulesVersion = rules.version,
            rows = input.rows.map { if (it.merges) it.copy(threshold = rules.threshold) else it },
            backup = input.backup.copy(legacyAppUnlockLevel = legacyAppUnlockLevel(input)),
        ) else input
        return stabilizeBoard(if (rhythmOn(migrated) && migrated.rows.size > rules.maxRows)
            migrated.copy(rows=migrated.rows.takeLast(rules.maxRows)) else migrated)
    }

    /** Project the battery alone from a live or saved main board. No rewards or board changes occur. */
    fun batteryStatus(input: GameState, now: Long): BatteryStatus {
        val cap = energyCap(input)
        val charge = chargeMs(input)
        val s = rechargeBattery(input, now, cap, charge)
        val nextCell = s.nextChargeAt.takeIf { s.energy < cap }
        return BatteryStatus(s.energy, cap, charge, nextCell, nextCell?.plus((cap - s.energy - 1L) * charge),
            canSwipe(s, now), s.account.firstBatteryDepletedAtMs)
    }

    /** Battery recharge up to [now]. */
    fun tick(input: GameState, now: Long): GameState {
        val s = restoreBoard(input)
        return rechargeBattery(s, now, energyCap(s), chargeMs(s))
    }

    private fun rechargeBattery(s: GameState, now: Long, cap: Int, charge: Long): GameState {
        if (s.energy >= cap) {
            val reserve = s.energy - cap
            return if (s.nextChargeAt == 0L && s.powerBankReserve == reserve) s
                else s.copy(nextChargeAt = 0, powerBankReserve = reserve)
        }
        if (s.nextChargeAt == 0L) return s.copy(nextChargeAt = now + charge)
        if (now < s.nextChargeAt) return s
        var energy = s.energy
        var at = s.nextChargeAt
        while (now >= at) {
            if (++energy == cap) return s.copy(energy = energy, nextChargeAt = 0)
            at += charge
        }
        return s.copy(energy = energy, nextChargeAt = at)
    }

    // Swipe ----------------------------------------------------------------------------------

    private fun rushContact(s: GameState, now: Long, gap: Row?, above: Row, below: Row): Boolean =
        gap?.kind==RowKind.Spam && above.kind==RowKind.App && below.kind==RowKind.App &&
            stageLive(s,now) && s.rhythm.kind(now)=="spam_rush"

    private fun canMerge(s: GameState, a: Row, b: Row): Boolean {
        if (!a.merges || !b.merges) return false
        if (a.app == b.app || a.kind == RowKind.Wild || b.kind == RowKind.Wild) return true
        return on(s, "maps") && (a.app == "maps" || b.app == "maps") &&
            Catalog.app(a.app!!).region != Catalog.app(b.app!!).region
    }

    /** Keep a row as drawn when possible. A substitute keeps its notification count and identity. */
    private fun quietRow(s: GameState, row: Row, rows: List<Row>, above: Row?, below: Row?): Row? {
        fun fits(candidate: Row) = (above == null || !canMerge(s, above, candidate)) &&
            (below == null || !canMerge(s, candidate, below))
        if (fits(row)) return row
        val size = s.active.size
        if (size == 0) return null
        val offset = Math.floorMod(row.id, size.toLong()).toInt()
        for (i in 0 until size) {
            val app = s.active[(offset + i) % size]
            if (rows.any { it.alert == Alert.Crash && it.app == app }) continue
            val candidate = row.copy(kind = RowKind.App, app = app)
            if (fits(candidate)) return candidate
        }
        return null
    }

    /** Check only contacts that change when we swap two notification rows. */
    private fun quietSwap(s: GameState, rows: List<Row>, from: Int): Int? {
        fun fits(to: Int): Boolean {
            fun at(i: Int) = when (i) {
                from -> rows[to]
                to -> rows[from]
                else -> rows.getOrNull(i)
            }
            fun clear(a: Row, b: Row?) = b == null || !canMerge(s, a, b)
            return clear(rows[to], at(from - 1)) && clear(rows[to], at(from + 1)) &&
                clear(rows[from], at(to - 1)) && clear(rows[from], at(to + 1))
        }
        return rows.indices.firstOrNull { it != from && rows[it].merges && fits(it) }
    }

    /** Remove unresolved contacts without reopening a chain, changing the RNG, or granting P. */
    private fun quietRows(s: GameState, original: List<Row>): List<Row> {
        if (!rules.fallingChains) return original  // Historical simulation mode.
        var repaired: MutableList<Row>? = null
        var index = 1
        while (true) {
            val rows = repaired ?: original
            if (index >= rows.size) return rows
            val upper = rows[index - 1]
            val lower = rows[index]
            if (!canMerge(s, upper, lower)) {
                index++
                continue
            }
            // Try replacing a wild first, or the newer of two ordinary notifications.
            val replaceUpperFirst = upper.kind == RowKind.Wild || (lower.kind != RowKind.Wild && upper.id > lower.id)
            val first = if (replaceUpperFirst) index - 1 else index
            val second = if (replaceUpperFirst) index else index - 1
            if (s.level >= rules.stableSandwichFrom) {
                val firstSwap = quietSwap(s, rows, first)
                val from = if (firstSwap != null) first else second
                val to = firstSwap ?: quietSwap(s, rows, second)
                if (to != null) {
                    val writable = repaired ?: original.toMutableList().also { repaired = it }
                    val moved = writable[from]
                    writable[from] = writable[to]
                    writable[to] = moved
                    continue
                }
            }
            fun checked(at: Int) = quietRow(s, rows[at], rows, rows.getOrNull(at - 1), rows.getOrNull(at + 1))
            val preferred = checked(first)
            val alternative = if (preferred == null) checked(second) else null
            val writable = repaired ?: original.toMutableList().also { repaired = it }
            when {
                preferred != null -> writable[first] = preferred
                alternative != null -> writable[second] = alternative
                else -> {
                    // A deck with no legal alternative may leave space. Removing a row exposes a new seam.
                    writable.removeAt(first)
                    index = maxOf(1, first)
                }
            }
        }
    }

    private fun stabilizeBoard(s: GameState): GameState {
        val rows = quietRows(s, s.rows)
        return if (rows === s.rows) s else s.copy(rows = rows)
    }

    fun guideSwipe(s: GameState): Boolean =
        s.swipes < rules.firstRunFreeSwipes && s.backup.bestLevel == 0 &&
            s.backup.resets == 0 && s.backup.cloud.syncs == 0

    fun canSwipe(s: GameState, now: Long): Boolean =
        s.challengeBoard || stageLive(s,now) || s.energy > 0 || s.freeSwipes > 0 || feverActive(s, now) || guideSwipe(s)

    fun answerCall(s: GameState, rowId: Long): GameState {
        if (s.challengeBoard || rowId == s.lastAnsweredCallId || s.rows.none { it.id == rowId && it.kind == RowKind.Call }) return s
        return s.copy(feverGaugeBp = (s.feverGaugeBp - rules.answeredCallGaugeLossBp).coerceAtLeast(0),
            lastAnsweredCallId = rowId)
    }

    fun swipe(input: GameState, rowId: Long, now: Long, visuals: Boolean = false): SwipeOutcome? =
        swipe(input, rowId, now, preview = false, visuals = visuals)

    fun swapNotifications(input: GameState, first: Long, second: Long, now: Long, visuals: Boolean = false): SwipeOutcome? =
        swipe(input, first, now, preview = false, visuals = visuals, swapWith = second)

    private data class SwapPlan(val seams: List<Int>, val burstContacts: Int)
    internal data class NotificationSwapOption(val first: Long, val second: Long, val burstContacts: Int)

    private fun planSwap(s: GameState, rows: List<Row>, top: Int): SwapPlan? {
        if (rows[top].kind != RowKind.App || rows[top + 1].kind != RowKind.App) return null
        fun moved(i: Int) = rows[when (i) { top -> top + 1; top + 1 -> top; else -> i }]
        val seams = listOf(top, top + 2).filter {
            it in 1 until rows.size && canMerge(s, moved(it - 1), moved(it))
        }
        val bursts = seams.filter { moved(it - 1).count + moved(it).count >= rules.threshold }
        if (bursts.isEmpty()) return null
        return SwapPlan(bursts + (seams - bursts.toSet()), bursts.size)
    }

    internal fun notificationSwapOptions(s: GameState): List<NotificationSwapOption> =
        if (!BoardTools.canSwap(rules, s)) emptyList() else
            (0 until s.rows.lastIndex).mapNotNull { i ->
                planSwap(s, s.rows, i)?.let { NotificationSwapOption(s.rows[i].id, s.rows[i + 1].id, it.burstContacts) }
            }.sortedByDescending { it.burstContacts }

    private fun swipe(input: GameState, rowId: Long, now: Long, preview: Boolean, visuals: Boolean = false, swapWith: Long? = null, gradeOnly: Boolean = false): SwipeOutcome? {
        val state = tick(input, now)
        val fever = feverActive(state, now)
        val swapping = swapWith != null
        if (if (swapping) !BoardTools.canSwap(rules, state) else !canSwipe(state, now)) return null
        val index = state.rows.indexOfFirst { it.id == rowId }
        if (index < 0) return null

        val rng = Rng(state.rng)
        val rows = state.rows.toMutableList()
        val beats = mutableListOf<Beat>()
        var pivot = index
        val landings = ArrayDeque<Pair<Long, Long>>()
        val removed = if (swapWith == null) rows.removeAt(index) else {
            val other = rows.indexOfFirst { it.id == swapWith }
            if (other < 0 || kotlin.math.abs(other - index) != 1) return null
            val top = minOf(index, other)
            val upper = rows[top]
            val lower = rows[top + 1]
            val plan = planSwap(state, rows, top) ?: return null
            pivot = plan.seams.first()
            rows[top] = lower
            rows[top + 1] = upper
            plan.seams.drop(1).forEach { landings.addLast(rows[it - 1].id to rows[it].id) }
            beats += Beat.Swapped(upper.id, lower.id)
            null
        }
        var s = state
        if (swapping) s = s.withAccount { it.copy(notificationSwapChargeCycle = null) }
        val shield = BoardTools.shieldActive(rules, s, now)
        val autoClear = BoardTools.autoClear(rules, s, now)
        var earned = ZERO
        var cleared = ZERO
        var chain = 0
        var merges = 0
        var igniterBp = 0
        val protectGauge = rules.starGaugeOverflow && rules.starMode.path && !state.challengeBoard
        var greenExtra = 0
        var pattern = state.pattern
        val regionAdd = mutableMapOf<Region, BigInteger>()
        val categoryAdd = mutableMapOf<Category, BigInteger>()
        val play = SetPlay.read(rules,state)
        var followAdded = ZERO
        var forecastHit = false
        var relaySteps = 0
        var relayAdded = ZERO
        var guarded = 0  // spam stopped this swipe: swiped away, hung up on, deleted by 손전등, kept from copying by 텔레그림
        val cleanBoard = play.perk("clean") > 0 && state.rows.none { it.kind == RowKind.Spam || it.kind == RowKind.Call }
        val setShare = linkedMapOf<String,BigInteger>()  // income each replacement effect added, before the payout scale
        var cascadeAdded = ZERO
        val setGaugeAdded = if (rules.starMode.hasSets && visuals) linkedMapOf<String,Int>() else null
        val sources = if (evolving(state) && visuals) linkedSetOf<String>() else null
        fun proc(id: String, salt: Int = 0): Int {
            if (!rollStar(state, id, salt)) return 0
            sources?.add(id)
            return 1
        }
        var spamCredit = ZERO
        var energyGain = 0
        var gameGaugeBp = 0
        var crashBoost = state.crashBoost
        var drillUntil = state.drillUntil
        var drillTaps = state.drillTaps
        val guided = guideSwipe(state)
        val stage = stageLive(state,now)
        var freeSwipes = if (swapping || fever || guided || stage) state.freeSwipes else (state.freeSwipes - 1).coerceAtLeast(0)
        val usesBattery = !stage && !swapping && !state.challengeBoard && !fever && !guided && state.freeSwipes <= 0
        // 로빈훗훗: one gamble roll per swipe, ×0.5 to ×3 (mean about ×1.4). Hashed from the state so effects never
        // shift the board's random sequence for decks without the app.
        val roll = mix(state.rng xor state.swipes.toLong())
        val rollStep = Math.floorMod(roll, 2_501L).toInt()
        val gamble = if (rollStep < 1_500) 500 + rollStep * 800 / 1_500 else 1_300 + (rollStep - 1_500) * 1_700 / 1_000
        fun pileOf(app: String?) = rows.count { it.app == app }
        fun ctx(direct: Boolean = false, app: String? = null, effects: MutableSet<String>? = null) =
            EarnCtx(direct = direct, fever = fever, gamblePermille = gamble, pile = pileOf(app),
                boosted = now < state.backup.cloud.account.boostUntil, effects = effects)

        fun track(row: Row, n: BigInteger) {
            if (row.kind != RowKind.App) return
            val app = Catalog.app(row.app!!)
            regionAdd.merge(app.region, n, BigInteger::add)
            categoryAdd.merge(app.category, n, BigInteger::add)
        }

        if (removed != null && (!preview || removed.event == EventCard.GroupText || removed.event == EventCard.Update ||
            removed.event == EventCard.Firmware)) when (removed.kind) {
            RowKind.App, RowKind.Wild -> {
                val n = BigInteger.valueOf(removed.count.toLong())
                val e = manualP(state, earn(state, valueApp(state, removed), n, 0, ctx(direct = true, app = removed.app, effects = sources)))
                earned += e
                cleared += n
                track(removed, n)
                beats += Beat.Swiped(removed, e)
            }
            RowKind.Call -> {
                guarded++
                if (on(state, "phone")) energyGain += 2 + proc("phone")
                if (rules.gameExpansion && on(state, "game_royale")) gameGaugeBp += star(state, "game_royale", 50)
                val e = if (on(state, "meet")) IncomeRewards.amount(state, star(state, "meet", 1_000)) else ZERO
                earned += e
                beats += Beat.Swiped(removed, e)
            }
            RowKind.Spam -> {
                guarded++
                if (!fever && !state.challengeBoard && rules.spamDirectPermille > 0) {
                    // Price one notification as if its row had just been removed, before any falls.
                    val visible = rows.filter { it.kind == RowKind.App }.mapNotNull { it.app }.distinct()
                    val unit = visible.ifEmpty { state.active }.minOfOrNull { app ->
                        val direct = ctx(direct = true, app = app).copy(pile = (pileOf(app) - 1).coerceAtLeast(0))
                        manualP(state, earn(state, app, BigInteger.ONE, 0, direct))
                    } ?: ZERO
                    spamCredit = unit * BigInteger.valueOf(rules.spamDirectPermille.coerceAtMost(999).toLong()) / BigInteger.valueOf(1_000)
                }
                val p = if (fever && rules.progressionV3)
                    manualP(state, earn(state, bestApp(state), BIG_TWO, 0, ctx(direct = true))) else ZERO
                earned += p
                beats += Beat.Swiped(removed, p)
            }
            RowKind.Alert -> {
                when (removed.alert!!) {
                    Alert.LowBattery -> energyGain += alertBatteryGain(state)
                    Alert.Storage -> {}
                    Alert.Crash -> crashBoost = removed.app
                }
                beats += Beat.Swiped(removed, ZERO)
            }
            RowKind.Event -> {
                var e = ZERO
                when (removed.event!!) {
                    EventCard.Update -> {
                        val targets = state.active.filter { canRank(s, it) }
                        if (targets.isNotEmpty()) {
                            val app = targets[rng.next(targets.size)]
                            val lv = s.appLevels.getValue(app) + 1
                            s = s.copy(appLevels = s.appLevels + (app to lv))
                            beats += Beat.FreeUpgrade(app, lv)
                        }
                    }
                    EventCard.AllHands -> {
                        val a = state.active[rng.next(state.active.size)]
                        val others = state.active - a
                        val b = others[rng.next(others.size)]
                        pattern = if (rules.choiceBoard && !state.challengeBoard) listOf(a,b,a,b,a,b,a) else listOf(a,b,a,b,a)
                    }
                    EventCard.Otp -> e = state.lastEarned * BigInteger.TEN
                    EventCard.Sale -> s = s.copy(saleNext = true)
                    EventCard.GroupText -> for (i in rows.indices) if (rows[i].kind == RowKind.App) rows[i] = rows[i].copy(count = rows[i].count + 1)
                    EventCard.Firmware -> s = s.copy(appLevels = s.appLevels.mapValues { (id, lv) -> if (id in s.active && lv < rankCap(s)) lv + 1 else lv })
                    EventCard.Lotto -> if (rng.next(2) == 1) e = state.lastEarned * BigInteger.valueOf(1L + rng.next(60))
                    EventCard.Birthday -> e = IncomeRewards.amount(state, 10_000)
                    EventCard.Drill -> { drillUntil = now + rules.drillMs; drillTaps = 0 }
                    EventCard.Dnd -> {}
                }
                earned += e
                beats += Beat.Swiped(removed, e)
            }
        }

        // Resolve the deletion seam first, then untouched contacts made by falling rows.
        val falling = rules.fallingChains && !preview
        val fallOdds = rules.fallMatchPermille + if (s.level >= rules.lateFallMatchFrom) rules.lateFallMatchBonusPermille else 0
        val fallBoardSize = state.rows.size - if (swapping) 0 else 1 // Reserve the original swipe's slot for scheduled cards and alerts.
        var nextId = maxOf(state.nextId, (state.rows.maxOfOrNull(Row::id) ?: 0L) + 1)
        var physicalBursts = 0
        val effectPilot = if (rules.progressionV3 && !state.challengeBoard) rules.appEffectRefresh else AppEffectPilot.Off
        val refreshedJelly = effectPilot.includes(AppEffectPilot.Jelly)
        val refreshedAirbnb = effectPilot.includes(AppEffectPilot.Airbnb)
        val refreshedOther = effectPilot.includes(AppEffectPilot.Other)
        val refreshedDance = refreshedOther || effectPilot == AppEffectPilot.Dance
        var jellyPopped = false
        var jellyNeighbor: Row? = null
        var jellyBurstEffects: MutableSet<String>? = null
        var danceCopied = false
        var airbnbBurstPaid = ZERO
        var greenFever = false
        var greenBurstEffects: MutableSet<String>? = null
        var megaBonusOffered = ZERO
        val isolateMega = rules.megaIncomeIsolationPilot || evolving(state)
        val megaRateFeedback = if (rules.progressionV3 && !state.challengeBoard)
            rules.megaRateFeedbackPermille.coerceIn(0, 1_000) else 1_000
        var trackedMega = ZERO
        var trackedMegaBursts = 0
        fun scaleEarned(numerator: Long, denominator: Long = 1) {
            val multiplier = BigInteger.valueOf(numerator)
            val divisor = BigInteger.valueOf(denominator)
            val scaled = earned * multiplier / divisor
            // Difference of the two whole-swipes preserves the rounding of the ordinary payout.
            if (trackedMega.signum() > 0) trackedMega = scaled - (earned - trackedMega) * multiplier / divisor
            earned = scaled
        }
        var steps = 0
        var stop = ChainEndReason.Natural
        var pendingCombo = false
        var comboUsed = false
        fun blockSpam(at: Int) {
            beats += Beat.SpamBlocked(rows.removeAt(at).id)
            steps++
            if (autoClear && physicalBursts > 0 && !comboUsed && rules.runSpamTreatment == SpamTreatment.Combo)
                pendingCombo = true
        }
        var drops = emptyList<String>()
        var relayPair = false
        var relayDrops = 0
        var lastBurstPaid = ZERO
        var pasting = false
        fun refillChain(): Boolean {
            var replacingSpam = false
            var spawnedSpam = false
            while (rows.size < fallBoardSize && steps < rules.fallWorkLimit) {
                val below = rows.firstOrNull()
                val copied = if (pasting && drops.isEmpty() && below?.kind == RowKind.App) below else null
                pasting = false
                val baseSpamChance = ((physicalBursts - rules.fallSpamFrom + 1).coerceAtLeast(0) *
                    rules.fallSpamStepPermille).coerceAtMost(rules.fallSpamMaxPermille)
                val currentSpamChance = baseSpamChance * rules.spamEverySwipes / spamInterval(s)
                val spamChance = currentSpamChance * BoardTools.spamChainPermille(rules, s.backup.lv(BackupItem.SpamFilter)) / 1_000
                val row = when {
                    // The copy lands on its original, so the next burst is certain.
                    copied != null -> Row(nextId++, RowKind.App, copied.app, count = copied.count, threshold = rules.threshold)
                    drops.isNotEmpty() -> Row(nextId++, RowKind.App, drops.first(), count = if (drops.size >= 2 && !(relayPair && drops.size == 3)) rules.previewCount else 1, threshold = rules.threshold)
                        .also {
                            if (relayPair && drops.size <= 2) {
                                relayDrops++
                                sources?.add("relay")
                            }
                            drops = drops.drop(1)
                        }
                    (!shield || autoClear && steps + 1 < rules.fallWorkLimit) && !replacingSpam && now >= s.dndUntil && spamChance > 0 && rows.count { it.kind == RowKind.Spam } < spamCap(s) &&
                        rng.next(1_000) < spamChance ->
                        Row(nextId++, RowKind.Spam, copyAt = s.swipes + 1 + rules.spamCopyAfterSwipes)
                    pattern.isNotEmpty() -> Row(nextId++, RowKind.App, pattern.first(),
                        count = rng.weighted(rules.countWeights) + 1, threshold = rules.threshold).also { pattern = pattern.drop(1) }
                    below?.kind == RowKind.App && below.app in s.active &&
                        rows.none { it.alert == Alert.Crash && it.app == below.app } &&
                        rng.next(1_000) < fallOdds ->
                        Row(nextId++, RowKind.App, below.app, count = rng.weighted(rules.countWeights) + 1, threshold = rules.threshold)
                    else -> spawnApp(s, rows, rng, nextId++)
                }
                rows.add(0, row)
                if (below != null && canMerge(s, row, below)) landings.addLast(row.id to below.id)
                beats += Beat.Spawn(row, 0, chain)
                steps++
                // A cleared slot gets one non-spam replacement, even at 100% spam odds.
                replacingSpam = autoClear && row.kind == RowKind.Spam
                if (replacingSpam) blockSpam(0)
                else spawnedSpam = spawnedSpam || row.kind == RowKind.Spam
            }
            return spawnedSpam
        }
        val linkMove = if (!swapping) mutationLink(state,index,now) else null
        fun matches(at: Int) = at in 1 until rows.size && (canMerge(s, rows[at - 1], rows[at]) ||
            (merges == 0 && at == index && (linkMove!=null || rushContact(state,now,removed,rows[at-1],rows[at]))))
        fun remainingLanding(): Int? {
            while (landings.isNotEmpty()) {
                val (above, below) = landings.removeFirst()
                val at = rows.indexOfFirst { it.id == below }
                if (at > 0 && rows[at - 1].id == above && matches(at)) return at
            }
            return null
        }
        // When falling is disabled, keep the old collapse ordering for backtests.
        val bursts = mutableListOf<Row>()
        val burstEffects = if (visuals) mutableListOf<MutableSet<String>>() else null
        var pendingChainEffect = false
        var whyStacks = state.whyStacks
        val bestTier = bestTier(s)
        var chainBonus = 0  // 메롱: later bursts in this swipe count one more chain
        while (true) {
            if (!matches(pivot)) {
                val spamAt = if (rows.getOrNull(pivot)?.kind == RowKind.Spam) pivot
                else if (rows.getOrNull(pivot - 1)?.kind == RowKind.Spam) pivot - 1 else null
                if (shield && physicalBursts > 0 && spamAt != null && steps < rules.fallWorkLimit) {
                    blockSpam(spamAt)
                    if (spamAt < pivot) pivot--
                    continue
                }
                val landing = if (falling) remainingLanding() else null
                if (landing == null) {
                    if (autoClear && !preview && steps < rules.fallWorkLimit) {
                        val at = rows.indexOfFirst { it.kind == RowKind.Spam }
                        if (at >= 0) {
                            blockSpam(at)
                            pivot = at
                            continue
                        }
                    }
                    if (spamAt != null) stop = ChainEndReason.Spam
                    break
                }
                pivot = landing
            }
            val a = rows[pivot - 1]
            val b = rows[pivot]
            val wild = a.kind == RowKind.Wild && b.kind == RowKind.Wild
            var merged = a.copy(
                kind = if (wild) RowKind.Wild else RowKind.App,
                app = a.app ?: b.app,
                count = a.count + b.count,
                threshold = rules.threshold,
            )
            rows.removeAt(pivot)
            rows[pivot - 1] = merged
            merges++
            beats += Beat.Merged(merged, b.id)
            // A taxi shares its explosion with one adjacent taxi, including that row's full count.
            var taxiPulled = false
            if (merged.app == "ctaxi" && on(s, "ctaxi")) {
                val j = listOf(pivot - 2, pivot).firstOrNull { i ->
                    rows.getOrNull(i)?.let { it.kind == RowKind.App && it.app == "ctaxi" } == true
                }
                if (j != null) {
                    val pulled = rows.removeAt(j)
                    taxiPulled = true
                    if (j < pivot - 1) pivot--
                    merged = merged.copy(count = merged.count + pulled.count)
                    rows[pivot - 1] = merged
                    merges++
                    beats += Beat.Merged(merged, pulled.id)
                }
            }
            if (merged.count < rules.threshold) break
            rows.removeAt(--pivot)
            val matched = a.app == "match" && b.app == "match" && on(s, "match")
            // A block can advance the next real burst only. Never mint an empty combo.
            if (pendingCombo) {
                chain++
                comboUsed = true
                pendingCombo = false
            }
            chain += if (matched) 3 + proc("match", physicalBursts) else 1
            physicalBursts++
            steps++
            val burstApp = valueApp(s, merged)
            if (physicalBursts == 1 && falling && pattern.isEmpty()) forecast(state)?.let { app ->
                val hit = burstApp == app
                forecastHit = hit
                drops = List(if (hit) 2 else 1) { app }
                val memoPair = app == "memo" && (s.appLevels[app] ?: 0) >= 10
                relayPair = hit && !memoPair && rules.relayPair && rules.skillPlay && state.cascadeReady &&
                    play.forecastSteps > 0 && play.followPermille > 0 && !swapping && state.pattern.isEmpty()
                if (hit && (memoPair || relayPair))
                    drops = drops + listOf(app, app)
            }
            val tier = Catalog.app(burstApp).tier
            igniterBp += 5 * (bestTier - tier).coerceAtLeast(0)
            val effects = if (visuals) linkedSetOf<String>() else null
            var burstPaid = ZERO
            if (!preview) {
                val n = BigInteger.valueOf(merged.count.toLong())
                if (matched) effects?.add("match")
                if (taxiPulled) effects?.add("ctaxi")
                if (pendingChainEffect) effects?.add("music")
                val mapsContact = a.kind == RowKind.App && b.kind == RowKind.App && a.app != b.app && canMerge(s,a,b)
                if (mapsContact) effects?.add("maps")
                burstPaid = manualP(s, earn(s, burstApp, n, chain + chainBonus, ctx(app = burstApp, effects = effects)))
                if (evolving(s)) {
                    val special = when {
                        taxiPulled -> "ctaxi"
                        mapsContact -> "maps"
                        else -> null
                    }
                    if (special != null) burstPaid = burstPaid * BigInteger.valueOf(star(s, special, 1000).toLong()) / BigInteger.valueOf(1000)
                    val link = when {
                        physicalBursts >= 3 -> StarEvolution.chain
                        physicalBursts == 2 && rules.phoneGuard -> rules.relay
                        else -> null
                    }
                    val rate = if (link == null) 0 else setValue(s,link)
                    if (link != null && rate > 0 && burstPaid.signum() > 0) {
                        if (physicalBursts == 3 && state.cascadeReady && !swapping)
                            followAdded = burstPaid * play.followPermille.toBigInteger() / thousand
                        val added = burstPaid * BigInteger.valueOf(rate.toLong()) / thousand +
                            if (physicalBursts == 3) followAdded else ZERO
                        if (added.signum() > 0) sources?.add(link.id)
                        if (physicalBursts == 2) relayAdded += added else cascadeAdded += added
                        burstPaid += added
                    }
                    // Replacement effects read the burst as it stood, so two of them never multiply each other.
                    val plain = burstPaid
                    fun share(set: String, permille: Int) {
                        val more = plain * permille.toBigInteger() / thousand
                        if (more.signum() <= 0) return
                        setShare.merge(set, more, BigInteger::add)
                        burstPaid += more
                        sources?.add(set)
                    }
                    if (fever) share("ignition", play.perk("blaze"))
                    if (cleanBoard) share("firewall", play.perk("clean"))
                    if (Catalog.app(burstApp).category == Category.Media) share("relay", play.perk("media"))
                    if (physicalBursts >= 3) share("cascade", play.perk("rate"))
                    if (physicalBursts >= 2) share("cascade", play.perk("climb") * (physicalBursts - 1).coerceAtMost(10))
                    lastBurstPaid = plain
                }
                if (refreshedAirbnb && burstApp == "airbnb" && on(s, "airbnb") && airbnbBurstPaid == ZERO)
                    airbnbBurstPaid = burstPaid
                earned += burstPaid
                cleared += n
                track(merged, n)
                bursts += merged
                if (effects != null) burstEffects?.add(effects)
                val burstSynergy = if (visuals) {
                    val app = Catalog.app(burstApp)
                    val (region, category) = synergy(s, burstApp)
                    when {
                        region > 0 && region >= category -> BurstSynergy("region", app.region.id, region)
                        category > 0 -> BurstSynergy("cat", app.category.name, category)
                        else -> null
                    }
                } else null
                beats += Beat.Burst(merged, chain, burstPaid, burstApp, burstSynergy, effects ?: emptySet())
            }
            // Burst effects of the app that burst. Mark branch effects only when they change the outcome.
            fun fired() { effects?.add(burstApp) }
            fun extra() = proc(burstApp, physicalBursts)
            when (burstApp.takeIf { on(s, it) }) {
                "green" -> if (refreshedOther) {
                    if (!greenFever && s.active.count { Catalog.app(it).category == Category.Social } >= 3) {
                        greenFever = true
                        greenBurstEffects = effects
                    }
                } else {
                    val bp = star(s, "green", 15)
                    if (protectGauge) greenExtra += bp - 15
                    igniterBp += if (protectGauge) 15 else bp
                    fired()
                }
                "music" -> { chainBonus += 1 + extra(); pendingChainEffect = true }
                "alarm" -> { pattern = pattern + List(1 + extra() + play.perk("again")) { "alarm" }; if (play.perk("again") > 0) sources?.add("relay"); fired() }
                "flash" -> rows.indexOfFirst { it.kind == RowKind.Spam }.takeIf { it >= 0 }
                    ?.let { rows.removeAt(it); if (it < pivot) pivot--; guarded++; gameGaugeBp += star(s, "flash", 0); fired() }
                "sms" -> rows.getOrNull(pivot - 1)?.takeIf { it.kind == RowKind.App }
                    ?.let { rows[pivot - 1] = it.copy(count = it.count + 1 + extra()); fired() }
                "chat" -> rows.getOrNull(pivot - 1)?.takeIf { it.app == "chat" }
                    ?.let { rows[pivot - 1] = it.copy(count = it.count + 1 + extra()); fired() }
                "michat" -> rows.getOrNull(pivot)?.takeIf { it.kind == RowKind.App }
                    ?.let { rows[pivot] = it.copy(count = it.count + 1 + extra()); fired() }
                "reddit" -> for (i in rows.indices) rows[i].app?.takeIf { it != "reddit" && Catalog.app(it).category == Category.Social }
                    ?.let { rows[i] = rows[i].copy(count = rows[i].count + 1 + extra()); fired() }
                "pay" -> { energyGain += 1 + extra(); if (state.energy - (if (usesBattery) 1 else 0) + energyGain <= energyCap(state)) fired() }
                "game_jelly" -> if (rules.gameExpansion && (if (refreshedJelly) !jellyPopped else physicalBursts == 1)) {
                    val neighbor = listOf(pivot - 1, pivot).firstOrNull { i ->
                        val row = rows.getOrNull(i)
                        row?.kind == RowKind.App && (refreshedJelly || row.count == 1) && row.app != burstApp &&
                            row.app?.let { Catalog.app(it).category == Category.Game } == true
                    }
                    if (refreshedJelly) {
                        jellyPopped = true
                        jellyNeighbor = neighbor?.let { rows[it] }
                        jellyBurstEffects = effects
                    } else if (neighbor != null) {
                        rows[neighbor] = rows[neighbor].copy(count = 2 + extra())
                        fired()
                    }
                }
                "game_dash" -> if (rules.gameExpansion && physicalBursts == 1 && state.energy <= 8 && state.swipes % 4 == 3) {
                    energyGain += 1 + extra(); fired()
                }
                "game_arena" -> if (rules.gameExpansion && physicalBursts == 1 && state.feverGaugeBp in 5_000..9_999 && !fever) {
                    gameGaugeBp += star(s, "game_arena", 25); fired()
                }
                "food" -> {
                    val gift = 3 + if (usesBattery) extra() else 0
                    if (freeSwipes < gift) fired()
                    freeSwipes = gift
                }
                "zalo" -> { igniterBp += star(s, "zalo", 2) * s.active.count { Catalog.app(it).region == Region.SoutheastAsia }; fired() }
                "line" -> { igniterBp += star(s, "line", 2) * s.active.count { Catalog.app(it).region == Region.Asia }; fired() }
                "bigo" -> { igniterBp += star(s, "bigo", 15); fired() }
                "superapp" -> if (!preview) {
                    Catalog.categories(rules.gameExpansion).forEach { c -> if (c != Catalog.app("superapp").category) categoryAdd.merge(c, BigInteger.valueOf(merged.count.toLong() + star(s, "superapp", 0)), BigInteger::add) }
                    fired()
                }
                "mega" -> if (!preview) {
                    val growthActive = GrowthProgress.active(s, now, rules)
                    var bonus = if (growthActive) IncomeRewards.amount(s, 2_000)
                        else rules.appPrice(Catalog.app("mega")) * BIG_TWO / BigInteger.valueOf(1_000)
                    if ((rules.megaBurstBonusPilot || rules.lateProgressionPilot) && growthActive) {
                        bonus = bonus.min(burstPaid * BigInteger.valueOf(rules.megaBurstBonusPermille.toLong()) / thousand)
                    }
                    if (evolving(s)) bonus = bonus * BigInteger.valueOf(star(s, "mega", 1000).toLong()) / BigInteger.valueOf(1000)
                    earned += bonus
                    megaBonusOffered += bonus
                    if (growthActive && bonus.signum() > 0 && (isolateMega || megaRateFeedback < 1_000)) {
                        trackedMega += bonus
                        trackedMegaBursts++
                    }
                    fired()
                }
                // phase 2: 25% copies by hash roll, so the board's random sequence is untouched
                "lazada", "dance" -> {
                    val copy = if (refreshedDance && burstApp == "dance") physicalBursts >= 3 && !danceCopied
                        else Math.floorMod(mix(roll xor (chain * 7919L)), 4L) == 0L ||
                            (evolving(s) &&
                                Math.floorMod(mix(roll xor (chain * 997L)), 75L) < star(s, burstApp, 25) - 25)
                    if (copy) {
                        pattern = pattern + List(1 + play.perk("again")) { burstApp }
                        if (play.perk("again") > 0) sources?.add("relay")
                        if (burstApp == "dance") danceCopied = true
                        fired()
                    }
                }
                "ride" -> if (merged.count >= 4) { igniterBp += star(s, "ride", 10); fired() }
                "edit" -> if (fever) {
                    for (i in rows.indices) if (rows[i].app == "edit") rows[i] = rows[i].copy(count = rows[i].count + 1 + extra())
                    fired()
                }
                "why" -> if (whyStacks < 15) { whyStacks++; fired() }
            }
            // Talk: every burst of a social app answers on every row that is still there.
            if (play.perk("reply") > 0 && Catalog.app(burstApp).category == Category.Social) {
                for (i in rows.indices) if (rows[i].kind == RowKind.App) rows[i] = rows[i].copy(count = rows[i].count + play.perk("reply"))
                sources?.add("relay")
            }
            if (falling && physicalBursts == 2 && play.perk("copy") > 0 &&
                Math.floorMod(mix(roll xor 0xED17), 100L) < play.perk("copy")) {
                pasting = true
                sources?.add("relay")
            }
            // 편집: the app of the second burst is pasted straight back onto the board.
            if (falling && play.perk("pasteAt") > 0 && physicalBursts == play.perk("pasteAt")) {
                drops = drops + listOf(burstApp, burstApp)
                sources?.add("relay")
            }
            if (falling && physicalBursts == 2 && play.perk("twin") > 0 &&
                Math.floorMod(mix(roll xor 0xED17), 100L) < play.perk("twin")) {
                drops = drops + listOf(burstApp, burstApp)
                sources?.add("relay")
            }
            if (falling && physicalBursts == 2 && play.perk("paste") > 0) {
                drops = drops + List(play.perk("paste")) { burstApp }
                sources?.add("relay")
            }
            if (falling) {
                if (physicalBursts >= rules.fallBurstLimit || steps >= rules.fallWorkLimit) {
                    stop = ChainEndReason.Cap
                    break
                }
                val addedBefore = rows.size
                val spawnedSpam = refillChain()
                pivot += rows.size - addedBefore
                if (spawnedSpam || steps >= rules.fallWorkLimit) {
                    stop = if (spawnedSpam) ChainEndReason.Spam else ChainEndReason.Cap
                    break
                }
            }
        }

        if (preview) return SwipeOutcome(state, beats, ZERO, chain, ZERO, false, ZERO)
        if (falling && physicalBursts > 0) beats += Beat.ChainEnd(stop, chain, physicalBursts, steps)
        if (play.perk("echo") > 0 && physicalBursts >= 3) {
            val again = lastBurstPaid * play.perk("echo").toBigInteger() / thousand
            setShare.merge("echo", again, BigInteger::add)
            earned += again
            sources?.add("cascade")
        }
        if (play.perk("queue") > 0 && physicalBursts >= 2 && pattern.size < 4) {
            pattern = pattern + List(play.perk("queue")) { valueApp(s, bursts.last()) }
            sources?.add("relay")
        }
        if (play.perk("stack") > 0 && physicalBursts >= 2) {
            for (i in rows.indices) if (rows[i].kind == RowKind.App) rows[i] = rows[i].copy(count = rows[i].count + play.perk("stack"))
            sources?.add("relay")
        }
        val gaugeGain = if (!fever && (usesBattery || guided)) {
            val chainBoost = if (physicalBursts > 0) 3 * s.assist(Assist.Overload) + 5 * s.backup.lv(BackupItem.DeepOverload) else 0
            val deckBoost = when {
                merges == 0 -> 0
                refreshedOther -> if (on(s, "settings")) 5 else 0
                protectGauge -> listOf("search", "settings", "ai").count { on(s, it) } * 5
                else -> listOf("search", "settings", "ai").sumOf { if (on(s, it)) star(s, it, 5) else 0 }
            }
            val baseGain = (165 + 10 * merges.coerceAtMost(2) + 20 * physicalBursts.coerceAtMost(2) +
                (igniterBp + chainBoost + deckBoost).coerceAtMost(30)).coerceAtMost(216) + gameGaugeBp
            val room = (10_000 - state.feverGaugeBp - baseGain).coerceAtLeast(0)
            val greenBonus = if (greenFever) minOf(15, room) else 0
            if (greenBonus > 0) greenBurstEffects?.add("green")
            val searchBonus = if (refreshedOther && physicalBursts >= 2 && on(s, "search")) minOf(15, room - greenBonus) else 0
            if (searchBonus > 0) burstEffects?.lastOrNull()?.add("search")
            var gained = baseGain + searchBonus + greenBonus
            fun addGauge(id: String, bp: Int) {
                if (bp > 0 && state.feverGaugeBp + gained < 10_000) {
                    val delta = minOf(bp, 10_000 - state.feverGaugeBp - gained)
                    gained += delta
                    setGaugeAdded?.put(id, delta)
                    sources?.add(id)
                }
            }
            // Only earned star deltas bypass the base gain cap, never the full meter.
            if (protectGauge) {
                fun chainCharge(id: String) = if (physicalBursts >= 2) GrowthPath.charge(rules,id,s.account.stars(id)) else 0
                addGauge("green", greenExtra + if (greenExtra > 0) chainCharge("green") else 0)
                if (merges > 0) for (id in listOf("search", "settings", "ai"))
                    if (on(s, id) && s.account.stars(id) > 0)
                        addGauge(id, star(s, id, 5) - 5 + chainCharge(id))
            }
            if (physicalBursts >= 2) addGauge("ignition", setValue(s, StarEvolution.fever))
            if (removed?.kind == RowKind.Spam && on(s, "secret")) addGauge("secret", star(s, "secret", 0))
            if (usesBattery && (removed?.kind == RowKind.Spam || removed?.kind == RowKind.Call)) {
                val defense = setValue(s,if (rules.phoneGuard) StarEvolution.phoneGuard else StarEvolution.guard)
                addGauge("firewall", defense)
                if (rules.counterBp>0 && defense>0 && physicalBursts>=2 && setValue(s,StarEvolution.fever)>0)
                    addGauge("counter",rules.counterBp)
            }
            gained
        } else 0
        if (chain >= 2 && on(s, "camera")) rows.filter { it.kind == RowKind.App }.takeIf { it.isNotEmpty() }
            ?.let { apps ->
                pattern = pattern + List(1 + proc("camera") + play.perk("again")) { apps[Math.floorMod(mix(roll xor 0xCA3E), apps.size.toLong()).toInt()].app!! }
                if (play.perk("again") > 0) sources?.add("relay")
                burstEffects?.lastOrNull()?.add("camera")
            }

        // Swipe-level effects: daily, return, after-purchase and binge bonuses.
        var dailyBonusDay = s.dailyBonusDay
        var boostNext = s.boostNext
        var returnBurst = s.returnBurst
        var returnSwipes = s.returnSwipes
        val today = now / 86_400_000L
        val firstEffects = burstEffects?.firstOrNull()
        fun window(id: String, base: Long) {
            if (earned.signum() > 0) sources?.add(id)
            if (evolving(s)) scaleEarned(StarEvolution.value(s, id).toLong(), 1000) else scaleEarned(base)
        }
        if (bursts.isNotEmpty()) {
            val additiveDaily = effectPilot == AppEffectPilot.AdditiveDaily || effectPilot == AppEffectPilot.DailyCarry
            var dailyMultiplier = 1L
            for ((app, mult) in listOf("momo" to 3L, "airbnb" to 5L)) {
                if (refreshedAirbnb && app == "airbnb") continue
                if (on(s, app) && (dailyBonusDay[app] ?: -1L) < today) {
                    if (additiveDaily) dailyMultiplier += mult - 1L else window(app, mult)
                    dailyBonusDay = dailyBonusDay + (app to today)
                    firstEffects?.add(app)
                }
            }
            if (dailyMultiplier > 1L) scaleEarned(dailyMultiplier)
            if (refreshedAirbnb && physicalBursts >= 2 && airbnbBurstPaid.signum() > 0 &&
                (dailyBonusDay["airbnb"] ?: -1L) < today) {
                earned += airbnbBurstPaid
                dailyBonusDay = dailyBonusDay + ("airbnb" to today)
                firstEffects?.add("airbnb")
            }
            if (boostNext && on(s, "travel")) { window("travel", 3); firstEffects?.add("travel") }
            boostNext = false
            if (returnBurst && on(s, "agoda")) { window("agoda", 3); firstEffects?.add("agoda") }
            returnBurst = false
        }
        if (returnSwipes > 0) { if (on(s, "ott")) { window("ott", 2); firstEffects?.add("ott") }; returnSwipes-- }
        var nightSwipes = s.nightSwipes
        if (nightSwipes > 0) { if (on(s, "mall")) { window("mall", 2); firstEffects?.add("mall") }; nightSwipes-- }
        // 날씨: the first swipe of the day adds one to its rows.
        if (on(s, "weather") && (dailyBonusDay["weather"] ?: -1L) < today) {
            for (i in rows.indices) if (rows[i].app == "weather") rows[i] = rows[i].copy(count = rows[i].count + 1 + proc("weather"))
            dailyBonusDay = dailyBonusDay + ("weather" to today)
        }
        // 음성 녹음 · 갤러리: echoes of the last swipe that burst.
        var echoSwipes = s.echoSwipes
        var lastBurstP = s.lastBurstP
        fun echo(id: String): BigInteger {
            val value = if (evolving(s)) lastBurstP * BigInteger.valueOf(StarEvolution.value(s, id).toLong()) / thousand else lastBurstP / BigInteger.TEN
            if (value.signum() > 0) sources?.add(id)
            return value
        }
        if (bursts.isEmpty() && echoSwipes > 0) { if (on(s, "recorder")) earned += echo("recorder"); echoSwipes-- }
        if (on(s, "gallery") && s.swipes % 5 == 4) earned += echo("gallery")
        if (bursts.isNotEmpty()) { lastBurstP = if (isolateMega) earned - trackedMega else earned; echoSwipes = 3 }
        // 앱 충돌 restarted: that app's next burst ×2. 알림훈련: taps raise income while the drill runs.
        if (crashBoost != null && bursts.any { valueApp(s, it) == crashBoost }) { scaleEarned(2); crashBoost = null }
        if (now < state.drillUntil) scaleEarned(100L + minOf(100, state.drillTaps), 100)
        // 메이버: a new trending category every 10 swipes.
        val trend = if (on(s, "portal") && s.swipes % 10 == 0) {
            val categories = Catalog.categories(rules.gameExpansion)
            categories[Math.floorMod(mix(roll), categories.size.toLong()).toInt()]
        } else s.trend

        if (rules.choiceBoard && rules.fallingChains && !state.challengeBoard)
            scaleEarned(rules.boardIncomePermille.toLong(), 1000)
        val baselineIncome = if (isolateMega) earned - trackedMega else earned
        val ordinaryRateIncome = earned - trackedMega
        val passBonus = if (rules.commerceTrial) CommerceTrial.directBonus(s, now) else 0L
        val speedBonus = if (passBonus > 0) {
            val ocExtra = if (rules.retainOverclock && now < s.account.overclockUntil)
                (rules.overclockPermille - 1000L).coerceIn(0,2000) * rules.activeSpeedIncomePermille / 1000 else 0L
            passBonus + ocExtra
        } else minOf(2_000L, speedPermille(s, now) - 1_000L) * rules.activeSpeedIncomePermille / 1_000
        if (speedBonus > 0) scaleEarned(1_000 + speedBonus, 1_000)
        if (s.level >= rules.lateDirectIncomeFrom)
            scaleEarned(rules.lateDirectIncomePermille.toLong(), 1_000)
        val beforeEvent = earned
        val event = tuning.eventAt(now)?.event
        var eventReserve = ZERO
        if (event != null && event.qualifies(s.active, bursts, removed)) {
            if (event.rewardMilliMinutes == 0) {
                val bp = tuning.bonusBasisPoints(event)
                scaleEarned(10_000L + bp, 10_000)
            } else if (!preview && rules.growthReservePermille > 0 && GrowthProgress.active(s, now, rules) && veteran(s)) {
                // The four veteran campaigns fund tomorrow's reserve. They do not change the current run's
                // score, cutoff, best record or wallet decision on the qualifying move.
                eventReserve = IncomeRewards.amount(s, event.rewardMilliMinutes).min(earned / BigInteger.valueOf(40))
            }
        }
        // Jackpot cap: luck may jump a few levels, never the whole run.
        if (fever) {
            val extra = if (rules.commerceTrial && state.feverSurge && !state.challengeBoard && now >= state.account.boostUntil)
                RunSpend.feverBonusPermille else 0L
            scaleEarned(state.feverMultAtStart.toLong() + extra, 1_000)
        }
        val elapsed = rhythmElapsed(s, now)
        if (rules.choiceBoard && !state.challengeBoard && removed?.kind != RowKind.Spam &&
            state.rows.count { it.kind == RowKind.Spam } >= 3) scaleEarned(90,100)
        val rhythmMove = if (rhythmOn(state) && !swapping)
            rhythmMove(state,now,forecastHit,removed?.kind==RowKind.Spam) else null
        val plan = state.rhythm.plan
        val planBonus = if (rhythmMove!=null && forecastHit && plan!=null && plan.gap==rowId && plan.valid(this,state))
            rules.planPermille else 0
        if (rhythmMove != null && rhythmMove.bonus+planBonus>0) scaleEarned(1000L+rhythmMove.bonus+planBonus,1000)
        // In a blocked corner the swipe may have no burst. Pay its normal cleanup unit with
        // the same stage percentage, never feed it into echoes, passive rates or combo.
        if (spamCredit.signum()>0 && rhythmMove!=null && rhythmMove.prize>0)
            spamCredit += spamCredit * rhythmMove.prize.toBigInteger() / 1000.toBigInteger()
        val room = swipePayoutRoom(s)
        val score = (earned + spamCredit).min(room)
        if (gradeOnly) return SwipeOutcome(state,emptyList(),score,chain,ZERO,false)
        val judge = if (rhythmMove!=null) {
            var best = score
            for (candidate in state.rows) {
                if (candidate.id==rowId || best>=room) continue
                val alternative = swipe(state,candidate.id,now,preview=false,gradeOnly=true) ?: continue
                best = best.max(alternative.earned)
            }
            val raw = ChoiceJudge.rate(score,best,state.rhythm.combo)
            if (rules.skillPlay) SkillPlay.judge(state,index,rules.threshold,beats,raw,planBonus>0,
                forecastHit && state.pattern.isEmpty(),fever,guideSwipe(state) || mergeTargets(state).isEmpty()) else raw
        } else null
        if (judge!=null) {
            val skillBonus = judge.comboBonusPermille + judge.techniqueBonusPermille
            if (skillBonus>0) scaleEarned(1000L+skillBonus,1000)
        }
        val directEarned = earned
        val support = if (rules.progressionV3) replayFloor(s, elapsed).max(openingSupport(s, elapsed)) - s.runEarned else ZERO
        earned = earned.max(support)
        val capped = (earned - room).max(ZERO)
        if (capped.signum() > 0) { earned = room; beats += Beat.Capped(capped) }
        // Audit OTP and Lotto separately from the record and the actual wallet deposit.
        val copyBase = (if (isolateMega) directEarned - trackedMega else directEarned).max(ZERO).min(room)
        val recordEligible = copyBase.max(support.min(room))

        // Settle last: never multiply, replay, or feed cleanup credit into passive income.
        val ordinaryPaid = earned
        if (spamCredit.signum() > 0 && removed != null) {
            val paid = spamCredit.min(room - earned)
            beats[0] = Beat.Swiped(removed, paid)
            earned += paid
        }

        // Progress: level follows this run's cumulative P.
        val runEarned = s.runEarned + earned
        val level = maxOf(s.level, rules.levelFor(runEarned, s.backup.lv(BackupItem.FastBoot)))
        for (l in s.level + 1..level) beats += Beat.LevelUp(l)

        val cap = energyCap(s)
        val left = state.energy - if (usesBattery) 1 else 0
        val energy = if (state.challengeBoard) state.energy else if (left < cap) minOf(cap, left + energyGain) else left
        val rateWindow = rules.recentIncomeWindow.toLong()
        val fullRateIncome = baselineIncome.min(room)
        val dampMegaRate = !isolateMega && trackedMegaBursts >= rules.megaRateFeedbackFromBursts.coerceAtLeast(1) &&
            fullRateIncome > ordinaryRateIncome
        val rateIncome = if (!dampMegaRate) fullRateIncome else
            ordinaryRateIncome + (fullRateIncome - ordinaryRateIncome) * BigInteger.valueOf(megaRateFeedback.toLong()) / BigInteger.valueOf(1_000)
        val liveRun = longEconomy(s)
        val fastElapsed = if (liveRun && s.lastActiveSwipeAt >= 0 && now - s.lastActiveSwipeAt in 1..12_000L)
            now - s.lastActiveSwipeAt else 0L
        val activeMs = if (rules.progressionV3) elapsed else fastElapsed
        val windowMinutes = if (rules.progressionV3) rules.v3WallWindowMinutes else rules.wallWindowMinutes
        val rhythm = if (preview || state.challengeBoard) s.prestigeRhythm else
            s.prestigeRhythm.afterSwipe(elapsed, baselineIncome, level, windowMinutes * 60_000L, rules.progressionV3)
        var next = s.copy(
            runActiveMs = s.runActiveMs + activeMs,
            lastActiveSwipeAt = now,
            cycleActiveMs = s.cycleActiveMs + activeMs,
            prestigeRhythm = rhythm,
            rows = rows,
            feverGaugeBp = if (state.challengeBoard) 0 else (state.feverGaugeBp + gaugeGain).coerceAtMost(10_000),
            // A power bank can go above the rechargeable capacity. Each swipe spends only its own cell.
            energy = energy,
            powerBankReserve = (energy - cap).coerceAtLeast(0),
            // Any swipe below a full battery keeps a charge scheduled, even if the cap grew meanwhile.
            nextChargeAt = when {
                energy >= cap -> 0
                state.nextChargeAt > 0 -> state.nextChargeAt
                else -> now + chargeMs(s)
            },
            wallet = s.wallet + earned,
            runEarned = runEarned,
            lastEarned = cardBase(state, level, copyBase, recordEligible, physicalBursts, index, swapping, judge),
            bestSwipe = s.bestSwipe.max(recordEligible),
            bestChain = maxOf(s.bestChain, chain),
            level = level,
            swipes = s.swipes + 1,
            rhythm = rhythmMove?.next?.copy(combo=judge!!.combo)
                ?: if (swapping) s.rhythm.copy(combo=0,noteNext=null,plan=null,setup=null,missed=false) else s.rhythm,
            pattern = pattern,
            nextId = nextId,
            regionCleared = s.regionCleared.toMutableMap().also { m -> regionAdd.forEach { (k, v) -> m.merge(k, v, BigInteger::add) } },
            categoryCleared = s.categoryCleared.toMutableMap().also { m -> categoryAdd.forEach { (k, v) -> m.merge(k, v, BigInteger::add) } },
            rng = rng.seed,
            // Ignore fever swipes and normalize the timed income boost out of the measured manual rate.
            earnRate = if (fever) s.earnRate else {
                val neutral = if (now < s.account.boostUntil) rateIncome * BigInteger.valueOf(1_000) /
                    BigInteger.valueOf(rules.boostPermille.toLong()) else rateIncome
                (s.earnRate * BigInteger.valueOf(rateWindow - 1) +
                    neutral * BigInteger.valueOf(rules.referenceClearsPerMinute.toLong())) / BigInteger.valueOf(rateWindow)
            },
            swipePace = if (fever || state.challengeBoard) s.swipePace else {
                val plain = if (now < s.account.boostUntil) earned * BigInteger.valueOf(1_000) / BigInteger.valueOf(rules.boostPermille.toLong()) else earned
                (s.swipePace * BigInteger.valueOf(PACE_SWIPES - 1) + plain) / BigInteger.valueOf(PACE_SWIPES)
            },
            lastBurstP = lastBurstP,
            echoSwipes = echoSwipes,
            nightSwipes = nightSwipes,
            whyStacks = whyStacks,
            freeSwipes = freeSwipes,
            boostNext = boostNext,
            returnBurst = returnBurst,
            returnSwipes = returnSwipes,
            dailyBonusDay = dailyBonusDay,
            trend = trend,
            crashBoost = crashBoost,
            drillUntil = drillUntil,
            drillTaps = drillTaps,
        )
        var lateChainPaid = ZERO
        var frontierChainPaid = ZERO
        var prestigeCarryPaid = ZERO
        if ((rules.latePurchaseGoalMoves > 0 || rules.lateChainGoalMoves > 0 || rules.lateProgressionPilot || rules.prestigeCarryPilot) &&
            !state.challengeBoard && removed != null &&
            (removed.merges || removed.kind == RowKind.Spam) && physicalBursts >= LateChainGoals.requiredPhysicalBursts) {
            if (rules.latePurchaseGoalMoves > 0) {
                val result = LatePurchaseGoals.settle(this, s, next, room - earned)
                next = result.state
                if (result.rankGoal) frontierChainPaid = result.paid else lateChainPaid = result.paid
            } else if (rules.lateChainGoalMoves > 0) {
                val result = LateChainGoals.settle(this, s, next, room - earned)
                next = result.state
                lateChainPaid = result.paid
            }
            if (rules.lateProgressionPilot && rules.latePurchaseGoalMoves == 0) {
                val rank = bursts.maxOf { s.appLevels[valueApp(s, it)] ?: 1 }
                val result = LateChainGoals.frontier(this, next, room - earned - lateChainPaid, rank)
                next = result.state
                frontierChainPaid = result.paid
                if (frontierChainPaid.signum() > 0) next = next.copy(prestigeRhythm = next.prestigeRhythm.let {
                    it.copy(frontierEarnedP = it.frontierEarnedP + frontierChainPaid)
                })
            }
            if (rules.prestigeCarryPilot) {
                val (replayed, paid) = applyReplayCarry(s, next, elapsed, room - earned - lateChainPaid - frontierChainPaid)
                next = replayed
                prestigeCarryPaid = paid
            }
            if (next.level > level) {
                if (rhythm.wallLevel in (level + 1)..next.level && rhythm.wallReachedMs == 0L)
                    next = next.copy(prestigeRhythm = next.prestigeRhythm.copy(wallReachedMs = rhythm.activeMs.coerceAtLeast(1)))
                for (unlocked in level + 1..next.level) beats += Beat.LevelUp(unlocked)
            }
        }
        if (rules.prestigeCarryPilot && next.level >= next.prestigeRhythm.wallLevel && next.prestigeRhythm.replayCarryP.signum() > 0)
            next = next.copy(prestigeRhythm = next.prestigeRhythm.copy(replayCarryP = ZERO))
        val settledRhythm = next.prestigeRhythm
        if (!state.challengeBoard && (!settledRhythm.resetSuggested || !settledRhythm.resetReady)) {
            val ready = settledRhythm.resetReady || resetWall(next)
            val suggested = settledRhythm.resetSuggested || ready || (rules.progressionV3 && resetWall(next, notice = true))
            if (ready != settledRhythm.resetReady || suggested != settledRhythm.resetSuggested)
                next = next.copy(prestigeRhythm = settledRhythm.copy(resetSuggested = suggested, resetReady = ready))
        }
        val staged = if (!preview && rules.growthReservePermille > 0 && veteran(s) && GrowthProgress.active(s, now, rules)) {
            val previous = s.account.growthReserve
            val releases = today > s.account.growthReserveDay
            val paid = if (releases) previous / BigInteger.valueOf(5) else ZERO
            val held = beforeEvent.min(earned) * BigInteger.valueOf(rules.growthReservePermille.toLong()) / BigInteger.valueOf(1_000)
            if (held.signum() > 0 || releases || eventReserve.signum() > 0) {
                next = next.copy(wallet = next.wallet - held + paid).withAccount {
                    it.copy(growthReserve = previous + held + eventReserve - paid, growthReserveDay = if (releases) today else it.growthReserveDay)
                }
            }
            held to paid
        } else ZERO to ZERO
        next = fillDeck(next)
        next = refill(next, now, beats)
        if (jellyPopped) {
            val preferredId = jellyNeighbor?.id
            val anchors = next.rows.filter { it.kind == RowKind.App && it.app?.let { app ->
                app != "game_jelly" && Catalog.app(app).category == Category.Game
            } == true }.sortedBy { it.id != preferredId }
            val setup = anchors.firstNotNullOfOrNull { gameJellySetup(next, it.id) }
            if (setup != null) {
                next = setup.first
                jellyBurstEffects?.add("game_jelly")
                beats += setup.second
            }
        }
        if ((effectPilot == AppEffectPilot.JellyRescue || effectPilot == AppEffectPilot.JellyGuide) &&
            rules.gameExpansion && !fever && physicalBursts == 0 && on(state, "game_jelly") &&
            (removed?.kind == RowKind.App || removed?.kind == RowKind.Spam) && canSwipe(next, now) &&
            next.rows.none { it.kind == RowKind.Call }) {
            if (effectPilot == AppEffectPilot.JellyRescue && immediateBurst(state) == null && immediateBurst(next) == null) {
                val setup = next.rows.asSequence().filter { it.kind == RowKind.App }
                    .firstNotNullOfOrNull { gameJellySetup(next, it.id, rescue = true) }
                if (setup != null) {
                    next = setup.first
                    beats += setup.second
                }
            }
            if (effectPilot == AppEffectPilot.JellyGuide && state.echoSwipes == 2) {
                // The echo countdown already identifies the second swipe without a burst.
                immediateBurst(next, gameOnly = true)?.let { (id, pair) ->
                    beats += Beat.AppSetup("game_jelly", null, id, pair)
                }
            }
        }
        if (refreshedOther && physicalBursts == 0 && !fever && (usesBattery || guided) &&
            next.feverGaugeBp < 10_000 && on(state, "ai")) {
            immediateBurst(next)?.let { (id, pair) ->
                if (immediateBurst(state) == null) {
                    next = next.copy(feverGaugeBp = (next.feverGaugeBp + 20).coerceAtMost(10_000))
                    beats += Beat.AppSetup("ai", null, id, pair)
                }
            }
        }
        var guardPaid = false
        // A real paid removal must create a burst. Free moves and repeated spam cannot recharge the guard.
        val refund = usesBattery && play.guardRecovery > 0 && state.guardWait == 0 &&
            removed?.kind == RowKind.Spam && physicalBursts > 0 && energy == left
        if (rules.setPlay?.guard != null && !state.challengeBoard) {
            if (on(state, "secret")) guarded += next.rows.count { it.kind == RowKind.Spam && it.copyAt == next.swipes }
            val kind = rules.setPlay.guard.kind
            val need = play.perk(kind)
            if (kind != "clean" && need > 0) {
                val total = state.guardWait + guarded
                // One reward a swipe at most, so a crowded board cannot pay for itself in a single move.
                next = next.copy(guardWait = if (total >= need) (total - need).coerceAtMost(need - 1) else total)
                if (total >= need) {
                    guardPaid = true
                    sources?.add("firewall")
                    next = if (kind == "battery") addEnergy(next,1,now,true) else {
                        val at = next.rows.indexOfFirst { it.kind == RowKind.App }
                        if (at < 0) next else stabilizeBoard(next.copy(rows = next.rows.toMutableList().also {
                            it[at] = it[at].copy(kind = RowKind.Wild, app = null)
                        }))
                    }
                }
            }
        }
        if (play.perk("extend") > 0 && fever && physicalBursts >= 2) {
            next = next.extendFever(play.perk("extend").toLong())
            sources?.add("ignition")
        }
        if (rules.setPlay != null && !state.challengeBoard) {
            next = next.copy(
                guardWait = when {
                    rules.setPlay.guard != null -> next.guardWait
                    refund -> play.guardRecovery
                    usesBattery && removed?.kind != RowKind.Spam -> (state.guardWait-1).coerceAtLeast(0)
                    else -> state.guardWait
                },
                cascadeReady = play.followPermille > 0 && physicalBursts >= 3 && !swapping,
            )
            if (refund) {
                next = addEnergy(next,1,now,true)
                sources?.add("firewall")
            }
        }
        // Fever's free swipes count too: a three-burst chain that leaves the board goal standing reads as a bug.
        if (rules.choiceBoard && !state.challengeBoard && !preview && !swapping) {
            val goal = state.boardGoal
            if (physicalBursts >= goal.chain) {
                if (forecastHit && physicalBursts >= 2 && usesBattery) {
                    relaySteps = minOf(play.forecastSteps, (goal.target-goal.progress-1).coerceAtLeast(0))
                    if (relaySteps > 0) sources?.add("relay")
                }
                next = if (goal.progress + 1 + relaySteps >= goal.target)
                    addEnergy(next.copy(boardGoal = BoardGoal(goal.id + 1)), 1, now, true)
                else next.copy(boardGoal = goal.copy(progress = goal.progress + 1 + relaySteps))
            }
        }
        if (rhythmMove!=null && physicalBursts==0 && state.active==next.active && canSwipe(next,now)) {
            val reserved = plans(state,now).firstOrNull { it.first==rowId && it.second.valid(this,next) }
            if (reserved!=null) next = next.copy(rhythm=next.rhythm.copy(plan=reserved.second))
        }
        if (judge?.skillGrade!=null) {
            val setup = if (state.active==next.active && "setup" in judge.techniques) SkillPlay.setup(state,index,rules.threshold)?.takeIf { it.intact(next) } else null
            next = next.extendFever(judge.extendedMs).copy(
                feverExtendedMs=state.feverExtendedMs+judge.extendedMs,
                rhythm=next.rhythm.copy(setup=setup,missed=judge.skillGrade=="miss"))
        }
        if (!state.challengeBoard) next = next.copy(runTimes = next.runTimes.mark(next))
        if (usesBattery && state.energy > 0 && next.energy == 0) {
            if (next.batteryGoalApp == null) {
                val goal = shopOrder(state).firstOrNull()
                    ?: shopOrder(next).firstOrNull()
                    ?: nextLockedShopApp(next)
                if (goal != null) next = next.copy(batteryGoalApp = goal.id)
            }
            if (next.account.firstBatteryDepletedAtMs == null)
                next = next.withAccount { it.copy(firstBatteryDepletedAtMs = now) }
        }
        val recovery = if (RecoveryJobs.enabled(rules) && next.recoveryJob != null)
            RecoveryJobs.settle(this, next, beats, fever, fullRateIncome.min(ordinaryPaid), room - earned - lateChainPaid - frontierChainPaid - prestigeCarryPaid) else null
        val paid = recovery?.paid ?: ZERO
        if (sources != null) {
            if (removed?.alert == Alert.LowBattery && on(state, "grab") && energy > left) sources.add("grab")
            burstEffects?.forEach { sources.addAll(it) }
            if (removed?.kind == RowKind.Call) {
                if (on(state, "meet") && IncomeRewards.amount(state, 1000).signum() > 0) sources.add("meet")
                if (on(state, "phone") && energy > left) sources.add("phone")
                if (on(state, "game_royale") && gaugeGain > 0 && state.feverGaugeBp < 10_000) sources.add("game_royale")
            }
            if (merges > 0 && gaugeGain > 0 && state.feverGaugeBp < 10_000)
                sources.addAll(listOf("settings","search","ai").filter { on(state, it) })
        }
        return SwipeOutcome(MutationTrials.settle(rules, state, recovery?.state ?: next), beats, earned, chain, cleared, fever, capped,
            if (event?.rewardMilliMinutes == 0) ordinaryPaid - beforeEvent.min(room) else eventReserve, staged.first, staged.second, paid,
            (ordinaryPaid - directEarned.min(room)).max(ZERO), megaBonusOffered, lateChainPaid, frontierChainPaid, prestigeCarryPaid, sources.orEmpty(), cascadeAdded, setGaugeAdded.orEmpty(), relayAdded, if (refund || guardPaid && play.perk("battery") > 0) 1 else 0, relaySteps, followAdded, judge, rhythmMove?.note==true, rhythmMove?.prize ?: 0, forecastHit && state.pattern.isEmpty(), planBonus, linkMove, relayDrops, setShare, guarded)
    }

    /** A rising minimum slot count pulls the best owned apps into the deck. */
    private fun fillDeck(s: GameState): GameState {
        val need = minSlots(s) - s.active.size
        if (need <= 0) return s
        val extra = s.appLevels.keys.filter { it !in s.active }.sortedByDescending { appIncomePerMinute(s, it) }.take(need)
        return stabilizeBoard(s.copy(active = s.active + extra, rhythm=s.rhythm.copy(plan=null,setup=null), cascadeReady = s.cascadeReady && extra.isEmpty()))
    }

    /** New rows arrive at the top until the board is full again. */
    private fun refill(state: GameState, now: Long, beats: MutableList<Beat>): GameState {
        val rng = Rng(state.rng)
        val n = state.swipes
        val autoClear = BoardTools.autoClear(rules, state, now)
        val surviving = state.rows.filterNot {
            // Work/chain cap is terminal. Clear leftovers without starting a new chain.
            if (autoClear && it.kind == RowKind.Spam) {
                beats += Beat.SpamBlocked(it.id)
                true
            } else it.expiresOn(n)
        }
        val rows = quietRows(state, surviving).toMutableList()
        var id = state.nextId
        val pattern = state.pattern.toMutableList()

        // Spam copies itself only while the board holds fewer than spamMax: otherwise young copies keep every refill spam
        // and the board locks into spam forever (found by the BM simulator, 11-23).
        val spamRows = rows.count { it.kind == RowKind.Spam }
        val spamMax = spamCap(state)
        val shield = !autoClear && BoardTools.shieldActive(rules, state, now)
        val overdue = if (shield || beginnerQuiet(state) || on(state, "secret") || spamRows >= spamMax) -1
        else rows.indexOfFirst { it.kind == RowKind.Spam && it.copyAt in 1..n }  // 텔레그림
        if (overdue >= 0) rows[overdue] = rows[overdue].copy(copyAt = 0)
        val quiet = now < state.dndUntil  // 방해 금지: no interruptions
        val rush = stageLive(state,now) && state.rhythm.kind(now)=="spam_rush" && n%2==0 && !autoClear
        var spam = !shield && !quiet && spamRows < spamMax && (rush || overdue >= 0 || n % spamInterval(state) == 0)
        val callLevel = if (rules.progressionV3 && firstRun(state)) maxOf(5, rules.callUnlockLevel) else rules.callUnlockLevel
        var call = !quiet && state.level >= callLevel && n % interruptionInterval(state, rules.callEverySwipes) == 0 &&
            rows.none { it.kind == RowKind.Call }
        val cards = state.equipped.filter { c -> c.everySwipes > 0 && n % c.everySwipes == 0 && rows.none { it.event == c } }.toMutableList()
        val today = now / 86_400_000L
        var birthdayDay = state.birthdayDay
        if (EventCard.Birthday in state.equipped && today > birthdayDay && rows.none { it.event == EventCard.Birthday }) { cards += EventCard.Birthday; birthdayDay = today }
        fun noAlert(a: Alert) = rows.none { it.alert == a }
        val alerts = mutableListOf<Row>()
        if (!quiet) {
            if (state.level >= rules.lowBatteryLevel && state.energy <= rules.lowBatteryAt && noAlert(Alert.LowBattery)) alerts += Row(0, RowKind.Alert, alert = Alert.LowBattery)
            val storage = interruptionInterval(state, rules.storageEverySwipes)
            val crash = interruptionInterval(state, rules.crashEverySwipes)
            if (!beginnerQuiet(state) && state.level >= rules.storageLevel && n % storage == storage / 2 && noAlert(Alert.Storage)) alerts += Row(0, RowKind.Alert, alert = Alert.Storage)
            if (state.level >= rules.crashLevel && n % crash == crash / 2 && noAlert(Alert.Crash) && state.active.size >= 2)
                alerts += Row(0, RowKind.Alert, app = state.active[rng.next(state.active.size)], alert = Alert.Crash)
        }

        var nextMajor = state.nextMajorEventAt
        var previousMajor = state.previousMajorEvent
        fun majorAllowed(tag: String) = rules.majorEventCooldownMs == 0L || (now >= nextMajor && tag != previousMajor)
        fun majorSpawned(tag: String) {
            if (rules.majorEventCooldownMs == 0L) return
            nextMajor = now + rules.majorEventCooldownMs
            previousMajor = tag
        }
        while (rows.size < rowCount(state)) {
            val alert = alerts.firstOrNull { it.alert == Alert.Storage || majorAllowed(it.alert!!.name) }
            val card = cards.firstOrNull { (it != EventCard.Drill && it != EventCard.Lotto) || majorAllowed(it.name) }
            val row = when {
                call && majorAllowed("call") -> {
                    call = false
                    majorSpawned("call")
                    Row(id++, RowKind.Call)
                }
                spam -> { spam = false; Row(id++, RowKind.Spam, copyAt = n + rules.spamCopyAfterSwipes) }
                alert != null -> {
                    alerts.remove(alert)
                    if (alert.alert != Alert.Storage) majorSpawned(alert.alert!!.name)
                    alert.copy(id = id++)
                }
                card != null -> {
                    cards.remove(card)
                    if (card == EventCard.Drill || card == EventCard.Lotto) majorSpawned(card.name)
                    Row(id++, RowKind.Event, event = card, expireAt = if (card == EventCard.Otp) n + rules.otpLifeSwipes else 0)
                }
                pattern.isNotEmpty() -> pattern.removeAt(0).let { a -> Row(id++, RowKind.App, a, count = rng.weighted(rules.countWeights) + 1, threshold = rules.threshold) }
                else -> spawnApp(state, rows, rng, id++)
            }
            if (autoClear && row.kind == RowKind.Spam) {
                beats += Beat.Spawned(row)
                beats += Beat.SpamBlocked(row.id)
                continue
            }
            val replacement = if (rules.fallingChains && state.level >= rules.stableSandwichFrom && row.merges && rows.size >= 2 && canMerge(state, row, rows[0])) {
                val second = rows[1]
                if (second.kind == RowKind.App && second.app in state.active &&
                    rows.none { it.alert == Alert.Crash && it.app == second.app } && !canMerge(state, rows[0], second))
                    row.copy(kind = RowKind.App, app = second.app)
                else row
            } else row
            val arrival = if (rules.fallingChains) quietRow(state, replacement, rows, null, rows.firstOrNull()) ?: break else replacement
            rows.add(0, arrival)
            beats += Beat.Spawned(arrival)
        }
        return state.copy(rows = rows, rng = rng.seed, nextId = id, pattern = pattern, birthdayDay = birthdayDay,
            nextMajorEventAt = nextMajor, previousMajorEvent = previousMajor)
    }

    private fun spawnApp(s: GameState, rows: List<Row>, rng: Rng, id: Long): Row {
        val count = { rng.weighted(rules.countWeights) + 1 }
        if (rng.next(100) < wildPercent(s)) return Row(id, RowKind.Wild, count = count(), threshold = rules.threshold)
        val top = rows.firstOrNull()
        val second = rows.getOrNull(1)
        val crashed = rows.filter { it.alert == Alert.Crash }.mapNotNull { it.app }  // 앱 충돌: that app posts nothing until restarted
        val options = s.active.filter { (top?.kind != RowKind.App || it != top.app) && it !in crashed }.ifEmpty { s.active }
        val sandwich = second?.kind == RowKind.App && second.app != top?.app && second.app in options
        val app = if (sandwich && rng.next(100) < sandwichPercent(s)) second!!.app!! else options[rng.next(options.size)]
        return Row(id, RowKind.App, app, count = count(), threshold = rules.threshold)
    }

    // Offline --------------------------------------------------------------------------------

    fun offlineCapMs(s: GameState): Long =
        (rules.step(rules.offlineCapSteps, s.level).toLong() + s.backup.lv(BackupItem.Offline) + s.backup.cloud.lv(CloudItem.CloudOffline)) * 3_600_000L
    private fun veteran(s: GameState) = maxOf(s.level, s.backup.bestLevel) >= LiveTuning.VETERAN_LEVEL

    private fun baseOfflinePercent(delta: Int) = (rules.offlineEfficiencyPercent + delta).coerceAtLeast(0)

    fun offlineEventDelta(s: GameState, now: Long): Int =
        if (veteran(s) && tuning.eventAt(now)?.event == LiveEvent.ReturnWeekend) {
            baseOfflinePercent(1) - baseOfflinePercent(tuning.veteranOfflinePercentDelta)
        } else 0

    fun offlinePercent(s: GameState): Int {
        val veteranDelta = if (veteran(s)) tuning.veteranOfflinePercentDelta else 0
        return baseOfflinePercent(veteranDelta) + 2 * minOf(BackupItem.Offline.max, s.backup.lv(BackupItem.Offline))
    }

    /** Only active subscriptions affect subsequent returns. */
    fun offlineBonus(s: GameState, now: Long): OfflineBonusStatus {
        val acc = s.account
        val speedLeftMs = if (acc.speedPass != null) (acc.speedPassUntil - now).coerceAtLeast(0) else 0
        return OfflineBonusStatus(
            rewardBonusPermille = rules.passOfflinePermille - 1_000,
            ultraBonusPermille = rules.ultraOfflinePermille - 1_000,
            passLeftMs = maxOf(0, acc.passUntil - now, speedLeftMs),
            ultraLeftMs = if (acc.speedPass == SpeedPass.Ultra) speedLeftMs else 0,
        )
    }

    fun settleOffline(s: GameState, awayMs: Long, now: Long): Pair<GameState, BigInteger> {
        val result = settleOfflineWithBonus(s, awayMs, now)
        return result.state to result.paid
    }

    /**
     * Returning after [awayMs]: pays the recent income rate for the capped time at the offline efficiency,
     * in P; the level follows. The battery refills through [tick] as usual.
     */
    fun settleOfflineWithBonus(input: GameState, awayMs: Long, now: Long): OfflineSettlement {
        val s = if (awayMs > 0 && rules.progressionV3) input.copy(lastActiveSwipeAt = -1) else input
        if (awayMs < tuning.offlineMinimumMs) {
            return OfflineSettlement(tick(s, now), ZERO, ZERO, offlineBonus(s, now), ZERO, ZERO)
        }
        // 오버클럭 time inside the away window counts that many times over.
        val from = now - awayMs
        val acc = s.backup.cloud.account
        val sub = if (acc.speedPass != null && now < acc.speedPassUntil) acc.speedPass.speedPermille.toLong() else 1_000L
        val until = acc.overclockUntil
        val boosted = if (until <= 0L || sub >= rules.overclockPermille) 0L else maxOf(0L, minOf(now, until) - from)
        val thousand = BigInteger.valueOf(1_000)
        val effective = BigInteger.valueOf(minOf(awayMs, offlineCapMs(s))) * BigInteger.valueOf(sub) / thousand +
            BigInteger.valueOf(boosted) * BigInteger.valueOf(rules.overclockPermille.toLong() - 1_000) / thousand
        val minutes = effective / BigInteger.valueOf(60_000)
        val ordinaryPercent = offlinePercent(s)
        val extraPercent = offlineEventDelta(s, now)
        val pct = BigInteger.valueOf((ordinaryPercent + extraPercent).toLong())
        val income = s.earnRate * minutes * pct * BigInteger.valueOf(rules.passiveYieldPermille.toLong())
        val bonus = offlineBonus(s, now)
        val cap = jackpotRoom(s, (rules.offlineLevelCap * sub / 1_000).toInt())
        val basePaid = (income / BigInteger.valueOf(100_000)).min(cap)
        val multiplier = bonus.multiplierPermille
        val offered = if (multiplier == 1_000) income / BigInteger.valueOf(100_000) else
            income * BigInteger.valueOf(multiplier.toLong()) / BigInteger.valueOf(100_000_000)
        val p = offered.min(cap)
        val runEarned = s.runEarned + p
        val level = maxOf(s.level, rules.levelFor(runEarned, s.backup.lv(BackupItem.FastBoot)))
        val next = fillDeck(tick(s, now).copy(wallet = s.wallet + p, runEarned = runEarned, level = level,
            returnBurst = true, returnSwipes = 3, nightSwipes = if (Math.floorMod(now / 3_600_000L + 9, 24L) !in 7..21) 3 else 0))  // KST 22~7시
        val extra = if (extraPercent == 0) ZERO else {
            val ordinaryIncome = s.earnRate * minutes * BigInteger.valueOf(ordinaryPercent.toLong()) *
                BigInteger.valueOf(rules.passiveYieldPermille.toLong())
            val ordinaryPaid = (ordinaryIncome * BigInteger.valueOf(multiplier.toLong()) /
                BigInteger.valueOf(100_000_000)).min(cap)
            p - ordinaryPaid
        }
        return OfflineSettlement(next.copy(runTimes = next.runTimes.mark(next)), p, basePaid, bonus, extra, (offered - p).max(ZERO))
    }

    // Targeting ------------------------------------------------------------------------------

    /** Rows whose removal makes two mergeable rows touch. */
    fun mergeTargets(s: GameState): List<Row> = s.rows.indices.filter { i ->
        val a = s.rows.getOrNull(i - 1)
        val b = s.rows.getOrNull(i + 1)
        a != null && b != null && (canMerge(s, a, b) || mutationLink(s,i)!=null)
    }.map { s.rows[it] }

    fun tutorialTarget(s: GameState, now: Long): Long? =
        mergeTargets(s).lastOrNull()?.id ?: bestTarget(s, now)

    /** Find a direct burst made by the existing neighbors, before any random refill. */
    internal fun immediateBurst(s: GameState, gameOnly: Boolean = false): Pair<Long, List<Long>>? {
        for (i in s.rows.lastIndex - 1 downTo 1) {
            val upper = s.rows[i - 1]
            val middle = s.rows[i]
            val lower = s.rows[i + 1]
            if (middle.kind !in setOf(RowKind.App, RowKind.Spam, RowKind.Wild)) continue
            if (gameOnly && !isGameRow(upper) && !isGameRow(lower)) continue
            if ((canMerge(s, upper, lower) || mutationLink(s,i)!=null) && upper.count + lower.count >= rules.threshold)
                return middle.id to listOf(upper.id, lower.id)
        }
        return null
    }

    private fun isGameRow(row: Row): Boolean = row.kind == RowKind.App &&
        row.app?.let { Catalog.app(it).category == Category.Game } == true

    /** Prepare a fresh contact across one removable row without erasing any move already on the settled board. */
    internal fun gameJellySetup(s: GameState, neighborId: Long, rescue: Boolean = false): Pair<GameState, Beat.AppSetup>? {
        val at = s.rows.indexOfFirst { it.id == neighborId }
        val anchor = s.rows.getOrNull(at) ?: return null
        val app = anchor.app?.takeIf { it in s.active && Catalog.app(it).category == Category.Game } ?: return null
        if (anchor.kind != RowKind.App || (!rescue && app == "game_jelly")) return null
        val oldMoves = mergeTargets(s).map { it.id }.toSet()
        for (offset in listOf(2, -2)) {
            val outer = at + offset
            val original = s.rows.getOrNull(outer) ?: continue
            val middle = s.rows[(at + outer) / 2]
            if (original.kind != RowKind.App || original.app == app || middle.kind !in setOf(RowKind.App, RowKind.Spam) ||
                middle.id in oldMoves || anchor.count + original.count < rules.threshold) continue
            if (rescue && (original.app == "maps" || original.app?.let { Catalog.app(it).category == Category.Game } == true)) continue
            val row = original.copy(app = app)
            if (listOfNotNull(s.rows.getOrNull(outer - 1), s.rows.getOrNull(outer + 1)).any { canMerge(s, row, it) })
                continue
            val next = s.copy(rows = s.rows.mapIndexed { index, old -> if (index == outer) row else old })
            if (!mergeTargets(next).map { it.id }.containsAll(oldMoves)) continue
            val pair = if (offset > 0) listOf(anchor.id, row.id) else listOf(row.id, anchor.id)
            return next to Beat.AppSetup("game_jelly", row, middle.id, pair)
        }
        return null
    }

    /** Find a physical burst on the second swipe using only rows already on the board. */
    fun chainSetup(s: GameState): ChainSetup? {
        if (!rules.fallingChains || s.challengeBoard || s.rows.size < 4 || mergeTargets(s).isNotEmpty()) return null
        val guideLeft = if (guideSwipe(s)) rules.firstRunFreeSwipes - s.swipes else 0
        if (s.energy.toLong() + s.freeSwipes + guideLeft < 2) return null

        // A level-up may auto-equip Maps, making extra contacts legal during board repair.
        val repairDeck = if ("maps" in s.appLevels && !on(s, "maps")) s.copy(active = s.active + "maps") else s
        fun hasContact(rows: List<Row>) = (1 until rows.size).any { canMerge(repairDeck, rows[it - 1], rows[it]) }
        fun canGuide(row: Row) = row.kind == RowKind.App || row.kind == RowKind.Spam
        if (hasContact(s.rows)) return null

        for (i in s.rows.size - 4 downTo 0) {
            val upper = s.rows[i]
            val lower = s.rows[i + 3]
            if (!canMerge(s, upper, lower) || upper.count + lower.count < rules.threshold) continue
            val middle = s.rows.subList(i + 1, i + 3)
            if (!middle.all(::canGuide)) continue
            for (first in middle.asReversed()) {
                val survivors = s.rows.filterNot { it.id == first.id }
                // Repair can run before or after scheduled events expire. With no contact
                // in either state it cannot move our rows, and refill only prepends rows.
                if (hasContact(survivors) || hasContact(survivors.filterNot { it.expiresOn(s.swipes + 1) })) continue
                val next = middle.first { it.id != first.id }
                return ChainSetup(first.id, next.id, listOf(upper.id, lower.id))
            }
        }
        return null
    }

    /**
     * Reference "good player" for simulators: tries every row and keeps the best immediate result
     * (chain, merges, then event cards and spam). Ties go to the lower row.
     */
    fun bestTarget(s: GameState, now: Long): Long? {
        val state = tick(s, now)
        if (!canSwipe(state, now)) return null
        var best: Long? = null
        var bestKey = -1L
        val rows = state.rows
        for ((i, row) in rows.withIndex()) {
            val before = rows.getOrNull(i - 1)
            val after = rows.getOrNull(i + 1)
            val link = mutationLink(state,i,now)
            val o = if (before != null && after != null && (canMerge(state, before, after) || link!=null || rushContact(state,now,row,before,after)))
                swipe(state, row.id, now, preview = true) else null
            val chain = o?.chain ?: 0
            val merges = o?.beats?.count { it is Beat.Merged } ?: 0
            val kind = when (row.kind) { RowKind.Event -> 2; RowKind.Spam -> 1; else -> 0 }
            val hit = chain > 0 && state.pattern.isEmpty() && forecast(state)?.let { it == before?.app || (link==null && it == after?.app) } == true
            val key = ((chain + (if (hit) 3 else 0)).toLong() * (rows.size + 1) + merges) * 3 + kind
            if (key >= bestKey) { best = row.id; bestKey = key }
        }
        return best
    }

    // Shop and deck --------------------------------------------------------------------------

    /** App price now: half after 앱스토어 세일. */
    fun appPrice(s: GameState, appId: String): BigInteger {
        val app = Catalog.app(appId)
        var p = rules.appPrice(app)
        if (on(s, "shopee") && p < rules.appPrice(Catalog.app("shopee"))) p = p * BigInteger.valueOf(1000L - star(s, "shopee", 100)) / BigInteger.valueOf(1000)
        return if (s.saleNext) p / BIG_TWO else p
    }

    private fun firstRun(s: GameState) = firstRun(s.backup)

    private fun firstRun(backup: Backup) =
        backup.bestLevel < rules.resetLevel && backup.resets == 0 && backup.cloud.syncs == 0

    /** Upgrade price after 글린츠츠 (업무 −10%) and 페이팔팔 (금융 −10%). */
    fun upgradePrice(s: GameState, appId: String): BigInteger =
        priceAtRank(s, Catalog.app(appId), s.appLevels[appId] ?: 1)

    private fun rankDiscount(s: GameState, app: AppDef): Int =
        when {
            on(s, "glints") && app.category == Category.Work -> 1000 - star(s, "glints", 100)
            on(s, "paypal") && app.category == Category.Money -> 1000 - star(s, "paypal", 100)
            else -> 1000
        }

    private fun priceAtRank(s: GameState, app: AppDef, rank: Int): BigInteger {
        if (rank == Int.MAX_VALUE) return s.wallet + BigInteger.ONE
        val discount = rankDiscount(s, app)
        if (rules.progressionV3 && rank >= Progression.APP_CONTINUATION) return rules.tailUpgradeCost(app, rank, 1, discount)
        var p = rules.upgradePrice(app, rank)
        val openingScale = s.openingUpgradeScalePermille
        if (openingScale == LiveTuning.OPENING_PILOT_PERMILLE && firstRun(s) && app.id == "memo" && rank == 1) {
            p = ((p * BigInteger.valueOf(openingScale.toLong()) + BigInteger.valueOf(500)) /
                BigInteger.valueOf(1_000)).max(BigInteger.ONE)
        }
        if (discount != 1_000) p = p * BigInteger.valueOf(discount.toLong()) / BigInteger.valueOf(1_000)
        return p
    }

    private fun legacyAppUnlockLevel(s: GameState): Int =
        if (s.rulesVersion < APP_UNLOCK_RULES_VERSION) maxOf(s.backup.legacyAppUnlockLevel, s.level, s.backup.bestLevel)
        else s.backup.legacyAppUnlockLevel

    /** Unlocks are permanent: the deepest level any run reached (and the reset count) opens apps for good. */
    fun unlocked(s: GameState, appId: String): Boolean {
        val app = Catalog.app(appId)
        if (!meetsAppPrestige(s, app)) return false
        if (maxOf(s.level, s.backup.bestLevel) >= rules.appUnlockLevel(app)) return true
        val previousGate = Catalog.legacyAppUnlockLevels[appId] ?: return false
        return legacyAppUnlockLevel(s) >= previousGate
    }

    private fun meetsAppPrestige(s: GameState, app: AppDef): Boolean = if (app.gameExpansion)
        rules.gameExpansion && paidFactoryResets(s) >= app.minResets else s.backup.resets >= app.minResets

    internal fun isBatteryGoal(s: GameState, appId: String): Boolean =
        appId !in s.appLevels && Catalog.hasApp(appId) && meetsAppPrestige(s, Catalog.app(appId))

    internal fun nextLockedShopApp(s: GameState): AppDef? = Catalog.forRules(rules)
        .filter { isBatteryGoal(s, it.id) && !unlocked(s, it.id) }
        .minWithOrNull(compareBy({ rules.appUnlockLevel(it) }, { appPrice(s, it.id) }))

    fun canBuy(s: GameState, appId: String): Boolean =
        appId !in s.appLevels && unlocked(s, appId) && s.wallet >= appPrice(s, appId)

    internal fun isOpenShopApp(s: GameState, appId: String): Boolean =
        appId !in s.appLevels && Catalog.hasApp(appId) && unlocked(s, appId)

    internal fun openShopApps(s: GameState): List<AppDef> =
        Catalog.forRules(rules).filter { isOpenShopApp(s, it.id) }

    /** Open apps in the order to save for them. On the first run that is what it takes until the deck is stronger: the price, plus the levels an app needs before it helps. Later runs only move the apps that help at once to the front. */
    internal fun shopOrder(s: GameState): List<AppDef> {
        val order = savingOrder(s)
        if (!rules.deckCatchUp || s.challengeBoard) return order
        // an app the player can pay for and that lifts the deck now comes first, the biggest lift of them on top
        fun lift(a: AppDef) = if (s.wallet < appPrice(s, a.id)) 0 else asBought(s, a.id)?.let { deckOffer(it, a.id) }?.permille ?: 0
        val now = order.map { it to lift(it) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        return now + (order - now.toSet())
    }

    private fun savingOrder(s: GameState): List<AppDef> {
        val open = openShopApps(s)
        if (!rules.deckCatchUp || s.challengeBoard || open.size < 2) return open.sortedBy { appPrice(s, it.id) }
        if (!firstRun(s)) {   // later runs: among the cheapest, first the ones that make the deck stronger as bought
            val byPrice = open.sortedBy { appPrice(s, it.id) }
            val near = byPrice.take(6)
            val helps = near.filter { helpsAtOnce(s, it.id) }
            return helps + (near - helps.toSet()) + byPrice.drop(6)
        }
        fun toHelp(id: String): BigInteger? {
            val bought = asBought(s, id) ?: return null
            val offer = deckOffer(bought, id) ?: return null
            return if (offer.after > offer.before) ZERO else joinLevel(bought, id, offer)?.second
        }
        return open.map { it to toHelp(it.id) }.sortedWith(compareBy({ it.second == null }, { appPrice(s, it.first.id) + (it.second ?: ZERO) })).map { it.first }
    }

    /** A bought app joins the deck by itself only while the deck is short of its minimum. An opted-in purchase takes a free slot or a weaker app's place. */
    fun buy(s: GameState, appId: String, equip: Boolean = false): GameState {
        val equipped = purchaseQuote(s, appId, equip)
        if (equipped === s) return s
        return stabilizeBoard(if (appId == Catalog.apps.maxBy { it.unlockLevel }.id)
            GrowthProgress.recordCounter(equipped, Achievement.LastApp) else equipped)
    }

    /** Before this many resets of a game that never synced (a sync clears the count) a bought app starts at [openingStartRank] at most. Only the fastest passes own better apps that early, and theirs took one run five digits past the last. */
    private val openingResets = 4
    private val openingStartRank = 55

    private fun startLevel(s: GameState, appId: String): Int {
        val start = when { !on(s, "store") -> 1; rollStar(s, "store", appId.hashCode()) -> 3; else -> 2 }
        if (!rules.deckCatchUp || s.challengeBoard) return start
        val best = s.appLevels.values.sortedDescending().take(maxSlots(s))   // owned, not equipped: emptying the deck of weak apps gains nothing
        return if (best.isEmpty()) start else maxOf(start, minOf(best.sum() / best.size, if (s.backup.cloud.syncs == 0 && s.backup.resets < openingResets) openingStartRank else Int.MAX_VALUE))
    }

    /** The game with [appId] owned at its first level and nothing else changed, to show its place in the deck before it is paid for. */
    internal fun asBought(s: GameState, appId: String): GameState? =
        if (appId in s.appLevels) null else s.copy(appLevels = s.appLevels + (appId to startLevel(s, appId)))

    internal fun purchaseQuote(s: GameState, appId: String, equip: Boolean): GameState {
        if (!Catalog.hasApp(appId) || !canBuy(s, appId)) return s
        val start = startLevel(s, appId)
        val bought = s.copy(wallet = s.wallet - appPrice(s, appId), appLevels = s.appLevels + (appId to start),
            saleNext = false, boostNext = on(s, "travel") || s.boostNext,
            batteryGoalApp = s.batteryGoalApp?.takeUnless { it == appId }).rememberCollection()
        val active = when {
            s.active.size < minOf(slotFloor(s), bought.appLevels.size) -> s.active + appId
            equip -> deckOffer(bought, appId)?.takeIf { it.after > it.before }?.apps ?: s.active
            else -> s.active
        }
        return bought.copy(active = active, rhythm=if (active==bought.active) bought.rhythm else bought.rhythm.copy(plan=null,setup=null), cascadeReady = bought.cascadeReady && active == bought.active)
    }

    /** P per minute of a deck of [size] apps worth [value] together: their mean, less what the board loses to more kinds. */
    internal fun deckIncome(s: GameState, value: BigInteger, size: Int): BigInteger {
        val kept = rules.deckSizePermille.getOrNull(size - 1) ?: rules.deckSizePermille.lastOrNull() ?: 1_000
        return manualP(s, value, size) * BigInteger.valueOf(kept.toLong()) / BigInteger.valueOf(1_000L * size)
    }

    /** [deckIncome] of the current deck at the reference pace: the number the deck screen shows. */
    internal fun deckPower(s: GameState): BigInteger = if (s.active.isEmpty()) ZERO else
        deckIncome(s, deckValuation(s, BigInteger.valueOf(rules.referenceClearsPerMinute.toLong()))(s.active), s.active.size)

    internal class DeckOffer(val apps: List<String>, val replaces: String?, val before: BigInteger, val after: BigInteger) {
        /** Change of the deck's power in per mille: what the ▲▼ beside a stored or new app reads. */
        val permille: Int get() = if (before.signum() == 0) 0 else
            ((after - before) * BigInteger.valueOf(1_000) / before).min(BigInteger.valueOf(1_000_000)).toInt()
    }

    /** The strongest deck that holds the stored app [appId]: in a free slot, or in place of the app it beats by most. Sets and a mutation at work stay together. */
    internal fun deckOffer(s: GameState, appId: String): DeckOffer? {
        if (appId !in s.appLevels || appId in s.active || s.challengeBoard) return null
        val value = deckValuation(s, BigInteger.valueOf(rules.referenceClearsPerMinute.toLong()))
        fun power(deck: List<String>) = deckIncome(s, value(deck), deck.size)
        val guard = StarDeck(this, s)
        val sets = if (rules.starMode.hasSets) StarEvolution.setsFor(rules).filter { it.tier(s) > 0 } else emptyList()
        var best: DeckOffer? = null
        for (old in listOf<String?>(null) + s.active) {
            val deck = if (old == null) s.active + appId else s.active.map { if (it == old) appId else it }
            if (!canSetDeck(s, deck) || guard.lostMutation(deck) != null) continue
            if (sets.any { it.tier(s.copy(active = deck)) < it.tier(s) }) continue
            val after = power(deck)
            if (best == null || after > best.after) best = DeckOffer(deck, old, ZERO, after)
        }
        return best?.let { DeckOffer(it.apps, it.replaces, power(s.active), it.after) }
    }

    /** What the deck gains or loses when [appId] goes into its next free slot, in per mille; null without one. A free slot is not always the better place: one more kind makes fewer rows match. */
    internal fun freeSlotPermille(s: GameState, appId: String): Int? {
        val deck = s.active + appId
        if (appId !in s.appLevels || appId in s.active || !canSetDeck(s, deck) || StarDeck(this, s).lostMutation(deck) != null) return null
        val value = deckValuation(s, BigInteger.valueOf(rules.referenceClearsPerMinute.toLong()))
        return DeckOffer(deck, null, deckIncome(s, value(s.active), s.active.size), deckIncome(s, value(deck), deck.size)).permille
    }

    /** Whether the open app [appId] makes the deck stronger as bought. */
    internal fun helpsAtOnce(s: GameState, appId: String): Boolean =
        asBought(s, appId)?.let { deckOffer(it, appId) }?.let { it.after > it.before } == true

    /** For an app that would weaken the deck today: the first level at which [offer] makes it stronger, and what those levels cost. Null when no level within reach does. */
    internal fun joinLevel(s: GameState, appId: String, offer: DeckOffer): Pair<Int, BigInteger>? {
        val now = s.appLevels[appId] ?: return null
        if (offer.after > offer.before) return null
        fun stronger(level: Int): Boolean {
            val raised = s.copy(appLevels = s.appLevels + (appId to level))
            return deckIncome(raised, deckValuation(raised, BigInteger.valueOf(rules.referenceClearsPerMinute.toLong()))(offer.apps), offer.apps.size) > offer.before
        }
        var high = minOf(rankCap(s), maxOf(now, s.active.maxOf { s.appLevels[it] ?: 1 }) + 50)   // further than this it is a different plan, not a next step
        if (high <= now || !stronger(high)) return null
        var low = now
        while (low + 1 < high) { val mid = (low + high) / 2; if (stronger(mid)) high = mid else low = mid }
        return high to upgradeCost(s, appId, high - now)
    }

    private val earlyProLevels = mapOf("alarm" to 10, "weather" to 11, "memo" to 12, "flash" to 13, "calc" to 14, "recorder" to 15)

    fun proLevel(s: GameState, appId: String): Int =
        (if (rules.firstRunEarlyPro && firstRun(s)) earlyProLevels[appId] else null) ?: Catalog.proLevel.getValue(appId)

    fun proPrice(s: GameState, appId: String): BigInteger {
        val level = proLevel(s, appId)
        return if (level == Catalog.proLevel.getValue(appId)) rules.proPrice(appId)
        else (rules.levelP(level + 1) * BigInteger.valueOf(3) / BigInteger.TEN).max(BigInteger.ONE)
    }

    /** Pro version: ×3 value for an owned app, from its pro level; priced from the level curve. */
    fun buyPro(s: GameState, appId: String): GameState {
        if (appId !in s.appLevels || appId in s.pro || s.level < proLevel(s, appId)) return s
        val price = proPrice(s, appId)
        if (s.wallet < price) return s
        return GrowthProgress.recordCounter(s.copy(wallet = s.wallet - price, pro = s.pro + appId), Achievement.Pro10)
    }

    fun upgrade(s: GameState, appId: String): GameState {
        val level = s.appLevels[appId] ?: return s
        if (level >= rankCap(s)) return s
        val price = upgradePrice(s, appId)
        if (s.wallet < price) return s
        return s.copy(wallet = s.wallet - price, appLevels = s.appLevels + (appId to level + 1))
    }

    /** Bulk upgrade: up to [times] levels (x10 button), stopping when the wallet runs out. Returns the state and levels bought. */
    fun upgradeMany(s: GameState, appId: String, times: Int): Pair<GameState, Int> {
        var cur = s
        var n = 0
        while (n < times) {
            val rank = cur.appLevels[appId] ?: break
            if (rules.progressionV3 && rank >= Progression.APP_CONTINUATION) {
                val extra = buyTailRanks(cur, Catalog.app(appId), rank, times - n)
                return extra.first to n + extra.second
            }
            val next = upgrade(cur, appId)
            if (next === cur || next == cur) break
            cur = next; n++
        }
        return cur to n
    }

    private fun buyTailRanks(s: GameState, app: AppDef, rank: Int, remaining: Int): Pair<GameState, Int> {
        val limit = minOf(remaining, (rankCap(s) - rank).coerceAtLeast(0))
        if (limit == 0) return s to 0
        val discount = rankDiscount(s, app)
        fun cost(count: Int) = rules.tailUpgradeCost(app, rank, count, discount)
        var low = 0
        var high = 1
        while (cost(high) <= s.wallet) {
            low = high
            if (high == limit) break
            high = minOf(limit.toLong(), high.toLong() * 2).toInt()
        }
        while (low + 1 < high) {
            val mid = low + (high - low) / 2
            if (cost(mid) <= s.wallet) low = mid else high = mid
        }
        if (low == 0) return s to 0
        return s.copy(wallet = s.wallet - cost(low), appLevels = s.appLevels + (app.id to rank + low)) to low
    }

    /** Max button: as many levels of one app as the wallet allows. */
    fun upgradeMax(s: GameState, appId: String): Pair<GameState, Int> = upgradeMany(s, appId, Int.MAX_VALUE)

    /** Total price of the next [times] levels of an app (what the x10 button shows). */
    fun upgradeCost(s: GameState, appId: String, times: Int): BigInteger {
        val app = Catalog.app(appId)
        val rank = s.appLevels[appId] ?: 1
        val count = times.coerceIn(0, (rankCap(s) - rank).coerceAtLeast(0))
        val individual = if (rules.progressionV3) minOf(count, (Progression.APP_CONTINUATION - rank).coerceAtLeast(0)) else count
        var total = ZERO
        for (offset in 0 until individual) total += priceAtRank(s, app, rank + offset)
        if (count > individual) total += rules.tailUpgradeCost(app, rank + individual, count - individual, rankDiscount(s, app))
        return total
    }

    /** Raise the lowest affordable deck app first. Break level ties by price, then deck order. */
    fun upgradeAll(s: GameState, limit: Int = Int.MAX_VALUE): Pair<GameState, Int> {
        // Only the purchased app changes price. Keep the exact rank / price / stable order
        // policy without rescanning and copying the whole collection for every single rank.
        data class Bid(val id: String, val rank: Int, val price: BigInteger, val order: Int)
        val pending = java.util.PriorityQueue(compareBy(Bid::rank, Bid::price, Bid::order))
        val ranks = s.appLevels.toMutableMap()
        var wallet = s.wallet
        val cap = rankCap(s)
        fun enqueue(id: String, rank: Int, order: Int) {
            if (rank >= cap) return
            val cost = priceAtRank(s,Catalog.app(id),rank)
            if (cost <= wallet) pending.add(Bid(id,rank,cost,order))
        }
        upgradeOrder(s).forEachIndexed { i,id -> ranks[id]?.let { enqueue(id,it,i) } }
        var n = 0
        while (n < limit && pending.isNotEmpty()) {
            val bid = pending.remove()
            if (bid.price > wallet) continue
            wallet -= bid.price
            ranks[bid.id] = bid.rank+1
            enqueue(bid.id,bid.rank+1,bid.order)
            n++
        }
        return (if (n==0) s else s.copy(wallet=wallet,appLevels=ranks)) to n
    }

    /** What [upgradeAll] and its button spend P on: the deck that plays. Stored apps are raised one by one. */
    fun upgradeOrder(s: GameState): List<String> = s.active

    /** 알림훈련: one tap on the drill panel while it runs (+1% income, up to +100%). */
    fun tapDrill(s: GameState, now: Long): GameState =
        if (now < s.drillUntil && s.drillTaps < 100) s.copy(drillTaps = s.drillTaps + 1) else s

    /** 방해 금지: switch on if equipped and used fewer than [RuleSet.dndPerDay] times today. */
    fun activateDnd(s: GameState, now: Long): GameState {
        val today = now / 86_400_000L
        val uses = if (s.dndDay >= today) s.dndUses else 0
        if (EventCard.Dnd !in s.equipped || uses >= rules.dndPerDay || now < s.dndUntil) return s
        return s.copy(dndUntil = now + rules.dndMs, dndDay = maxOf(today, s.dndDay), dndUses = uses + 1)
    }

    fun buyEvent(s: GameState, card: EventCard): GameState {
        val price = rules.cardPrice(card)
        if (card in s.events || s.level < card.unlockLevel || s.wallet < price) return s
        val equipped = if (s.equipped.size < eventSlots(s)) s.equipped + card else s.equipped
        return s.copy(wallet = s.wallet - price, events = s.events + card, equipped = equipped)
    }

    fun buyAssist(s: GameState, a: Assist): GameState {
        val owned = s.assist(a)
        val price = rules.assistPrice(a, owned)
        if (s.level < a.unlockLevel || owned >= assistMax(s,a) || s.wallet < price) return s
        return s.copy(wallet = s.wallet - price, assists = s.assists + (a to owned + 1))
    }

    fun canSetDeck(s: GameState, apps: List<String>): Boolean =
        apps.size in maxOf(2, minSlots(s))..maxSlots(s) && apps.distinct().size == apps.size &&
            s.appLevels.keys.containsAll(apps)

    /** Set both decks. Apps: owned, distinct, between the level's minimum and maximum. Takes effect on new rows. */
    fun setDeck(s: GameState, apps: List<String>, cards: List<EventCard> = s.equipped): GameState? {
        val ok = canSetDeck(s, apps) && cards.distinct().size == cards.size && cards.size <= eventSlots(s) &&
            s.events.containsAll(cards)
        return if (ok) stabilizeBoard(s.copy(active = apps, equipped = cards, rhythm=if (apps==s.active) s.rhythm else s.rhythm.copy(plan=null,setup=null), cascadeReady = s.cascadeReady && apps == s.active)) else null
    }
}
