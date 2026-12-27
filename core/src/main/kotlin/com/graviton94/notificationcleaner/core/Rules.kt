package com.graviton94.notificationcleaner.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.BigInteger.ONE
import java.math.BigInteger.TEN
import java.math.RoundingMode

private fun big(x: Long): BigInteger = BigInteger.valueOf(x)

internal const val APP_UNLOCK_RULES_VERSION = 5

enum class ReplayCopy { Full, ExitOnly, Tenth, Half, ProtectPlay, MissOnly }

enum class SpamTreatment { Suppress, Clear, Combo }

enum class AppEffectPilot {
    Off, Jelly, Airbnb, Other, All, Dance, AdditiveDaily, DailyCarry, JellyRescue, JellyGuide;

    fun includes(group: AppEffectPilot): Boolean = this == All || this == group

    companion object {
        fun parse(value: String): AppEffectPilot = when (value) {
            "false" -> Off
            "true" -> All
            else -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                ?: error("Unknown app effect pilot: $value")
        }
    }
}

/**
 * Every tunable number of the core rules. The engine reads only this; a rules change is a new [version].
 * Economy values are drafts until the economy simulator (economy v0.2) fixes them.
 */
data class RuleSet(
    val version: Int = APP_UNLOCK_RULES_VERSION,
    // Board
    val baseRows: Int = 7,
    val choiceBoard: Boolean = false,
    val rhythm: Boolean = false,
    val skillPlay: Boolean = false,
    val mutationLinks: Boolean = false,
    val relayPair: Boolean = false,
    internal val directCardCopy: Boolean = false,
    internal val replayCopy: ReplayCopy = ReplayCopy.Full,
    val planPermille: Int = 0,
    val boardIncomePermille: Int = 1000,
    val previewCount: Int = 3,
    val maxRows: Int = 12,
    val threshold: Int = 2,
    val countWeights: List<Int> = listOf(1, 2, 1),
    val fallingChains: Boolean = true,
    /** A refill can form a pair with the row it lands on. The usual deck distribution supplies other rows. */
    val fallMatchPermille: Int = 100,
    val lateFallMatchFrom: Int = 69,
    val lateFallMatchBonusPermille: Int = 30,
    val stableSandwichFrom: Int = 85,
    val lateDirectIncomeFrom: Int = 85,
    val lateDirectIncomePermille: Int = 1_200,
    val firstCycleFileWallFrom: Int = 48,
    val firstCycleFileWallPermille: Int = 40,
    val secondEventSlotResets: Int = 19,
    val secondEventSlotPrice: Long = 200_000,
    /** Chain spam starts at this many physical bursts and gains one step per further burst. */
    val fallSpamFrom: Int = 4,
    val fallSpamStepPermille: Int = 45,
    val fallSpamMaxPermille: Int = 500,
    /** Independent limits on physical explosions and total explosion/refill operations. */
    val fallBurstLimit: Int = 40,
    val fallWorkLimit: Int = 96,
    val sandwichPercent: Int = 60,
    /** Extra sandwich chance per active app above four: a bigger deck still gets proposals. */
    val sandwichPerExtraApp: Int = 2,
    /** One extra board row per this many active apps above four. */
    val appsPerExtraRow: Int = 2,
    val sandwichPerAssist: Int = 3,
    val wildPerAssist: Int = 2,
    // Deck: level → slots. A deck must hold at least min(minSlots, owned) apps.
    val maxSlotSteps: List<Pair<Int, Int>> = listOf(1 to 3, 3 to 4, 8 to 5, 20 to 6, 30 to 7, 40 to 8, 50 to 9, 74 to 10),
    val minSlotSteps: List<Pair<Int, Int>> = listOf(1 to 3, 10 to 4, 20 to 5, 30 to 6, 40 to 7, 62 to 8),
    val eventSlotSteps: List<Pair<Int, Int>> = listOf(6 to 1, 14 to 2, 38 to 3, 63 to 4),
    // Synergy: same category / region in the deck → bonus % for those apps
    // Synergy (research A·B plan S3): same category / region in the deck → bonus % for those apps,
    // and every active set (2+ apps) multiplies all values by diversityPermille‰ once more.
    val categorySynergySteps: List<Pair<Int, Int>> = listOf(2 to 25, 3 to 60, 4 to 110, 5 to 180, 6 to 270),
    val regionSynergySteps: List<Pair<Int, Int>> = listOf(2 to 20, 3 to 50, 4 to 95, 5 to 155, 6 to 230),
    val diversityPermille: Int = 1_220,
    /** Bonus % per digit of cumulative notifications cleared in a region / category. */
    val regionDigitPercent: Int = 10,
    val categoryDigitPercent: Int = 12,
    // Monetization (docs/bible/17-monetization.md)
    val commerce: CommerceOffers = CommerceOffers(),
    val starMode: StarMode = StarMode.Off,
    internal val excludedSetForAudit: String? = null,
    val commerceTrial: Boolean = false,
    val retainOverclock: Boolean = true,
    val starGaugeOverflow: Boolean = false,
    val starChainChargeBp: Int = 0,
    val growthEdition: Int = 0,
    val deepSteps: Boolean = false,
    val phoneGuard: Boolean = false,
    internal val counterBp: Int = 0,
    internal val setPlay: Boolean = false,
    internal val mutePlayForAudit: String? = null,
    internal val relay: StarSet? = null,
    val premiumMaxStars: Int = 5,
    /** Each premium star multiplies the app's value by this. */
    val premiumStepPermille: Int = 2_000,
    /** Credits for ★0→★5 of a top-tier app: what 12 weeks of attendance + missions pay a steady free player. */
    val premiumBudget: Long = 6_000,
    /** Share of the full premium cost per star, ‰ (sums to 1000). */
    val premiumStarShare: List<Int> = listOf(50, 100, 170, 280, 400),
    /**
     * 30-day consecutive attendance board (missed day → day 1). Currencies alternate; days 10, 20, 30 are big.
     * 1,520 data per board, so 12 steady weeks still pay ≈ [premiumBudget] with the daily missions.
     */
    val attendanceBoard: List<AttendReward> = run {
        val B = CreditItem.Battery; val Bo = CreditItem.Boost; val W = CreditItem.Warp; val O = CreditItem.Overclock; val BB = CreditItem.BackupBoost
        fun d(n: Long) = AttendReward(n)
        fun tk(vararg p: Pair<CreditItem, Int>) = AttendReward(0, mapOf(*p))
        // Weekdays alternate currencies and let everyone taste the paid speed-ups (오버클럭 on days 3, 13, 23).
        fun band(a: Long, b: Long, c: Long) = listOf(d(a), tk(B to 2), tk(O to 1), tk(Bo to 1), d(b), tk(B to 2), tk(W to 1), d(c), tk(Bo to 1))
        band(30, 40, 40) + AttendReward(200, mapOf(O to 2, BB to 1)) +
            band(40, 50, 50) + AttendReward(300, mapOf(W to 2), starVouchers = 1) +
            band(50, 60, 60) + AttendReward(600, mapOf(O to 6, BB to 2), starVouchers = 2, title = "알림 개근왕")
    },
    /** 프리미엄 ★ 선택권 raise an app up to this many stars. */
    val voucherMaxStars: Int = 2,
    val missionCredits: Long = 35,
    val adCredits: Long = 10,
    val passInstantCredits: Long = 300,
    val passDailyCredits: Long = 60,
    val boostMinutes: Int = 60,
    val boostPermille: Int = 2_000,
    val warpMinutes: Int = 120,
    val backupBoostPercent: Int = 100,
    /** 오버클럭: game speed while on (offline time). */
    val overclockPermille: Int = 3_000,
    val passOverclockMinutes: Int = 180,
    /** P from an ad or a credit item (×2 offers, 시간 도약) raises the level by at most this. */
    val adLevelCap: Int = 1,
    /** 오프라인 광고: the settlement once more at this percent. */
    val offlineAdPercent: Int = 70,
    val freeUpgradeLevels: Int = 5,
    /** 최고 기록 ×2 is offered from this level. */
    val bestDoubleFrom: Int = 20,
    // Battery and manual income
    val energyCap: Int = 30,
    /** Swipes that cost no energy on a brand-new game (no factory reset yet), enough to finish the first guide. */
    val firstRunFreeSwipes: Int = 60,
    val chargeMs: Long = 60_000,
    val batteryAdCells: Int = 26,
    val powerBankCells: Int = 15,
    val referenceClearsPerMinute: Int = 20,
    val manualIncomePermille: Int = 7_000,
    val manualIncomeRampPermille: Int = 55,
    /** Replace part of the old extra turns with P; the battery clock remains fixed. */
    val activeSpeedIncomePermille: Int = 400,
    // Interruptions (base rules, not cards)
    val spamEverySwipes: Int = 11,
    val spamDirectPermille: Int = 0,
    val spamCopyAfterSwipes: Int = 3,
    /** Spam stops copying itself at this many spam rows on the board. */
    val spamMax: Int = 3,
    val callEverySwipes: Int = 23,
    val callUnlockLevel: Int = 2,
    /** Shared arrival cooldown for call, low battery, crash, drill, and lotto. 0 preserves legacy cadence. */
    val majorEventCooldownMs: Long = 450_000,
    val otpLifeSwipes: Int = 3,
    // Interruptions added in rules v3.1 and timed cards
    val lowBatteryLevel: Int = 9,
    val lowBatteryAt: Int = 3,
    val storageLevel: Int = 20,
    val storageEverySwipes: Int = 70,
    val crashLevel: Int = 51,
    val crashEverySwipes: Int = 90,
    val drillMs: Long = 30_000,
    val dndMs: Long = 20_000,
    val dndPerDay: Int = 3,
    // Value
    val tierBase: Long = 6,
    val levelMilestones: List<Int> = listOf(10, 25, 50, 100, 200, 300, 400, 500),
    val appPriceBase: Long = 100,
    val firstRunEarlyPro: Boolean = false,
    /** A bought app starts at the mean rank of the player's best apps, one for each deck slot: useful the moment it is paid for. The first runs cap that rank (Engine.startLevel). */
    val deckCatchUp: Boolean = false,
    /** Smallest deck the game insists on until the first factory reset. 0 = [minSlotSteps]. */
    val firstRunMinSlots: Int = 0,
    /** Direct income below Lv 10 of the first run, in place of [v3OpeningManualPermille]. 0 = the same. */
    val firstRunStartPermille: Int = 0,
    /** The same from Lv 13 on, where the first flood of levels is over and the first reset is still far. 0 = the same. */
    val firstRunLatePermille: Int = 0,
    /** Swipes by which the first run has its last levels up to [resetLevel], one entry a level. In between the floor rises evenly, so slow hands get a minimum pay. */
    val firstRunPace: List<Int> = emptyList(),
    /** What the board leaves of the deck's mean app value, in ‰ by deck size: more kinds, fewer pairs. Forecasts only. Empty = not counted. */
    val deckSizePermille: List<Int> = emptyList(),
    /** A deck of this many apps sees two-move plans further ahead than the next drop. */
    val planReachKinds: Int = 6,
    /** Every app past the third adds this ‰ to what swipes earn, so another slot is worth opening although more kinds pair up less. */
    val deckSlotPermille: Int = 0,
    /** The same for the fourth app alone: the step from three to four apps loses the most pairs. */
    val deckFourthPermille: Int = 0,
    /** Advice treats anything below this ‰ of the wallet as equally cheap, so pocket change does not come before a big step. */
    val adviceChangePermille: Int = 0,
    val appPriceTierRatio: Long = 60,
    val appPriceOrderPermille: List<Int> = listOf(1_000, 1_600, 2_500, 4_000, 6_300, 10_000),
    val appPriceLevelPermille: Int = 100,
    /** An upgrade L→L+1 costs this ‰ of the app's price × growth^(L−1). */
    val upgradeSharePermille: Int = 250,
    val upgradeBase: Long = 25,
    val upgradeGrowthPermille: Int = 1_300,
    /**
     * Extra upgrade growth per tier above 1, in ‰ (research: low tiers cheap to catch up, high tiers steep).
     * 0 keeps one growth for every tier; turning it on is an economy change and needs a simulator pass.
     */
    val upgradeGrowthPerTierPermille: Int = 0,
    // Progress
    val resetLevel: Int = 19,
    val answeredCallGaugeLossBp: Int = 1_000,
    val growthReservePermille: Int = 80,
    /**
     * Level is the run's cumulative P: reaching level L needs levelPBase × ratio^(L−2), the ratio rising by
     * [levelRatioStepPermille] every level from [levelLateFrom]. The transition from [lateGrowthFrom]
     * onward scales that ratio by [lateGrowthPermille]. Backup-file multipliers speed up leveling.
     */
    val levelPBase: Long = 30,
    val levelRatioPermille: Int = 2_360,
    val levelLateFrom: Int = 25,
    val levelRatioStepPermille: Int = 1,
    /** Multiplier on level-to-level P growth from this level onward. */
    val lateGrowthFrom: Int = 69,
    val lateGrowthPermille: Int = 855,
    /** Every backup file ever earned adds this % to all notification values. Compounds across resets. */
    val lifetimeFilePercent: Int = 5,
    /** Passive bonus = (1 + 5% × lifetime files)^0.85: compounding, but tapering (research A3). */
    val lifetimeExponentPermille: Int = 850,
    // Offline settlement
    /** Offline pays this fraction of the reference manual rate × efficiency, up to the cap (research E1). */
    val passiveYieldPermille: Int = 62,
    /** Number of swipes over which recent P/minute is smoothed. The baseline weight of a new swipe is 1/window. */
    val recentIncomeWindow: Int = 180,
    val offlineEfficiencyPercent: Int = 9,
    /** Offline multiplier for Ultra alone. Multiplies the payout after the pass reward. */
    val ultraOfflinePermille: Int = 1_500,
    /** Offline multiplier for an active pass. */
    val passOfflinePermille: Int = 1_700,
    val offlineCapSteps: List<Pair<Int, Int>> = listOf(1 to 8, 7 to 10, 35 to 12),
    /** Content priced from the level curve: a pro version costs this ‰ of the P its level needs. */
    val proPricePermille: Int = 1_000,
    val cardPricePermille: Int = 500,
    /** Value multiplier of a pro version. */
    val proMultiplier: Long = 2,
    /**
     * Backup files total = ⌊10 × (best run P ÷ P(Lv[resetLevel]))^0.5⌋; beyond softcap digits above that anchor the
     * exponent halves. Paid as the delta over files already earned (research A2). The anchor follows the level
     * curve, so reaching the reset level always pays the first 10 files whatever the value tuning.
     */
    val progressionV3: Boolean = false,
    val v3GameApps: Boolean = false,
    val wallWindowMinutes: Int = 20,
    val wallMinWindows: Int = 3,
    val shallowWallRatioPermille: Int = 350,
    val v3WallWindowMinutes: Int = 12,
    val v3WallStartMinutes: Int = 44,
    val v3WallExtensionMinutes: Int = 94,
    val v3WallRampResets: Int = 7,
    val appUnlockOverrides: Map<String, Int> = emptyMap(),
    val appPurchaseScalePermille: Map<String, Int> = emptyMap(),
    val v3ShallowWallRatioPermille: Int = 450,
    val v3OpeningManualPermille: Int = 2_500,
    val v3FirstRunSupport: Boolean = true,
    val v3StartFundsLevelCap: Int = 0,
    val openingRewardStepMs: Long = 0,
    val v3ResetHintLeadMinutes: Int = 5,
    val syncMinResets: Int = 3,
    val v3FirstSyncLevel: Int = 58,
    val v3FirstSyncMinDays: Int = 21,
    val v3RepeatSyncMinDays: Int = 3,
    val v3SyncYieldImprovementPermille: Int = 700,
    val v3RepeatSyncBoundaryGrace: Boolean = true,
    val syncFileImprovementPermille: Int = 500,
    val syncLevelImprovement: Int = 3,
    val replayTimePermille: Int = 420,
    /** How the levels up to the old wall spread over that time: 1000 = evenly, less = most of them right after the reset. The time to the wall stays. */
    val replayShapePermille: Int = 1_000,
    val v3ManualOverflowPermille: Int = 0,
    val v3ShopPowerSoftcapDigits: Int = 8,
    val v3ShopPowerTailPermille: Int = 250,
    val v3ShopPowerSyncRampPermille: Int = 0,
    val v3LongUnlockLevel: Int = 0,
    val v3GrowthUnlockLevel: Int = 0,
    val v3FinalTierCurvePermille: Int = 1_000,
    val v3RepeatGbBase: Long = 32,
    val v3AppCurve: Boolean = false,
    /** Experimental share of each rank band's log growth paid on the tenth rank; zero keeps live rules. */
    val appDecadeJumpPermille: Int = 0,
    val appDecadeTailOnly: Boolean = false,
    /** Moves part of nearby rank growth into ranks 20, 30 and 40 while retaining the live anchors. */
    val appLocalStepPermille: Int = 0,
    val mutationTrialPilot: Boolean = false,
    val prestigeExchangePilot: Boolean = false,
    val deckUpgradePilot: Boolean = false,
    val recoveryJobPilot: Boolean = false,
    val megaBurstBonusPilot: Boolean = false,
    /** With the pilot on, one Mega burst adds at most this ‰ of its own pay. Stars raise the capped bonus. */
    val megaBurstBonusPermille: Int = 400,
    val megaIncomeIsolationPilot: Boolean = false,
    /** Fraction of the adaptive bonus admitted to the recent income sample. The paid bonus is unchanged. */
    val megaRateFeedbackPermille: Int = 1_000,
    /** Apply the rate-only change after this many adaptive Mega bursts on the same swipe. */
    val megaRateFeedbackFromBursts: Int = 1,
    val appEffectRefresh: AppEffectPilot = AppEffectPilot.Off,
    /** Qualifying swipes per late-chain goal; zero leaves the live economy unchanged. */
    val lateChainGoalMoves: Int = 0,
    /** From this many cloud syncs a late-chain goal costs [lateChainGoalMoves]; each sync short of it adds as many again. */
    val lateChainGoalSyncs: Int = 0,
    /** Qualifying swipes for a late app purchase or app-rank goal. Zero disables the pilot. */
    val latePurchaseGoalMoves: Int = 0,
    val lateProgressionPilot: Boolean = false,
    val prestigeCarryPilot: Boolean = false,
    val notificationSwapPilot: Boolean = false,
    val spamFilterStepsPilot: Boolean = false,
    val spamShieldPilot: Boolean = false,
    val runSpamTreatment: SpamTreatment = SpamTreatment.Suppress,
    val v3AppSlopePermille: Int = 167,
    val v3BackupAlphaPermille: Int = 450,
    val v3GbAlphaPermille: Int = 450,
    val v3SoftcapGammaPermille: Int = 550,
    val v3BackupSoftcapDigits: Int = 8,
    val v3GbSoftcapDigits: Int = 4,
    val backupExponentPermille: Int = 605,
    val postSyncBackupExponentPermille: Int = 535,
    val backupSoftcapDigits: Int = 8,
    /** Backup files paid by a run that just reaches the reset level. */
    val backupBase: Long = 10,
    // Jackpot limits: luck jumps a few steps, never the whole run.
    /** Base level headroom for one swipe, including chains, waves and event payouts. */
    val swipeLevelCap: Int = 3,
    /** Additional swipe headroom once the condensed late level curve begins. */
    val lateSwipeCapSteps: Int = 3,
    /** The caps apply from this level: the first levels are the tutorial and may jump freely. */
    val jackpotCapFrom: Int = 10,
    /** One offline settlement raises the level by at most this many steps. */
    val offlineLevelCap: Int = 2,
    /** Region × category × diversity synergy together multiply a value by at most this ‰: below one tier step (×[tierBase]). */
    val synergyCapPermille: Int = 4_000,
    // 2nd prestige: 클라우드 동기화
    val syncLevel: Int = 75,
    val syncGatePermille: Int = 580,
    val cloudAnchorLevel: Int = 60,
    /** GB total = ⌊cloudBase × (backup files of the best cycle ÷ files of a Lv[cloudAnchorLevel] run)^exponent⌋, paid as a delta. */
    val cloudBase: Long = 10,
    val cloudExponentPermille: Int = 500,
    /** Every GB ever synced adds this % to backup files paid by factory resets. */
    val cloudFilePercent: Int = 10,
) {
    val gameExpansion: Boolean get() = progressionV3 && v3GameApps

    fun step(steps: List<Pair<Int, Int>>, level: Int): Int = steps.lastOrNull { level >= it.first }?.second ?: 0

    fun maxSlots(level: Int, backup: Backup) = step(maxSlotSteps, level) + backup.lv(BackupItem.ExtraSlot) + backup.cloud.lv(CloudItem.CloudSlot)
    fun minSlots(level: Int) = step(minSlotSteps, level)
    fun eventSlots(level: Int, backup: Backup) = step(eventSlotSteps, level) +
        if (level >= EXTRA_EVENT_SLOT_LEVEL) backup.lv(BackupItem.EventSlot) + backup.cloud.lv(CloudItem.CloudEventSlot) else 0

    /** Ease the sync entry threshold alone. The tail holds the last marginal ratio constant. */
    private val levelTable by lazy {
        val values = mutableListOf(BigInteger.ZERO, BigInteger.ZERO)
        var q = BigDecimal.valueOf(levelPBase)
        var ratio = levelRatioPermille.toLong()
        for (level in 2..400) {
            val threshold = if (level == syncLevel) q * BigDecimal.valueOf(syncGatePermille.toLong(), 3) else q
            values += threshold.toBigInteger().max(values.last() + ONE)
            if (level >= levelLateFrom) ratio += levelRatioStepPermille
            val lateMultiplier = if (level >= lateGrowthFrom) lateGrowthPermille else 1_000
            val finalTier = if (progressionV3 && level in 100..123) v3FinalTierCurvePermille else 1_000
            q = q * BigDecimal.valueOf(ratio * lateMultiplier * finalTier) / BigDecimal.valueOf(1_000_000_000)
        }
        values
    }
    private val tailNumerator = big((levelRatioPermille.toLong() +
        (401L - levelLateFrom.coerceAtLeast(2)).coerceAtLeast(0) * levelRatioStepPermille) *
        if (lateGrowthFrom <= 400) lateGrowthPermille else 1_000)
    private fun extendLevel() {
        levelTable += (levelTable.last() * tailNumerator / big(1_000_000)).max(levelTable.last() + ONE)
    }

    /** Cumulative run P needed to reach [level], before the FastBoot discount. */
    fun levelP(level: Int): BigInteger = synchronized(levelTable) {
        while (levelTable.lastIndex < level) extendLevel()
        levelTable[level.coerceAtLeast(1)]
    }

    /** Level for [runEarned]; FastBoot lowers every threshold by 10% per step (multiplicative). */
    fun levelFor(runEarned: BigInteger, fastBoot: Int): Int {
        val boosted = if (fastBoot == 0) runEarned else runEarned * big(10).pow(fastBoot) / big(9).pow(fastBoot)
        return synchronized(levelTable) {
            while (boosted >= levelTable.last()) extendLevel()
            var low = 1
            var high = levelTable.lastIndex
            while (low < high) {
                val mid = low + (high - low + 1) / 2
                if (boosted >= levelTable[mid]) low = mid else high = mid - 1
            }
            low
        }
    }

    /** Run P at which [level] is reached with [fastBoot] (the raw threshold the player must earn). */
    fun levelCeil(level: Int, fastBoot: Int): BigInteger =
        (levelP(level) * big(9).pow(fastBoot) + big(10).pow(fastBoot) - ONE) / big(10).pow(fastBoot)

    fun synergyPercent(count: Int, backup: Backup, steps: List<Pair<Int, Int>>): Int {
        val base = step(steps, count)
        return base * (100 + 10 * backup.lv(BackupItem.Synergy)) / 100
    }

    private data class BackupValue(val source: Backup, val wide: Boolean, val numerator: BigInteger, val denominator: BigInteger)
    private val backupValues = ThreadLocal<BackupValue>()

    internal fun notificationValuePermille(backup: Backup, wide: Boolean): BigInteger {
        val value = backupValue(backup, wide)
        return value.numerator * big(1_000) / value.denominator
    }

    private fun backupValue(backup: Backup, wide: Boolean): BackupValue {
        backupValues.get()?.takeIf { it.source === backup && it.wide == wide }?.let { return it }
        val v = backup.lv(BackupItem.Value)
        val legacy = Math.pow(1.0 + lifetimeFilePercent / 100.0 * backup.lifetime, lifetimeExponentPermille / 1000.0) * 1e6
        val passive = if (!wide || (backup.lifetimeWide == null && legacy < Long.MAX_VALUE.toDouble())) {
            big(Math.round(legacy))
        } else {
            val base = big(100) + big(lifetimeFilePercent.toLong()) * backup.lifetimeExact
            wideFromLog(6.0 + (log10(base) - 2.0) * lifetimeExponentPermille / 1_000.0)
        }
        val sync = backup.cloud.lv(CloudItem.SyncValue)
        val ai = backup.cloud.lv(CloudItem.AiBoost)
        val numerator = big(5).pow(v) * passive * big(2).pow(sync) * big(3).pow(ai)
        val denominator = big(4).pow(v) * big(1_000_000)
        if (progressionV3 && backup.cloud.syncs > 0) {
            val log = log10(numerator) - log10(denominator)
            if (log > shopPowerThreshold(backup.cloud.syncs)) return BackupValue(backup, wide,
                wideFromLog(6.0 + shopPowerLog(log, backup.cloud.syncs)), big(1_000_000)).also(backupValues::set)
        }
        return BackupValue(backup, wide, numerator, denominator).also(backupValues::set)
    }

    private val affinity = java.util.concurrent.ConcurrentHashMap<AppDef, BigInteger>()
    private fun appAffinity(app: AppDef): BigInteger = affinity.computeIfAbsent(app) {
        val unit = log10(openingRankPrice(Catalog.app("alarm"), 1))
        wideFromLog(6.0 + (log10(openingRankPrice(app, 1)) - unit) * v3AppSlopePermille / 1_000.0)
    }

    fun earlyAppStep(app: AppDef): Int = 5 + app.order % 3
    private fun earlyAppStepPermille(app: AppDef): Int = 1_030 + 6 * ((app.tier + app.order) % 4)
    fun earlyAppSynergy(app: AppDef, rank: Int): Int =
        if (progressionV3 && v3AppCurve && (decadeJump == 0 || appDecadeTailOnly) && rank >= earlyAppStep(app))
            2 + ((app.tier + app.order) % 4) else 0

    private val decadeJump get() = if (starMode == StarMode.PathTen) 650 else appDecadeJumpPermille

    private fun decadeActive(rank: Int): Boolean =
        decadeJump > 0 && (!appDecadeTailOnly || rank >= Progression.APP_CONTINUATION)

    private val localAppSteps = listOf(20, 30, 40)

    private fun localRankUnits(rank: Int): Long {
        val step = localAppSteps.firstOrNull { rank in (it - 3)..(it + 3) } ?: return rank * 1_000L
        val shift = if (rank < step) step - 4 - rank else step + 4 - rank
        return rank * 1_000L + shift * appLocalStepPermille.toLong()
    }

    private val decadeAnchors by lazy { listOf(1) + levelMilestones.map { (it + 9) / 10 * 10 }.distinct() }
    private val decadeFactors = java.util.concurrent.ConcurrentHashMap<Triple<Int, Int, Int>, Pair<BigInteger, BigInteger>>()

    private fun decadeFactor(app: AppDef, rank: Int, backup: Backup): Pair<BigInteger, BigInteger> {
        val boost = backup.lv(BackupItem.Milestone)
        val tailPercent = Progression.appStepPercent(app)
        return decadeFactors.computeIfAbsent(Triple(rank, boost, tailPercent)) {
            val anchor = decadeAnchors.last()
            val steps = decadeAnchors.count { it <= rank } - 1
            val tailSteps = (rank - anchor).coerceAtLeast(0) / Progression.APP_REPEAT
            val start = if (rank < anchor) decadeAnchors[steps] else anchor + tailSteps * Progression.APP_REPEAT
            val end = if (rank < anchor) decadeAnchors[steps + 1] else start.toLong() + Progression.APP_REPEAT
            val lastDecade = maxOf(start, rank / 10 * 10)
            val smoothShare = 1.0 - decadeJump / 1_000.0
            val fraction = (lastDecade - start + (rank - lastDecade) * smoothShare) / (end.toDouble() - start)
            val step = if (rank < anchor) (20.0 + boost) / 10.0 else tailPercent / 100.0
            val partial = big(Math.round(Math.pow(step, fraction) * 1_000_000))
            big(20 + boost.toLong()).pow(steps) * big(tailPercent.toLong()).pow(tailSteps) * partial to
                TEN.pow(steps) * big(100).pow(tailSteps) * big(1_000_000)
        }
    }

    internal fun extraSteps(rank: Int) = when {
        deepSteps && starMode.path && rank > 100 -> 8 + (rank - 100) / 50 + (rank - 100) / 100
        starMode.path -> (rank / 10 - 2).coerceIn(0, 8)
        starMode == StarMode.RankSets -> (rank / 10).coerceIn(0, 8)
        else -> 0
    }

    fun appMilestonePermille(app: AppDef, milestone: Int, backup: Backup): Int {
        val base = nativeMilestonePermille(app,milestone,backup)
        return (base.toLong() * (2 + extraSteps(milestone)) / (2 + extraSteps(milestone - 1))).toInt()
    }

    private fun nativeMilestonePermille(app: AppDef, milestone: Int, backup: Backup): Int = when {
        appLocalStepPermille > 0 && milestone in localAppSteps ->
            (localRankUnits(milestone) * 1_000 / localRankUnits(milestone - 1)).toInt()
        decadeActive(milestone - 1) && milestone > 1 -> {
            val (oldNum, oldDen) = decadeFactor(app, milestone - 1, backup)
            val (num, den) = decadeFactor(app, milestone, backup)
            (num * oldDen * big(1_000) / (den * oldNum)).toInt()
        }
        progressionV3 && v3AppCurve && milestone == earlyAppStep(app) -> earlyAppStepPermille(app)
        milestone <= Progression.APP_CONTINUATION && milestone !in levelMilestones -> 1000
        milestone <= Progression.APP_CONTINUATION -> 2_000 + 100 * backup.lv(BackupItem.Milestone)
        else -> 10 * Progression.appStepPercent(app)
    }

    /** One notification before deck multipliers, from its app rank and permanent upgrades. */
    fun baseValue(app: AppDef, level: Int, backup: Backup, taper: Boolean = true): Pair<BigInteger, BigInteger> {
        val v3 = progressionV3 && level >= Progression.APP_CONTINUATION
        val m = levelMilestones.count { level >= it }
        val extraMilestones = if (v3) (level - Progression.APP_CONTINUATION) / Progression.APP_REPEAT else 0
        val k = backup.lv(BackupItem.Milestone).toLong()
        val value = backupValue(backup, taper)
        val rank = big(level.toLong())
        // Match both value and slope at rank 500. Six decimal places keep each next rank valuable.
        val flat = !taper || level <= 500
        val local = appLocalStepPermille > 0 && level in 17..43
        val rankScale = if (local) big(1_000) else if (flat) ONE else big(1_000_000)
        val valueRank = if (local) big(localRankUnits(level)) else if (flat) rank else
            floorSqrt(rank * big(2_000) * rankScale.pow(2)) - big(500) * rankScale
        val useAffinity = progressionV3 && v3AppCurve
        val base = if (useAffinity) appAffinity(app) else big(tierBase).pow(app.tier - 1)
        if (decadeActive(level)) {
            val (num, den) = decadeFactor(app, level, backup)
            val early = useAffinity && appDecadeTailOnly
            val earlyNum = if (early) big(earlyAppStepPermille(app).toLong()) else ONE
            val affinityDen = if (early) big(1_000_000_000) else if (useAffinity) big(1_000_000) else ONE
            return base * valueRank * value.numerator * num * earlyNum to value.denominator * rankScale * affinityDen * den
        }
        val activeStep = useAffinity && level >= earlyAppStep(app)
        val num = base * valueRank * big(20 + k).pow(m) * value.numerator *
            big(if (activeStep) earlyAppStepPermille(app).toLong() else 1)
        val scale = if (activeStep) 1_000_000_000L else if (useAffinity) 1_000_000L else 1L
        return num * big(Progression.appStepPercent(app).toLong()).pow(extraMilestones) to
            TEN.pow(m) * value.denominator * rankScale * big(100).pow(extraMilestones) * big(scale)
    }

    /**
     * App price: the tier ladder, but never below [appPriceLevelPermille]‰ of the P its unlock level needs.
     * Unlocks are permanent (Engine.unlocked), so in a later run the price — not the level — sets the order:
     * high tiers stay out of reach at the start of a run and are bought one after another.
     */
    private val purchasePrices = java.util.concurrent.ConcurrentHashMap<AppDef, BigInteger>()
    fun appUnlockLevel(app: AppDef): Int = appUnlockOverrides[app.id] ?: app.unlockLevel

    fun appPrice(app: AppDef): BigInteger = purchasePrices.computeIfAbsent(app) {
        val ladder = big(appPriceBase) * big(appPriceTierRatio).pow(app.tier - 1) * big(appPriceOrderPermille[app.order].toLong()) / big(1_000)
        val base = ladder.max(levelP(appUnlockLevel(app)) * big(appPriceLevelPermille.toLong()) / big(1_000))
        val scale = appPurchaseScalePermille[app.id] ?: 1_000
        base * big(scale.toLong()) / big(1_000)
    }

    fun upgradeGrowth(app: AppDef): Int = upgradeGrowthPermille + upgradeGrowthPerTierPermille * (app.tier - 1)

    private data class RankQuote(val level: Int, val numerator: BigInteger, val denominator: BigInteger, val price: BigInteger)
    private val nextQuotes = ThreadLocal.withInitial { mutableMapOf<AppDef, RankQuote>() }
    fun nextAppMilestone(rank: Int, app: AppDef? = null): Int? {
        if (decadeActive(rank)) return Progression.next(rank, emptyList(), 10)
        if (progressionV3 && v3AppCurve && app != null && rank < earlyAppStep(app)) return earlyAppStep(app)
        val shipped = Progression.next(rank, levelMilestones, if (progressionV3) Progression.APP_REPEAT else 0)
        val local = if (appLocalStepPermille > 0) localAppSteps.firstOrNull { it > rank } else null
        val extra = when {
            starMode.path && rank < 100 -> maxOf(30, (rank / 10 + 1) * 10)
            starMode == StarMode.RankSets && rank < 80 -> (rank / 10 + 1) * 10
            else -> null
        }
        return listOfNotNull(local, shipped, extra).minOrNull()
    }

    fun upgradePrice(app: AppDef, level: Int): BigInteger =
        if (progressionV3 && level in Progression.APP_CONTINUATION until Int.MAX_VALUE)
            tailUpgradeCost(app, level, 1, 1_000) else openingRankPrice(app, level)

    internal fun tailUpgradeCost(app: AppDef, rank: Int, count: Int, discountPermille: Int): BigInteger {
        val anchor = openingRankPrice(app, Progression.APP_CONTINUATION)
        val offset = rank - Progression.APP_CONTINUATION
        val ratio = upgradeGrowth(app)
        return Progression.cumulativePrice(anchor, ratio, offset + count, discountPermille) -
            Progression.cumulativePrice(anchor, ratio, offset, discountPermille)
    }
    private fun openingRankPrice(app: AppDef, level: Int): BigInteger {
        val quotes = nextQuotes.get()
        val last = quotes[app]
        if (last != null && last.level == level) return last.price
        val growth = big(upgradeGrowth(app).toLong())
        val thousand = big(1_000)
        val divisor = growth.gcd(thousand)
        val numeratorStep = growth / divisor
        val denominatorStep = thousand / divisor
        val numerator: BigInteger
        val denominator: BigInteger
        if (last != null && level == last.level + 1) {
            numerator = last.numerator * numeratorStep
            denominator = last.denominator * denominatorStep
        } else {
            val base = appPrice(app) * big(upgradeSharePermille.toLong()) / thousand
            numerator = base * numeratorStep.pow(level - 1)
            denominator = denominatorStep.pow(level - 1)
        }
        val price = (numerator / denominator).max(ONE)
        quotes[app] = RankQuote(level, numerator, denominator, price)
        return price
    }


    fun assistPrice(a: Assist, owned: Int): BigInteger = big(a.base) * big(a.growth).pow(owned)

    fun proPrice(appId: String): BigInteger = (levelP(Catalog.proLevel.getValue(appId)) * big(proPricePermille.toLong()) / big(1_000)).max(ONE)

    fun cardPrice(card: EventCard): BigInteger =
        if (card.price > 0) big(card.price) else (levelP(card.unlockLevel) * big(cardPricePermille.toLong()) / big(1_000)).max(ONE)

    fun backupPrice(item: BackupItem, owned: Int): Long =
        Math.ceil(item.base * Math.pow(item.growthPermille / 1000.0, owned.toDouble())).toLong()

    /** Shipped curve evaluated in log space so the permanent currencies cannot overflow. */
    private fun backupLog(bestRunP: BigInteger, firstCycle: Boolean): Double {
        val lx = log10(bestRunP) - log10(levelP(resetLevel))
        if (lx < 0) return Double.NEGATIVE_INFINITY
        val e = (if (firstCycle) backupExponentPermille else postSyncBackupExponentPermille) / 1000.0
        val logB = if (lx <= backupSoftcapDigits) e * lx else e * backupSoftcapDigits + e / 2 * (lx - backupSoftcapDigits)
        val wall = if (firstCycle) firstCycleFileWallPermille else 0
        val extra = if (wall == 0) 0.0 else {
            val start = log10(levelP(firstCycleFileWallFrom))
            val end = log10(levelP(syncLevel))
            (log10(bestRunP) - start).coerceIn(0.0, end - start) * wall / 1_000.0
        }
        return logB + extra
    }

    // Anchor both curves at the campaign's last app. This keeps the launch cadence while
    // making the marginal reward beyond the campaign independent of the v2 exponent.
    private fun softcapLog(log: Double, threshold: Int): Double =
        if (log <= threshold) log else threshold + (log - threshold) * v3SoftcapGammaPermille / 1_000.0

    private fun v3BackupLog(p: BigInteger, firstCycle: Boolean): Double {
        val anchor = levelP(124)
        if (!progressionV3 || p <= anchor) return backupLog(p, firstCycle)
        val above = log10(p) - log10(anchor)
        return backupLog(anchor, firstCycle) + v3BackupAlphaPermille / 1_000.0 * softcapLog(above, v3BackupSoftcapDigits)
    }

    private fun backupCurve(log: Double): BigInteger {
        val old = backupBase * Math.pow(10.0, log)
        return if (old < FILE_LIMIT) big(old.toLong()) else wideFromLog(Math.log10(backupBase.toDouble()) + log)
    }

    fun backupTotalExact(bestRunP: BigInteger, firstCycle: Boolean = false): BigInteger =
        backupCurve(v3BackupLog(bestRunP, firstCycle))

    fun backupTotal(bestRunP: BigInteger, firstCycle: Boolean = false): Long =
        minOf(FILE_LIMIT, (backupBase * Math.pow(10.0, v3BackupLog(bestRunP, firstCycle))).toLong())

    /** Cloud multiplier on backup files. Historical path keeps its existing rounding. */
    fun fileMultiplier(cloud: Cloud): Double =
        if (progressionV3) Math.pow(10.0, shopPowerLog(cloudFilePowerLog(cloud), cloud.syncs)) else
            Math.pow(1.5, cloud.lv(CloudItem.Compression).toDouble()) * Math.sqrt(1.0 + cloudFilePercent / 100.0 * cloud.lifetime)

    internal fun fileMultiplierPermille(cloud: Cloud): BigInteger {
        val scale = fileMultiplier(cloud)
        return if (scale.isFinite()) BigDecimal.valueOf(scale).movePointRight(3).setScale(0, RoundingMode.HALF_UP).toBigInteger()
        else wideFromLog(3.0 + if (progressionV3) shopPowerLog(cloudFilePowerLog(cloud), cloud.syncs) else cloudFilePowerLog(cloud))
    }

    private fun cloudFilePowerLog(cloud: Cloud): Double {
        val gbFactor = big(100) + big(cloudFilePercent.toLong()) * cloud.lifetimeExact
        return cloud.lv(CloudItem.Compression) * Math.log10(1.5) + (log10(gbFactor) - 2.0) / 2.0
    }

    private fun shopPowerThreshold(syncs: Int): Double =
        v3ShopPowerSoftcapDigits + Math.log10(syncs.toDouble() + 1) * v3ShopPowerSyncRampPermille / 1_000.0

    private fun shopPowerLog(digits: Double, syncs: Int): Double {
        val threshold = shopPowerThreshold(syncs)
        return if (digits <= threshold) digits else threshold + (digits - threshold) * v3ShopPowerTailPermille / 1_000.0
    }

    fun repeatGbCeiling(syncs: Int): BigInteger = big(v3RepeatGbBase) * big(syncs.toLong() + 1).pow(2)

    fun backupFilesExact(runEarned: BigInteger, level: Int, backup: Backup): BigInteger {
        if (level < resetLevel) return BigInteger.ZERO
        val log = v3BackupLog(runEarned.max(backup.bestRunP), backup.cloud.syncs == 0)
        val raw = backupCurve(log)
        val cloud = backup.cloud
        val legacy = raw.toDouble() * fileMultiplier(cloud)
        val total = if (legacy < FILE_LIMIT && cloud.lifetimeWide == null) big(legacy.toLong()) else {
            if (raw.signum() == 0) BigInteger.ZERO else {
                if (progressionV3) wideFromLog(log10(raw) + shopPowerLog(cloudFilePowerLog(cloud), cloud.syncs))
                else {
                    val gbFactor = big(100) + big(cloudFilePercent.toLong()) * cloud.lifetimeExact
                    wideFromLog(log10(raw) + cloud.lv(CloudItem.Compression) * Math.log10(1.5) +
                        (log10(gbFactor) - 2.0) / 2.0)
                }
            }
        }
        return (total - backup.lifetimeExact).max(BigInteger.ZERO)
    }

    fun backupFiles(runEarned: BigInteger, level: Int, backup: Backup): Long {
        if (level < resetLevel) return 0
        val total = minOf(FILE_LIMIT, (backupTotal(runEarned.max(backup.bestRunP), backup.cloud.syncs == 0) *
            fileMultiplier(backup.cloud)).toLong())
        return (total - backup.lifetime).coerceAtLeast(0L)
    }

    /** Total GB ever earnable from a cycle that earned [cycleFiles] backup files. */
    fun cloudTotalExact(cycleFiles: BigInteger): BigInteger {
        val anchor = backupTotalExact(levelP(cloudAnchorLevel))
        if (cycleFiles < anchor || anchor.signum() == 0) return BigInteger.ZERO
        val exponent = cloudExponentPermille / 1000.0
        val v3Anchor = if (progressionV3) backupTotalExact(levelP(124)) else cycleFiles
        val old = cloudBase * Math.pow(cycleFiles.toDouble() / anchor.toDouble(), exponent)
        if (cycleFiles <= v3Anchor && old < FILE_LIMIT) return big(old.toLong())
        val start = cycleFiles.min(v3Anchor)
        val growth = if (cycleFiles > start) softcapLog(log10(cycleFiles) - log10(start), v3GbSoftcapDigits) *
            v3GbAlphaPermille / 1_000.0 else 0.0
        return wideFromLog(Math.log10(cloudBase.toDouble()) + (log10(start) - log10(anchor)) * exponent + growth)
    }

    fun cloudTotal(cycleFiles: Long): Long {
        if (progressionV3) return cloudTotalExact(big(cycleFiles)).legacyPrestige()
        val anchor = backupTotal(levelP(cloudAnchorLevel))
        if (cycleFiles < anchor || anchor <= 0) return 0
        return Math.floor(cloudBase * Math.pow(cycleFiles.toDouble() / anchor, cloudExponentPermille / 1_000.0)).toLong()
    }

    fun cloudPrice(item: CloudItem, owned: Int): Long =
        Math.ceil(item.base * Math.pow(item.growthPermille / 1000.0, owned.toDouble())).toLong()

    fun prestigePriceExact(base: Long, growth: Int, rank: Int): BigInteger {
        val normal = Math.ceil(base * Math.pow(growth / 1000.0, rank.toDouble()))
        if (normal < FILE_LIMIT) return big(normal.toLong())
        val g = big(growth.toLong())
        val divisor = g.gcd(big(1_000))
        val denominator = (big(1_000) / divisor).pow(rank)
        return (big(base) * (g / divisor).pow(rank) + denominator - ONE) / denominator
    }

    /** Opening the repeat shop preserves the previous price through the join, including rounding. */
    fun continuedPrestigePrice(base: Long, growth: Int, rank: Int, pivot: Int): BigInteger =
        Progression.repeatPrice(base, rank, growth, pivot, growth).max(prestigePriceExact(base, growth, rank))

    // The launch's nominal direct-P supply is the neutral point. Above it, a rule-source
    // increase remains positive but arrives logarithmically before it can recycle through prestige.
    // App, deck and offer bonuses are separate multipliers and keep their advertised rules.
    val manualSourceAfterValve: Int by lazy {
        val nominal = 7_000
        if (!progressionV3 || v3ManualOverflowPermille == 0 || manualIncomePermille <= nominal) manualIncomePermille
        else nominal + Math.round(nominal * (v3ManualOverflowPermille / 1_000.0) *
            Math.log(manualIncomePermille / nominal.toDouble())).toInt()
    }

    private fun wideFromLog(log: Double): BigInteger {
        if (log < 0.0) return BigInteger.ZERO
        val exponent = Math.floor(log).toInt()
        return BigDecimal.valueOf(Math.pow(10.0, log - exponent)).scaleByPowerOfTen(exponent).toBigInteger()
    }

    companion object {
        /** Legacy API projection and transition to wide arithmetic. */
        const val FILE_LIMIT: Long = 100_000_000_000_000_000L
        internal const val EXTRA_EVENT_SLOT_LEVEL = 6

        /** Main game's verified growth rules. Bare RuleSet() retains the v2 comparison. */
        fun live() = RuleSet(progressionV3 = true, spamDirectPermille = 250, v3ShopPowerSyncRampPermille = 6_000,
            v3GrowthUnlockLevel = 94, v3FinalTierCurvePermille = 750,
            v3AppCurve = true, v3ManualOverflowPermille = 3,
            v3GameApps = true, v3StartFundsLevelCap = 16, openingRewardStepMs = 50_000,
            v3WallExtensionMinutes = 96, lateGrowthPermille = 800,
            appUnlockOverrides = mapOf("gallery" to 13, "contacts" to 20, "settings" to 22, "food" to 22),
            appPurchaseScalePermille = mapOf("food" to 230, "ai" to 125))

        /** Main board for the Android host and the desktop server. Keep old studies reproducible. */
        fun play() = live().copy(baseRows = 9, maxRows = 10, choiceBoard = true, rhythm = true, planPermille = 750, boardIncomePermille = 455, previewCount = 10)

        /** Single integration point for host, JVM server and economy runs. */
        fun growthV1() = play().copy(starMode = StarMode.PathTen, starGaugeOverflow = true,
            growthEdition = 1, setPlay = true, phoneGuard = true, relay = StarEvolution.relay, counterBp = 100, deepSteps = true, starChainChargeBp = 12, mutationTrialPilot = true, prestigeExchangePilot = true, deckUpgradePilot = true,
            megaBurstBonusPilot = true, lateChainGoalMoves = 50, lateChainGoalSyncs = 7,
            // First day (docs/balance/first-day.md): Lv 13 by swipe 45 and the first factory reset by swipe 128 for every style of play.
            deckCatchUp = true, firstRunMinSlots = 3, firstRunEarlyPro = true, firstRunStartPermille = 1_600, firstRunLatePermille = 6_000, replayShapePermille = 300,
            firstRunPace = listOf(20, 26, 32, 42, 55, 70, 85, 100, 114, 128),
            v3FirstSyncMinDays = 12,   // the cloud opens in the second week, when the backup shop is bought out
            deckSizePermille = listOf(1_000, 1_000, 1_000, 690, 610, 540, 470, 450, 420, 400), deckSlotPermille = 150, deckFourthPermille = 250, adviceChangePermille = 250)

        fun log10(n: BigInteger): Double {
            val str = n.toString()
            val head = str.take(15).toDouble()
            return Math.log10(head) + (str.length - minOf(15, str.length))
        }

        fun cubeRoot(n: BigInteger): BigInteger {
            if (n.signum() <= 0) return BigInteger.ZERO
            var lo = BigInteger.ZERO
            var hi = ONE.shiftLeft(n.bitLength() / 3 + 1)
            while (lo < hi) {
                val mid = (lo + hi + ONE).shiftRight(1)
                if (mid.pow(3) <= n) lo = mid else hi = mid - ONE
            }
            return lo
        }
    }
}
