import com.graviton94.notificationcleaner.core.AdSlot
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.WebSession
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val PRESENTATION_MINUTE = 60_000L
private const val OPENING_LIMIT_MS = 600_000L
private const val SHARED_GAP_MS = 60_000L
private const val PUMP_MS = 700L
private val openingScenes = setOf("alli_tutorial_done", "alli_unlock_event_cards", "alli_unlock_fever")
private val presentationStart = Instant.parse("2026-12-04T00:00:00Z").toEpochMilli()

private data class Arrival(
    val time: Long,
    val method: String,
    val scene: String? = null,
    val tier: String? = null,
    val from: Int = 0,
    val to: Int = 0,
    val unlocks: List<String> = emptyList(),
)

private data class Display(
    val time: Long, val kind: String, val key: String = "", val waitMs: Long? = null, val readyWaitMs: Long? = null,
)
private data class PaceResult(val displays: List<Display>, val deferred: Int, val drainAt: Long?)
private data class GuidedSwipe(val rowId: Long, val ok: Boolean, val physical: Int, val earned: String)
private data class OpeningTrace(val arrivals: List<Arrival>, val swipe: GuidedSwipe)

private class PendingLevel(level: Arrival) {
    val from = level.from
    var to = level.to
    val unlocks = level.unlocks.toMutableSet()
    private var qualifiesAt: Long? = null

    var bannered = false

    fun big(open: Boolean) = if (open) listOf(5, 10, 15).any { from < it && to >= it }
        else to / 5 > from / 5 || unlocks.isNotEmpty()

    fun updated(now: Long, open: Boolean) {
        if (qualifiesAt == null && big(open)) qualifiesAt = now
    }

    fun merge(level: Arrival) {
        to = maxOf(to, level.to)
        unlocks += level.unlocks
    }

    fun waitMs(now: Long, guideDoneAt: Long = 0L) = now - maxOf(requireNotNull(qualifiesAt), guideDoneAt)
}

/** Replays the c3071f9 queue on the input-ready clock. Modal reading time is outside that clock. */
private fun paceOpening(arrivals: List<Arrival>, guideDoneAt: Long, routeTiers: Boolean, onboardingV3: Boolean = false): PaceResult {
    val shown = mutableListOf<Display>()
    val scenes = mutableListOf<Arrival>()
    var pending: PendingLevel? = null
    var openingScenesShown = 0
    var nextPump = Long.MAX_VALUE
    var index = 0
    var lastFull = -SHARED_GAP_MS
    var frozenAtWindow = false
    var deferred = emptySet<String>()
    var remaining = emptySet<String>()
    var drainAt: Long? = null
    var followUpAt = if (onboardingV3) arrivals.firstOrNull { it.to > it.from }
        ?.let { maxOf(SHARED_GAP_MS, it.time) } ?: Long.MAX_VALUE else Long.MAX_VALUE
    val timeLimit = 60 * PRESENTATION_MINUTE

    while (true) {
        val arrivalAt = arrivals.getOrNull(index)?.time ?: Long.MAX_VALUE
        val boundary = if (frozenAtWindow) Long.MAX_VALUE else OPENING_LIMIT_MS
        val now = minOf(arrivalAt, nextPump, boundary, followUpAt)
        if (now >= timeLimit) break
        val open = now < OPENING_LIMIT_MS
        if (!frozenAtWindow && !open) {
            frozenAtWindow = true
            deferred = scenes.mapNotNull(Arrival::scene).toSet()
            remaining = deferred
            if (remaining.isEmpty()) drainAt = now
        }
        while (arrivals.getOrNull(index)?.time == now) {
            val entry = arrivals[index++]
            if (entry.scene == null) {
                pending = pending?.apply { merge(entry) } ?: PendingLevel(entry)
                pending.updated(now, open)
            } else if ((!routeTiers || entry.tier == "full" || !onboardingV3 && entry.scene == "alli_tutorial_done") &&
                (!onboardingV3 || entry.scene != "alli_tutorial_done") &&
                (!entry.scene.startsWith("alli_tutorial_") || entry.scene == "alli_tutorial_done")) {
                scenes += entry
            }
            if (nextPump == Long.MAX_VALUE && (pending != null || scenes.isNotEmpty())) nextPump = now + PUMP_MS
        }
        pending?.updated(now, open)
        if (now == followUpAt) {
            val level = requireNotNull(pending)
            shown += Display(now, "onboarding_followup", "${level.from}->${level.to}")
            pending = null
            lastFull = now
            followUpAt = Long.MAX_VALUE
        }
        if (now != nextPump) continue
        nextPump = now + PUMP_MS
        val level = pending
        if (level == null && scenes.isEmpty()) {
            nextPump = Long.MAX_VALUE
            continue
        }
        if (now < guideDoneAt) continue
        if (onboardingV3 && followUpAt != Long.MAX_VALUE) continue
        val paceOk = now - lastFull >= SHARED_GAP_MS
        if (level != null) {
            if (!level.big(open)) {
                shown += Display(now, "banner", "${level.from}->${level.to}")
                pending = null
            } else if (paceOk) {
                shown += Display(now, "level_screen", "${level.from}->${level.to}", level.waitMs(now), level.waitMs(now, guideDoneAt))
                pending = null
                lastFull = now
            } else if (!level.bannered && SHARED_GAP_MS - (now - lastFull) > 30_000) {
                level.bannered = true
                shown += Display(now, "early_banner", "${level.from}->${level.to}")
            }
        } else if (paceOk && scenes.isNotEmpty() && (!open || openingScenesShown < 3)) {
            val preferred = if (open) scenes.indexOfFirst { it.scene in openingScenes } else -1
            val pick = preferred.coerceAtLeast(0)
            val key = requireNotNull(scenes[pick].scene)
            scenes.removeAt(pick)
            shown += Display(now, "scene", key)
            if (open) openingScenesShown++
            lastFull = now
            if (key in remaining) {
                remaining = remaining - key
                if (remaining.isEmpty()) drainAt = now
            }
        }
    }
    return PaceResult(shown, deferred.size, drainAt)
}

