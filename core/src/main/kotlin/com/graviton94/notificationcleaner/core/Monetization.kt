@file:kotlinx.serialization.UseSerializers(BigIntegerSerializer::class)

package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.security.MessageDigest
import java.util.Base64

/**
 * Monetization layer (docs/bible/17-monetization.md). Four currencies:
 * P (run gold) · 데이터 (paid, permanent; `credits` in code) · 백업파일/GB (prestige) · 배터리 (energy).
 * Everything here is permanent and lives in [Account], which survives resets and syncs.
 */

/** Rewarded ad placements and their daily caps. A month pass gives the same rewards without the ad. */
enum class AdSlot(val label: String, val daily: Int) {
    BestDouble("최고 기록 ×2", 2),
    OfflineDouble("복귀 보상 +70%", 1),
    Boost("수입 부스트 ×2", 2),
    Warp("시간 도약", 1),
    Overclock("오버클럭 1시간", 2),
    Battery("보조배터리", 2),
    CreditBox("데이터 상자", 1),
    FreeUpgrade("무료 강화", 1),
}

/** What 데이터 (credits) buys besides premium stars. */
enum class CreditItem(val label: String, val price: Long, val daily: Int) {
    Boost("수입 부스트 ×2", 40, 6),
    Warp("시간 도약", 80, 12),
    Battery("보조배터리", 10, 2),
    BackupBoost("백업 부스트 (다음 초기화 파일 ×2)", 150, 1),
    Overclock("오버클럭 1시간", 40, 24),
}

/** Speed subscriptions, each including the month pass. */
enum class SpeedPass(val label: String, val won: Int, val speedPermille: Int, val dailyData: Long, val prestigePermille: Int, val productId: String) {
    Turbo("터보 패스", 33_000, 3_500, 0, 1_750, "pass_turbo"),
    Ultra("울트라 패스", 99_000, 8_000, 200, 4_000, "pass_ultra"),
}

/** One day of the 30-day attendance board: data, free uses of credit items, premium star vouchers, a title. */
data class AttendReward(val data: Long, val tickets: Map<CreditItem, Int> = emptyMap(), val starVouchers: Int = 0, val title: String? = null)

data class DataPack(val id: String, val data: Long, val won: Int)

const val PASS_DAYS = 30
/** 출석: how often a missed day is let go. */
const val GRACE_EVERY = 7
const val FIRST_TOP_UP_MULTIPLIER = 2

data class PassValue(
    val wonPrice: Int,
    val dataNow: Long,
    val dataDaily: Long,
    val overclockMinutesDaily: Int,
    val speedPermille: Int,
    val prestigePermille: Int,
) {
    val dataTotal get() = dataNow + dataDaily * PASS_DAYS
    val dataEquivalent get() = dataTotal + (overclockMinutesDaily.toLong() * PASS_DAYS * CreditItem.Overclock.price / 60)
}

