package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.math.BigInteger
import java.security.MessageDigest

data class CloudUpgradeSelection(
    val run: String,
    val item: CloudItem,
    val rankAfter: Int,
    val paidGb: BigInteger,
    val gbAfterSync: BigInteger,
    val costGb: BigInteger,
)

/**
 * The game screen is a web page (the approved FX demo, 22 §0) driven by this session: every call runs the core engine
 * and answers JSON the page can replay. The Android bridge and the desktop dev server both sit on top of it, so the
 * page behaves the same in a browser as on the phone. Persistence and clocks are the host's job.
 */
class WebSession(engine: Engine = Engine(RuleSet.growthV1()), state: GameState? = null, now: Long = System.currentTimeMillis()) {
    companion object {
        fun growthV1(state: GameState? = null, now: Long = System.currentTimeMillis()) =
            WebSession(Engine(RuleSet.growthV1()), state, now)
    }

    private val dungeonConfig = engine.rules.setPlay?.dungeon
    private val dungeonSession = dungeonConfig?.let { DungeonSession(it,engine) }

    @Synchronized
    fun dungeon(op: String, args: Map<String,String>, now: Long): String {
        val game = dungeonSession ?: return """{"ok":false,"reason":"disabled"}"""
        if (home != null || ranked != null) return """{"ok":false,"reason":"busy"}"""
        val (updated, response) = game.act(state,op,args,now)
        state = updated
        return response
    }

    private val baseEngine = engine
    private var mainEngine = engine
    val engine: Engine get() = ranked?.engine ?: mainEngine
    private val meta = Meta(baseEngine)
    private val setHistory = SetHistory()
    private val chainReading = ChainReading()
    val shop = Shop(baseEngine)
    private var feverEndPending = false
    private var openingPricePending = state == null
    private var deferPassDaily = false
    private val miru get() = MiruScenes(mainEngine)
    var state: GameState = installed(GrowthProgress.begin(engine.restoreBoard(state ?: engine.newGame(now, now)), now).rememberCollection().migrateRewardClaims(now).expireRewardClaims(now), now)
        private set

    init {
        val initial = this.state
        this.state = miru.initialize(
            if (initial.batteryGoalApp?.let { !engine.isBatteryGoal(initial, it) } == true)
                initial.copy(batteryGoalApp = null) else initial,
            now,
        )
    }

    // The Android host applies cached tuning before the first board is shown.
    private fun lockOpeningPrice() {
        if (!openingPricePending) return
        state = state.copy(openingUpgradeScalePermille = mainEngine.tuning.openingUpgradeScalePermille.takeIf { it != 1_000 })
        openingPricePending = false
    }

    // Only a host that explicitly requests playback timing can pause a fever.
    private class Playback(val token: String, val started: Long, var credited: Long, var until: Long)
    private var playback: Playback? = null

    private fun accountPlayback(now: Long) {
        val p = playback ?: return
        if (home!=null || state.feverUntil!=p.until || now<p.started) {
            playback=null
            return
        }
        val elapsed=(now-p.started).coerceAtMost(SkillPlay.PLAYBACK_CAP)
        if (elapsed>p.credited) {
            val before=state.feverUntil
            state=state.protectPlayback(elapsed-p.credited)
            p.credited+=state.feverUntil-before
            p.until=state.feverUntil
        }
        if (elapsed>=SkillPlay.PLAYBACK_CAP) playback=null
    }

    fun feverInputReady(token: String, now: Long): String {
        val p = playback
        val ok = p!=null && p.token==token && now>=p.started && state.feverUntil==p.until && home==null
        if (ok) {
            accountPlayback(now)
            playback=null
        }
        return buildJsonObject {
            put("ok",ok)
            if (ok) {
                put("pausedMs",p!!.credited)
                put("activeMs",(state.feverUntil-now).coerceAtLeast(0))
            }
        }.toString()
    }

    private fun tick(now: Long): GameState {
        if (ranked != null) return state   // a ranked run keeps its own clock
        accountPlayback(now)
        lockOpeningPrice()
        state = engine.tick(state, now).expireRewardClaims(now)
        if (!deferPassDaily) state = shop.claimPassDaily(state, now)
        if (home == null) {
            if (state.feverUntil != 0L && !engine.feverActive(state, now)) {
                state = state.copy(feverUntil = 0, feverDurationAtStart = 0, feverMultAtStart = 0)
                feverEndPending = true
            }
            state = GrowthProgress.rollPeriods(state, now, engine.rules)
        }
        return state
    }

    private var tuningGeneration = 0L
    private var previousTuning: LiveTuning? = null

    /** Versioned documents replace the active configuration only after all checks pass. */
    fun applyTuning(json: String): String {
        fun reply(ok: Boolean, reason: String? = null) = buildJsonObject {
            put("ok", ok)
            put("generation", tuningGeneration)
            if (reason != null) put("reason", reason)
        }.toString()
        fun apply(tuning: LiveTuning) {
            mainEngine = if (tuning == baseEngine.tuning) baseEngine else Engine(baseEngine.rules, tuning)
        }

        val document = LiveTuning.document(json)
        if (document == null || "version" !in document) {
            if (tuningGeneration != 0L) return reply(false, "unversioned")
            apply(LiveTuning.parse(json))
            return reply(true)
        }
        fun scalar(key: String) = (document[key] as? JsonPrimitive)?.takeUnless { it.isString }
        val generation = scalar("generation")?.longOrNull
        if (scalar("version")?.intOrNull != 2 || generation == null || generation !in 1..9_007_199_254_740_991L)
            return reply(false, "invalid_config")
        if (generation <= tuningGeneration) return reply(false, "stale_generation")
        val rollback = scalar("rollback")?.booleanOrNull == true
        val tuning = when {
            rollback && document.keys == setOf("version", "generation", "rollback") -> previousTuning ?: baseEngine.tuning
            document.keys == setOf("version", "generation", "values") ->
                (document["values"] as? JsonObject)?.let(LiveTuning::validated)
            else -> null
        } ?: return reply(false, "invalid_config")
        previousTuning = mainEngine.tuning
        apply(tuning)
        tuningGeneration = generation
        return reply(true)
    }

    fun claimBook(at: Int, now: Long = System.currentTimeMillis()): String =
        act(now, operation = "reward_claimed", operationId = "book:$at") { if (home != null) it else CollectionRewards.claimBook(it, at, shop) ?: it }

    fun buyCosmetic(id: String, now: Long = System.currentTimeMillis()): String =
        act(now) { if (home != null) it else Cosmetics.buy(it, id, now) ?: it }

    fun equipCosmetic(id: String, now: Long = System.currentTimeMillis()): String =
        act(now) { if (home != null) it else Cosmetics.equip(it, id) ?: it }

    fun profile(now: Long): String = Profiles.json((home ?: tick(now))).toString()

    fun wearProfile(picture: String?, frame: String?, now: Long): String =
        act(now) { if (home != null) it else Profiles.wear(it, picture, frame) ?: it }

    fun buyPicture(id: String, now: Long): String =
        act(now) { if (home != null) it else Profiles.buy(it, id, shop) ?: it }

    /** The host calls this with the server's own answer, never with numbers from the page. [battery] in the answer is what was added. */
    fun settleSocial(day: Long, taken: Int, invited: Int, welcomed: Boolean, now: Long): String {
        var battery = 0
        val raw = act(now, operation = "friends") {
            if (home != null) it else Profiles.settle(engine, it, day, taken, invited, welcomed, now).let { (next, got) -> battery = got; next }
        }
        return buildJsonObject { kotlinx.serialization.json.Json.parseToJsonElement(raw).let { it as JsonObject }.forEach { (k, v) -> put(k, v) }; put("battery", battery) }.toString()
    }

    fun startMutationTrial(appId: String, now: Long = System.currentTimeMillis()): String =
        act(now, operation = "mutation_trial_started", operationId = appId) { MutationTrials.start(engine.rules, it, appId) ?: it }

    fun researchMutation(appId: String, now: Long): String =
        act(now, operation = "mutation_researched", operationId = appId) { shop.researchMutation(it, appId) ?: it }

    fun assignPrestigeStar(generation: Long, id: String, appId: String, now: Long): String =
        act(now, operation = "prestige_star_assigned", operationId = appId) {
            PrestigeExchange.assignStar(engine, it, generation, id, appId) ?: it
        }

    fun assignPrestigeMutation(generation: Long, grade: Int, appId: String, now: Long): String =
        act(now, operation = "prestige_mutation_assigned", operationId = appId) {
            PrestigeExchange.assignMutation(engine, it, generation, grade, appId) ?: it
        }

    private var weeklyOwner: String? = null

    /** After the host has selected the authenticated account's save. Null unbinds on sign-out. */
    fun bindWeeklyAccount(accountUid: String?): Boolean {
        weeklyOwner = null
        if (accountUid == null) return true
        if (accountUid.isBlank()) return false
        val key = rewardKey(accountUid)
        val save = home ?: state
        val previous = save.account.weeklyOwnerKey
        if (previous != null && previous != key) return false
        if (previous == null) {
            val bound = save.withAccount { it.copy(weeklyOwnerKey = key) }
            if (home == null) state = bound else home = bound
        }
        weeklyOwner = key
        return true
    }

    /** After that account was deleted on the server: the save stays on the phone and the next account may own its weekly prizes. */
    fun releaseWeeklyAccount(accountUid: String) {
        val key = rewardKey(accountUid)
        fun free(s: GameState) = Receipts.release(if (s.account.weeklyOwnerKey == key) s.withAccount { it.copy(weeklyOwnerKey = null) } else s, key)
        home = home?.let(::free)
        state = free(state)
        weeklyOwner = null
    }

    /** Trusted host entry point. Supply the UID captured before fetching the verified server result. */
    fun grantWeekly(claimId: String, tier: String, now: Long = System.currentTimeMillis(), accountUid: String? = null): String {
        val owner = accountUid?.let(::rewardKey)
        if (owner == null || owner != weeklyOwner) return "{\"ok\":false}"
        val parked = home
        if (parked == null) return act(now) { CollectionRewards.grantWeekly(it, claimId, tier, owner, shop) ?: it }
        val granted = CollectionRewards.grantWeekly(parked, claimId, tier, owner, shop)
        if (granted != null) home = granted
        return buildJsonObject { put("ok", granted != null); put("state", snap(state, now)) }.toString()
    }

    /** Board, HUD and shop data. */
    fun snapshot(now: Long): String {
        dungeonSession?.snapshot(state,now)?.let { return it.toString() }
        ranked?.let { return rankedSnap(it, now).toString() }
        val before = tick(now)
        val scenes = takeScenes(before, now, "snapshot")
        val current = snap(state, now)
        if (home != null && scenes.isEmpty()) return current.toString()
        return buildJsonObject {
            current.forEach { (key, value) -> put(key, value) }
            if (home == null) put("feelParams", FeelParams.json)
            putScenes(scenes)
            putFeverBeats()
        }.toString()
    }

    fun fever(now: Long): String {
        ranked?.let { return rankedFever(it, now) }
        val before = tick(now)
        if (home == null) state = engine.startFever(before, now)
        val started = state !== before
        if (started) rememberBond("fever",now)
        val scenes = if (started) takeScenes(before, now, "fever_start") else emptyList()
        return buildJsonObject {
            put("ok", started)
            if (started && engine.rules.setPlay == SetBook()) put("ignitionExtraMs",SetPlay.read(engine.rules,before).feverExtraMs)
            if (started) put("telemetryEvent", telemetryEvent("fever_start") {
                put("durationMs", state.feverDurationAtStart); put("multPermille", state.feverMultAtStart)
            })
            putScenes(scenes)
            put("state", snap(state, now))
            putFeverBeats(started = started)
        }.toString()
    }

    private fun JsonObjectBuilder.putFeverBeats(started: Boolean = false, beats: List<JsonObject> = emptyList()) {
        val ended = home == null && feverEndPending
        if (ended) feverEndPending = false
        if (ended || started || beats.isNotEmpty()) putJsonArray("beats") {
            if (ended) add(buildJsonObject { put("t", "fever_end") })
            if (started) add(buildJsonObject { put("t", "fever_start") })
            beats.forEach { add(it) }
        }
    }

    /** A player swipe. Null outcome = refused (no battery, row gone). */
    fun swipe(rowId: Long, now: Long): String = swipe(rowId,now,false)

    fun swipe(rowId: Long, now: Long, timePlayback: Boolean): String {
        ranked?.let { return rankedSwipe(it, rowId, now) }
        if (playback!=null && home==null && now < playback!!.started+SkillPlay.PLAYBACK_CAP) {
            return buildJsonObject { put("ok",false); put("reason","playback"); put("state",snap(tick(now),now)) }.toString()
        }
        val current = tick(now)
        val o = engine.swipe(current, rowId, now, visuals = true)
            ?: return buildJsonObject { put("ok", false); put("reason", if (!engine.canSwipe(current, now)) "battery" else "gone"); put("state", snap(current, now)); putFeverBeats() }.toString()
        playback = if (timePlayback && o.fever && o.judge?.skillGrade!=null && home==null)
            Playback(java.util.UUID.randomUUID().toString(), now, 0, o.state.feverUntil) else null
        val reading = if (home == null) chainReading.record(current, o, runKey(current)) { engine.chainSetup(current) } else null
        state = if (home == null) SkillBook.record(meta.record(o.state, o, now), o) else o.state
        val (withMedals, appUps) = if (home == null) AppMedals.record(state, o, shop) else state to emptyList()
        state = withMedals
        if (o.chain > 0) rememberBond("burst",now)
        val medals = if (home == null) SkillBook.ups(current.account.skill, state.account.skill) else JsonArray(emptyList())
        val near = if (home == null) SkillBook.near(current.account.skill, state.account.skill) else JsonArray(emptyList())
        val body = outcome(o, now, current, takeScenes(current, now, "swipe", o), reading)
        return JsonObject(body + listOf("masteryUp" to medals, "masteryNear" to near, "appMedals" to AppMedals.ups(appUps)).filter { it.second.isNotEmpty() }).toString()
    }

    fun answerCall(rowId: Long, now: Long): String {
        val before = tick(now)
        if (home == null) state = engine.answerCall(before, rowId)
        return buildJsonObject {
            put("ok", state !== before)
            put("gaugeLostBp", before.feverGaugeBp - state.feverGaugeBp)
            put("state", snap(state, now))
        }.toString()
    }

    /** A suggested row for the manual-play tutorial. */
    fun hint(now: Long): String {
        val s = tick(now)
        val hint = engine.playHint(s, now)
        return buildJsonObject {
            put("id", hint.id)
            hint.kind?.let {
                put("kind", it)
                put("atSwipe", s.swipes)
                put("matchIds", JsonArray(hint.matchIds.map(::JsonPrimitive)))
            }
        }.toString()
    }

    fun setBatteryGoal(appId: String?, now: Long): String {
        val before = tick(now)
        val reason = when {
            home != null -> "challenge_active"
            appId == null -> null
            engine.canSwipe(before, now) -> "can_swipe"
            !engine.isOpenShopApp(before, appId) && engine.nextLockedShopApp(before)?.id != appId -> "unavailable_app"
            else -> null
        }
        if (reason == null && before.batteryGoalApp != appId) state = before.copy(batteryGoalApp = appId)
        return buildJsonObject {
            put("ok", reason == null)
            reason?.let { put("reason", it) }
            put("state", snap(state, now))
        }.toString()
    }

    fun resumeBatteryGoal(now: Long): String {
        val current = tick(now)
        return buildJsonObject {
            val goal = returnGoal(current, now)
            put("ok", goal != null)
            goal?.let { put("goal", it) }
        }.toString()
    }

    /** Away time → offline pay (the host measures the time with [TrustedClock]). */
    val offlineMinimumMs: Long get() = mainEngine.tuning.offlineMinimumMs
    fun canSettleOffline(awayMs: Long): Boolean = home == null && awayMs >= offlineMinimumMs

    /**
     * The part of an absence no settlement has paid yet. The host keeps its departure clock outside the save, so a kill
     * right after a settlement brings the same [departedAt] back; the save knows it was paid.
     */
    fun unpaidAway(awayMs: Long, departedAt: Long, now: Long): Long {
        val paid = (home ?: state).account.settledReturn?.takeIf { departedAt > 0 && it.departedAt == departedAt } ?: return awayMs
        return minOf(awayMs, (now - paid.at).coerceAtLeast(0))
    }

    /** [departedAt]: the host's wall clock when the player left, 0 when it has none. */
    fun offline(awayMs: Long, now: Long, departedAt: Long = 0): String {
        playback=null
        lockOpeningPrice()
        val before = state
        if (home == null) {
            if (state.feverUntil != 0L && !engine.feverActive(state, now)) {
                state = state.copy(feverUntil = 0, feverDurationAtStart = 0, feverMultAtStart = 0)
                feverEndPending = true
            }
            state = GrowthProgress.rollPeriods(state, now, engine.rules)
        }
        val away = awayMs.coerceAtLeast(0)
        if (home == null && away > 0 && engine.rules.progressionV3) state = state.copy(lastActiveSwipeAt = -1)
        val cap = engine.offlineCapMs(state)
        val settlingAway = if (canSettleOffline(away)) away else 0L
        val settlement = engine.settleOfflineWithBonus(state, settlingAway, now)
        if (home == null) state = settlement.state.closeReturnOffer()
        if (settlingAway > 0L) {   // the check-in is never taken here: the player presses it (screen.md)
            if (!deferPassDaily) state = shop.claimPassDaily(state, now)
            state = state.withAccount { it.copy(settledReturn = SettledReturn(departedAt, now, settlement.paid)) }
        }
        val bonusPaid = settlement.paid - settlement.basePaid
        val scenes = if (settlingAway > 0L) takeScenes(before, now, "offline") else emptyList()
        return buildJsonObject {
            putProgress(before, now, "offline", scenes)
            put("paid", big(settlement.paid))
            put("paidShort", short(settlement.paid))
            put("economy", economy(offline = settlement.paid, capped = settlement.capped))
            put("eligibleMs", minOf(settlingAway, cap))
            put("minimumAwayMs", offlineMinimumMs)
            put("adOfferAvailable", returnOffer(state, now) != null)
            put("basePaid", big(settlement.basePaid))
            put("basePaidShort", short(settlement.basePaid))
            put("awayMs", away)
            if (engine.tuning.eventAt(now)?.event == LiveEvent.ReturnWeekend) {
                put("liveEventExtraP", big(settlement.liveEventExtra))
                put("liveEventExtraPShort", short(settlement.liveEventExtra))
            }
            put("offlineCapMs", cap)
            put("baseOfflineCapMs", cap)
            put("exExtraEligibleMs", 0)
            put("exExtraPShort", short(BigInteger.ZERO))
            put("bonusPaid", big(bonusPaid))
            put("bonusPaidShort", short(bonusPaid))
            put("offlineBonus", bonusJson(settlement.bonus))
            put("returnSummary", returnSummary(before, if (home == null) settlement.state else before, away, now, settlement.paid))
            if (away > 0 && before.energy == 0 && state.energy > 0) returnGoal(state, now)?.let { put("resumeGoal", it) }
            put("state", snap(state, now))
        }.toString()
    }

    private fun returnSummary(before: GameState, after: GameState, away: Long, now: Long, paid: BigInteger) = buildJsonObject {
        amount("earnedP", paid)
        put("autoClears", 0)
        put("batteryRecharged", (after.energy - before.energy).coerceAtLeast(0))
        put("levelFrom", before.level)
        put("levelTo", after.level)
        val leftAt = now - away
        putJsonArray("expired") {
            if (home != null || away == 0L) return@putJsonArray
            fun ended(id: String, at: Long) {
                if (at > 0 && at > leftAt && at <= now) add(buildJsonObject { put("id", id); put("endedAt", at) })
            }
            val account = before.account
            ended("pass", account.passUntil)
            ended("speed_pass", account.speedPassUntil)
            ended("boost", account.boostUntil)
            ended("overclock", account.overclockUntil)
            ended("fever", before.feverUntil)
            ended("dnd", before.dndUntil)
        }
        putJsonArray("unlocked") {
            if (home != null || away == 0L) return@putJsonArray
            fun opened(kind: String, id: String, label: String) {
                add(buildJsonObject { put("kind", kind); put("id", id); put("label", label) })
            }
            if (after.level > before.level) {
                for (app in Catalog.forRules(engine.rules)) {
                    if (!engine.unlocked(before, app.id) && engine.unlocked(after, app.id))
                        opened("buy", app.id, app.name)
                    if (app.id in before.appLevels && engine.proLevel(after, app.id) in before.level + 1..after.level)
                        opened("pro", app.id, app.name)
                }
                for (card in EventCard.entries) if (card.unlockLevel in before.level + 1..after.level)
                    opened("card", card.name, card.label)
                for (assist in Assist.entries) if (assist.unlockLevel in before.level + 1..after.level)
                    opened("assist", assist.name, assist.label)
                if (engine.resetLevelFor(before) in before.level + 1..after.level) opened("reset", "reset", "공장 초기화")
                if (engine.maxSlots(after) > engine.maxSlots(before)) opened("deck", "slot", "덱 슬롯")
            }
            if (!engine.canSync(before, leftAt) && engine.canSync(after, now))
                opened("sync", "sync", "클라우드 동기화")
            if (!GrowthProgress.active(before, leftAt, engine.rules) && GrowthProgress.active(after, now, engine.rules))
                opened("growth", "growth", "성장 미션")
        }
    }