/** Records candidates with their ready-time so responses in the same tick can be grouped. */
private class OpeningPresentationRun(private val payer: Payer, private val seed: Int, private val plan: String) {
    private val engine = Engine(simRules())
    private val game = WebSession(engine, engine.newGame(presentationStart, seed.toLong()), presentationStart)
    private var readyMs = 0L
    private val points = mutableListOf<Arrival>()
    private val scenes = mutableSetOf<String>()

    private fun record(method: String, response: String) {
        val json = Json.parseToJsonElement(response).jsonObject
        for (value in json["alliScenes"]?.jsonArray.orEmpty()) {
            val scene = value.jsonObject
            val id = scene.getValue("id").jsonPrimitive.content
            val key = scene.getValue("key").jsonPrimitive.content
            if (scenes.add(id)) points += Arrival(readyMs, method, scene = key,
                tier = scene["tier"]?.jsonPrimitive?.content ?: "full")
        }
        json["levelUp"]?.jsonObject?.let { level ->
            val from = level.getValue("from").jsonPrimitive.int
            val to = level.getValue("to").jsonPrimitive.int
            val ids = level.getValue("unlocks").jsonArray.map { item ->
                val unlock = item.jsonObject
                "${unlock.getValue("kind").jsonPrimitive.content}:${unlock.getValue("id").jsonPrimitive.content}"
            }
            points += Arrival(readyMs, method, from = from, to = to, unlocks = ids)
        }
    }

    fun play(): OpeningTrace {
        record("snapshot", game.snapshot(presentationStart))
        if (payer.pass) {
            record("buyPass", game.buyPass(payer.speed?.name ?: "month", "presentation-pass", presentationStart))
            record("snapshot", game.snapshot(presentationStart))
        }
        val ads = listOf(AdSlot.CreditBox, AdSlot.Boost, AdSlot.Overclock, AdSlot.Battery, AdSlot.Battery)
        var adUsed = 0
        var nextClaim = 50_000L
        var guidedSwipe: GuidedSwipe? = null
        val visits = if (plan == "continuous") 1 else 4
        val duration = if (visits == 1) 60 * PRESENTATION_MINUTE else 15 * PRESENTATION_MINUTE
        repeat(visits) { visit ->
            val start = presentationStart + visit * 6 * 60 * PRESENTATION_MINUTE
            readyMs = visit * duration
            if (visit > 0) record("offline", game.offline(6 * 60 * PRESENTATION_MINUTE - duration, start))
            var local = 0L
            while (local < duration) {
                readyMs = visit * duration + local
                val now = start + local
                if (payer == Payer.Ads && adUsed < ads.size && readyMs >= (adUsed + 1) * 2 * PRESENTATION_MINUTE) {
                    val slot = ads[adUsed++]
                    record("watchAd", game.watchAd(slot.name, "presentation-ad-$adUsed", now))
                }
                if (readyMs >= nextClaim) {
                    if (game.state.swipes > 0) record("claimAll", game.claimAll(now))
                    nextClaim += 50_000L
                }
                if (game.state.feverGaugeBp >= 10_000) record("fever", game.fever(now))
                val target = if (game.state.swipes == 0) engine.tutorialTarget(game.state, now) else engine.bestTarget(game.state, now)
                if (target != null) {
                    val reply = game.swipe(target, now)
                    if (guidedSwipe == null) {
                        val json = Json.parseToJsonElement(reply).jsonObject
                        guidedSwipe = GuidedSwipe(target, json.getValue("ok").jsonPrimitive.boolean,
                            json["telemetryEvent"]?.jsonObject?.get("physical")?.jsonPrimitive?.int ?: 0,
                            json["earned"]?.jsonPrimitive?.content ?: "0")
                    }
                    record("swipe", reply)
                    // The first available app, then a deck upgrade, with a separate purchase for the first eligible card.
                    val s = game.state
                    Catalog.forRules(engine.rules).firstOrNull { engine.canBuy(s, it.id) }?.let {
                        record("buy", game.buy(it.id, now, equip = true))
                    }
                    val after = game.state
                    after.active.minByOrNull { engine.upgradePrice(after, it) }?.takeIf {
                        after.wallet >= engine.upgradePrice(after, it)
                    }?.let { record("upgrade", game.upgrade(it, now)) }
                    val cardState = game.state
                    EventCard.entries.firstOrNull {
                        it !in cardState.events && it.unlockLevel <= cardState.level && engine.rules.cardPrice(it) <= cardState.wallet
                    }?.let { record("buyEvent", game.buyEvent(it.name, now)) }
                }
                local += 4_500
            }
        }
        return OpeningTrace(points, requireNotNull(guidedSwipe))
    }
}