data class CommerceOffers(
    val packs: List<DataPack> = listOf(
        DataPack("data_100", 100, 2_200), DataPack("data_540", 540, 5_900), DataPack("data_1200", 1_200, 12_000),
        DataPack("data_3700", 3_700, 33_000), DataPack("data_8600", 8_600, 69_000), DataPack("data_16800", 16_800, 119_000),
    ),
    val starterWon: Int = 2_500,
    val starterData: Long = 500,
    val starterMs: Long = 48 * 3_600_000L,
    val starterTickets: Map<CreditItem, Int> = mapOf(CreditItem.Boost to 3, CreditItem.Overclock to 3),
    val rookieWon: Int = 3_300,
    val rookieNow: Long = 300,
    val rookieDaily: Long = 50,
    val rookieDays: Int = 7,
    val passWon: Int = 5_500,
    val starterProductId: String = "starter_pack",
    val rookieProductId: String = "rookie_pass",
    val monthlyProductId: String = "pass_monthly",
) {
    val baseWonPerData: Double get() = packs.first().won.toDouble() / packs.first().data

    /** One decimal on the same list-price basis used for first-purchase offers. */
    fun valueX(dataEquivalent: Long, won: Int): Double {
        val reference = packs.first()
        return BigDecimal.valueOf(dataEquivalent).multiply(BigDecimal.valueOf(reference.won.toLong()))
            .divide(BigDecimal.valueOf(won.toLong()).multiply(BigDecimal.valueOf(reference.data)), 1, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun passValue(rules: RuleSet, speed: SpeedPass? = null) = PassValue(
        wonPrice = speed?.won ?: passWon,
        dataNow = rules.passInstantCredits,
        dataDaily = rules.passDailyCredits + (speed?.dailyData ?: 0),
        overclockMinutesDaily = rules.passOverclockMinutes,
        speedPermille = speed?.speedPermille ?: 0,
        prestigePermille = speed?.prestigePermille ?: 0,
    )

    fun dataReceived(pack: DataPack, first: Boolean): Long =
        if (first) pack.data * FIRST_TOP_UP_MULTIPLIER else pack.data

    fun voucherValue(rules: RuleSet): Long = Catalog.apps.first { it.tier == 5 }.let {
        if (rules.starMode.path) rules.premiumCost(it, 1) / GrowthPath.units(it.tier, 1)
        else rules.premiumCost(it, 1) + rules.premiumCost(it, 2)
    }

    /** One tier-five first upgrade, or the same units split between cheaper apps. */
    fun introUnits(rules: RuleSet): Int = if (rules.growthEdition == 1) GrowthPath.units(5,1) else 1

    fun starterValue(rules: RuleSet): Long =
        starterData + introUnits(rules) * voucherValue(rules) + starterTickets.entries.sumOf { (item, quantity) -> item.price * quantity }

    fun rookieValue(rules: RuleSet): Long = rookieNow + rookieDaily * rookieDays + introUnits(rules) * voucherValue(rules)
}

/** The last return that was paid. In the save with its payout, so a restart neither pays it again nor loses the ad offer. */
@Serializable
data class SettledReturn(
    /** The host's departure clock, 0 = unknown. */
    val departedAt: Long = 0,
    val at: Long = 0,
    /** What one ad may still add to; 0 once used or closed by a reset. */
    val paid: BigInteger = BigInteger.ZERO,
)

@Serializable
data class Account(
    val miruBond: MiruBond = MiruBond(),
    val credits: Long = 0,
    /** App id → premium stars (0..5). */
    val premium: Map<String, Int> = emptyMap(),
    val attendDay: Long = -1,
    /** Day of the 30-day board reached by the current unbroken streak (0 = not started). One missed day in seven is forgiven, else it restarts at 1. */
    val streak: Int = 0,
    /** The last day a missed day was forgiven. */
    val graceDay: Long = -1,
    /** Free uses of credit items (from attendance), spent like a purchase without data. */
    val tickets: Map<CreditItem, Int> = emptyMap(),
    /** Unspent account-wide voucher units. */
    val starVouchers: Int = 0,
    val titles: Set<String> = emptySet(),
    /** Lifetime counters for achievements (Meta.kt), keyed by [Stat] name. */
    val stats: Map<String, Long> = emptyMap(),
    /** Today's mission progress (Meta.kt), reset when [missionProgressDay] changes. */
    val missionProgress: Map<String, Long> = emptyMap(),
    val missionProgressDay: Long = -1,
    val growthEpochDay: Long = -1,
    val achievementRanks: Map<String, Int> = emptyMap(),
    val achievementCounts: Map<String, Long> = emptyMap(),
    val achievementWideCounts: Map<String, @Serializable(with = BigIntegerSerializer::class) BigInteger> = emptyMap(),
    val dailyGoals: GoalPeriod? = null,
    val weeklyGoals: GoalPeriod? = null,
    /** Exchange currency from collection, challenges, achievements and weekly rankings. */
    val pieces: Int = 0,
    val collectedApps: Set<String> = emptySet(),
    val claimedBook: Set<Int> = emptySet(),
    /** 일일 도전: day of the last key use, keys used that day, best points of a day. */
    val challengeDay: Long = -1,
    val challengeKeys: Int = 0,
    val rankedBestDay: Long = -1,
    val rankedBestPoints: Int = 0,
    /** 주간전 기록 순위: week and most points won by swiping in one ranked run of it. */
    val contestGainedWeek: Long = -1,
    val contestGained: Int = 0,
    /** 참여 보상 (RunPay.kt): its day, thousandths paid and runs counted by kind of run. */
    val runPayDay: Long = -1,
    val runPaid: Map<String, Int> = emptyMap(),
    val runCount: Map<String, Int> = emptyMap(),
    val growthReserve: BigInteger = BigInteger.ZERO,
    val growthReserveDay: Long = -1,
    /** Granted purchase ids. Older saves also stored debug ad ids here. */
    val processedClaims: List<String> = emptyList(),
    /** What each one-time purchase was, by its receipt, so it can move to the save the player keeps (Receipts.kt). */
    val receipts: Map<String, Receipt> = emptyMap(),
    /** UTC claim day → compact rewarded ad ids, kept for seven calendar days. */
    val processedAdClaims: Map<Long, List<String>> = emptyMap(),
    val missionDay: Long = -1,
    val openingFirstSwipeAt: Long = -1,
    val openingRewardsClaimed: Int = 0,
    val adDay: Long = -1,
    val adUses: Map<AdSlot, Int> = emptyMap(),
    val itemSerial: Long = 0,
    val shopDay: Long = -1,
    val shopUses: Map<CreditItem, Int> = emptyMap(),
    /** 수입 부스트: all income ×2 until this time. */
    val boostUntil: Long = 0,
    /** 오버클럭: the game runs faster until this time. */
    val overclockUntil: Long = 0,
    /** 속도 구독 (터보 ×3 / 울트라 ×6): permanent game speed until [speedPassUntil]. */
    val speedPass: SpeedPass? = null,
    val speedPassUntil: Long = 0,
    /** 월간 패스: ad-free rewards and daily credits until this time. */
    val passUntil: Long = 0,
    /** Play renews the pass by itself at [passUntil]. */
    val passRenews: Boolean = false,
    /** Set on Play entitlement reconciliation. Local debug transactions and simulator passes stay separate. */
    val playPassManaged: Boolean = false,
    /** Unspent Play-pass overclock is attributed at the tail of the shared overclock timer. */
    val playPassOverclockMs: Long = 0,
    val passDay: Long = -1,
    /** Exact Data granted on passDay, absent in saves written before receipt display. */
    val passDailyPaidData: Long? = null,
    /** 백업 부스트 bought for the next factory reset. */
    val backupBoost: Boolean = false,
    val creditsFree: Long = 0,
    val creditsBought: Long = 0,
    val creditsSpent: Long = 0,
    /** First day the game ran: the 초심자 패스 is sold for 7 days from here. */
    val installDay: Long = -1,
    /** Install time in ms: the starter pack's 48-hour countdown runs from here. */
    val installAt: Long = -1,
    /** 초심자 패스: purchase day (-1 = not bought) and the last day its daily data was taken. */
    val rookieDay: Long = -1,
    val rookieClaimDay: Long = -1,
    /** Store products already bought once (first purchase pays double). */
    val firstBuys: Set<String> = emptySet(),
    val ownedCosmetics: Set<String> = emptySet(),
    val equippedCosmetics: Map<String, String> = emptyMap(),
    /** A fingerprint of the authenticated save owner. Never store the external account identifier. */
    val weeklyOwnerKey: String? = null,
    val miruSceneHistory: MiruSceneHistory? = null,
    /** First main-board swipe that left the battery empty. */
    val firstBatteryDepletedAtMs: Long? = null,
    val mutationTrial: MutationTrialProgress? = null,
    val rankRecords: Map<String, Int> = emptyMap(),
    val deferOpeningUnits: Boolean = false,
    val recoveryPaidCycle: Int? = null,
    val notificationSwapUnlocked: Boolean = false,
    val notificationSwapChargeCycle: Int? = null,
    val spamShieldUntil: Long = 0L,
    val spamShieldCycle: Int? = null,
    val prestigeExchange: PrestigeExchangeInventory? = null,
    val skill: SkillRecord = SkillRecord(),
    /** Main-board bursts by app (AppMedals.kt). */
    val appBursts: Map<String, Long> = emptyMap(),
    /** Strongest growth this player ever had ([RankedBuild] save), so a reset never costs a place in the rankings. */
    val rankBuild: String = "",
    val settledReturn: SettledReturn? = null,
    val profile: PlayerProfile = PlayerProfile(),
    val dungeon: DungeonBook? = null,
) {
    fun stars(appId: String) = premium[appId] ?: 0
}

val GameState.account: Account get() = backup.cloud.account
fun GameState.withAccount(f: (Account) -> Account): GameState = copy(backup = backup.copy(cloud = backup.cloud.copy(account = f(backup.cloud.account))))

internal const val DAY_MS = 86_400_000L
private const val AD_CLAIM_DAYS = 7
private val AD_CLAIM_LIMIT = AD_CLAIM_DAYS * AdSlot.entries.sumOf { it.daily }
private val rewardIdEncoding = Base64.getUrlEncoder().withoutPadding()

internal fun rewardKey(id: String): String = rewardIdEncoding.encodeToString(
    MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8)).copyOf(16)
)