    fun buy(appId: String, now: Long, equip: Boolean = false): String {
        val before = tick(now)
        val many = appId == REBUY   // everything had before the reset, in one tap
        if (home == null) state = if (many) engine.rebuyApps(before) else engine.buy(before, appId, equip)
        val bought = state !== before
        val scenes = if (bought) takeScenes(before, now, "app_buy") else emptyList()
        return buildJsonObject {
            put("ok", bought)
            if (bought && many) put("bought", state.appLevels.size - before.appLevels.size)
            if (bought && !many) put("telemetryEvent", telemetryEvent("app_buy", appId) {
                put("tier", Catalog.app(appId).tier)
                put("firstAppBuy", appId !in CollectionRewards.owned(before))
            })
            putProgress(before, now, "app_buy", scenes)
            put("state", snap(state, now))
            put("equipped", bought && (many || appId in state.active))
            if (bought && !many) engine.deckOffer(state, appId)?.let { putDeckOffer(state, appId, it) }
            put("replaced", before.active.firstOrNull { it !in state.active }?.let(::JsonPrimitive) ?: JsonNull)
        }.toString()
    }
    fun upgrade(appId: String, now: Long): String = act(now, operation = "upgrade_buy", operationId = appId) { s -> engine.upgrade(s, appId).let { n -> if (n !== s) meta.upgraded(n, 1, now) else n } }

    private fun runKey(s: GameState): String =
        "${s.account.stats[Stat.Resets.name] ?: 0}:${s.account.stats[Stat.Syncs.name] ?: 0}"

    fun buyDeckUpgrade(id: String, rank: Int, count: Int, run: String, now: Long): String =
        act(now, operation = "deck_upgrade_buy", operationId = id) {
            if (run == runKey(it)) DeckUpgrades.buy(engine, it, id, rank, count) else it
        }

    fun startRecoveryJob(kind: String, run: String, now: Long): String =
        act(now, operation = "recovery_job_started", operationId = kind) { s ->
            val type = RecoveryJobKind.entries.firstOrNull { it.id == kind }
            if (type == null || run != runKey(s)) s else RecoveryJobs.start(engine, s, type, now) ?: s
        }

    fun swapNotifications(first: Long, second: Long, run: String, now: Long): String {
        val before = tick(now)
        val swapped = if (home == null && run == runKey(before))
            engine.swapNotifications(before, first, second, now, visuals = true) else null
        if (swapped == null)
            return buildJsonObject { put("ok", false); put("state", snap(before, now)) }.toString()
        chainReading.clear()
        state = meta.record(swapped.state, swapped, now)
        return outcome(swapped, now, before, takeScenes(before, now, "swipe", swapped)).toString()
    }

    fun startSpamShield(now: Long): String =
        act(now, operation = "spam_shield_started") { BoardTools.startShield(engine.rules, it, now) ?: it }

    fun reset(now: Long, exchange: PrestigeExchangeSelection? = null): String =
        act(now, prestige = "reset") { s -> meta.reset(s, now, exchange)?.closeReturnOffer() ?: s }

    /** ×1, ×10 or "max" levels of one app; "all" raises the lowest affordable levels across the deck. */
    fun upgradeN(appId: String, n: String, now: Long): String = act(now, operation = "upgrade_buy", operationId = if (n == "all") "all" else appId) { s ->
        val (next, done) = when (n) {
            "max" -> engine.upgradeMax(s, appId)
            "all" -> engine.upgradeSaving(s)
            else -> engine.upgradeMany(s, appId, n.toIntOrNull() ?: 1)
        }
        if (done > 0) meta.upgraded(next, done, now) else s
    }

    /** 알림 훈련: one tap while the drill runs (+1% income each, up to +100%). */
    fun tapDrill(now: Long): String { state = engine.tapDrill(tick(now), now); return buildJsonObject { put("taps", state.drillTaps) }.toString() }

    /** 클라우드 동기화 (2nd prestige) and its shop: GB survives everything. */
    fun sync(now: Long, exchange: PrestigeExchangeSelection? = null, upgrade: CloudUpgradeSelection? = null,
             quoteId: String? = null): String {
        val confirmed = quoteId != null || upgrade != null
        return act(now, prestige = "sync", cloudUpgrade = upgrade, failureReason = "sync_requote".takeIf { confirmed }) { s ->
            if (upgrade != null && upgrade.run != runKey(s)) return@act s
            val synced = meta.sync(s, now, exchange) ?: return@act s
            if (confirmed && (synced.backup.cloud.syncs <= s.backup.cloud.syncs ||
                    quoteId != syncQuoteId(s, syncTerms(s, synced)))) return@act s
            val done = if (upgrade == null) synced else buyWithSync(s, synced, upgrade) ?: return@act s
            done.closeReturnOffer()
        }
    }

    private fun buyWithSync(before: GameState, synced: GameState, upgrade: CloudUpgradeSelection): GameState? {
        val cloud = synced.backup.cloud
        val old = before.backup.cloud
        if (cloud.syncs <= old.syncs || cloud.gbExact - old.gbExact != upgrade.paidGb ||
            cloud.gbExact != upgrade.gbAfterSync || cloud.lv(upgrade.item).toLong() + 1 != upgrade.rankAfter.toLong() ||
            engine.cloudPriceExact(synced, upgrade.item) != upgrade.costGb) return null
        return engine.buyCloud(synced, upgrade.item).takeIf { it !== synced }
    }

    /** The confirmation sheet uses the real sync transition to quote shop gates and prices after the wipe. */
    fun syncPlan(now: Long): String {
        val before = tick(now)
        val after = if (home == null) engine.sync(before, now)?.takeIf {
            it.backup.cloud.syncs > before.backup.cloud.syncs
        } else null
        return buildJsonObject {
            put("ok", after != null)
            if (after == null) return@buildJsonObject
            val terms = syncTerms(before, after)
            terms.forEach { (key, value) -> put(key, value) }
            put("quoteId", syncQuoteId(before, terms))
            val old = before.backup.cloud
            val cloud = after.backup.cloud
            if (engine.rules.progressionV3 && old.syncs > 0) {
                val limit = engine.applyPrestigePass(before, now, engine.rules.repeatGbCeiling(old.syncs))
                amount("maxAdditionalGbThisCycle", (limit - (cloud.gbExact - old.gbExact)).max(BigInteger.ZERO))
            }
            val reset = engine.factoryReset(before, now)?.takeIf { it.backup.resets > before.backup.resets }
            put("canResetForFilesNow", reset != null)
            putAffordableBackup("backupInvestmentsNow", before)
            if (reset != null) put("backupAlternative", backupAlternative(before, reset, now))
            putJsonArray("cloudUpgrades") {
                CloudItem.entries.filter { engine.cloudOpen(after, it) && cloud.lv(it) < Int.MAX_VALUE }.forEach { item ->
                    val cost = engine.cloudPriceExact(after, item)
                    add(buildJsonObject {
                        put("id", item.name)
                        put("rankAfter", cloud.lv(item) + 1)
                        amount("costGb", cost)
                        put("canBuyNow", engine.cloudOpen(before, item) && old.gbExact >= engine.cloudPriceExact(before, item))
                        put("canBuyAfter", cloud.gbExact >= cost)
                        amount("shortfallGb", (cost - cloud.gbExact).max(BigInteger.ZERO))
                        putCloudUpgradeEffects(after, item)
                    })
                }
            }
        }.toString()
    }

    private fun backupAlternative(before: GameState, reset: GameState, now: Long) = buildJsonObject {
        val current = before.backup
        val following = reset.backup
        amount("paidFiles", following.filesExact - current.filesExact)
        amount("filesAfterReset", following.filesExact)
        val syncAfterReset = engine.cloudGbExact(reset, now)
        put("canSyncAfterReset", syncAfterReset.signum() > 0)
        if (syncAfterReset.signum() > 0) amount("paidGbAfterReset", engine.applyPrestigePass(reset, now, syncAfterReset))
        putAffordableBackup("newlyAffordable", reset, before)
    }

    private fun JsonObjectBuilder.putAffordableBackup(key: String, state: GameState, before: GameState? = null) {
        putJsonArray(key) {
            for (item in BackupItem.entries) {
                if (!engine.backupVisible(item) || !engine.backupOpen(state, item)) continue
                val rank = state.backup.lv(item)
                if (rank == Int.MAX_VALUE) continue
                val cost = engine.backupPriceExact(state, item)
                if (state.backup.filesExact < cost) continue
                if (before != null && engine.backupOpen(before, item) &&
                    before.backup.filesExact >= engine.backupPriceExact(before, item)) continue
                add(buildJsonObject {
                    put("id", item.name)
                    put("rankAfter", rank + 1)
                    amount("costFiles", cost)
                })
            }
        }
    }

    private fun JsonObjectBuilder.putCloudUpgradeEffects(s: GameState, item: CloudItem) {
        if (item == CloudItem.ValueCap && engine.backupRepeats(s, BackupItem.Value)) {
            put("effectUnavailable", "backup_value_repeatable")
            return
        }
        val next = engine.raiseCloudRank(s, item)
        val rules = engine.rules
        putJsonObject("effects") {
            fun wide(key: String, atLevel: Int? = null, read: (GameState) -> BigInteger) = putJsonObject(key) {
                amount("before", read(s))
                amount("after", read(next))
                atLevel?.let { put("atLevel", it) }
            }
            fun count(key: String, atLevel: Int? = null, read: (GameState) -> Number) =
                wide(key, atLevel) { BigInteger.valueOf(read(it).toLong()) }

            when (item) {
                CloudItem.Compression -> wide("backupFileMultiplierPermille") { rules.fileMultiplierPermille(it.backup.cloud) }
                CloudItem.SyncValue, CloudItem.AiBoost -> wide("notificationValuePermille", read = engine::notificationValuePermille)
                CloudItem.ValueCap -> count("backupValueMaxRank") { engine.backupMax(it, BackupItem.Value) }
                CloudItem.Discount -> {
                    count("backupPricePercent") { engine.backupPriceTenths(it) * 10 }
                    wide("backupValuePriceFiles") { engine.backupPriceExact(it, BackupItem.Value) }
                }
                CloudItem.KeepShop -> count("backupShopStage", read = engine::shopStage)
                CloudItem.CloudSlot -> count("appSlots", read = engine::maxSlots)
                CloudItem.CloudOffline -> count("baseOfflineCapMs", read = engine::offlineCapMs)
                CloudItem.CloudEventSlot -> {
                    val level = maxOf(s.level, RuleSet.EXTRA_EVENT_SLOT_LEVEL)
                    count("eventSlots", RuleSet.EXTRA_EVENT_SLOT_LEVEL) { rules.eventSlots(level, it.backup) }
                }
                CloudItem.CloudChain -> count("chainBonusTenthsPerLink", read = engine::chainBonusTenths)
                CloudItem.QuietHours -> {
                    count("callIntervalSwipes", rules.callUnlockLevel) { engine.interruptionInterval(it, rules.callEverySwipes) }
                    count("storageIntervalSwipes", rules.storageLevel) { engine.interruptionInterval(it, rules.storageEverySwipes) }
                    count("crashIntervalSwipes", rules.crashLevel) { engine.interruptionInterval(it, rules.crashEverySwipes) }
                }
                CloudItem.Recharge -> count("batteryChargeMs", read = engine::chargeMs)
            }
        }
    }

    private fun syncTerms(before: GameState, after: GameState) = buildJsonObject {
        put("run", runKey(before))
        val old = before.backup.cloud
        val cloud = after.backup.cloud
        amount("paidGb", cloud.gbExact - old.gbExact)
        amount("gbAfterSync", cloud.gbExact)
        if (engine.rules.progressionV3 && old.syncs > 0)
            put("atCycleCeiling", cloud.lifetimeExact - old.lifetimeExact == engine.rules.repeatGbCeiling(old.syncs))
        putJsonObject("resetLayer") {
            amount("points", before.wallet)
            amount("files", before.backup.filesExact)
            put("resets", before.backup.resets)
            put("backupRanks", before.backup.items.values.sumOf(Int::toLong))
            put("level", before.level)
            put("apps", before.appLevels.size)
            put("appRanks", before.appLevels.values.sumOf(Int::toLong))
            put("proApps", before.pro.size)
            put("eventCards", before.events.size)
            put("assistRanks", before.assists.values.sumOf(Int::toLong))
        }
    }

