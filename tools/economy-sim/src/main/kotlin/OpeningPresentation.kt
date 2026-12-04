import com.graviton94.notificationcleaner.core.AdSlot
import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.EventCard
import com.graviton94.notificationcleaner.core.WebSession
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val PRESENTATION_MINUTE = 60_000L
private val presentationStart = Instant.parse("2026-12-04T00:00:00Z").toEpochMilli()

/** Records candidates with their ready-time so responses in the same tick can be grouped. */
private class OpeningPresentationRun(private val payer: Payer, private val seed: Int, private val plan: String) {
    private val engine = Engine(simRules())
    private val game = WebSession(engine, engine.newGame(presentationStart, seed.toLong()), presentationStart)
    private var readyMs = 0L
    private val points = mutableListOf<List<Any?>>()
    private val scenes = mutableSetOf<String>()

    private fun record(method: String, response: String) {
        val json = Json.parseToJsonElement(response).jsonObject
        for (value in json["alliScenes"]?.jsonArray.orEmpty()) {
            val scene = value.jsonObject
            val id = scene.getValue("id").jsonPrimitive.content
            val key = scene.getValue("key").jsonPrimitive.content
            if (scenes.add(id)) points += row(method, "scene", key = key)
        }
        json["levelUp"]?.jsonObject?.let { level ->
            val from = level.getValue("from").jsonPrimitive.int
            val to = level.getValue("to").jsonPrimitive.int
            val ids = level.getValue("unlocks").jsonArray.map { item ->
                val unlock = item.jsonObject
                "${unlock.getValue("kind").jsonPrimitive.content}:${unlock.getValue("id").jsonPrimitive.content}"
            }
            if (ids.isNotEmpty() || to / 5 > from / 5) points += row(method, "level_screen", from, to, ids.joinToString("|"))
        }
    }

    private fun row(method: String, kind: String, from: Int? = null, to: Int? = null, key: String = "") =
        listOf(plan, payer.name, seed, readyMs, method, kind, from, to, key)

    fun play(): List<List<Any?>> {
        record("snapshot", game.snapshot(presentationStart))
        if (payer.pass) {
            record("buyPass", game.buyPass(payer.speed?.name ?: "month", "presentation-pass", presentationStart))
            record("snapshot", game.snapshot(presentationStart))
        }
        val ads = listOf(AdSlot.CreditBox, AdSlot.Boost, AdSlot.Overclock, AdSlot.Battery, AdSlot.Battery)
        var adUsed = 0
        var nextClaim = 50_000L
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
                    record("swipe", game.swipe(target, now))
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
        return points
    }
}

fun openingPresentation(out: File, seeds: Int) {
    require(simLiveRules && seeds >= 5)
    val cases = listOf("continuous", "visits").flatMap { plan ->
        Payer.entries.flatMap { payer -> (1..seeds).map { seed -> Triple(plan, payer, seed) } }
    }
    val results = cases.parallelStream().map { (plan, payer, seed) -> OpeningPresentationRun(payer, seed, plan).play() }.toList()
    csv(out, listOf("plan", "profile", "seed", "ready_ms", "method", "kind", "from", "to", "keys"),
        results.asSequence().flatten())
}