private fun Map<Long, List<String>>.retainRecentAds(today: Long): Map<Long, List<String>> {
    var remaining = AD_CLAIM_LIMIT
    return entries.sortedByDescending { it.key }.filter { it.key > today - AD_CLAIM_DAYS }.mapNotNull { (day, ids) ->
        if (remaining == 0) return@mapNotNull null
        val recent = ids.takeLast(remaining)
        remaining -= recent.size
        day to recent
    }.toMap()
}

/** Migrate timestamp-less debug ad ids once. Preserve all ambiguous ids as purchase receipts. */
internal fun GameState.migrateRewardClaims(now: Long): GameState {
    val (legacyAds, purchases) = account.processedClaims.partition { it.startsWith("fakead-") }
    if (legacyAds.isEmpty()) return this
    val day = dayOf(now)
    val carried = legacyAds.takeLast(AD_CLAIM_LIMIT).map(::rewardKey)
    return withAccount { a ->
        val ads = a.processedAdClaims + (day to (carried + a.processedAdClaims[day].orEmpty()).distinct())
        a.copy(processedClaims = purchases, processedAdClaims = ads.retainRecentAds(day))
    }
}

internal fun GameState.expireRewardClaims(now: Long): GameState {
    val day = dayOf(now)
    val claims = account.processedAdClaims
    if (claims.keys.none { it <= day - AD_CLAIM_DAYS }) return this
    return withAccount { it.copy(processedAdClaims = claims.retainRecentAds(day)) }
}
fun dayOf(now: Long) = Math.floorDiv(now, DAY_MS)