    // Only confirmed terms and cycle identity matter. Routine clock and battery ticks can continue.
    private fun syncQuoteId(before: GameState, terms: JsonObject): String {
        val content = "${before.backup.cloud.syncs}:${before.prestigeRhythm.cycleStartedAt}:$terms"
        return MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8)).toHexString()
    }

    fun buyCloud(item: String, now: Long): String = act(now) { s ->
        CloudItem.entries.firstOrNull { it.name == item }?.let { engine.buyCloud(s, it) } ?: s
    }

    fun deckPreview(apps: List<String>): String {
        val s = home ?: state
        if (!engine.canSetDeck(s, apps)) {
            return """{"ok":false,"reason":"deck"}"""
        }
        val proposed = s.copy(active = apps)
        return buildJsonObject {
            amount("power", engine.shownPower(proposed, deckPower(proposed)))
            if (home == null && engine.rules.starMode.hasSets && !s.challengeBoard) {
                with(StarEvolution) { describeSets(proposed,engine.rules) }
                if (apps == s.active && engine.rules.starMode == StarMode.PathTen) {
                    put("starPlans", starPlans(engine, s, setHistory, runKey(s)))
                    if (engine.rules.growthEdition==1) put("starCombinations",starCombinations(engine,s))
                }
            }
            putJsonArray("synergies") {
                fun group(kind: String, name: String, count: Int, pct: Int) = buildJsonObject {
                    put("kind", kind); put("name", name); put("count", count); put("pct", pct)
                }
                val definitions = apps.map(Catalog::app)
                definitions.filter { it.region != Region.Stock }.groupBy { it.region }.forEach { (region, members) ->
                    if (members.size > 1) add(group("region", region.label, members.size, engine.synergy(proposed, members.first().id).first))
                }
                definitions.groupBy { it.category }.forEach { (category, members) ->
                    if (members.size > 1) add(group("cat", category.label, members.size, engine.synergy(proposed, members.first().id).second))
                }
            }
        }.toString()
    }

    private fun deckPower(s: GameState): BigInteger = ActionForecast(engine, s).power

    fun setDeck(apps: List<String>, now: Long): String = act(now) { engine.setDeck(it, apps) ?: it }

    // ---- in-run progression the screen opens from v1.4 on (pro versions, event cards, board assists) ----

    /** Pro version of an owned app (×value from its pro level). */
    fun buyPro(appId: String, now: Long): String = act(now, operation = "pro_buy", operationId = appId) { engine.buyPro(it, appId) }

    /** Buy an event card; it is equipped at once when a card slot is free. */
    fun buyEvent(card: String, now: Long): String = act(now, operation = "card_buy", operationId = card) { s ->
        EventCard.entries.firstOrNull { it.name == card }?.let { engine.buyEvent(s, it) } ?: s
    }

    /** One more step of a board assist (overload depth, sandwich, wide board, wild). */
    fun buyAssist(id: String, now: Long): String = act(now, operation = "assist_buy", operationId = id) { s ->
        Assist.entries.firstOrNull { it.name == id }?.let { engine.buyAssist(s, it) } ?: s
    }

    /** 방해 금지 card: 20 s without interruptions, a few times a day (needs the card equipped). */
    fun dnd(now: Long): String = act(now) { engine.activateDnd(it, now) }

    /** Equipped event cards (owned, distinct, at most the card slots); the app deck stays as it is. */
    fun setCards(cards: List<String>, now: Long): String = act(now) { s ->
        val cs = cards.mapNotNull { c -> EventCard.entries.firstOrNull { it.name == c } }
        if (cs.size != cards.size) s else engine.setDeck(s, s.active, cs) ?: s
    }

    /** [item] "all" spends every file, cheapest upgrade first. */
    fun buyBackup(item: String, now: Long): String = act(now) { s ->
        if (item == "all") engine.buyBackupAll(s) else BackupItem.entries.firstOrNull { it.name == item }?.let { engine.buyBackup(s, it) } ?: s
    }

    // ---- M4 monetization (bible 17, bm-screens). Billing and ads are faked until M6: every grant still goes through
    // permanent purchase or bounded ad ledgers so M6 callbacks can supply their own ids.

    private val offers get() = engine.rules.commerce

    private fun firstBuy(s: GameState, id: String) = id !in s.account.firstBuys
    private fun bought(s: GameState, id: String) = s.withAccount { it.copy(firstBuys = it.firstBuys + id) }
    private fun installed(s: GameState, now: Long) = if (s.account.installAt >= 0) s else s.withAccount {
        val previousDay = it.installDay
        it.copy(installDay = if (previousDay >= 0) previousDay else dayOf(now),
            installAt = if (previousDay >= 0) previousDay * 86_400_000L else now)
    }
    private fun rookieOpen(s: GameState, now: Long) = s.account.rookieDay < 0 && dayOf(now) - s.account.installDay < offers.rookieDays
    private fun rookieDayNo(s: GameState, now: Long) = (dayOf(now) - s.account.rookieDay).toInt()  // 0 = purchase day
    private fun starterLeftMs(s: GameState, now: Long) = if (!firstBuy(s, "starter_pack")) 0 else (s.account.installAt + offers.starterMs - now).coerceAtLeast(0)
    private fun firstData(s: GameState) = firstBuy(s, "data")
    fun packGets(s: GameState, p: DataPack) = offers.dataReceived(p, firstData(s))

    fun buyData(packId: String, orderId: String, now: Long): String = act(now, operation = "purchase_complete", operationId = packId) { s ->
        handOver(s, packId, orderId, now) ?: s
    }

    fun buyStarter(orderId: String, now: Long): String = act(now, operation = "purchase_complete", operationId = offers.starterProductId) { s ->
        if (starterLeftMs(installed(s, now), now) <= 0) s else handOver(s, offers.starterProductId, orderId, now) ?: s
    }

    fun buyRookie(orderId: String, now: Long): String = act(now, operation = "purchase_complete", operationId = offers.rookieProductId) { s ->
        if (!rookieOpen(installed(s, now), now)) s else handOver(s, offers.rookieProductId, orderId, now) ?: s
    }

    /** The goods of a one-time product, once per receipt. */
    /** [carried]: the Data this purchase gave in another save, when it moves here. */
    private fun handOver(s: GameState, productId: String, receipt: String, now: Long, carried: Long? = null): GameState? =
        shop.claimOnce(installed(s, now), receipt) { st ->
            when (productId) {
                offers.starterProductId -> bought(shop.credit(st, offers.starterData, bought = true), "starter_pack").withAccount { a ->
                    a.copy(starVouchers = a.starVouchers + offers.introUnits(engine.rules), tickets = offers.starterTickets.entries.fold(a.tickets) { m, (k, v) -> m + (k to (m[k] ?: 0) + v) })
                }
                offers.rookieProductId -> shop.credit(st, offers.rookieNow, bought = true).withAccount { it.copy(rookieDay = dayOf(now), rookieClaimDay = -1, starVouchers = it.starVouchers + offers.introUnits(engine.rules)) }
                else -> offers.packs.firstOrNull { it.id == productId }?.let { p -> bought(shop.credit(st, carried ?: packGets(st, p), bought = true), "data") }
            }
        }?.let { paid -> paid.withAccount { it.copy(receipts = it.receipts + (receipt to Receipt(productId, it.creditsBought - s.account.creditsBought))) } }

    /** The save in play now belongs to this account, with everything bought in it. Call before each upload. */
    fun ownPurchases(accountUid: String) = onSave { Receipts.own(it, rewardKey(accountUid)) }

    /** After the player chose between two saves: purchases made in [dropped] follow. Returns how many did. */
    fun carryPurchases(dropped: GameState, accountUid: String, now: Long): Int {
        val owner = rewardKey(accountUid)
        val moved = Receipts.missing(dropped, home ?: state, owner)
        onSave { save -> Receipts.own(moved.entries.fold(save) { s, (id, r) ->
            if (r.product == Receipts.ULTRA_LOOK) shop.giveUltraLook(s) else handOver(s, r.product, id, now, r.data) ?: s }, owner) }
        return moved.size
    }

    /** The one-time purchases in the save that a refund could still take back. */
    val refundable: Boolean get() = (home ?: state).account.receipts.values.any { it.product != Receipts.ULTRA_LOOK }

    /**
     * The store gave the money back for these. The bought Data goes, below zero if it was already spent, and nothing can be
     * paid with Data until it is above zero again. Of what came with it only the unused part goes; upgrades stay as they are.
     * A claim stays known, so the same purchase never pays twice. Returns how many purchases this undid.
     */
    fun refundPurchases(claims: Collection<String>): Int {
        val undone = claims.toSet().filter { id -> (home ?: state).account.receipts[id]?.let { it.product != Receipts.ULTRA_LOOK } == true }
        if (undone.isNotEmpty()) onSave { save -> undone.fold(save) { s, id -> s.withAccount { a -> takeBack(a, a.receipts.getValue(id)).copy(receipts = a.receipts - id) } } }
        return undone.size
    }

    private fun takeBack(a: Account, r: Receipt): Account {
        val left = a.copy(credits = a.credits - r.data, creditsBought = (a.creditsBought - r.data).coerceAtLeast(0L))
        val intro = (left.starVouchers - offers.introUnits(engine.rules)).coerceAtLeast(0)
        return when (r.product) {
            offers.starterProductId -> left.copy(starVouchers = intro, tickets = left.tickets.mapValues { (k, n) -> (n - (offers.starterTickets[k] ?: 0)).coerceAtLeast(0) })
            offers.rookieProductId -> left.copy(starVouchers = intro, rookieDay = 0)   // long over: no more daily Data, and not on sale again
            else -> left
        }
    }

    /** The player's own save, also while a daily or contest run is open. */
    private fun onSave(f: (GameState) -> GameState) { val parked = home; if (parked == null) state = f(state) else home = f(parked) }

    /** [settled]: this receipt is in the save, now or from before, so the store may close the purchase. */
    data class PurchaseUpdate(val granted: Boolean, val settled: Boolean)

    /**
     * Native billing only: hands over a one-time product the store has already charged for. A purchase can clear while a
     * daily or contest run is open, or days later when its sale window is over; refusing it then would keep the money
     * without the goods, so only the receipt decides.
     */
    fun grantPurchase(productId: String, receipt: String, now: Long): PurchaseUpdate {
        val before = home ?: tick(now)
        val paid = handOver(before, productId, receipt, now)?.let { miru.purchase(it, productId) }
        if (paid != null) { if (home == null) state = paid else home = paid }
        return PurchaseUpdate(paid != null, paid != null || receipt in before.account.processedClaims)
    }

    /** The pass's daily 50: once a day for 7 days from the purchase day. */
    private fun rookieClaim(s: GameState, now: Long): GameState? {
        val a = s.account
        if (a.rookieDay < 0 || rookieDayNo(s, now) !in 0 until offers.rookieDays || a.rookieClaimDay >= dayOf(now)) return null
        return shop.credit(s, offers.rookieDaily, bought = true).withAccount { it.copy(rookieClaimDay = dayOf(now)) }
    }

    fun claimRookie(now: Long): String = act(now, operation = "reward_claimed", operationId = "rookie") { s -> rookieClaim(s, now) ?: s }

    fun claimOpening(now: Long): String = act(now, operation = "reward_claimed", operationId = "opening") { s -> OpeningRewards.claim(s, now, mainEngine.rules) ?: s }

    private fun warpOffer(s: GameState) =
        IncomeRewards.amount(s, engine.rules.warpMinutes * engine.rules.passiveYieldPermille)

    fun buyItem(item: String, now: Long, quoteId: String? = null): String {
        val strict=mainEngine.rules.growthEdition==1
        val kind=CreditItem.entries.firstOrNull { it.name==item }
        return act(now, failureReason=if (strict) "item_requote" else null,
            confirmedItem=kind.takeIf { strict },
            quoted={ if (kind==CreditItem.Warp) warpOffer(it) else BigInteger.ZERO }) { s ->
            if (kind==null) return@act s
            if (strict) ItemContract.confirm(engine,shop,s,kind,now,quoteId) ?: s
            else shop.useTicket(s,kind,now) ?: shop.buyItem(s,kind,now) ?: s
        }
    }

    /** The last return payout while an ad can still add to it: until the end of that UTC day, one ad, no pass. */
    private fun returnOffer(s: GameState, now: Long): SettledReturn? =
        s.account.settledReturn?.takeIf { home == null && it.paid.signum() > 0 && dayOf(it.at) == dayOf(now) && !shop.passActive(s, now) &&
            shop.adsLeft(s, AdSlot.OfflineDouble, now) > 0 && shop.offlineAdExtra(it.paid).signum() > 0 &&
            engine.jackpotRoom(s, engine.rules.adLevelCap).signum() > 0 }

    private fun GameState.closeReturnOffer(): GameState {
        val last = account.settledReturn?.takeIf { it.paid.signum() > 0 } ?: return this
        return withAccount { it.copy(settledReturn = last.copy(paid = BigInteger.ZERO)) }
    }

    /** A rewarded placement; [adId] is the ad network's reward id (faked for now). With a month pass no ad is shown. */
    fun watchAd(slot: String, adId: String, now: Long): String = act(
        now, operation = "reward_claimed", operationId = "ad:$slot", offline = slot == "OfflineDouble", quoted = { s ->
            when (slot) {
                "BestDouble" -> s.bestSwipe
                "OfflineDouble" -> returnOffer(s, now)?.let { shop.offlineAdExtra(it.paid) } ?: BigInteger.ZERO
                "Warp" -> warpOffer(s)
                else -> BigInteger.ZERO
            }
        },
    ) { s ->
        val a = AdSlot.entries.firstOrNull { it.name == slot } ?: return@act s
        val offer = when (a) {
            AdSlot.BestDouble -> if (s.level >= engine.rules.bestDoubleFrom) s.bestSwipe else return@act s
            AdSlot.OfflineDouble -> returnOffer(s, now)?.paid ?: return@act s
            else -> BigInteger.ZERO
        }
        val next = shop.claimAdOnce(s, adId, now) { shop.watchAd(it, a, now, offer) } ?: return@act s
        if (a == AdSlot.OfflineDouble) next.closeReturnOffer() else next
    }

    private fun passProduct(kind: String): String? =
        if (kind == "month") offers.monthlyProductId else SpeedPass.entries.firstOrNull { it.name == kind }?.productId

    fun buyPass(kind: String, orderId: String, now: Long): String =
        act(now, operation = "purchase_complete", operationId = passProduct(kind)) { s ->
        shop.claimOnce(s, orderId) {
            val subscribed = when (kind) {
                "month" -> shop.buyPass(it, now)
                "Turbo" -> shop.buySpeedPass(it, now, SpeedPass.Turbo)
                "Ultra" -> shop.buySpeedPass(it, now, SpeedPass.Ultra)
                else -> return@claimOnce null
            }
            shop.claimPassDaily(subscribed, now)
        } ?: s
    }

    /** Native billing only. A pending query withholds new daily grants while a stored pass is being checked. */
    fun deferPlayPassDaily(defer: Boolean) { deferPassDaily = defer }

    data class PlayPassUpdate(val changed: Boolean, val granted: Boolean)

    fun reconcilePlayPass(kind: String?, receipt: String?, expiry: Long, now: Long, manageLegacy: Boolean, renews: Boolean = false): PlayPassUpdate {
        val before = home ?: state
        val (owned, granted) = shop.reconcilePlayPass(before, kind, receipt, expiry, now, manageLegacy, renews)
        val daily = if (!deferPassDaily) shop.claimPassDaily(owned, now) else owned
        val product = kind?.let(::passProduct)
        val after = if (granted && product != null) miru.purchase(daily, product) else daily
        if (home == null) state = after else home = after
        return PlayPassUpdate(after !== before, granted)
    }

    private fun rememberBond(event: String, now: Long) {
        if (home != null || event in state.account.miruBond.memories) return
        state = state.withAccount { it.copy(miruBond=it.miruBond.remember(event,now)) }
    }

    fun recordMiruBond(event: String, now: Long): String = act(now,operation="miru_bond") { s ->
        val bond = s.account.miruBond.interact(event,now) ?: return@act s
        s.withAccount { it.copy(miruBond=bond) }
    }

    fun claimMiruDare(now: Long): String = act(now,operation="miru_dare") { s ->
        val bond = s.account.miruBond.claim(s,now) ?: return@act s
        engine.addEnergy(s.withAccount { it.copy(miruBond=bond) },1,now,true)
    }

    fun rankForStar(appId: String, quoteId: String, now: Long): String =
        act(now, operation = "upgrade_buy", operationId = appId, failureReason = "rank_requote") { s ->
            val goal = RankGoal.quote(engine,s,appId) ?: return@act s
            if (quoteId != goal.quoteId || goal.cost > s.wallet) return@act s
            val count = goal.toRank - goal.fromRank
            val (next, done) = engine.upgradeMany(s, appId, count)
            if (done != count || s.wallet-next.wallet != goal.cost) s else meta.upgraded(next,done,now)
        }

    fun premium(appId: String, voucher: Boolean, now: Long, targetStar: Int? = null, quoteId: String? = null): String = act(now,
        operation = if (engine.rules.growthEdition == 1) "star_upgrade" else null, operationId = appId,
        failureReason = if (engine.rules.growthEdition == 1) "star_requote" else null) { s ->
        if (!Catalog.hasApp(appId)) return@act s
        if (engine.rules.starMode.path && targetStar != s.account.stars(appId) + 1) return@act s
        if (engine.rules.growthEdition == 1) {
            val offer = StarContract.offer(engine.rules,shop,s,appId) ?: return@act s
            if (targetStar != offer.target || quoteId != offer.quote(voucher)) return@act s
        }
        (if (voucher) shop.useStarVoucher(s, appId) else shop.upgradePremium(s, appId)) ?: s
    }

    /** Daily check-in on the 30-day board (also done on return from away). ok = claimed just now. */
    fun attend(now: Long): String = act(now, operation = "reward_claimed", operationId = "attendance") { shop.claimAttendance(it, now) }

    fun claimMissions(now: Long): String = act(now, operation = "reward_claimed", operationId = "mission") { meta.claimMissions(shop, it, now) ?: it }

    private data class ClaimOffer(
        val kind: String,
        val id: String,
        val label: String,
        val reward: JsonObject,
        val grant: ((GameState) -> GameState?)? = null,
        val remaining: Int? = null,
        val requiresAd: Boolean = false,
    ) {
        fun json() = buildJsonObject {
            put("kind", kind); put("id", id); put("label", label); put("reward", reward)
            put("bulkEligible", grant != null)
            put("progressClass", rewardProgressClass(kind))
            if (kind == "opening") put("offerN", reward.getValue("pieces"))
            remaining?.let { put("remaining", it) }
            if (kind == "ad") put("requiresAd", requiresAd)
        }
    }

    private fun rewardChanges(before: GameState, after: GameState, now: Long): JsonObject = buildJsonObject {
        val a = before.account
        val b = after.account
        put("data", b.credits - a.credits)
        put("pieces", b.pieces - a.pieces)
        put("vouchers", b.starVouchers - a.starVouchers)
        amount("p", after.runEarned - before.runEarned)
        putJsonArray("items") {
            fun item(id: String, n: Long) {
                if (n > 0) add(buildJsonObject { put("id", id); put("n", n) })
            }
            for ((ticket, count) in b.tickets) item(ticket.name, (count - (a.tickets[ticket] ?: 0)).toLong())
            item("battery_cells", (after.energy - before.energy).toLong())
            item("boost_minutes", (b.boostUntil - maxOf(a.boostUntil, now)) / 60_000)
            item("overclock_minutes", (b.overclockUntil - maxOf(a.overclockUntil, now)) / 60_000)
            val ranks = after.appLevels.entries.sumOf { (id, rank) ->
                (rank.toLong() - (before.appLevels[id] ?: rank)).coerceAtLeast(0)
            }
            item("upgrade_ranks", ranks)
        }
        val titles = b.titles - a.titles
        if (titles.isNotEmpty()) put("titles", JsonArray(titles.map(::JsonPrimitive)))
    }

    private fun inbox(s: GameState, now: Long, includeActions: Boolean): List<ClaimOffer> = buildList {
        if (home != null) return@buildList
        fun regular(kind: String, id: String, label: String, quotedFrom: GameState = s, grant: (GameState) -> GameState?) {
            val after = grant(quotedFrom) ?: return
            if (after !== quotedFrom) add(ClaimOffer(kind, id, label, rewardChanges(quotedFrom, after, now), grant))
        }
        regular("attendance", "attendance", "출석 보상") { shop.claimAttendance(it, now) }
        val directDaily = s.account.missionDay < dayOf(now) && meta.missionsDone(s, now)
        if (directDaily) regular("mission", "mission", "일일 미션 보상") { meta.claimMissions(shop, it, now) }
        val collected = CollectionRewards.owned(s).count(Catalog::hasApp)
        for (at in CollectionRewards.milestones.keys) {
            if (at <= collected && at !in s.account.claimedBook)
                regular("book", at.toString(), "도감 ${at}종 보상") { CollectionRewards.claimBook(it, at, shop) }
        }
        if (GrowthProgress.active(s, now, mainEngine.rules)) {
            val dailyQuote = if (directDaily) s.withAccount { it.copy(missionDay = dayOf(now)) } else s
            regular("growth", "daily", "일일 성장 미션", dailyQuote) { GrowthProgress.claimMission(shop, it, now, false) }
            regular("growth", "weekly", "주간 성장 미션") { GrowthProgress.claimMission(shop, it, now, true) }
            for (achievement in Achievement.entries) {
                regular("achievement", achievement.name, achievement.title) { GrowthProgress.claimAchievement(shop, it, achievement, now) }
            }
        }
        regular("rookie", "rookie", "초심자 패스 보상") { rookieClaim(it, now) }
        regular("opening", "opening", "첫 10분 보상") { OpeningRewards.claim(it, now, mainEngine.rules) }
        if (!includeActions) return@buildList
        val pass = shop.passActive(s, now)
        for (ad in AdSlot.entries) {
            val left = shop.adsLeft(s, ad, now)
            if (left <= 0) continue
            val offer = when (ad) {
                AdSlot.BestDouble -> s.bestSwipe.takeIf { s.level >= mainEngine.rules.bestDoubleFrom } ?: continue
                AdSlot.OfflineDouble -> returnOffer(s, now)?.paid ?: continue
                else -> BigInteger.ZERO
            }
            val after = shop.watchAd(s, ad, now, offer) ?: continue
            val reward = rewardChanges(s, after, now)
            if (reward.getValue("p").jsonPrimitive.content != "0" ||
                reward.getValue("data").jsonPrimitive.content != "0" || reward.getValue("items").jsonArray.isNotEmpty())
                add(ClaimOffer("ad", ad.name, ad.label, reward, remaining = left, requiresAd = !pass))
        }
        val keys = if (dayOf(now) != dayOf(now + 60_000)) 0 else (2 - s.account.keysUsed(dayOf(now))).coerceAtLeast(0)
        if (keys > 0) add(ClaimOffer("action", "challenge", "일일 도전 열쇠", rewardChanges(s, s, now), remaining = keys))
    }

    fun claimAll(now: Long): String {
        val before = tick(now)
        var current = before
        val claimed = buildList {
            for (offer in inbox(before, now, includeActions = false)) {
                val previous = current
                val after = offer.grant?.invoke(previous) ?: continue
                if (after === previous) continue
                current = after
                add(offer.copy(reward = rewardChanges(previous, after, now)).json())
            }
        }
        state = current
        val scenes = if (claimed.isNotEmpty()) takeScenes(before, now, "reward") else emptyList()
        return buildJsonObject {
            put("ok", claimed.isNotEmpty())
            putProgress(before, now, "reward", scenes)
            put("claimed", JsonArray(claimed))
            put("total", rewardChanges(before, state, now))
            put("state", snap(state, now))
        }.toString()
    }

    private fun actions(s: GameState, now: Long, filesNow: BigInteger, offers: List<ClaimOffer>, gbNow: BigInteger,
        current: ActionForecast, protectedApp: String?, goalAction: NextAction?): List<JsonObject> {
        if (home != null) return emptyList()
        val actions = buildList {
            if (s.feverGaugeBp >= 10_000 && !engine.feverActive(s, now)) {
                val gain = current.power * BigInteger.valueOf(engine.feverMultiplier(s) - 1_000L) / BigInteger.valueOf(1_000)
                add(NextAction("fever", "fever", gain = gain, reason = "fever_ready"))
            }
            if (gbNow.signum() > 0 && engine.syncCadenceReady(s, now))
                add(NextAction("sync", "sync", reason = "cloud_wall"))
            else if (engine.resetFirst(s, filesNow))
                add(NextAction("reset", "reset", reason = "factory_wall"))
            if (goalAction != null && protectedApp == s.batteryGoalApp && (goalAction.kind == "buy" || goalAction.kind == "upgrade"))
                add(goalAction)
            if (engine.rules.choiceBoard) {
                current.swap?.let { add(it) }
                val first = current.purchases.firstOrNull()
                val special = current.specials.firstOrNull()
                if (special != null && special.gain > (first?.gain ?: BigInteger.ZERO)) add(special)
                if (first != null) add(first)
                if (special != null && special !in this) add(special)
            }
            if (offers.any { it.grant != null }) add(NextAction("claim", "claimAll", reason = "rewards_ready"))
            if (size < 3) {
                if (protectedApp != null && current.deckUpgradePilotOpen) {
                    if (goalAction != null && none { it.kind == goalAction.kind && it.id == goalAction.id }) add(goalAction)
                } else addAll(current.purchases.filter { candidate -> none { it.kind == candidate.kind && it.id == candidate.id } }.take(3 - size))
            }
        }
        return actions.distinctBy { it.kind to it.id }.take(3).map { it.json(current) }
    }

    private fun NextAction.json(current: ActionForecast) = buildJsonObject {
        val permille = if (gain.signum() <= 0 || current.power.signum() == 0) 0 else
            (gain * BigInteger.valueOf(1_000) / current.power).min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt()
        put("kind", kind); put("id", id); put("reason", reason)
        if (count > 1) put("n", count)
        put("currency",currency)
        put("cost",if (currency=="P") cost.toString() else units.toString())
        replaces?.let { put("replaced",it) }
        amount("costP", cost)
        amount("gainPerMin", gain)
        put("gainPerMinPermille", permille)
        put("gainPct", permille / 10.0)
    }

    private fun adviseApp(id: String, s: GameState, now: Long, offers: List<ClaimOffer>, current: ActionForecast): NextAction? {
        return when {
            // Money for an app is no reason by itself: it has to join the deck now, unless the player chose to save for it.
            engine.canBuy(s, id) && (id == s.batteryGoalApp || s.appLevels.size < engine.maxSlots(s) || engine.helpsAtOnce(s, id)) -> NextAction("buy", id, engine.appPrice(s, id), reason = "goal_ready")
            offers.any { it.grant != null && it.reward.getValue("p").jsonPrimitive.content != "0" } ->
                NextAction("claim", "claimAll", reason = "goal_reward")
            else -> current.upgradeToward(goalGap(id, s))
                ?: if (engine.canSwipe(s, now)) NextAction("play", "board", reason = "goal_save") else null
        }
    }

    private fun unlockGap(id: String, s: GameState): BigInteger = if (engine.unlocked(s, id)) BigInteger.ZERO else
        (engine.rules.levelCeil(engine.rules.appUnlockLevel(Catalog.app(id)), s.backup.lv(BackupItem.FastBoot)) - s.runEarned)
            .max(BigInteger.ZERO)

    private fun goalGap(id: String, s: GameState) = (engine.appPrice(s, id) - s.wallet).max(unlockGap(id, s))

    private fun batteryGoal(id: String, s: GameState, current: ActionForecast, action: NextAction?): JsonObject {
        val price = engine.appPrice(s, id)
        val remaining = (price - s.wallet).max(BigInteger.ZERO)
        val canBuy = engine.canBuy(s, id)
        return buildJsonObject {
            put("appId", id)
            put("canBuy", canBuy)
            amount("priceP", price)
            amount("remainingP", remaining)
            put("progressPermille", if (canBuy) 1_000 else GrowthProgress.progressPermille(s.wallet, price))
            if (!engine.unlocked(s, id)) putJsonObject("unlock") {
                put("level", engine.rules.appUnlockLevel(Catalog.app(id)))
                amount("remainingRunP", unlockGap(id, s))
            }
            action?.let { put("nextAction", it.json(current)) }
        }
    }

    /** The return quote checks real swipe settlements outside the per-swipe snapshot. */
    private fun returnGoal(s: GameState, now: Long): JsonObject? {
        if (home != null) return null
        val app = s.batteryGoalApp?.takeIf { engine.isBatteryGoal(s, it) } ?: return null
        val current = ActionForecast(engine, s)
        val offers = inbox(s, now, includeActions = false)
        val advice = adviseApp(app, s, now, offers, current)
        val gap = goalGap(app, s)
        val claimEnough = advice?.kind == "claim" && offers.any {
            it.grant != null && it.reward.getValue("p").jsonPrimitive.content.toBigInteger() >= gap
        }
        val playable = gap.signum() > 0 && !claimEnough && engine.canSwipe(s, now)
        val immediate = if (playable) engine.immediateBurst(s) else null
        val quotes = if (!playable) emptyList() else s.rows.asReversed().sortedBy { it.id != immediate?.first }
            .filter { it.kind == RowKind.App || it.kind == RowKind.Spam || it.kind == RowKind.Wild }
            .mapNotNull { row -> engine.swipe(s, row.id, now)?.let { row.id to it.state } }
        val quickBuy = quotes.firstOrNull { (_, after) -> engine.canBuy(after, app) }
        val action = if (quickBuy != null) NextAction("play", "board", reason = "goal_one_swipe") else advice
        return buildJsonObject {
            batteryGoal(app, s, current, action).forEach { (key, value) -> put(key, value) }
            fun cue(kind: String, rowId: Long, matchIds: List<Long> = emptyList()) = putJsonObject("move") {
                put("kind", kind)
                put("rowId", rowId)
                put("run", runKey(s))
                put("atSwipe", s.swipes)
                if (matchIds.isNotEmpty()) put("matchIds", JsonArray(matchIds.map(::JsonPrimitive)))
                if (kind == "purchase_in_one" && quickBuy != null) amount("walletAfterP", quickBuy.second.wallet)
            }
            if (quickBuy != null) cue("purchase_in_one", quickBuy.first)
            else if (action?.kind == "play") {
                if (immediate != null) {
                    val direct = quotes.firstOrNull { it.first == immediate.first }?.second
                    val normalRow = engine.playHint(s, now).id
                    val normal = quotes.firstOrNull { it.first == normalRow }?.second
                        ?: normalRow?.let { engine.swipe(s, it, now)?.state }
                    if (direct != null && (normal == null || (direct.wallet >= normal.wallet && direct.runEarned >= normal.runEarned)))
                        cue("burst", immediate.first, immediate.second)
                }
                else engine.chainSetup(s)?.let { cue("setup", it.firstId, it.matchIds) }
            }
        }
    }

    fun claimGrowthMission(period: String, now: Long): String {
        if (period != "daily" && period != "weekly") return claimIncome(now, 0) { null }
        val weekly = period == "weekly"
        val minutes = if (weekly) GrowthProgress.WEEKLY_MINUTES else GrowthProgress.DAILY_MINUTES
        return claimIncome(now, minutes, "growth:$period") { GrowthProgress.claimMission(shop, it, now, weekly) }
    }

    fun claimAchievementRank(id: String, now: Long): String =
        claimIncome(now, GrowthProgress.ACHIEVEMENT_MINUTES, "achievement:$id") { s ->
            Achievement.entries.firstOrNull { it.name == id }?.let { GrowthProgress.claimAchievement(shop, s, it, now) }
        }

    private fun claimIncome(now: Long, minutes: Int, id: String? = null, claim: (GameState) -> GameState?): String {
        val before = tick(now)
        val after = if (home == null) claim(before) else null
        if (after != null) state = after
        val scenes = if (after != null) takeScenes(before, now, "reward") else emptyList()
        return buildJsonObject {
            put("ok", after != null)
            putProgress(before, now, "reward", scenes)
            if (after != null) {
                put("telemetryEvent", telemetryEvent("reward_claimed", id) { put("progressClass", "reward") })
                val paid = after.runEarned - before.runEarned
                put("reward", IncomeReward(before.earnRate, minutes, paid).json())
                put("economy", economy(active = paid, capped = (IncomeRewards.amount(before, minutes) - paid).max(BigInteger.ZERO)))
            }
            put("state", snap(state, now))
        }.toString()
    }

    private fun JsonObjectBuilder.amount(key: String, n: BigInteger) {
        put(key, big(n))
        put(key + "Short", short(n))
    }

    private fun IncomeReward.json() = buildJsonObject {
        amount("rewardP", paid)
        amount("incomePerMinuteP", rate)
        put("rewardMinutes", milliMinutes / 1_000.0)
        val actual = if (rate.signum() == 0) BigInteger.ZERO else paid * BigInteger.valueOf(1_000) / rate
        put("actualRewardMinutes", actual.min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt() / 1_000.0)
        amount("actualRewardMilliMinutes", actual)
    }

    private fun growth(s: GameState, now: Long) = buildJsonObject {
        put("active", GrowthProgress.active(s, now, engine.rules) && home == null)
        putJsonArray("achievements") {
            Achievement.entries.forEach { a ->
                val rank = GrowthProgress.achievement(s, a)
                add(buildJsonObject {
                    put("id", rank.id)
                    put("rank", rank.rank)
                    put("nextRank", rank.rank + 1)
                    amount("progress", rank.progress)
                    amount("goal", rank.nextGoal)
                    put("progressPermille", GrowthProgress.progressPermille(rank.progress, rank.nextGoal))
                    put("canClaim", GrowthProgress.active(s, now, engine.rules) && rank.rank > 0 && rank.progress >= rank.nextGoal)
                    put("pieces", rank.pieces)
                    put("reward", IncomeRewards.quote(engine, s, if (rank.rank == 0) 0 else GrowthProgress.ACHIEVEMENT_MINUTES,
                        engine.rules.adLevelCap).json())
                })
            }
        }
        putJsonArray("missions") {
            for (weekly in listOf(false, true)) {
                val period = GrowthProgress.period(s, now, weekly)
                add(buildJsonObject {
                    put("id", if (weekly) "weekly" else "daily")
                    put("period", period.key)
                    put("claimed", period.claimed)
                    put("canClaim", GrowthProgress.active(s, now, engine.rules) && !period.claimed &&
                        period.goals.all { (id, wanted) -> (period.progress[id] ?: 0) >= wanted })
                    putJsonArray("goals") {
                        period.goals.forEach { (id, goal) ->
                            add(buildJsonObject {
                                val progress = BigInteger.valueOf(period.progress[id] ?: 0)
                                put("id", id)
                                amount("progress", progress)
                                amount("goal", BigInteger.valueOf(goal))
                                put("progressPermille", GrowthProgress.progressPermille(progress, BigInteger.valueOf(goal)))
                            })
                        }
                    }
                    put("reward", IncomeRewards.quote(engine, s, if (weekly) GrowthProgress.WEEKLY_MINUTES
                        else GrowthProgress.DAILY_MINUTES, engine.rules.adLevelCap).json())
                })
            }
        }
    }

    private fun JsonObjectBuilder.speedBreakdown(speed: Int) {
        put("activeIncomeBonusPermille", (speed-1000).coerceIn(0,2000) * engine.rules.activeSpeedIncomePermille / 1000)
        put("offlineTimePermille",speed.coerceAtLeast(1000))
    }

    private fun passValueJson(value: PassValue): JsonObject = buildJsonObject {
        put("wonPrice", value.wonPrice)
        put("dataNow", value.dataNow)
        put("dataDaily", value.dataDaily)
        put("days", PASS_DAYS)
        put("overclockHoursDaily", value.overclockMinutesDaily / 60.0)
        put("adFree", true)
        put("speedPermille", value.speedPermille)
        speedBreakdown(value.speedPermille)
        put("prestigePermille", value.prestigePermille)
        put("dataTotal", value.dataTotal)
        val growth = engine.rules.growthEdition==1
        val covered = growth && value.speedPermille>=engine.rules.overclockPermille
        val equivalent = if (covered) value.dataTotal else value.dataEquivalent
        if (growth) put("overclockCounted",!covered)
        put("dataEquivalent", equivalent)
        put("valueX", offers.valueX(equivalent, value.wonPrice))
        put("valueXDataOnly", offers.valueX(value.dataTotal, value.wonPrice))
    }

    private fun activeSpeedPass(s: GameState, now: Long): JsonObject? {
        val account = s.account
        val pass = account.speedPass?.takeIf { now < account.speedPassUntil } ?: return null
        return buildJsonObject {
            put("id", pass.name)
            put("until", account.speedPassUntil)
            put("leftMs", account.speedPassUntil - now)
            put("speedPermille", pass.speedPermille)
            speedBreakdown(pass.speedPermille)
            put("prestigePermille", pass.prestigePermille)
        }
    }

    private fun speedBenefits(s: GameState, now: Long): JsonObject? {
        val summary = activeSpeedPass(s, now) ?: return null
        val account = s.account
        val pass = requireNotNull(account.speedPass)
        val dailyGranted = account.passDay >= dayOf(now)
        val files = engine.resetFilesWithBooster(s, engine.backupFilesExact(s))
        return buildJsonObject {
            summary.forEach { (key, value) -> put(key, value) }
            put("dataDaily", engine.rules.passDailyCredits + pass.dailyData)
            put("dailyGranted", dailyGranted)
            if (dailyGranted) account.passDailyPaidData?.let { put("todayData", it) }
            amount("extraFiles", engine.applyPrestigePass(s, now, files) - files)
            amount("recentRateP", s.earnRate / BigInteger.valueOf(60))
        }
    }

    /** What the deck would be worth with a stored app in it: the ▲▼ and the button of the purchase card and the deck screen. */
    private fun JsonObjectBuilder.putDeckOffer(s: GameState, appId: String, offer: Engine.DeckOffer) = putJsonObject("deckOffer") {
        put("apps", JsonArray(offer.apps.map(::JsonPrimitive)))
        put("replaces", offer.replaces?.let(::JsonPrimitive) ?: JsonNull)
        put("permille", offer.permille)
        engine.freeSlotPermille(s, appId)?.let { put("freePermille", it) }
        amount("power", engine.shownPower(s, offer.after))
        engine.joinLevel(s, appId, offer)?.let { (level, cost) -> put("joinLevel", level); put("joinBy", level - s.appLevels.getValue(appId)); amount("joinCost", cost); put("canJoin", s.wallet >= cost) }
    }

    private var bestKey: List<Any?>? = null
    private var bestOffer: Engine.DeckOffer? = null
    /** [bestDeck], searched again only when something that decides it changed: a swipe changes none of these. */
    private fun bestDeckOf(s: GameState): Engine.DeckOffer? {
        val key = listOf(s.active, s.appLevels, s.pro, s.deckUpgrades, s.runIncomePilot, s.account.premium, s.backup, s.level, s.whyStacks)
        val same = bestKey?.let { old -> old.indices.all { i -> if (key[i] is Int) old[i] == key[i] else old[i] === key[i] } } ?: false
        if (!same) { bestOffer = engine.bestDeck(s); bestKey = key }
        return bestOffer
    }

    private val REBUY = "again"
    /** What a reset now would let the player buy at once: two files and forty files look alike as a number. */
    private fun resetBuys(s: GameState, now: Long): JsonArray? {
        if (s.level < engine.resetLevelFor(s) || engine.backupFilesExact(s).signum() == 0) return null
        val after = engine.factoryReset(s, now) ?: return null
        val bought = engine.buyBackupAll(after)
        return buildJsonArray {
            for (b in BackupItem.entries) (bought.backup.lv(b) - after.backup.lv(b)).takeIf { it > 0 }?.let { n -> addJsonObject { put("id", b.name); put("n", n) } }
        }.takeIf { it.isNotEmpty() }
    }

    private var fileKey: Backup? = null
    private var filePrice = BigInteger.ONE
    /** The P a run has to earn before a factory reset pays its first file. It only moves with the backup, so it is kept. */
    private fun firstFileAt(s: GameState): BigInteger {
        if (fileKey === s.backup) return filePrice
        fun pays(p: BigInteger) = engine.rules.backupFilesExact(p, engine.rules.resetLevel, s.backup).signum() > 0
        var low = BigInteger.ZERO
        var high = s.runEarned.max(BigInteger.ONE)
        var steps = 0
        while (!pays(high) && steps++ < 200) { low = high; high = high.shiftLeft(1) }
        repeat(12) { val mid = (low + high).shiftRight(1); if (pays(mid)) high = mid else low = mid }
        fileKey = s.backup; filePrice = high.max(BigInteger.ONE)
        return filePrice
    }

    /** How far the last levels before the first factory reset have come: the goal once the shop has little left to offer. */
    private fun firstResetPermille(s: GameState): Int? {
        val from = engine.resetLevelFor(s) - 4
        if (home != null || everResets(s) > 0L || s.backup.cloud.syncs > 0 || s.level !in from until engine.resetLevelFor(s)) return null
        val boot = s.backup.lv(BackupItem.FastBoot)
        val lo = engine.rules.levelCeil(s.level, boot)
        val hi = engine.rules.levelCeil(s.level + 1, boot)
        val part = if (hi > lo) ((s.runEarned - lo).max(BigInteger.ZERO) * BigInteger.valueOf(1000) / (hi - lo)).toInt().coerceIn(0, 999) else 0
        return ((s.level - from) * 1000 + part) / 4
    }

    private fun putAppQuote(target: JsonObjectBuilder, s: GameState, id: String) = with(target) {
        val price = engine.appPrice(s, id)
        amount("price", price)
        put("canBuy", id !in s.appLevels && engine.unlocked(s, id) && s.wallet >= price)
        engine.asBought(s, id)?.let { put("startLevel", it.appLevels.getValue(id)) }
    }

    private fun JsonObjectBuilder.putRankPath(s: GameState, app: AppDef) {
        val target = s.account.stars(app.id) + 1
        putJsonObject("rankPath") {
            put("cap", engine.rankCap(s))
            put("atCap", !engine.canRank(s, app.id))
            put("peak", GrowthPath.peak(s, app.id))
            if (engine.rules.growthEdition == 1) {
                put("owned",app.id in s.appLevels)
                RankGoal.quote(engine,s,app.id)?.let { put("rankGoal",it.json(s)) }
                if (app.id in GrowthPath.chargeApps) {
                    put("chainMinBursts",2)
                    put("requiresOwnBurst",app.id == "green")
                    put("chainChargeBp",GrowthPath.charge(engine.rules,app.id,target-1))
                    if (target <= engine.rules.premiumMaxStars)
                        put("nextChainChargeBp",GrowthPath.charge(engine.rules,app.id,target))
                }
            }
            if (target <= engine.rules.premiumMaxStars && app.id in StarEvolution.curves) {
                put("targetStar", target)
                put("rankRequired", GrowthPath.required(target))
                val cost = GrowthPath.units(app.tier, target)
                put("voucherCost", cost)
                put("voucherShort", (cost - s.account.starVouchers).coerceAtLeast(0))
                val eligible = shop.premiumOpen(s,app.id)
                put("eligible",eligible)
                if (engine.rules.growthEdition == 1) {
                    val required = GrowthPath.required(target)
                    val rank = s.appLevels[app.id]
                    put("canUseData", eligible && s.account.credits >= shop.premiumPrice(s,app.id))
                    put("canUseVouchers", eligible && s.account.starVouchers >= cost)
                    put("gate", when {
                        rank == null -> "acquire"
                        eligible -> "ready"
                        required > engine.rankCap(s) -> "player_level"
                        else -> "app_rank"
                    })
                }
            }
            if (app.id in MutationTrials.choices) {
                if (engine.rules.growthEdition == 1) {
                    put("mutationCategory",MutationTrials.choices.getValue(app.id).name)
                    put("mutationPartner",MutationTrials.hasPartner(s,app.id))
                }
                put("mutationRankRequired", GrowthPath.mutationRank)
                put("mutationRankMet", GrowthPath.peak(s, app.id) >= GrowthPath.mutationRank)
                put("mutationSyncsLeft", (2 - s.backup.cloud.syncs).coerceAtLeast(0))
                val remaining = target..engine.rules.premiumMaxStars
                put("unitsToFive", remaining.sumOf { GrowthPath.units(app.tier, it) })
                put("dataToFive", remaining.sumOf { engine.rules.premiumCost(app, it) })
            }
        }
    }

    fun bm(now: Long): String {
        val s = tick(now)
        val a = s.account
        val r = engine.rules
        return buildJsonObject {
            put("state", snap(s, now))
            put("offlineBonus", bonusJson(engine.offlineBonus(s, now)))
            put("data", a.credits)
            put("vouchers", a.starVouchers)
            putJsonArray("packs") { offers.packs.forEach { p -> add(buildJsonObject { put("id", p.id); put("data", p.data); put("gets", packGets(s, p)); put("won", p.won) }) } }
            put("firstData", firstData(s))
            put("firstTopUpMultiplier", FIRST_TOP_UP_MULTIPLIER)
            // The legacy banner shows the largest bonus available in the catalog.
            put("firstBonusCap", offers.packs.maxOf { offers.dataReceived(it, first = true) - it.data })
            put("baseWon", offers.baseWonPerData)
            put("starterProductId", offers.starterProductId)
            put("rookieProductId", offers.rookieProductId)
            putJsonObject("passProductIds") {
                put("month", offers.monthlyProductId)
                SpeedPass.entries.forEach { put(it.name, it.productId) }
            }
            putJsonObject("passValues") {
                put("month", passValueJson(offers.passValue(r)))
                SpeedPass.entries.forEach { put(it.name, passValueJson(offers.passValue(r, it))) }
            }
            put("starterLeftMs", starterLeftMs(s, now)); put("starterWon", offers.starterWon); put("starterData", offers.starterData)
            put("voucherData", offers.voucherValue(r))
            if (r.growthEdition == 1) {
                put("starterVouchers", offers.introUnits(r))
                put("rookieVouchers", offers.introUnits(r))
                put("rookieNow",offers.rookieNow)
                put("rookieDaily",offers.rookieDaily)
                put("rookieDays",offers.rookieDays)
                putJsonObject("starterItemCounts") {
                    for ((item, n) in offers.starterTickets) put(item.name,n)
                }
            }
            put("starterValue", offers.starterValue(r))
            put("starterValueX", offers.valueX(offers.starterValue(r), offers.starterWon))
            putJsonArray("starterTickets") { offers.starterTickets.forEach { (k, v) -> add(buildJsonObject { put("label", k.label); put("n", v) }) } }
            put("rookieOpen", rookieOpen(s, now))
            put("rookieDaysLeft", (offers.rookieDays - (dayOf(now) - a.installDay)).toInt().coerceAtLeast(0))
            put("rookieBought", a.rookieDay >= 0)
            put("rookieDay", if (a.rookieDay >= 0) rookieDayNo(s, now) + 1 else 0)
            put("rookieCanClaim", a.rookieDay >= 0 && rookieDayNo(s, now) in 0 until offers.rookieDays && a.rookieClaimDay < dayOf(now))
            put("rookieWon", offers.rookieWon); put("rookieValue", offers.rookieValue(r))
            put("rookieValueX", offers.valueX(offers.rookieValue(r), offers.rookieWon))
            putJsonArray("items") {
                CreditItem.entries.forEach { c -> add(buildJsonObject {
                    ItemContract.offer(engine,shop,s,c,now)?.let { put("itemOffer",it.json()) }
                    put("id", c.name); put("label", c.label); put("price", c.price); put("left", shop.shopLeft(s, c, now)); put("tickets", a.tickets[c] ?: 0)
                }) }
            }
            putJsonArray("ads") { AdSlot.entries.forEach { ad -> add(buildJsonObject { put("id", ad.name); put("label", ad.label); put("left", shop.adsLeft(s, ad, now)); put("daily", ad.daily); if (ad == AdSlot.Battery) put("cells", r.batteryAdCells) }) } }
            put("passActive", shop.passActive(s, now))
            put("passDaysLeft", (((a.passUntil - now).coerceAtLeast(0) + 86_399_999L) / 86_400_000L).toInt())   // a pass bought today reads 30
            put("passUntil", a.passUntil.takeIf { it > now } ?: 0)
            put("passRenews", a.passRenews && a.passUntil > now)
            put("passExpiryEstimated", a.playPassManaged && a.passUntil > now)
            put("speedPass", a.speedPass?.name ?: "")
            speedBenefits(s, now)?.let { put("activeSpeedPass", it) }
            if (a.passDay >= dayOf(now)) a.passDailyPaidData?.let { put("passTodayData", it) }
            put("speedDaysLeft", (((a.speedPassUntil - now).coerceAtLeast(0) + 86_399_999L) / 86_400_000L).toInt())
            put("boostLeftMin", ((a.boostUntil - now).coerceAtLeast(0) / 60_000L).toInt())
            put("overclockLeftMin", ((a.overclockUntil - now).coerceAtLeast(0) / 60_000L).toInt())
            put("backupBoost", a.backupBoost)
            putJsonArray("premium") {
                s.appLevels.keys.map { Catalog.app(it) }.sortedByDescending { it.tier * 100 + it.order }.forEach { app ->
                    val stars = a.stars(app.id)
                    add(buildJsonObject {
                        put("id", app.id); put("name", app.name); put("tier", app.tier); put("stars", stars); put("max", r.premiumMaxStars)
                        put("open", shop.premiumOpen(s, app.id)); put("price", if (stars < r.premiumMaxStars) shop.premiumPrice(s, app.id) else 0)
                        if (r.starMode != StarMode.Off && !s.challengeBoard) with(StarEvolution) { describe(s, app.id) }
                        put("permille", r.premiumPermille(stars)); put("voucherOk", if (r.starMode.path)
                            shop.voucherCost(s, app.id)?.let { it <= a.starVouchers } == true else stars < r.voucherMaxStars)
                        with(StarContract) { display(r,s,app.id) }
                        if (r.starMode.path && !s.challengeBoard) putRankPath(s, app)
                        if (home == null) StarContract.offer(r,shop,s,app.id)?.let { put("starOffer",it.json(s)) }
                    })
                }
            }
            // 30-day board: today's check-in day, the streak, what each day pays
            put("streak", a.streak)
            put("today", shop.attendanceDay(s, now))
            put("graceNow", shop.attendanceGrace(s, now))
            put("claimedToday", a.attendDay >= dayOf(now))
            putJsonArray("board") {
                r.attendanceBoard.indices.forEach { index -> add(buildJsonObject {
                    val d = shop.attendanceReward(s, now, index + 1)
                    put("data", d.data); put("vouchers", d.starVouchers); d.title?.let { put("title", it) }
                    putJsonArray("tickets") { d.tickets.forEach { (k, v) -> add(buildJsonObject { put("id", k.name); put("label", k.label); put("n", v) }) } }
                }) }
            }
            putJsonArray("missions") {
                meta.missionsFor(now).forEach { m -> add(buildJsonObject { put("id", m.name); put("label", m.label); put("goal", m.goal); put("now", minOf(m.goal, meta.missionProgress(s, m, now))) }) }
            }
            putJsonObject("incomeRewards") {
                put("warp", shop.warpQuote(s).json())
                if (s.level >= engine.rules.bestDoubleFrom && s.bestSwipe.signum() > 0)
                    put("bestDouble", IncomeRewards.contextual(engine, s, s.bestSwipe, r.adLevelCap).json())
                returnOffer(s, now)?.let {
                    put("offlineDouble", IncomeRewards.contextual(engine, s, shop.offlineAdExtra(it.paid), r.adLevelCap).json())
                }
            }
            put("missionsDone", meta.missionsDone(s, now))
            put("missionsClaimed", s.account.missionDay >= dayOf(now))   // screen: today's mission payout already taken
            put("missionReward", r.missionCredits)
            put("titles", JsonArray(a.titles.map { JsonPrimitive(it) }))
        }.toString()
    }

    /** Everything the pull-down shade and its sheets show (screens-v1 Shade · Shop · Upgrade · Deck · Reset). */
    fun panel(now: Long): String {
        val s = tick(now)
        val r = engine.rules
        val fb = s.backup.lv(BackupItem.FastBoot)
        val lo = r.levelCeil(s.level, fb)
        val hi = r.levelCeil(s.level + 1, fb)
        val filesNow = engine.backupFilesExact(s)
        val progress = if (hi > lo) ((s.runEarned - lo).max(BigInteger.ZERO) * BigInteger.valueOf(1000) / (hi - lo)).toInt().coerceIn(0, 1000) else 1000
        return buildJsonObject {
            put("state", snap(s, now, filesNow))
            if (home != null) put("challenge", challengeState(s, now))
            val nextActivePrice = engine.upgradeOrder(s).filter { engine.canRank(s, it) }.minOfOrNull { engine.upgradePrice(s, it) }
            putJsonObject("upgradeAll") {
                val can = nextActivePrice != null && s.wallet >= nextActivePrice
                val saving = if (can && home == null && engine.upgradeSaving(s).second == 0) engine.wantedApp(s) else null
                put("canBuy", can && saving == null)
                saving?.let { put("savingFor", it.id) }
                amount("shortfallP", nextActivePrice?.minus(s.wallet)?.max(BigInteger.ZERO) ?: BigInteger.ZERO)
            }
            val book = home ?: s
            val collected = CollectionRewards.owned(book).filter(Catalog::hasApp).sorted()
            putJsonObject("book") {
                put("owned", collected.size)
                put("collectedIds", JsonArray(collected.map(::JsonPrimitive)))
                put("total", Catalog.forRules(mainEngine.rules).size)
                put("medals", AppMedals.json(book)); put("medalCount", AppMedals.total(book))
                putJsonArray("milestones") {
                    CollectionRewards.milestones.forEach { (at, reward) ->
                        if (at > Catalog.forRules(mainEngine.rules).size) return@forEach
                        add(buildJsonObject {
                            put("at", at)
                            putJsonObject("reward") {
                                put("data", reward.data); put("pieces", reward.pieces); put("vouchers", reward.vouchers)
                            }
                            put("claimed", at in book.account.claimedBook)
                        })
                    }
                }
            }
            putJsonObject("cosmetics") {
                put("pieces", book.account.pieces)
                putJsonArray("items") {
                    Cosmetics.offer(book, now).forEach { offer ->
                        val item = offer.item
                        add(buildJsonObject {
                            put("id", item.id); put("kind", item.kind.id); put("cost", offer.cost)
                            put("available", offer.available); put("rarity", item.rarity.id); put("season", item.season)
                            put("archive", offer.archive); put("featured", offer.featured); put("rotation", offer.rotation)
                            put("revealed", offer.revealed); offer.revealAt?.let { put("revealAt", it) }
                            offer.endsAt?.let { put("endsAt", it) }
                            put("owned", item.id in book.account.ownedCosmetics)
                            put("equipped", book.account.equippedCosmetics[item.kind.id] == item.id)
                        })
                    }
                }
            }
            put("levelProgress", progress)
            amount("nextLevelP", hi)
            put("growth", growth(book, now))
            putJsonObject("timedIncomeRewards") {
                put("birthday", IncomeRewards.quote(engine, s, 10_000, engine.rules.swipeLevelCap).json())
                put("call", IncomeRewards.quote(engine, s, 1_000, engine.rules.swipeLevelCap).json())
                if (GrowthProgress.active(s, now, engine.rules)) {
                    put("mega", IncomeRewards.quote(engine, s, 2_000, engine.rules.swipeLevelCap).json())
                    if (engine.rules.megaBurstBonusPilot) put("megaCapPermille", engine.rules.megaBurstBonusPermille)
                }
            }
            putJsonObject("prestige") {
                amount("files", s.backup.filesExact)
                amount("filesNow", filesNow)
                amount("gb", s.backup.cloud.gbExact)
                amount("gbNow", engine.cloudGbExact(s, now))
                amount("filesLifetime", s.backup.lifetimeExact)
                amount("gbLifetime", s.backup.cloud.lifetimeExact)
                put("resetActiveMs", s.runActiveMs)
                put("resetGoalMs", 0L)
                put("resetCadenceReady", engine.resetCadenceReady(s))
                put("syncActiveMs", s.cycleActiveMs)
                put("syncGoalMs", 0L)
                put("syncCadenceReady", engine.syncCadenceReady(s, now))
                if (engine.rules.progressionV3) put("syncEntryLevel", engine.syncEntryLevel(s))
            }
            put("bestChain", s.bestChain)
            put("deckSizeBonusPermille", engine.deckSizeBonus(s.active.size)); put("deckSlotPermille", engine.rules.deckSlotPermille); put("deckFourthPermille", engine.rules.deckFourthPermille); put("minSlots", engine.minSlots(s))
            put("maxSlots", engine.maxSlots(s))
            put("sets", engine.activeSets(s))
            val forecast = ActionForecast(engine, s)
            amount("deckPower", engine.shownPower(s, forecast.power))
            bestDeckOf(s)?.let { o -> putJsonObject("deckBest") { put("apps", JsonArray(o.apps.map(::JsonPrimitive))); put("permille", o.permille) } }
            val income = s.appLevels.keys.associateWith { engine.appIncomePerMinute(s, it) }
            val ranks = income.values.distinct().sorted().withIndex().associate { (rank, value) -> value to rank + 1 }
            putJsonArray("apps") {
                Catalog.forRules(r).sortedWith(compareBy({ it.tier }, { it.order })).forEach { a ->
                    val owned = a.id in s.appLevels
                    val open = engine.unlocked(s, a.id)
                    if (!owned && !open && r.appUnlockLevel(a) > s.level + 40 && a.minResets > s.backup.resets) return@forEach
                    add(buildJsonObject {
                        put("id", a.id); put("name", a.name); put("tier", a.tier)
                        put("region", a.region.label); put("cat", a.category.label)
                        if (r.starMode != StarMode.Off && !s.challengeBoard) with(StarEvolution) { describe(s, a.id) }
                        with(StarContract) { display(r,s,a.id) }
                        put("owned", owned); put("active", a.id in s.active); put("open", open)
                        put("unlockLevel", r.appUnlockLevel(a)); put("minResets", a.minResets)
                        if (a.gameExpansion) put("resetsRemaining", (a.minResets - engine.paidFactoryResets(s)).coerceAtLeast(0))
                        if (home == null && (owned || open)) (if (owned) s else engine.asBought(s, a.id))?.let { with -> engine.deckOffer(with, a.id)?.let { putDeckOffer(with, a.id, it) } }
                        if (owned) {
                            val lv = s.appLevels[a.id] ?: 1
                            put("level", lv)
                            val rate = income.getValue(a.id)
                            if (r.starMode.path && !s.challengeBoard) putRankPath(s, a)
                            put("incomeScore", ranks.getValue(rate))
                            put("incomePerMinShort", short(rate))
                            val price = engine.upgradePrice(s, a.id)
                            amount("price1", price)
                            putJsonObject("nextUpgrade") {
                                put("stage", lv)
                                put("nextStage", if (engine.canRank(s, a.id)) lv + 1 else lv)
                                amount("goalP", price)
                                put("progressPermille", GrowthProgress.progressPermille(s.wallet, price))
                                amount("clearGainP", engine.upgradeEarnGain(s, a.id, BigInteger.ONE))
                                val (appGain, deckGain) = forecast.upgradeGain(a.id)
                                amount("gainPerMin", appGain)
                                amount("deckPowerDelta", engine.shownPower(s, forecast.power + deckGain) - engine.shownPower(s, forecast.power))
                                put("canBuy", engine.canRank(s, a.id) && s.wallet >= price)
                            }
                            put("price10", big(engine.upgradeCost(s, a.id, 10)))
                            put("maxN", engine.upgradeMax(s, a.id).second)
                            put("nextMilestone", r.nextAppMilestone(lv, a) ?: 0)
                            if (r.progressionV3) r.nextAppMilestone(lv, a)?.let { next ->
                                putJsonObject("nextStep") {
                                    put("rank", next); put("remaining", next - lv)
                                    if (r.deepSteps) {
                                        val bigStep = Progression.next(maxOf(lv,99),emptyList(),50)
                                        if (bigStep != null) {
                                            put("majorRank",bigStep)
                                            put("majorMultPermille",r.appMilestonePermille(a,bigStep,s.backup))
                                            put("majorWithinCap",bigStep<=engine.rankCap(s))
                                        }
                                    }
                                    put("multPermille", r.appMilestonePermille(a, next, s.backup))
                                    if (next == r.earlyAppStep(a)) put("categorySynergyPct", r.earlyAppSynergy(a, next))
                                }
                            }
                            val (rs, cs) = engine.synergy(s, a.id)
                            put("synRegion", rs); put("synCat", cs)
                            put("pro", a.id in s.pro)
                            put("proLevel", engine.proLevel(s, a.id))
                            if (a.id !in s.pro && Catalog.proLevel.containsKey(a.id)) put("proPrice", big(engine.proPrice(s, a.id)))
                        } else if (open) putAppQuote(this, s, a.id)
                    })
                }
            }
            put("proMultiplier", r.proMultiplier)
            put("eventSlots", engine.eventSlots(s))
            val today = now / 86_400_000L
            put("dnd", buildJsonObject {
                put("equipped", EventCard.Dnd in s.equipped)
                put("left", engine.rules.dndPerDay - if (s.dndDay >= today) s.dndUses else 0)
                put("activeMs", (s.dndUntil - now).coerceAtLeast(0))
            })
            putJsonArray("cards") {
                EventCard.entries.forEach { c ->
                    add(buildJsonObject {
                        put("id", c.name); put("unlockLevel", c.unlockLevel); put("open", s.level >= c.unlockLevel)
                        put("owned", c in s.events); put("equipped", c in s.equipped); put("price", big(r.cardPrice(c)))
                    })
                }
            }
            putJsonArray("assists") {
                Assist.entries.forEach { x ->
                    val owned = s.assist(x)
                    add(buildJsonObject {
                        put("id", x.name); put("unlockLevel", x.unlockLevel); put("open", s.level >= x.unlockLevel)
                        if (x==Assist.Board && engine.rhythmOn(s)) put("forecastBonusPermille",50)
                        put("lv", owned); put("max", engine.assistMax(s,x)); put("price", big(r.assistPrice(x, owned)))
                    })
                }
            }
            put("canReset", home == null && s.level >= engine.resetLevelFor(s))
            put("syncLevel", engine.syncEntryLevel(s))
            put("canSync", engine.canSync(s, now))
            put("syncMinResets", r.syncMinResets)
            put("gbNow", engine.cloudGbNow(s, now))
            put("gb", s.backup.cloud.gb)
            put("syncs", s.backup.cloud.syncs)
            putJsonArray("cloudShop") {
                CloudItem.entries.filter { engine.cloudVisible(it) && (it.pack == null || it.pack in Catalog.packs) }.forEach { c ->
                    add(buildJsonObject {
                        put("id", c.name); put("label", c.label); put("lv", s.backup.cloud.lv(c)); put("max", c.max)
                        val exact = engine.cloudPriceExact(s, c)
                        val open = engine.cloudOpen(s, c)
                        put("price", exact.legacyPrestige()); put("open", open); put("minSyncs", c.minSyncs)
                        amount("priceExact", exact)
                        put("repeatable", engine.cloudRepeats(s, c))
                        put("canBuy", open && s.backup.cloud.gbExact >= exact)
                        if (home == null && open && s.backup.cloud.lv(c) < Int.MAX_VALUE) putCloudUpgradeEffects(s, c)
                    })
                }
            }
            put("files", s.backup.files)
            put("resets", s.backup.resets)
            put("everResets", engine.paidFactoryResets(s))   // a sync puts resets back to 0, not this
            if (r.gameExpansion) put("lifetimeResets", engine.paidFactoryResets(s))
            if (home == null) engine.appsToRebuy(s).takeIf { it.size >= 2 }?.let { ids -> putJsonObject("rebuy") {
                put("apps", JsonArray(ids.map(::JsonPrimitive))); amount("cost", ids.fold(BigInteger.ZERO) { sum, id -> sum + engine.appPrice(s, id) })
            } }
            if (home == null && s.backup.resets > 0) resetBuys(s, now)?.let { put("resetBuys", it) }
            putJsonArray("backupShop") {
                BackupItem.entries.filter(engine::backupVisible).forEach { b ->
                    add(buildJsonObject {
                        put("id", b.name)
                        if (b==BackupItem.Board && engine.rhythmOn(s)) put("forecastBonusPermille",50)
                        put("label", if (r.progressionV3 && b == BackupItem.Fever) "피버 지속·수입" else b.label)
                        put("lv", s.backup.lv(b)); put("max", engine.backupMax(s, b))
                        put("price", engine.backupPrice(s, b)); put("open", engine.backupOpen(s, b)); put("minResets", b.minResets)
                        val exact = engine.backupPriceExact(s, b)
                        amount("priceExact", exact)
                        put("repeatable", engine.backupRepeats(s, b))
                        put("canBuy", engine.backupOpen(s, b) && s.backup.filesExact >= exact)
                    })
                }
            }
        }.toString()
    }

    fun saveState(): GameState = home ?: state
    fun save(): String = SaveCodec.encode(saveState())

    fun saveChecked(): String = SaveCodec.encode(saveState(), checked = true)

    fun mainBatteryStatus(now: Long): BatteryStatus = mainEngine.batteryStatus(saveState(), now)

    /** The clock was corrected ([TrustedClock.confirm]): the save follows it and a ranked run keeps the seconds it has left. */
    fun retime(step: ClockStep) {
        playback = null
        val parked = home
        if (parked == null) state = mainEngine.tick(state, step.from).follow(step) else {
            home = mainEngine.tick(parked, step.from).follow(step)
            if (ranked == null) state = state.follow(step.copy(whole = true))
            rankedAt += step.to - step.from
            if (challengeEnds > 0) challengeEnds += step.to - step.from
        }
    }

    // ---- 업적 · 칭호 · 일일 도전 (18 meta-and-ops) -------------------------------------------------------------

    /** Main game parked while a ranked run is played; saves always write the main game. */
    private var home: GameState? = null
    private var challengeEnds = 0L
    /** The ranked run on the board, on the player's own growth: the daily challenge or the weekly contest. */
    private var ranked: RankedPlay? = null
    private var rankedAt = 0L
    private fun rankedMs(play: RankedPlay, now: Long) = (now - rankedAt).coerceAtLeast(play.moves.lastOrNull()?.atMs ?: 0L)
    private fun power(build: GameState): Int = RankedBuild.power(RankedBuild.engine(), build)
    private var keptText = ""
    private var kept: GameState? = null
    private fun kept(s: GameState): GameState? {
        val text = s.account.rankBuild
        if (text != keptText) { keptText = text; kept = if (text.isEmpty()) null else runCatching { RankedBuild.decode(text) }.getOrNull() }
        return kept
    }
    /** The strongest growth so far, now or before a reset: rankings are fought with this one. */
    private fun rankBuild(s: GameState): GameState {
        val now = RankedBuild.of(s)
        val old = kept(s) ?: return now
        return if (power(old) > power(now)) old else now
    }
    /** Remembers [before] when an action (reset, sync, another deck) leaves the player weaker than that. */
    private fun keepBest(before: GameState, after: GameState): GameState {
        if (after.level >= before.level && after.active == before.active && after.equipped == before.equipped &&
            after.backup.cloud.syncs == before.backup.cloud.syncs) return after
        val build = RankedBuild.of(before)
        val was = power(build)
        if (was <= power(RankedBuild.of(after)) || was <= (kept(before)?.let(::power) ?: 0)) return after
        return after.withAccount { it.copy(rankBuild = RankedBuild.encode(build)) }
    }
    /** League this player's next first run of a week would land in ([RankLeague]). */
    fun rankLeague(): Int = RankLeague.of(power(rankBuild(home ?: state)))
    private fun JsonObjectBuilder.putRankBuild(s: GameState) {
        val build = rankBuild(s)
        val points = power(build)
        val league = RankLeague.of(points)
        put("deck", deckJson(build)); put("power", points); put("face", RankedBuild.face(build))
        put("kept", build === kept)   // stronger than the growth in play right now
        if (build === kept) put("nowPower", power(RankedBuild.of(s)))
        put("league", league); put("leagueFrom", RankLeague.opensAt(league)); put("leagueNext", RankLeague.opensAt(league + 1))
    }
    private fun deckJson(s: GameState) = buildJsonArray {
        s.active.forEach { id -> add(buildJsonObject { put("id", id); put("name", Catalog.app(id).name); put("level", s.appLevels.getValue(id)); put("stars", s.account.stars(id)) }) }
    }

    private fun startRanked(play: RankedPlay, main: GameState, now: Long) {
        playback = null
        home = main.copy(lastActiveSwipeAt = -1)
        ranked = play
        rankedAt = now
        state = play.state
    }

    private fun movesJson(play: RankedPlay) = buildJsonArray {
        play.moves.forEach { m -> add(buildJsonObject { put("rowId", m.rowId); put("atMs", m.atMs) }) }
    }

    private fun challengeState(s: GameState, now: Long) = buildJsonObject {
        put("active", true)
        put("endsAt", challengeEnds)
        put("remainingMs", (challengeEnds - now).coerceAtLeast(0))
        put("batteryUnlimited", true)
        putJsonArray("deck") {
            s.active.forEach { id ->
                add(buildJsonObject {
                    put("id", id); put("name", Catalog.app(id).name); put("level", s.appLevels.getValue(id))
                })
            }
        }
    }

    private fun challengeRuleJson(rule: ChallengeRule) = buildJsonObject {
        put("id", rule.id)
        put("descriptionKey", rule.descriptionKey)
        put("swipes", rule.swipeLimit)
        put("league", "L1")
        put("maxWeeklyPointsPerDay", ChallengeRule.MAX_WEEKLY_POINTS)
        put("rawUnit", rule.rawUnit)
    }

    /** Uses a key and opens today's rule on the player's own deck for 60 seconds. */
    fun challengeStartV2(now: Long): String {
        val rejection = when {
            home != null -> "active"
            dayOf(now) != dayOf(now + 60_000) -> "utc_close"
            state.account.keysUsed(dayOf(now)) >= 2 -> "keys"
            else -> null
        }
        if (rejection != null) return buildJsonObject { put("ok", false); put("reason", rejection) }.toString()
        val main = tick(now).withAccount { it.copy(challengeDay = dayOf(now), challengeKeys = if (it.challengeDay == dayOf(now)) it.challengeKeys + 1 else 1) }
        val play = DailyPlay(dayOf(now), rankBuild(main))
        startRanked(play, main, now)
        challengeEnds = now + play.runMs
        return buildJsonObject {
            put("ok", true)
            put("endsAt", challengeEnds)
            put("rule", challengeRuleJson(play.rule))
            put("state", rankedSnap(play, now))
        }.toString()
    }

    private fun achGoal(s: GameState, a: Achievement): Pair<Long, Long> {
        fun st(k: Stat) = s.account.stats[k.name] ?: 0L
        return when (a) {
            Achievement.FirstReset -> st(Stat.Resets) to 1L
            Achievement.FirstSync -> st(Stat.Syncs) to 1L
            Achievement.LastApp -> (if (Catalog.apps.maxBy { it.unlockLevel }.id in s.appLevels) 1L else 0L) to 1L
            Achievement.Chain10 -> st(Stat.BestChain) to 10L
            Achievement.Wave9 -> st(Stat.BestWave) to 9L
            Achievement.Spam1000 -> st(Stat.SpamCleared) to 1_000L
            Achievement.Crash100 -> st(Stat.CrashRestarts) to 100L
            Achievement.Pro10 -> s.pro.size.toLong() to 10L
            Achievement.Streak30 -> s.account.streak.toLong() to 30L
        }
    }

    /** Achievements with progress, held titles, 꾸미기 조각 and today's challenge keys. */
    @Synchronized
    fun meta(now: Long): String {
        val cfg = dungeonConfig?.takeIf { home == null && ranked == null }
        val s = home ?: engine.tick(state, now).let { if (cfg == null) it else Dungeon.current(it,now,cfg) }.also { state = it }
        return buildJsonObject {
            if (cfg != null && s.account.dungeon!!.high >= cfg.levels.values.minOrNull()!!)
                put("dungeon",Dungeon.list(engine,s,cfg))
            putJsonArray("achievements") {
                Achievement.entries.forEach { a -> val (v, g) = achGoal(s, a)
                    add(buildJsonObject { put("id", a.name); put("title", a.title); put("pieces", a.pieces); put("got", a.title in s.account.titles); put("now", minOf(v, g)); put("goal", g) }) }
            }
            put("mastery", SkillBook.json(s.account.skill)); put("masteryLevel", SkillBook.level(s.account.skill))
            put("contest", contestInfo(s, now))
            put("titles", JsonArray(s.account.titles.map { JsonPrimitive(it) }))
            put("growth", growth(s, now))
            put("todayChallengeRule", challengeRuleJson(ChallengeRule.today(now)))
            put("challengeLeague", "L1")   // the kind of the daily board's id
            put("l1Keys", (2 - s.account.keysUsed(dayOf(now))).coerceAtLeast(0))
            put("l1Best", s.account.rankedBestPoints.takeIf { s.account.rankedBestDay == dayOf(now) } ?: 0)
            put("pieces", s.account.pieces)
            amount("dailyPayP", RunPay.quote(shop, s, RunPay.Run.Daily, now)); put("dailyPayLeft", RunPay.left(s, RunPay.Run.Daily, now))
            put("active", home != null); put("endsAt", challengeEnds)
            putRankBuild(s)
        }.toString()
    }

    /** Ends the daily run: the day's best counts and a finished run pays a piece; back to the main game. */
    fun challengeEnd(now: Long): String {
        val play = ranked
        if (play is Contest.Play) return contestEnd(now)
        if (play !is DailyPlay) return buildJsonObject { put("ok", false) }.toString()
        val h = home!!
        val accepted = dayOf(now) == play.day && play.moves.isNotEmpty()
        val points = if (accepted) play.points else 0
        val oldBest = h.account.rankedBestPoints.takeIf { h.account.rankedBestDay == play.day } ?: 0
        home = null
        challengeEnds = 0
        ranked = null
        val paid = if (accepted) RunPay.finish(meta, shop, h, RunPay.Run.Daily, play.tally, play.swipeLimit / 2, now) else null   // a minute is short: half the swipes already are the whole reward
        state = mainEngine.tick(paid?.state?.withAccount {
            it.copy(pieces = it.pieces + 1, rankedBestDay = play.day, rankedBestPoints = maxOf(points, oldBest))
        } ?: h, now)
        val scenes = if (accepted) takeScenes(h, now, "challenge_end") else emptyList()
        return buildJsonObject {
            put("ok", accepted)
            putScenes(scenes)
            put("rule", challengeRuleJson(play.rule))
            put("utcDay", play.day)
            amount("rawScore", play.raw)
            put("weeklyPoints", points)
            put("power", play.power)
            put("rankMoves", movesJson(play))
            put("build", RankedBuild.encode(play.build))
            put("newBest", accepted && points > oldBest)
            put("bestPoints", maxOf(oldBest, points))
            put("piecesGot", if (accepted) 1 else 0)
            paid?.let { putPaid(it) }
            put("pieces", state.account.pieces)
            put("attempt", h.account.challengeKeys)
            put("titleId", h.account.equippedCosmetics["title"] ?: "")
            put("state", snap(state, now))
        }.toString()
    }

    // ---- weekly contest against other players (Contest.kt) ------------------------------------------------------

    private fun JsonObjectBuilder.putPaid(o: RunPay.Paid) { amount("paidP", o.p); putJsonArray("paidGoals") { o.goals.forEach { add(it.name) } } }

    private fun contestInfo(s: GameState, now: Long) = buildJsonObject {
        val week = Contest.week(now)
        put("week", week); put("theme", ContestTheme.of(week).id); put("nextTheme", ContestTheme.of(week + 1).id)
        put("swipes", Contest.SWIPES); put("endsAt", Contest.start(week + 1)); put("closesAt", Contest.start(week + 1) - Contest.CLOSE_MS); put("runMs", Contest.RUN_MS)
        put("gainedBest", gainedBest(s, week)); amount("payP", RunPay.quote(shop, s, RunPay.Run.Contest, now)); put("payLeft", RunPay.left(s, RunPay.Run.Contest, now)); putJsonArray("payGoals") { meta.fillable(s, now).forEach { add(it.name) } }
        putRankBuild(s)
        val build = rankBuild(s)
        val deck = LentDeck.of(week)
        if (deck != null) { put("lentDeck", deck.id); putJsonArray("tricks") { deck.tricks.forEach { add(it) } } }
        putJsonArray("kinds") {   // the five apps on the contest board; "lent" ones are not the player's
            (deck?.apps ?: Contest.kinds(build)).forEach { id -> add(buildJsonObject {
                put("id", id); put("name", Catalog.app(id).name); put("stars", if (deck != null) 5 else build.account.stars(id)); if (id !in build.appLevels) put("lent", true)
                if (deck != null) put("unlockLevel", Catalog.app(id).unlockLevel)
            }) }
        }
    }
    /** Most points won by swiping in one ranked run of [week]: the player's entry on the record board. 0 = none yet. */
    private fun gainedBest(s: GameState, week: Long): Int = s.account.contestGained.takeIf { s.account.contestGainedWeek == week } ?: 0

    private fun rankedSnap(play: RankedPlay, now: Long): JsonObject {
        val ms = rankedMs(play, now)
        val current = snap(state, play.at(ms))
        return buildJsonObject {
            current.forEach { (key, value) -> put(key, value) }
            putForecast(state, play.at(ms))
            if (play is Contest.Play) putJsonObject("contest") {
                put("theme", play.theme.id); LentDeck.of(play.week)?.let { put("lentDeck", it.id) }; put("points", play.points); put("power", play.power); put("swipesLeft", play.swipeLimit - play.swipes)
                put("remainingMs", (play.runMs - ms).coerceAtLeast(0))
            } else if (play is DailyPlay) {
                put("challenge", challengeState(state, now))
                putJsonObject("challengeV2") {
                    put("rule", challengeRuleJson(play.rule)); put("swipesLeft", play.swipeLimit - play.swipes)
                    put("weeklyPoints", play.points); put("power", play.power)
                }
            }
        }
    }

    /** What a player needs to read the board ahead: forecast, two-move plan, pattern note, combo. */
    private fun JsonObjectBuilder.putForecast(s: GameState, now: Long) {
        putRhythm(engine,s,now)
        put("refillMatchCount",engine.rules.previewCount)
        // Rows an app has already called up come before the forecast.
        if (s.pattern.isNotEmpty()) putJsonArray("nextPattern") { s.pattern.filter(Catalog::hasApp).take(5).forEach { add(it) } }
        if (s.pattern.isEmpty()) putJsonArray("nextRefill") {
            for (offset in 0..(if (engine.rhythmOn(s)) 4 else 1)) engine.forecast(s,offset)?.let { add(JsonPrimitive(it)) }
        }
        put("spamHeatPermille",if (s.rows.count { it.kind==RowKind.Spam } >= 3) 100 else 0)
    }

    /** Parks the main game and opens this week's contest. [practice] deals another board of the same week; ranking is the host's job. */
    fun contestStart(now: Long, practice: Boolean = false): String {
        val week = Contest.week(now)
        val reason = when {
            home != null -> "active"
            Contest.week(now + Contest.RUN_MS) != week -> "week_close"
            else -> null
        }
        if (reason != null) return buildJsonObject { put("ok", false); put("reason", reason) }.toString()
        val main = tick(now)
        val play = Contest.Play(week, rankBuild(main), if (practice) 1 + now % 1_000_000 else 0)
        startRanked(play, main, now)
        return buildJsonObject { put("ok", true); put("info", contestInfo(main, now)); put("state", rankedSnap(play, now)) }.toString()
    }

    private fun rankedSwipe(play: RankedPlay, rowId: Long, now: Long): String {
        val ms = rankedMs(play, now)
        val before = state
        val was = play.points
        val over = play.over(ms)
        val o = play.swipe(rowId, ms, visuals = true)
        if (o == null) return buildJsonObject {
            put("ok", false); put("reason", if (!over) "gone" else if (play is DailyPlay) "challenge_limit" else "contest_over")
            put("state", rankedSnap(play, now))
        }.toString()
        state = play.state
        val body = outcome(o, play.at(ms), before, emptyList(), null)
        return buildJsonObject {
            body.forEach { (key, value) -> if (key != "state") put(key, value) }
            if (play is Contest.Play) put("contestPoints", play.points - was)
            val judged = (body["state"] as? JsonObject)?.get("judge")
            put("state", JsonObject(rankedSnap(play, now) + (if (judged == null) emptyMap() else mapOf("judge" to judged))))
        }.toString()
    }

    private fun rankedFever(play: RankedPlay, now: Long): String {
        val started = play.fever(rankedMs(play, now))
        state = play.state
        return buildJsonObject {
            put("ok", started)
            put("state", rankedSnap(play, now))
            if (started) putJsonArray("beats") { add(buildJsonObject { put("t", "fever_start") }) }
        }.toString()
    }

    /**
     * Back to the main game with the build and the move list the server replays. Taking part is paid ([RunPay]), the place is not. [counted]: the
     * host opened this run on the server, so its swiped points may enter the week's record. Practice never does.
     */
    fun contestEnd(now: Long, counted: Boolean = false): String {
        val play = ranked as? Contest.Play ?: return buildJsonObject { put("ok", false) }.toString()
        val main = home!!
        ranked = null
        home = null
        val was = gainedBest(main, play.week)
        val best = if (counted && !play.isPractice) maxOf(was, play.gained) else was
        val paid = RunPay.finish(meta, shop, main, RunPay.Run.Contest, play.tally, play.swipeLimit, now)
        state = mainEngine.tick(if (best > was) paid.state.withAccount { it.copy(contestGainedWeek = play.week, contestGained = best) } else paid.state, now)
        return buildJsonObject {
            put("ok", play.swipes > 0); put("week", play.week); put("theme", play.theme.id); put("points", play.points); put("power", play.power)
            put("swipes", play.swipes); put("gained", play.gained); put("gainedBest", best); put("gainedNew", best > was)
            putPaid(paid)
            put("parts", buildJsonArray { play.parts.forEach { (id, v) -> add(buildJsonObject { put("id", id); put("count", v.first); put("points", v.second) }) } })
            // Do not offer a practice seed to the host for official replay.
            if (!play.isPractice) put("moves", movesJson(play))
            put("build", RankedBuild.encode(play.build)); put("titleId", main.account.equippedCosmetics["title"] ?: "")
            put("state", snap(state, now))
        }.toString()
    }

    private fun economy(active: BigInteger = BigInteger.ZERO, offline: BigInteger = BigInteger.ZERO, capped: BigInteger = BigInteger.ZERO) =
        buildJsonObject {
            put("activeP", big(active)); put("offlineP", big(offline)); put("cappedP", big(capped))
        }

    private fun act(
        now: Long, offline: Boolean = false, prestige: String? = null,
        operation: String? = null, operationId: String? = null,
        cloudUpgrade: CloudUpgradeSelection? = null, failureReason: String? = null,
        confirmedItem: CreditItem? = null,
        quoted: ((GameState) -> BigInteger)? = null, f: (GameState) -> GameState,
    ): String {
        val before = tick(now)
        val quote = quoted?.invoke(before) ?: BigInteger.ZERO
        if (home == null) state = f(before).let { if (it === before) it else keepBest(before, it) }
        val changed = state !== before
        val source = prestige ?: operation ?: "action"
        val paidPrestige = when (prestige) {
            "reset" -> engine.paidFactoryResets(state) > engine.paidFactoryResets(before)
            "sync" -> state.backup.cloud.syncs > before.backup.cloud.syncs
            else -> false
        }
        if (changed && prestige != null) rememberBond(prestige,now)
        if (changed && source == "purchase_complete" && operationId != null) state = miru.purchase(state, operationId)
        val scenes = if (changed) takeScenes(before, now, source) else emptyList()
        return buildJsonObject {
            put("ok", changed)
            if (source == "miru_dare") put("cells",if (changed) 1 else 0)
            if (changed && failureReason == "rank_requote" && operationId != null) {
                put("fromRank", before.appLevels.getValue(operationId))
                put("toRank", state.appLevels.getValue(operationId))
                amount("paidP", before.wallet-state.wallet)
            }
            if (!changed && failureReason != null) put("reason", failureReason)
            putProgress(before, now, if (source == "reward_claimed") "reward" else source, scenes)
            if (changed && (paidPrestige || operation != null))
                put("telemetryEvent", telemetryEvent(source, operationId) {
                    if (source == "upgrade_buy") put("n", (state.account.stats[Stat.Upgrades.name] ?: 0L) -
                        (before.account.stats[Stat.Upgrades.name] ?: 0L))
                    if (source == "reward_claimed") {
                        put("progressClass", rewardProgressClass(operationId))
                        put("pieces", state.account.pieces - before.account.pieces)
                    }
                    if (prestige != null) {
                        put("resets", state.backup.resets)
                        put("syncCount", state.backup.cloud.syncs)
                    }
                })
            if (changed && home == null) {
                if (confirmedItem!=null) putJsonObject("itemReceipt") {
                    val old=before.account
                    val account=state.account
                    put("item",confirmedItem.name)
                    put("dataPaid",old.credits-account.credits)
                    put("dataLeft",account.credits)
                    put("ticketsLeft",account.tickets[confirmedItem] ?: 0)
                    put("ticketsPaid",(old.tickets[confirmedItem] ?: 0)-(account.tickets[confirmedItem] ?: 0))
                    amount("paidP",state.wallet-before.wallet)
                    put("cells",state.energy-before.energy)
                    put("boostUntil",account.boostUntil)
                    put("overclockUntil",account.overclockUntil)
                    put("backupBoost",account.backupBoost)
                }
                if (source == "star_upgrade") putJsonObject("starReceipt") {
                    val id = checkNotNull(operationId)
                    put("app",id)
                    put("from",before.account.stars(id))
                    put("to",state.account.stars(id))
                    put("previous",StarContract.step(engine.rules,id,before.account.stars(id)))
                    put("dataPaid",before.account.credits-state.account.credits)
                    put("vouchersPaid",before.account.starVouchers-state.account.starVouchers)
                    put("dataLeft",state.account.credits)
                    put("vouchersLeft",state.account.starVouchers)
                    with(StarEvolution) { describe(state,id); describeSets(state,engine.rules) }
                    with(StarContract) { display(engine.rules,state,id) }
                }
                if (prestige == "reset" && paidPrestige) {
                    val gb = engine.repeatSyncOfferAfterReset(before, state, now)
                    if (gb.signum() > 0) putJsonObject("syncOffer") { amount("gb", gb) }
                }
                val earned = (state.runEarned - before.runEarned).max(BigInteger.ZERO)
                if (prestige == null && (earned.signum() > 0 || quote.signum() > 0)) {
                    val lost = (quote - earned).max(BigInteger.ZERO)
                    put("economy", if (offline) economy(offline = earned, capped = lost) else economy(active = earned, capped = lost))
                }
                if (prestige != null) putJsonObject("prestigeReceipt") {
                    val factory = prestige == "reset"
                    val old = if (factory) before.backup.filesExact else before.backup.cloud.gbExact
                    val wallet = if (factory) state.backup.filesExact else state.backup.cloud.gbExact
                    val lifetime = if (factory) state.backup.lifetimeExact else state.backup.cloud.lifetimeExact
                    val paid = wallet - old + (cloudUpgrade?.costGb ?: BigInteger.ZERO)
                    amount("paid", paid.max(BigInteger.ZERO))
                    if (cloudUpgrade != null) putJsonObject("cloudUpgrade") {
                        put("id", cloudUpgrade.item.name)
                        put("rank", cloudUpgrade.rankAfter)
                        amount("costGb", cloudUpgrade.costGb)
                        amount("gbLeft", wallet)
                    }
                    put("lifetimeLog10", if (lifetime.signum() > 0) RuleSet.log10(lifetime) else -1.0)
                    put("intervalActiveMs", if (factory) before.runActiveMs else before.cycleActiveMs)
                    if (paid.signum() > 0) put("paidLog10", RuleSet.log10(paid))
                    if (!factory && before.backup.cloud.syncs > 0) before.prestigeRhythm.cycleStartedAt?.let {
                        put("intervalMs", (now - it).coerceAtLeast(0))
                    }
                }
            }
            put("state", snap(state, now))
        }.toString()
    }

    private fun takeScenes(before: GameState, now: Long, source: String, swipe: SwipeOutcome? = null): List<JsonObject> {
        if (home != null) return emptyList()
        val (next, scenes) = miru.take(state, before, now, source, swipe)
        state = next
        return scenes
    }

    private fun JsonObjectBuilder.putScenes(scenes: List<JsonObject>) {
        if (scenes.isNotEmpty()) put("miruScenes", JsonArray(scenes))
    }

    private fun JsonObjectBuilder.putProgress(before: GameState, now: Long, source: String, scenes: List<JsonObject>) {
        if (home == null) ProgressPresentation.levelUp(engine, before, state, now, source)?.let { put("levelUp", it) }
        putScenes(scenes)
    }

    private fun telemetryEvent(kind: String, id: String? = null, extra: JsonObjectBuilder.() -> Unit = {}) =
        buildJsonObject {
            put("kind", kind)
            if (id != null) put("id", id)
            extra()
        }

    // ---- JSON ------------------------------------------------------------------------------------------------

    private fun big(n: BigInteger): JsonElement = JsonPrimitive(n.toString())

    fun row(r: Row, fallbackRegion: Region? = null): JsonObject = buildJsonObject {
        put("id", r.id)
        put("kind", r.kind.name)
        put("count", r.count)
        put("threshold", r.threshold)
        put("merges", r.merges)
        r.app?.let { id ->
            val a = Catalog.app(id)
            put("app", id); put("name", a.name); put("cat", a.category.name); put("tier", a.tier)
        }
        (r.app?.let { Catalog.app(it).region } ?: fallbackRegion)?.let { put("region", it.id) }
        r.event?.let { put("event", it.name); put("label", it.label) }
        r.alert?.let { put("alert", it.name); put("label", it.label) }
    }

    private fun bonusJson(bonus: OfflineBonusStatus): JsonObject = buildJsonObject {
        put("rewardBonusPermille", bonus.rewardBonusPermille)
        put("ultraBonusPermille", bonus.ultraBonusPermille)
        put("ultraWithPassMultiplierPermille", bonus.ultraWithPassMultiplierPermille)
        put("passActive", bonus.passLeftMs > 0)
        put("passLeftMs", bonus.passLeftMs)
        put("ultraActive", bonus.ultraLeftMs > 0)
        put("ultraLeftMs", bonus.ultraLeftMs)
        put("rewardActive", bonus.rewardActive)
        put("multiplierPermille", bonus.multiplierPermille)
    }

    private fun prestigeExchange(s: GameState, files: BigInteger, gb: BigInteger): JsonObject {
        val inventory = s.account.prestigeExchange ?: PrestigeExchangeInventory()
        val stars = s.account.premium.entries.filter { Catalog.hasApp(it.key) && it.value in 1..engine.rules.premiumMaxStars }
            .sortedBy { it.key }
        val count = stars.size + if (inventory.mutation?.app != null) 1 else 0
        return buildJsonObject {
            put("generation", inventory.generation)
            put("resetReleaseLimit", if (s.level >= engine.resetLevelFor(s) && files.signum() > 0) minOf(1, count) else 0)
            put("syncReleaseLimit", if (gb.signum() > 0) count else 0)
            putJsonArray("assignedStars") {
                stars.forEach { (app, rank) -> add(buildJsonObject {
                    put("app", app)
                    put("tier", Catalog.app(app).tier)
                    put("stars", rank)
                }) }
            }
            putJsonArray("starVouchers") {
                inventory.starVouchers.forEach { voucher -> add(buildJsonObject {
                    put("id", voucher.id)
                    put("tier", voucher.tier)
                    put("stars", voucher.stars)
                    put("targets", JsonArray(PrestigeExchange.starTargets(engine, s, voucher).map(::JsonPrimitive)))
                }) }
            }
            inventory.mutation?.let { right -> putJsonObject("mutation") {
                put("grade", right.grade)
                put("app", right.app?.let(::JsonPrimitive) ?: JsonNull)
                put("active", PrestigeExchange.activeMutation(engine.rules, s) != null)
                if (right.grade == 1) MutationTrials.choices[right.app]?.let { put("category", it.name) }
                if (right.app == null) put("targets", JsonArray(
                    PrestigeExchange.mutationTargets(engine, s, right.grade).map(::JsonPrimitive)))
            } }
            put("researchCostData", PrestigeExchange.researchCost)
            put("researchOffers", JsonArray(PrestigeExchange.researchOffers(engine, s).map(::JsonPrimitive)))
        }
    }

    private fun recoveryJob(s: GameState, now: Long): JsonObject? {
        if (!RecoveryJobs.enabled(engine.rules) || home != null || s.challengeBoard) return null
        val job = s.recoveryJob
        val offer = if (job == null) RecoveryJobs.offer(engine, s, now) else null
        if (job == null && offer == null) return null
        return buildJsonObject {
            put("run", runKey(s))
            if (offer != null) {
                put("status", "offered")
                put("targetApp", offer.target)
                put("choices", JsonArray(offer.kinds.map { JsonPrimitive(it.id) }))
                put("rewardKind", RecoveryJobs.reward(engine.rules).id)
            }
            if (job != null) {
                put("status", when {
                    job.paid != null -> "completed"
                    RecoveryJobs.goalsMet(job) -> "awaiting_payout"
                    else -> "active"
                })
                put("targetApp", job.targetApp)
                put("kind", job.kind.id)
                val reward = job.reward ?: when {
                    job.swapGranted -> RecoveryJobReward.Swap
                    job.paid != null -> RecoveryJobReward.Points
                    else -> RecoveryJobs.reward(engine.rules)
                }
                put("rewardKind", reward.id)
                if (job.kind == RecoveryJobKind.Mixed) {
                    put("bursts", job.bursts)
                    put("categories", job.categories.size)
                } else {
                    put("feverApps", if (RecoveryJobs.goalsMet(job) || (engine.feverActive(s, now) && job.feverUntil == s.feverUntil))
                        job.feverApps.size else 0)
                }
                if (job.swapGranted) put("swapGranted", true)
                if (job.paid != null && reward == RecoveryJobReward.Points) amount("paidP", job.paid)
            }
            put("requiredBursts", RecoveryJobs.requiredBursts)
            put("requiredCategories", RecoveryJobs.requiredCategories)
            put("requiredFeverApps", RecoveryJobs.requiredFeverApps)
        }
    }

    private fun snap(s: GameState, now: Long, filesNow: BigInteger = engine.backupFilesExact(s)): JsonObject = buildJsonObject {
        if (home == null && engine.rules.growthEdition == 1 && !s.challengeBoard) {
            put("growthEdition",1)
            put("readyStarSets", readyStarSets(engine,s))
            nearStarSet(engine,s)?.let { put("nearStarSet",it) }
        }
        if (home == null && engine.rules.starMode.path && !s.challengeBoard) put("appRankCap", engine.rankCap(s))
        if (home == null && engine.rules.starMode == StarMode.PathTen && !s.challengeBoard) put("starPlansAvailable",true)
        if (engine.rules.starMode.hasSets && !s.challengeBoard) with(StarEvolution) { describeSets(s,engine.rules) }
        val main = home ?: s
        val gbNow = if (home == null) engine.cloudGbExact(s, now) else BigInteger.ZERO
        if (home == null) putJsonObject("prestigePayout") {
            val files = if (s.level >= engine.resetLevelFor(s)) engine.resetFilesWithBooster(s, filesNow) else BigInteger.ZERO
            amount("files", engine.applyPrestigePass(s, now, files))
            amount("gb", engine.applyPrestigePass(s, now, gbNow))
        }
        val rhythm = s.prestigeRhythm
        if (home == null && engine.rules.prestigeCarryPilot && s.level < rhythm.wallLevel && rhythm.replayCarryP.signum() > 0)
            putJsonObject("prestigeCarry") {
                put("wallLevel", rhythm.wallLevel)
                amount("remainingP", rhythm.replayCarryP)
            }
        put("telemetry", ProgressPresentation.telemetry(engine, if (ranked == null) s else s.copy(challengeBoard = true), now, gbNow))
        val offers = inbox(s, now, includeActions = true)
        val current = ActionForecast(engine, s)
        val protectedApp = if (home == null) current.protectedApp() else null
        val goalAction by lazy { protectedApp?.let { adviseApp(it, s, now, offers, current) } }
        put("claimables", JsonArray(offers.map { it.json() }))
        recoveryJob(s, now)?.let { put("recoveryJob", it) }
        if (BoardTools.enabled(engine.rules) && home == null && !s.challengeBoard) putJsonObject("boardTools") {
            put("run", runKey(s))
            put("swapEnabled", engine.rules.notificationSwapPilot)
            put("swapUnlocked", s.account.notificationSwapUnlocked)
            put("swapCharge", if (BoardTools.canSwap(engine.rules, s)) 1 else 0)
            putJsonArray("swapPairs") {
                engine.notificationSwapOptions(s).forEach { (first, second, burstContacts) -> add(buildJsonObject {
                    put("first", first)
                    put("second", second)
                    put("burstContacts", burstContacts)
                }) }
            }
            put("spamShieldEnabled", engine.rules.spamShieldPilot)
            put("spamShieldAvailable", BoardTools.shieldAvailable(engine.rules, s, now))
            val moves = BoardTools.shieldMoveEstimate(engine, s, now)
            put("spamShieldHasMoves", moves >= BoardTools.shieldRecommendedMoves)
            put("spamShieldMoveEstimate", moves)
            put("spamShieldLeftMs", if (BoardTools.shieldActive(engine.rules, s, now)) s.account.spamShieldUntil - now else 0)
            put("spamShieldDurationMs", BoardTools.shieldDurationMs)
            val filterRank = s.backup.lv(BackupItem.SpamFilter)
            put("fallSpamScalePermille", BoardTools.spamChainPermille(engine.rules, filterRank))
            if (engine.rules.spamFilterStepsPilot && filterRank < BackupItem.SpamFilter.max) {
                val next = (filterRank.coerceAtLeast(0) / 10 + 1) * 10
                putJsonObject("nextFilterStep") {
                    put("rank", next)
                    put("scalePermille", BoardTools.spamChainPermille(engine.rules, next))
                }
            }
        }
        if (home == null && engine.rules.latePurchaseGoalMoves == 0) LateChainGoals.current(engine, s)?.let { goal ->
            putJsonObject("lateChainGoal") {
                put("app", goal.app)
                put("nextLevel", s.level + 1)
                put("appUnlockLevel", engine.rules.appUnlockLevel(Catalog.app(goal.app)))
                put("qualifyingMoves", goal.qualifyingMoves)
                put("requiredMoves", LateChainGoals.required(engine.rules, s))
                LateChainGoals.afterSync(engine.rules, s)?.let { put("requiredMovesAfterSync", it) }
                put("requiredPhysicalBursts", LateChainGoals.requiredPhysicalBursts)
                amount("quotedP", goal.quotedP)
                goal.targetLevel?.let { put("targetLevel", it) }
                amount("remainingP", LateChainGoals.missingP(engine, s, goal.targetLevel ?: goal.level + 1))
            }
        }
        if (home == null && engine.rules.latePurchaseGoalMoves == 0)
            LateChainGoals.opensAt(engine, s)?.let { put("lateChainGoalOpensAt", it) }
        if (home == null) LatePurchaseGoals.current(engine, s)?.let { goal ->
            putJsonObject("latePurchaseGoal") {
                put("app", goal.app)
                goal.targetRank?.let { put("targetRank", it) }
                put("qualifyingMoves", goal.qualifyingMoves)
                put("requiredMoves", engine.rules.latePurchaseGoalMoves)
                put("requiredPhysicalBursts", LateChainGoals.requiredPhysicalBursts)
                amount("quotedP", goal.quotedP)
                amount("paidP", goal.paidP)
                amount("remainingP", LatePurchaseGoals.remaining(engine, s, goal))
            }
        }
        if (home == null) {
            val bond = s.account.miruBond
            putJsonObject("miruBond") {
                put("hearts",bond.hearts); put("level",bond.level); put("dareStreak",bond.dareStreak)
                putJsonObject("memories") { bond.memories.forEach { (key,at) -> put(key,at) } }
            }
            putJsonObject("miruDareReward") { put("cells",1); put("leftToday",bond.left(now)) }
            putJsonObject("resetAdvice") {
                amount("files",filesNow)
                put("stalled",s.prestigeRhythm.rateRatioPermille()?.let {
                    it <= if (engine.rules.progressionV3) engine.rules.v3ShallowWallRatioPermille else engine.rules.shallowWallRatioPermille
                } ?: false)
                put("expectedSpeedupPermille",engine.resetTimeRatio(s)?.takeIf { it > 0 }?.let { JsonPrimitive(1000000/it) } ?: JsonNull)
            }
            fun times(t: RunTimes) = buildJsonObject {
                put("lv10Ms",t.lv10); put("lv25Ms",t.lv25); put("lv50Ms",t.lv50); put("bestChain",t.bestChain)
            }
            putJsonObject("runRecords") {
                put("current",times(s.runTimes.mark(s)))
                put("previous",s.previousTimes?.let(::times) ?: JsonNull)
            }
            if (engine.rules.choiceBoard) {
                put("bestUpgrade",current.takeUnless { home == null && engine.resetFirst(s, filesNow) }?.bestUpgrade()?.let { action ->
                    val quote = action.json(current)
                    buildJsonObject {
                        put("kind",if (action.kind=="upgrade") "level" else action.kind)
                        put("appId",action.id); put("gainPermille",quote.getValue("gainPerMinPermille"))
                        put("cost",quote.getValue("cost")); put("currency",action.currency); put("n",action.count)
                    }
                } ?: JsonNull)
                val goal = s.boardGoal
                putJsonObject("boardGoal") {
                    put("id",goal.id); put("kind",if (goal.chain==1) "burst" else "chain3")
                    put("target",goal.target); put("progress",goal.progress)
                    putJsonObject("reward") { put("cells",1) }
                }
                if (engine.rules.setPlay != null) putJsonObject("setPlay") {
                    val play = SetPlay.read(engine.rules,s)
                    // Spam stopped so far and how many it takes. The other base sets need nothing beyond deckSynergies.
                    if (play.perk("battery") > 0) { put("guardCount",s.guardWait); put("guardNeed",play.perk("battery")) }
                    if (engine.rules.setPlay != SetBook()) return@putJsonObject
                    put("guardWait",s.guardWait)
                    put("guardRecovery",play.guardRecovery)
                    put("feverExtraMs",play.feverExtraMs)
                    put("forecastSteps",play.forecastSteps)
                    put("followPermille",play.followPermille)
                    put("cascadeReady",s.cascadeReady && play.followPermille>0)
                    if (engine.rules.relayPair && engine.rules.skillPlay && play.forecastSteps>0 && play.followPermille>0)
                        put("relayPair",true)
                }
                if (engine.rules.mutationLinks && home==null && !s.challengeBoard)
                    put("mutationLinks",JsonArray(engine.mutationLinks(s,now).map { it.json() }))
                putForecast(s,now)
            }
            if (engine.rules.starMode.hasSets) putJsonArray("setProgress") {
                for (set in StarEvolution.setsFor(engine.rules)) add(buildJsonObject {
                    val tier = (set.tier(s)+1).coerceAtMost(2)
                    val ranks = set.targets(tier)
                    val missing = ranks.indices.filter { set.members[it] !in s.active || s.account.stars(set.members[it]) < ranks[it] }
                    put("setId",set.id); put("tier",tier); put("owned",ranks.size-missing.size); put("need",ranks.size)
                    put("missingAppIds",JsonArray(missing.map { JsonPrimitive(set.members[it]) }))
                    putJsonArray("missing") {
                        for (index in missing) addJsonObject {
                            val app = set.members[index]
                            put("app", app)
                            put("stars", s.account.stars(app))
                            put("needStars", ranks[index])
                            put("equipped", app in s.active)
                        }
                    }
                })
            }
        }
        put("nextActions", JsonArray(actions(s, now, filesNow, offers, gbNow, current, protectedApp, goalAction)))
        if (home == null && current.deckUpgradeLines.isNotEmpty()) putJsonObject("deckUpgrades") {
            put("run", runKey(s))
            protectedApp?.let { put("goalApp", it) }
            putJsonArray("lines") {
                for (line in current.deckUpgradeLines) add(buildJsonObject {
                    put("id", line.id)
                    val suffix = line.id.substringAfter(':')
                    put("label",Region.entries.find { it.id == suffix }?.label ?: Category.entries.find { it.name == suffix }?.label ?: "All")
                    put("rank", line.rank)
                    put("active", line.active)
                    put("unlockLevel", line.unlockLevel)
                    put("ranksToStep", DeckUpgrades.ranksToStep(line.rank))
                    put("members", JsonArray(line.members.map(::JsonPrimitive)))
                    fun putQuote(key: String, count: Int) {
                        val quote = DeckUpgrades.quote(engine, s, line, count) ?: return
                        val gain = current.scopeGain(quote)
                        putJsonObject(key) {
                            put("count", count)
                            amount("costP", quote.cost)
                            put("affordable", quote.cost <= s.wallet)
                            amount("gainPerMin", gain.max(BigInteger.ZERO))
                            put("gainBasisPoints", if (current.power.signum() <= 0) 0 else
                                (gain.max(BigInteger.ZERO) * BigInteger.valueOf(10_000) / current.power)
                                    .min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt())
                        }
                    }
                    putQuote("next", 1)
                    putQuote("step", DeckUpgrades.ranksToStep(line.rank))
                })
            }
        }
        if (home == null && engine.rules.prestigeExchangePilot && !s.challengeBoard)
            put("prestigeExchange", prestigeExchange(s, filesNow, gbNow))
        if (home == null && engine.rules.mutationTrialPilot && !s.challengeBoard) {
            val mutationOffers = MutationTrials.offers(engine.rules, s)
            val trial = s.account.mutationTrial
            if (trial != null || mutationOffers.isNotEmpty()) putJsonObject("mutationTrial") {
                putJsonArray("offers") {
                    mutationOffers.forEach { offer ->
                        val preview = s.copy(deckMutationPilot = offer)
                        add(buildJsonObject {
                            put("app", offer.appId)
                            put("category", offer.category.name)
                            putJsonArray("categorySynergyChanges") {
                                s.active.forEach { appId ->
                                    val before = engine.synergy(s, appId).second
                                    val after = engine.synergy(preview, appId).second
                                    if (before != after) add(buildJsonObject {
                                        put("app", appId)
                                        put("beforePct", before)
                                        put("afterPct", after)
                                    })
                                }
                            }
                        })
                    }
                }
                put("limit", 30)
                if (trial != null) {
                    put("app", trial.appId)
                    MutationTrials.choices[trial.appId]?.let { put("category", it.name) }
                    put("remaining", trial.remaining)
                    val active = MutationTrials.active(engine.rules, s) != null
                    put("status", when {
                        trial.endedByPrestige -> "expired"
                        trial.remaining <= 0 -> "completed"
                        active -> "active"
                        else -> "paused"
                    })
                } else put("status", "available")
            }
        }
        OpeningRewards.nextAt(s, now, engine.rules)?.let { put("openingRewardNextAt", it) }
        put("openingUpgradeScalePermille", main.openingUpgradeScalePermille ?: 1_000)
        putJsonObject("cosmeticReveal") {
            Cosmetics.seasonOneReveals(main.account, now).forEach { item ->
                putJsonObject(item.id) {
                    put("revealed", Cosmetics.revealed(item, main.account, now))
                    Cosmetics.revealAt(item)?.let { put("revealAt", it) }
                }
            }
        }
        if (engine.rules.progressionV3) putJsonObject("progressionV3") {
            put("spamIntervalSwipes", engine.spamInterval(s))
            put("spamCopyCap", engine.spamCap(s))
            val feverRank = engine.feverLevel(s)
            Progression.next(feverRank, emptyList(), 10)?.takeIf { it <= engine.backupMax(s, BackupItem.Fever) }?.let { rank ->
                putJsonObject("feverNextStep") {
                    put("rank", rank); put("remaining", rank - feverRank)
                    put("extraDurationMs", 1_000); put("extraMultPermille", 100)
                }
            }
            putJsonObject("utilityNextStep") {
                fun step(id: String, current: Int, maxRank: Int, effect: JsonObjectBuilder.(Int) -> Unit) {
                    val next = Progression.next(current, emptyList(), 10)?.takeIf { it <= maxRank } ?: return
                    putJsonObject(id) { put("rank", next); put("remaining", next - current); effect(next) }
                }
                step(BackupItem.SpamFilter.name, s.backup.lv(BackupItem.SpamFilter), BackupItem.SpamFilter.max) { next ->
                    put("spamCopyCap", (engine.rules.spamMax - next / 10).coerceAtLeast(1))
                }
                step(BackupItem.EnergyCap.name, s.backup.lv(BackupItem.EnergyCap), BackupItem.EnergyCap.max) {
                    put("extraCapacity", 2)
                }
                step(CloudItem.QuietHours.name, s.backup.cloud.lv(CloudItem.QuietHours), CloudItem.QuietHours.max) {
                    put("extraIntervalPct", 15)
                }
                step(CloudItem.Recharge.name, s.backup.cloud.lv(CloudItem.Recharge), CloudItem.Recharge.max) {
                    put("extraChargeCutMs", 2_000)
                }
            }
            putJsonObject("appsNextStep") {
                s.active.forEach { id -> s.appLevels[id]?.let { lv ->
                    val app = Catalog.app(id)
                    engine.rules.nextAppMilestone(lv, app)?.let { rank ->
                        putJsonObject(id) {
                            put("rank", rank); put("remaining", rank - lv)
                            put("multPermille", engine.rules.appMilestonePermille(app, rank, s.backup))
                            if (rank == engine.rules.earlyAppStep(app))
                                put("categorySynergyPct", engine.rules.earlyAppSynergy(app, rank))
                        }
                    }
                } }
            }
        }
        val cosmetics = main.account.equippedCosmetics
        putJsonObject("cosmeticLoadout") {
            for (kind in listOf(CosmeticKind.TitleBackground, CosmeticKind.MiruOutfit)) {
                if (kind.id !in cosmetics) put(kind.id, JsonNull)
            }
            cosmetics.forEach { (kind, id) -> put(kind, id) }
        }
        engine.tuning.eventAt(now)?.let { e ->
            putJsonObject("liveEvent") {
                put("id", e.event.id); put("title", e.event.title)
                put("startsAt", e.startAt); put("endsAt", e.endAt); put("leftMs", e.endAt - now)
                put("bonusBp", engine.tuning.bonusBasisPoints(e.event))
                if (e.event.rewardMilliMinutes > 0) {
                    put("reward", IncomeRewards.quote(engine, s, e.event.rewardMilliMinutes, engine.rules.swipeLevelCap).json())
                    put("reserveDeposit", true)
                    put("eligible", GrowthProgress.active(s, now, engine.rules) && maxOf(s.level, s.backup.bestLevel) >= LiveTuning.VETERAN_LEVEL)
                    put("rewardMinutes", e.event.rewardMilliMinutes / 1_000.0)
                    put("descriptionKey", "#live_${e.event.id}_rule")
                }
                if (e.event == LiveEvent.ReturnWeekend) {
                    put("offlineEfficiencyDeltaPercent", engine.offlineEventDelta(s, now))
                    put("minHighestLevel", LiveTuning.VETERAN_LEVEL)
                }
            }
        }
        put("offlineBonus", bonusJson(engine.offlineBonus(s, now)))
        amount("wallet", s.wallet)
        putJsonObject("cloudSync") {
            put("count", main.backup.cloud.syncs)
            amount("gb", main.backup.cloud.gbExact)
        }
        if (main.account.growthReserve.signum() > 0) amount("growthReserve", main.account.growthReserve)
        put("level", s.level)
        putJsonObject("prestigeRhythm") {
            val rhythm = s.prestigeRhythm
            put("activeMs", rhythm.activeMs)
            put("growthRateRatioPermille", rhythm.rateRatioPermille()?.let(::JsonPrimitive) ?: JsonNull)
            val ratio = engine.resetTimeRatio(s)
            put("nextRunTimeRatioPermille", ratio?.let(::JsonPrimitive) ?: JsonNull)
            put("nextRunSpeedPermille", ratio?.takeIf { it > 0 }?.let { JsonPrimitive(1_000_000 / it) } ?: JsonNull)
            put("cycleFileImprovementPermille", rhythm.fileImprovementPermille()?.let(::JsonPrimitive) ?: JsonNull)
            put("cycleFileYieldImprovementPermille", rhythm.fileYieldImprovementPermille()?.let(::JsonPrimitive) ?: JsonNull)
            put("cycleLevelDelta", rhythm.levelImprovement()?.let(::JsonPrimitive) ?: JsonNull)
            put("resetSuggested", engine.resetSuggested(s))
            put("syncSuggested", engine.syncWall(s, now))
        }
        put("maxAppRank", s.appLevels.values.maxOrNull() ?: 0)
        put("ageDays", (dayOf(now) - main.account.growthEpochDay).coerceAtLeast(0))
        putJsonObject("fever") {
            val hasFever = home == null || ranked?.hasFever == true   // the daily challenge has none; the contest runs its own
            val activeMs = if (hasFever) (s.feverUntil - now).coerceAtLeast(0) else 0
            put("gauge", if (hasFever) s.feverGaugeBp / 100 else 0)
            val finished = ranked?.let { it.over(now - it.at(0)) } == true
            put("ready", hasFever && !finished && activeMs == 0L && s.feverGaugeBp >= 10_000)
            put("activeMs", activeMs)
            if (home==null && engine.rules.skillPlay) {
                put("extendedMs",if (activeMs>0) s.feverExtendedMs else 0L)
                put("extensionCapMs",SkillPlay.EXTENSION_CAP)
                put("playbackCapMs",SkillPlay.PLAYBACK_BUDGET)
                put("playbackUsedMs",if (activeMs>0) s.feverPlaybackMs.coerceIn(0L,SkillPlay.PLAYBACK_BUDGET) else 0L)
            }
            put("durationMs", if (activeMs > 0 && s.feverDurationAtStart > 0) s.feverDurationAtStart else engine.feverDurationMs(s))
            put("multPermille", if (activeMs > 0) s.feverMultAtStart else engine.feverMultiplier(s))
            put("level", engine.feverLevel(s))
        }
        put("energy", s.energy)
        (home ?: s).account.profile.let { if (it.picture.isNotEmpty() || it.frame.isNotEmpty()) putJsonObject("look") { put("picture", it.picture); put("frame", it.frame) } }
        put("energyCap", engine.energyCap(s))
        put("powerBankReserve", s.powerBankReserve)
        put("nextChargeAt", s.nextChargeAt)
        put("chargeEveryMs", engine.chargeMs(s))
        if (home == null) putJsonObject("batteryRecovery") {
            val battery = engine.batteryStatus(s, now)
            put("firstDepletedAtMs", battery.firstDepletedAtMs?.let(::JsonPrimitive) ?: JsonNull)
            put("nextCellAtMs", battery.nextCellAtMs?.let(::JsonPrimitive) ?: JsonNull)
            put("fullAtMs", battery.fullAtMs?.let(::JsonPrimitive) ?: JsonNull)
            put("canSwipeNow", battery.canSwipeNow)
            if (protectedApp != null) put("goal", batteryGoal(protectedApp, s, current, goalAction))
        }
        activeSpeedPass(main, now)?.let { put("activeSpeedPass", it) }
        put("now", now)
        put("swipes", s.swipes)
        put("bestSwipe", big(s.bestSwipe))
        put("deck", s.active.size)
        put("slots", engine.maxSlots(s))
        put("resetLevel", engine.resetLevelFor(s))
        firstResetPermille(s)?.let { put("firstResetPermille", it) }
        if (home == null && s.level >= engine.resetLevelFor(s)) putJsonObject("resetProgress") {   // the goal of a long run: how far to the first file, then how many
            put("permille", if (filesNow.signum() > 0) 1000 else (s.runEarned * BigInteger.valueOf(1000) / firstFileAt(s)).toInt().coerceIn(0, 999))
            put("suggested", engine.resetFirst(s, filesNow))
            if (gbNow.signum() > 0 && engine.syncCadenceReady(s, now)) put("sync", true)   // the second layer goes before the first
        }
        put("backupFilesNow", filesNow.legacyPrestige())
        put("files", s.backup.files)
        amount("filesExact", s.backup.filesExact)
        amount("backupFilesNowExact", filesNow)
        amount("gbExact", s.backup.cloud.gbExact)
        amount("gbNowExact", engine.cloudGbExact(s, now))
        if (home != null) put("challenge", challengeState(s, now))
        putJsonArray("rows") { s.rows.forEach { add(row(it)) } }
        if (home == null && s.swipes > 0) {
            val setup = engine.chainSetup(s)
            if (setup != null) putJsonObject("chainSetup") {
                put("atSwipe", s.swipes)
                put("firstId", setup.firstId)
                put("nextId", setup.nextId)
                put("matchIds", JsonArray(setup.matchIds.map(::JsonPrimitive)))
            }
            val run = runKey(s)
            chainReading.cue(s, run, setup)?.let { cue ->
                putJsonObject("chainReading") {
                    put("phase", cue.phase)
                    put("run", run)
                    put("atSwipe", s.swipes)
                    cue.firstId?.let { put("firstId", it) }
                    put("matchIds", JsonArray(cue.matchIds.map(::JsonPrimitive)))
                }
            }
        }
        putJsonArray("deckApps") {
            s.active.forEach { id ->
                add(buildJsonObject {
                    val a = Catalog.app(id)
                    put("id", id); put("name", a.name); put("tier", a.tier); put("level", s.appLevels[id] ?: 1)
                    put("stars", if (s.challengeBoard) 0 else s.account.stars(id))
                    put("upgradePrice", big(engine.upgradePrice(s, id)))
                })
            }
        }
        putJsonArray("shopApps") {
            engine.shopOrder(s).take(6).forEach { a ->
                    add(buildJsonObject {
                        put("id", a.id); put("name", a.name); put("tier", a.tier); put("helps", engine.helpsAtOnce(s, a.id))
                        putAppQuote(this, s, a.id)
                    })
                }
        }
    }

    private fun outcome(
        o: SwipeOutcome, now: Long, before: GameState, scenes: List<JsonObject>, reading: ChainReading.Result? = null,
    ): JsonObject = buildJsonObject {
        put("ok", true)
        if (home == null && engine.rules.starMode == StarMode.PathTen && !before.challengeBoard)
            setHistory.record(runKey(before), o, before.freeSwipes > 0, engine.guideSwipe(before), engine.stageLive(before,now))
        putProgress(before, now, "swipe", scenes)
        reading?.let {
            putJsonObject("chainReadingResult") {
                put("kind", it.kind)
                put("matchIds", JsonArray(it.matchIds.map(::JsonPrimitive)))
            }
        }
        if (home == null) put("telemetryEvent", telemetryEvent("swipe") {
            if (o.beats.any { it is Beat.Swapped }) put("input", "swap")
            val blocked = o.beats.count { it is Beat.SpamBlocked }
            if (blocked > 0) put("autoBlockedSpam", blocked)
            put("firstSwipe", state.account.stats[Stat.Swipes.name] == 1L)
            put("firstBatteryDepleted", before.account.firstBatteryDepletedAtMs == null &&
                state.account.firstBatteryDepletedAtMs != null)
            put("physical", o.beats.count { it is Beat.Burst })
            put("k", o.chain)
            put("waves", 0)
            put("end", o.beats.filterIsInstance<Beat.ChainEnd>().lastOrNull()?.reason?.name?.lowercase() ?: "none")
        })
        if (engine.rules.starMode != StarMode.Off && !before.challengeBoard) putJsonArray("effectSources") {
            for (id in o.effectSources) addJsonObject {
                val set = StarEvolution.setsFor(engine.rules).find { it.id == id }
                o.setGaugeAdded[id]?.let { put("addedGaugeBp", it) }
                if (id == "firewall" && o.guardRefund>0) put("refundedCells",o.guardRefund)
                if (id == "relay" && o.relayDrops>0) put("extraDrops",o.relayDrops)
                if (id == "relay" && o.relaySteps>0) put("extraGoalSteps",o.relaySteps)
                if (id == "cascade" && o.followAddedBeforeScale.signum()>0)
                    amount("followBeforeScaleP",o.followAddedBeforeScale)
                if (id == "relay") amount("addedBeforeScaleP",o.relayAddedBeforeScale)
                if (id == "cascade") amount("addedBeforeScaleP",o.cascadeAddedBeforeScale + (o.setShare[id] ?: BigInteger.ZERO))
                if (id == "ignition") o.setShare[id]?.let { amount("addedBeforeScaleP",it) }
                put("id", id)
                if (id=="counter") {
                    put("kind","combination"); put("unit","gaugeBp"); put("value",engine.rules.counterBp)
                } else if (set != null) {
                    put("kind", "set"); put("tier", set.tier(before)); put("unit", set.unit); put("value", set.amount(before,engine.rules.deepSteps))
                } else {
                    put("kind", "app"); put("stars", before.account.stars(id))
                    StarEvolution.curves[id]?.let { put("unit", it.kind); put("value", StarEvolution.value(before, id)) }
                }
            }
        }
        if (engine.rules.starMode.hasSets && !before.challengeBoard) putJsonArray("setFired") {
            // Only settled sources count. A ready set or a combination alone is not a proc.
            for (set in StarEvolution.setsFor(engine.rules)) {
                if (set.id !in o.effectSources) continue
                val tier = set.tier(before)
                if (tier > 0) addJsonObject {
                    put("setId", set.id)
                    put("tier", tier)
                }
            }
        }
        o.mutationLink?.let { put("mutationLink",it.json()) }
        put("earned", big(o.earned))
        if (state.recoveryJob?.swapGranted == true && before.recoveryJob?.swapGranted != true) {
            put("recoverySwapGranted", true)
        } else if (before.recoveryJob?.paid == null && state.recoveryJob?.paid != null &&
            state.recoveryJob?.reward == RecoveryJobReward.Shield) {
            put("recoveryShieldGranted", true)
        } else if (before.recoveryJob?.paid == null && state.recoveryJob?.paid != null) {
            amount("recoveryPaidP", o.recoveryPaid)
        }
        val reserveChanged = o.reserveAdded.signum() > 0 || o.reserveReleased.signum() > 0 || o.recoveryPaid.signum() > 0
        if (o.lateChainPaid.signum() > 0) amount("lateChainPaidP", o.lateChainPaid)
        // The state already holds the next goal at zero, so the finished count travels with the swipe.
        if (home == null && engine.rules.latePurchaseGoalMoves == 0) LateChainGoals.current(engine, before)?.let { goal ->
            val needed = LateChainGoals.required(engine.rules, before)
            val moves = if (o.lateChainPaid.signum() > 0) needed else o.state.lateChainGoal?.qualifyingMoves ?: 0
            if (moves > goal.qualifyingMoves) putJsonObject("lateChainStep") {
                put("app", goal.app)
                put("level", before.level + 1)
                put("qualifyingMoves", moves)
                put("requiredMoves", needed)
                put("done", o.lateChainPaid.signum() > 0)
            }
        }
        if (o.frontierChainPaid.signum() > 0) amount("frontierChainPaidP", o.frontierChainPaid)
        if (o.prestigeCarryPaid.signum() > 0) amount("prestigeCarryPaidP", o.prestigeCarryPaid)
        if (reserveChanged || o.lateChainPaid.signum() > 0 || o.frontierChainPaid.signum() > 0 || o.prestigeCarryPaid.signum() > 0)
            amount("walletPaid", o.walletPaid)
        if (reserveChanged) {
            amount("growthReserveAdded", o.reserveAdded)
            amount("growthReserveReleased", o.reserveReleased)
        }
        put("chain", o.chain)
        put("overload", false)
        put("capped", big(o.capped))
        if (home == null) put("economy", economy(active = o.walletPaid, capped = o.capped))
        if (engine.tuning.eventAt(now) != null) {
            put("liveEventExtraP", big(o.liveEventExtra))
            put("liveEventExtraPShort", short(o.liveEventExtra))
        }
        val tierMax = o.beats.filterIsInstance<Beat.Burst>().maxOfOrNull { Catalog.app(it.valueApp).tier }
        putFeverBeats(beats = o.beats.map { beat(it, before.lastEarned, tierMax) })
        val snapshot = snap(state,now)
        if (o.judge?.skillGrade!=null && o.fever) playback?.let { put("feverPlaybackToken",it.token) }
        val grade = o.judge?.json()
        if (grade!=null) put("judge",grade)
        if (grade!=null && before.pattern.isEmpty()) put("forecastHit",o.forecastHit)
        if (o.planBonusPermille>0) put("planBonusPermille",o.planBonusPermille)
        if (o.noteCompleted) put("patternCompleted",true)
        if (o.stageBonusPermille>0) put("stageBonusPermille",o.stageBonusPermille)
        put("state",if (grade==null) snapshot else JsonObject(snapshot+("judge" to grade)))
    }

    private fun beat(b: Beat, prevLast: BigInteger, tierMax: Int?): JsonObject = when (b) {
        is Beat.Swapped -> buildJsonObject { put("t", "swapped"); put("upperId", b.upperId); put("lowerId", b.lowerId) }
        is Beat.SpamBlocked -> buildJsonObject { put("t", "spamBlocked"); put("id", b.rowId) }
        is Beat.Swiped -> buildJsonObject {
            put("t", "swiped"); put("id", b.row.id); put("earned", big(b.earned)); put("kind", b.row.kind.name)
            b.row.event?.let { put("event", it.name) }; b.row.alert?.let { put("alert", it.name) }
            // 행운 알림: the multiplier the engine rolled (0 = miss), so the page spins to the real result
            if (b.row.event == EventCard.Lotto) put("x", if (b.earned.signum() > 0 && prevLast.signum() > 0) (b.earned / prevLast).toInt() else 0)
        }
        is Beat.Merged -> buildJsonObject { put("t", "merged"); put("into", row(b.into)); put("from", b.fromId) }
        is Beat.Burst -> buildJsonObject {
            put("t", "burst"); put("row", row(b.row, Catalog.app(b.valueApp).region)); put("chain", b.chain); put("earned", big(b.earned))
            tierMax?.let { put("tierMax", it) }
            b.synergy?.let { synergy ->
                put("synergy", buildJsonObject {
                    put("kind", synergy.kind); put("key", synergy.key); put("mult", (100 + synergy.percent) / 100.0)
                })
            }
            if (b.effects.isNotEmpty()) putJsonArray("effect") { b.effects.forEach { add(JsonPrimitive(it)) } }
            // chips × mult: the engine pays count × value × (1 + chain); the plate shows the two factors.
            put("chips", big(b.earned / BigInteger.valueOf(1L + b.chain)))
        }
        is Beat.Spawn -> buildJsonObject {
            put("t", "spawn"); put("row", row(b.row)); put("slot", b.slot); put("chain", b.chain)
        }
        is Beat.AppSetup -> buildJsonObject {
            put("t", "appSetup"); put("app", b.app); put("nextId", b.nextId)
            put("matchIds", JsonArray(b.matchIds.map(::JsonPrimitive)))
            b.row?.let { put("row", row(it)) }
        }
        is Beat.ChainEnd -> buildJsonObject {
            put("t", "chainEnd"); put("reason", b.reason.name.lowercase()); put("chain", b.chain)
            put("bursts", b.bursts); put("steps", b.steps)
        }
        is Beat.Spawned -> buildJsonObject { put("t", "spawned"); put("row", row(b.row)) }
        is Beat.FreeUpgrade -> buildJsonObject { put("t", "freeUpgrade"); put("app", b.app); put("name", Catalog.app(b.app).name); put("level", b.level) }
        is Beat.LevelUp -> buildJsonObject { put("t", "levelUp"); put("level", b.level) }
        is Beat.Capped -> buildJsonObject { put("t", "capped"); put("lost", big(b.lost)) }
    }
}


private fun rewardProgressClass(kind: String?) = when (kind) {
    "opening" -> "timed"
    "action" -> "action"
    else -> "reward"
}