fun openingPresentation(out: File, seeds: Int) {
    require(simLiveRules && seeds >= 5)
    val cases = listOf("continuous", "visits").flatMap { plan ->
        Payer.entries.flatMap { payer -> (1..seeds).map { seed -> Triple(plan, payer, seed) } }
    }
    val results = cases.parallelStream().map { (plan, payer, seed) ->
        Triple(plan, payer, seed) to OpeningPresentationRun(payer, seed, plan).play()
    }.toList()
    csv(out, listOf("plan", "profile", "seed", "ready_ms", "method", "kind", "from", "to", "keys"),
        results.asSequence().flatMap { (case, trace) -> trace.arrivals.asSequence().filter {
            it.scene != null || it.unlocks.isNotEmpty() || it.to / 5 > it.from / 5
        }.map { row ->
            listOf(case.first, case.second.name, case.third, row.time, row.method, if (row.scene != null) "scene" else "level_screen",
                row.from.takeIf { row.scene == null }, row.to.takeIf { row.scene == null }, row.scene ?: row.unlocks.joinToString("|"))
        } })
    val summaries = mutableListOf<List<Any?>>()
    val displayRows = mutableListOf<List<Any?>>()
    val onboardingRows = mutableListOf<List<Any?>>()
    for ((case, trace) in results) {
        val (plan, payer, seed) = case
        val arrivals = trace.arrivals
        for (policy in listOf("classified", "all_full", "onboarding_v3")) {
            val routeTiers = policy != "all_full"
            val v3 = policy == "onboarding_v3"
            val result = paceOpening(arrivals, guideDoneAt = if (v3) 0 else 60_000L, routeTiers = routeTiers, onboardingV3 = v3)
            val visible = result.displays.filter { it.kind == "scene" || it.kind == "level_screen" || it.kind == "onboarding_followup" }
            val gaps = visible.zipWithNext { a, b -> b.time - a.time }
            check(gaps.all { it >= SHARED_GAP_MS })
            val first = visible.filter { it.time < OPENING_LIMIT_MS }
            check(first.count { it.kind == "scene" } <= 3)
            if (routeTiers) {
                check(visible.count { it.kind == "scene" } <= 8)
                check(requireNotNull(result.drainAt) <= OPENING_LIMIT_MS * 2)
            }
            if (v3) {
                val swipe = trace.swipe
                check(swipe.ok && swipe.physical > 0 && swipe.earned.toBigInteger().signum() > 0)
                val followUp = visible.single { it.kind == "onboarding_followup" }
                check(followUp.time in 60_000L..180_000L)
                val levels = arrivals.filter { it.to > it.from }
                onboardingRows += listOf(plan, payer.name, seed, swipe.rowId, swipe.ok, swipe.physical, swipe.earned,
                    levels.firstOrNull()?.time, levels.firstOrNull { it.unlocks.isNotEmpty() }?.time,
                    levels.firstOrNull { it.time > 0 }?.time,
                    levels.firstOrNull { it.time > 0 && it.unlocks.isNotEmpty() }?.time, followUp.time)
            }
            summaries += listOf(plan, payer.name, seed, policy, first.count { it.kind == "scene" }, first.count { it.kind == "level_screen" },
                visible.count { it.kind == "scene" }, visible.count { it.kind == "level_screen" },
                result.deferred, result.drainAt, gaps.minOrNull())
            displayRows.addAll(result.displays.map {
                listOf(plan, payer.name, seed, policy, it.time, it.kind, it.key, it.waitMs, it.readyWaitMs)
            })
        }
    }
    csv(out.resolveSibling("${out.nameWithoutExtension}-summary.csv"),
        listOf("plan", "profile", "seed", "policy", "scene10", "level10", "sceneTotal", "levelTotal", "deferredAt10", "drainReadyMs", "minFullGapMs"),
        summaries.asSequence())
    csv(out.resolveSibling("${out.nameWithoutExtension}-display.csv"),
        listOf("plan", "profile", "seed", "policy", "readyMs", "kind", "id", "waitMs", "readyWaitMs"), displayRows.asSequence())
    csv(out.resolveSibling("${out.nameWithoutExtension}-onboarding.csv"),
        listOf("plan", "profile", "seed", "guidedRowId", "guidedOk", "guidedPhysical", "guidedEarned", "firstLevelMs",
            "firstUnlockMs", "firstPostHandoffLevelMs", "firstPostHandoffUnlockMs", "followupShownMs"), onboardingRows.asSequence())
}