/** Premium star value multiplier in ‰. */
fun RuleSet.premiumPermille(stars: Int): Long {
    if (starMode != StarMode.Off) return 1_000L
    var m = 1_000L
    repeat(stars) { m = m * premiumStepPermille / 1_000 }
    return m
}

/**
 * Credits for one premium star. A full ★0→★5 costs [RuleSet.premiumBudget] for a top-tier app, half for a
 * mid-tier one and a quarter for tier 1: what 12 weeks of steady free play (attendance + missions) earns.
 */
fun RuleSet.premiumCost(app: AppDef, star: Int): Long {
    val full = premiumBudget / 4.0 * Math.pow(2.0, (app.tier - 1) / 4.5)
    val share = premiumStarShare[star - 1]
    return (Math.round(full * share / 1_000 / 5) * 5).coerceAtLeast(5)
}

/** All monetization actions. Pure: state in, state out. */
class Shop(private val engine: Engine) {
    internal val rules get() = engine.rules

    fun credit(s: GameState, n: Long, bought: Boolean = false): GameState = s.withAccount {
        it.copy(credits = it.credits + n, creditsFree = it.creditsFree + if (bought) 0 else n, creditsBought = it.creditsBought + if (bought) n else 0)
    }

    /**
     * Pays a store purchase at most once: [grant] runs only for an unseen [claimId], and the id is stored with the
     * result so the caller saves both in one transaction before confirming to the SDK. Retains previously granted ids across saves.
     */
    fun claimOnce(s: GameState, claimId: String, grant: (GameState) -> GameState?): GameState? {
        if (claimId.isBlank() || claimId in s.account.processedClaims) return null
        val paid = grant(s) ?: return null
        return paid.withAccount { it.copy(processedClaims = it.processedClaims + claimId) }
    }

    /** Deduplicate ad callbacks for seven UTC dates and keep the ad ledger bounded. */
    fun claimAdOnce(s: GameState, claimId: String, now: Long, grant: (GameState) -> GameState?): GameState? {
        if (claimId.isBlank() || claimId in s.account.processedClaims) return null
        val current = s.expireRewardClaims(now)
        val key = rewardKey(claimId)
        if (current.account.processedAdClaims.values.any { key in it }) return null
        val paid = grant(current) ?: return null
        return paid.withAccount { a ->
            val day = dayOf(now)
            val ads = a.processedAdClaims + (day to (a.processedAdClaims[day].orEmpty() + key))
            a.copy(processedAdClaims = ads.retainRecentAds(day))
        }
    }

    internal fun spend(s: GameState, n: Long): GameState? =
        if (n <= 0 || s.account.credits < n) null else s.withAccount { it.copy(credits = it.credits - n, creditsSpent = it.creditsSpent + n) }

    // Daily free credits -------------------------------------------------------------------

    /** Yesterday was missed and is let go: once in [GRACE_EVERY] days. The board goes on where it was, the missed day pays nothing. */
    fun attendanceGrace(s: GameState, now: Long): Boolean {
        val a = s.account
        return a.attendDay >= 0 && a.attendDay == dayOf(now) - 2 && a.streak < rules.attendanceBoard.size &&
            (a.graceDay < 0 || dayOf(now) - a.graceDay >= GRACE_EVERY)
    }

    /** The board day today's check-in would claim: the streak continues from yesterday, or over one forgiven day. */
    fun attendanceDay(s: GameState, now: Long): Int {
        val a = s.account
        val continues = a.attendDay == dayOf(now) - 1 && a.streak < rules.attendanceBoard.size || attendanceGrace(s, now)
        return if (continues) a.streak + 1 else 1
    }

    /** 30-day consecutive attendance board: once per calendar day. */
    private fun deferUnits(s: GameState, now: Long): Boolean {
        if (rules.starMode != StarMode.PathTen) return false
        val a = s.account
        return if (a.attendDay < dayOf(now) && attendanceDay(s, now) == 1)
            a.attendDay >= 0 && a.streak < rules.attendanceBoard.size
        else a.deferOpeningUnits
    }

    fun attendanceReward(s: GameState, now: Long, day: Int): AttendReward =
        GrowthPath.attendance(rules, day, deferUnits(s,now))

    fun claimAttendance(s: GameState, now: Long): GameState {
        if (s.account.attendDay >= dayOf(now)) return s
        val day = attendanceDay(s, now)
        val r = attendanceReward(s,now,day)
        val reward = credit(s, r.data).withAccount { a ->
            val t = a.tickets.toMutableMap().also { m -> r.tickets.forEach { (k, n) -> m.merge(k, n, Int::plus) } }
            a.copy(attendDay = dayOf(now), streak = day, graceDay = if (attendanceGrace(s, now)) dayOf(now) else a.graceDay, deferOpeningUnits = deferUnits(s,now), tickets = t, starVouchers = a.starVouchers + r.starVouchers, titles = a.titles + listOfNotNull(r.title))
        }
        return GrowthProgress.recordCounter(reward, Achievement.Streak30)
    }

    /** Cost in voucher units, or null if the next rank is locked. */
    fun voucherCost(s: GameState, appId: String): Int? {
        if (!premiumOpen(s, appId)) return null
        val n = s.account.stars(appId) + 1
        return if (rules.starMode.path) GrowthPath.units(Catalog.app(appId).tier, n)
            else if (n <= rules.voucherMaxStars) 1 else null
    }

    fun useStarVoucher(s: GameState, appId: String): GameState? {
        val cost = voucherCost(s, appId) ?: return null
        if (s.account.starVouchers < cost) return null
        return s.withAccount { it.copy(starVouchers = it.starVouchers - cost, premium = it.premium + (appId to it.stars(appId) + 1)) }
    }

    /** Spend a ticket: the item's effect, no data, no daily limit. */
    fun useTicket(s: GameState, item: CreditItem, now: Long): GameState? {
        val have = s.account.tickets[item] ?: 0
        if (have <= 0 || (item == CreditItem.BackupBoost && s.account.backupBoost)) return null
        return apply(s.withAccount { it.copy(tickets = it.tickets + (item to have - 1)) }, item, now)
    }

    /** Daily missions (the game decides when they are done): one payout per day. */
    fun claimMissions(s: GameState, now: Long): GameState {
        if (s.account.missionDay >= dayOf(now)) return s
        return credit(s, rules.missionCredits).withAccount { it.copy(missionDay = dayOf(now)) }
    }

    // Month pass -----------------------------------------------------------------------------

    fun passActive(s: GameState, now: Long) = now < s.account.passUntil

    /** Purchase: 30 days of ad-free rewards and daily credits, plus credits now. Stacks. */
    fun buyPass(s: GameState, now: Long): GameState =
        credit(s, rules.passInstantCredits, bought = true).withAccount { it.copy(passUntil = maxOf(now, it.passUntil) + PASS_DAYS * DAY_MS) }

    /** 터보·울트라: 30 days of permanent speed, the month pass included. */
    fun buySpeedPass(s: GameState, now: Long, pass: SpeedPass): GameState =
        ultraLook(buyPass(s, now).withAccount { it.copy(speedPass = pass, speedPassUntil = maxOf(now, it.speedPassUntil) + PASS_DAYS * DAY_MS) })

    /** What only Ultra gives: a profile frame and a burst effect. They stay after the pass ends. */
    private fun ultraLook(s: GameState): GameState = if (s.account.speedPass != SpeedPass.Ultra ||
        Profiles.ULTRA_FRAME in s.account.profile.frames && Cosmetics.ULTRA_BURST in s.account.ownedCosmetics) s
        else giveUltraLook(s)

    internal fun giveUltraLook(s: GameState): GameState = s.withAccount { it.copy(ownedCosmetics = it.ownedCosmetics + Cosmetics.ULTRA_BURST,
        profile = it.profile.copy(frames = it.profile.frames + Profiles.ULTRA_FRAME),
        receipts = if (Receipts.ULTRA_LOOK in it.receipts) it.receipts else it.receipts + (Receipts.ULTRA_LOOK to Receipt(Receipts.ULTRA_LOOK))) }

    fun claimPassDaily(s: GameState, now: Long): GameState {
        if (!passActive(s, now) || s.account.passDay >= dayOf(now)) return s
        val extra = s.account.speedPass?.takeIf { now < s.account.speedPassUntil }?.dailyData ?: 0
        val paid = rules.passDailyCredits + extra
        val grant = credit(s, paid, bought = true).withAccount { it.copy(passDay = dayOf(now), passDailyPaidData = paid) }
        return overclock(grant, now, rules.passOverclockMinutes, fromPlayPass = s.account.playPassManaged)
    }

    /** Only a successful Play ownership query may clear a missing subscription. */
    internal fun reconcilePlayPass(
        s: GameState, kind: String?, claim: String?, until: Long, now: Long, manageLegacy: Boolean, renews: Boolean = false,
    ): Pair<GameState, Boolean> {
        val account = s.account
        val speed = SpeedPass.entries.firstOrNull { it.name == kind }
        if (kind != null && ((kind != "month" && speed == null) || claim.isNullOrBlank() || until <= now)) return s to false
        val legacy = !account.playPassManaged && account.passUntil > 0 &&
            (manageLegacy || account.processedClaims.any { it.startsWith("play:GPA.") })
        if (kind == null && !legacy && !account.playPassManaged) return s to false

        val overclockLeft = (account.overclockUntil - now).coerceAtLeast(0)
        val legacyPassClock = if (legacy && account.passDay == dayOf(now)) rules.passOverclockMinutes * 60_000L else 0
        val playClock = minOf(overclockLeft, maxOf(legacyPassClock, account.playPassOverclockMs))
        val adjusted = account.copy(
            playPassManaged = true,
            passUntil = if (kind == null) 0 else until,
            passRenews = kind != null && renews,
            speedPass = speed,
            speedPassUntil = if (speed == null) 0 else until,
            overclockUntil = if (kind == null) account.overclockUntil - playClock else account.overclockUntil,
            playPassOverclockMs = if (kind == null) 0 else playClock,
        )
        val available = ultraLook(if (adjusted == account) s else s.withAccount { adjusted })
        if (kind == null) return available to false
        val paid = claimOnce(available, requireNotNull(claim)) { credit(it, rules.passInstantCredits, bought = true) }
        return (paid ?: available) to (paid != null)
    }

    // Premium versions --------------------------------------------------------------------------

    /** Premium works on any app the player has ever unlocked; the stars stay through resets and syncs. */
    fun premiumOpen(s: GameState, appId: String): Boolean {
        if (rules.starMode != StarMode.Off && appId !in StarEvolution.curves) return false
        val app = Catalog.app(appId)
        if (rules.starMode.path) return GrowthPath.qualified(s, appId, s.account.stars(appId) + 1)
        val ever = maxOf(s.backup.bestLevel, s.level)
        return app.unlockLevel <= ever && s.account.stars(appId) < rules.premiumMaxStars
    }

    fun premiumPrice(s: GameState, appId: String): Long = rules.premiumCost(Catalog.app(appId), s.account.stars(appId) + 1)

    fun upgradePremium(s: GameState, appId: String): GameState? {
        if (!premiumOpen(s, appId)) return null
        val paid = spend(s, premiumPrice(s, appId)) ?: return null
        return paid.withAccount { it.copy(premium = it.premium + (appId to it.stars(appId) + 1)) }
    }

    fun researchMutation(s: GameState, appId: String): GameState? {
        if (appId !in PrestigeExchange.researchOffers(engine, s)) return null
        val paid = spend(s, PrestigeExchange.researchCost) ?: return null
        return paid.withAccount { account ->
            val inventory = account.prestigeExchange ?: PrestigeExchangeInventory()
            account.copy(prestigeExchange = inventory.copy(mutation = MutationResearchRight(appId)))
        }
    }

    // Ads and the credit shop share their rewards --------------------------------------------

    fun adsLeft(s: GameState, slot: AdSlot, now: Long): Int {
        if (rules.starMode.path && slot == AdSlot.FreeUpgrade && s.active.none { engine.canRank(s,it) }) return 0
        val a = s.account
        return if (a.adDay < dayOf(now)) slot.daily else slot.daily - (a.adUses[slot] ?: 0)
    }

    fun offlineAdExtra(paid: BigInteger): BigInteger =
        paid * BigInteger.valueOf(rules.offlineAdPercent.toLong()) / BigInteger.valueOf(100)

    /**
     * One rewarded placement (an ad watched, or claimed directly with a month pass). [offerP] is the P the
     * offer is the last swipe or settlement before its bonus is applied.
     */
    fun watchAd(s: GameState, slot: AdSlot, now: Long, offerP: BigInteger = BigInteger.ZERO): GameState? {
        if (adsLeft(s, slot, now) <= 0) return null
        if (slot == AdSlot.BestDouble && offerP.signum() <= 0) return null
        if (slot == AdSlot.OfflineDouble && (passActive(s, now) || offlineAdExtra(offerP).signum() <= 0 ||
                engine.jackpotRoom(s, rules.adLevelCap).signum() <= 0)) return null
        val counted = s.withAccount { a ->
            val uses = if (a.adDay < dayOf(now)) emptyMap() else a.adUses
            val today = dayOf(now)
            a.copy(adDay = today, adUses = uses + (slot to (uses[slot] ?: 0) + 1))
        }
        return when (slot) {
            AdSlot.BestDouble -> grantP(counted, offerP, rules.adLevelCap)
            AdSlot.OfflineDouble -> grantP(counted, offlineAdExtra(offerP), rules.adLevelCap)
            AdSlot.Boost -> boost(counted, now)
            AdSlot.Warp -> warp(counted)
            AdSlot.Battery -> engine.addEnergy(counted, rules.batteryAdCells, now)
            AdSlot.CreditBox -> credit(counted, rules.adCredits)
            AdSlot.Overclock -> overclock(counted, now, 60)
            AdSlot.FreeUpgrade -> {
                val eligible = counted.active.filter { engine.canRank(counted,it) }
                if (eligible.isEmpty()) return null
                val id = engine.bestApp(counted.copy(active = eligible))
                val old = counted.appLevels.getValue(id)
                val gain = minOf(rules.freeUpgradeLevels, engine.rankCap(counted) - old)
                counted.copy(appLevels = counted.appLevels + (id to old + gain))
            }
        }
    }

    fun price(item: CreditItem): Long = item.price

    fun shopLeft(s: GameState, item: CreditItem, now: Long): Int {
        val a = s.account
        return if (a.shopDay < dayOf(now)) item.daily else item.daily - (a.shopUses[item] ?: 0)
    }

    fun buyItem(s: GameState, item: CreditItem, now: Long): GameState? {
        if (shopLeft(s, item, now) <= 0) return null
        if (item == CreditItem.BackupBoost && s.account.backupBoost) return null
        val paid = spend(s, item.price) ?: return null
        val counted = paid.withAccount { a ->
            val uses = if (a.shopDay < dayOf(now)) emptyMap() else a.shopUses
            a.copy(shopDay = dayOf(now), shopUses = uses + (item to (uses[item] ?: 0) + 1))
        }
        return apply(counted, item, now)
    }

    private fun apply(s: GameState, item: CreditItem, now: Long): GameState = when (item) {
        CreditItem.Boost -> boost(s, now)
        CreditItem.Warp -> warp(s)
        CreditItem.Battery -> engine.addEnergy(s, rules.powerBankCells, now, allowReserve = true)
        CreditItem.BackupBoost -> s.withAccount { it.copy(backupBoost = true) }
        CreditItem.Overclock -> overclock(s, now, 60)
    }

    fun overclockActive(s: GameState, now: Long) = now < s.account.overclockUntil

    private fun overclock(s: GameState, now: Long, minutes: Int, fromPlayPass: Boolean = false) = s.withAccount {
        val start = maxOf(now, it.overclockUntil)
        val length = minutes * 60_000L
        val playClock = minOf(start - now, it.playPassOverclockMs) + if (fromPlayPass) length else 0
        it.copy(overclockUntil = start + length, playPassOverclockMs = playClock)
    }

    fun boostActive(s: GameState, now: Long) = now < s.account.boostUntil

    private fun boost(s: GameState, now: Long) = s.withAccount { it.copy(boostUntil = maxOf(now, it.boostUntil) + rules.boostMinutes * 60_000L) }

    /** 시간 도약: [RuleSet.warpMinutes] of passive income now (before offline efficiency). */
    fun warpQuote(s: GameState): IncomeReward =
        IncomeRewards.quote(engine, s, rules.warpMinutes * rules.passiveYieldPermille, rules.adLevelCap)

    private fun warp(s: GameState) = grantP(s, warpQuote(s).paid, rules.adLevelCap)

    internal fun room(s: GameState, steps: Int = rules.adLevelCap): BigInteger = engine.jackpotRoom(s, steps)

    /** P granted outside a swipe; the one-shot level cap still applies (과열 보호). */
    fun grantP(s: GameState, p: BigInteger, levelCap: Int): GameState {
        val got = p.min(engine.jackpotRoom(s, levelCap)).max(BigInteger.ZERO)
        val run = s.runEarned + got
        return s.copy(wallet = s.wallet + got, runEarned = run, level = maxOf(s.level, rules.levelFor(run, s.backup.lv(BackupItem.FastBoot))))
    }
}
