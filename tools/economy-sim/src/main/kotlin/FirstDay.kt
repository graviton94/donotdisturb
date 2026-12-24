import com.graviton94.notificationcleaner.core.*
import kotlinx.serialization.json.*
import java.io.File
import java.math.BigInteger
import kotlin.random.Random

/** How a first-day player swipes and spends. Every step goes through [WebSession], as on the phone. */
internal enum class DayStyle(val label: String) {
    /** Half the swipes are any row, half the hint. "Upgrade all" about every fifth swipe, every app the moment it is affordable. */
    Novice("초보"),
    /** Hint swipes, then one tap on the first suggested action. */
    Follower("추천 한 번씩"),
    /** Hint swipes, takes every suggestion and buys nothing else. */
    Careful("추천만 삼"),
    /** Hint swipes, buys every affordable app first and follows the suggestions with what is left. */
    Collector("앱부터 삼"),
    /** Not a style of its own: the novice's hands with the careful player's shopping, to tell the two apart. */
    NoviceHands("초보 손·추천만 삼"),
    /** Levels the cheap apps to 30 first, then buys everything: what waiting for a high starting level is worth. */
    Hoarder("늦게 삼"),
}

private const val MORNING = 20_797L * 86_400_000L + 9 * 3_600_000L  // a Thursday, 09:00
private const val SWIPE_MS = 4_000L
private const val FEVER_SWIPE_MS = 2_000L
private const val AD_MS = 30_000L
private const val BREAK_MS = 10 * 60_000L  // comes back to ten cells
private const val BATTERY_ADS = 3

internal class FirstDayRun(private val rules: RuleSet, val style: DayStyle, val seed: Long, private val trace: Boolean = false) {
    private val engine = Engine(rules)
    private var now = MORNING
    private val session = WebSession(engine, engine.newGame(now, seed), now)
    private val hand = Random(seed * 7_919 + if (style == DayStyle.NoviceHands) DayStyle.Novice.ordinal else style.ordinal)
    private val novice = style == DayStyle.Novice || style == DayStyle.NoviceHands
    private var state: JsonObject = Json.parseToJsonElement(session.snapshot(now)).jsonObject

    val levels = mutableListOf<Int>()          // after each swipe
    val paid = mutableListOf<BigInteger>()     // P of each swipe
    val states = mutableListOf<GameState>()    // the build before each swipe
    val bought = mutableListOf<Pair<Int, String>>()
    /** Bought apps that made the deck stronger as they came. */
    var helped = 0
        private set
    /** Swipes paid up to the first run's floor, and the P they got. */
    val lifted = mutableListOf<Int>()
    var resetAt: Int? = null
        private set
    var ads = 0
        private set
    var minutes = 0.0
        private set

    val s: GameState get() = session.state
    /** Most swipes between two level-ups before the first reset opens. */
    fun longestWait(): Int { val ups = listOf(0) + levels.indices.filter { levels[it] > (levels.getOrNull(it - 1) ?: 1) }.map { it + 1 }.filter { it <= (resetAt ?: levels.size) }; return ups.zipWithNext { a, b -> b - a }.maxOrNull() ?: 0 }
    fun levelAt(level: Int): Int? = levels.indexOfFirst { it >= level }.takeIf { it >= 0 }?.plus(1)
    fun perSwipe(from: Int, to: Int): Double = paid.subList(from, to).sumOf { it.toBigDecimal() }.toDouble() / (to - from)

    val resets = mutableListOf<Int>()
    private var files = java.math.BigInteger.ONE.negate()

    fun play(swipes: Int): FirstDayRun {
        while (levels.size < swipes) {
            if (!engine.canSwipe(s, now)) { recharge(); continue }
            if (s.feverGaugeBp >= 10_000 && !engine.feverActive(s, now)) read(session.fever(now))
            states += s
            swipe()
            now += if (engine.feverActive(s, now)) FEVER_SWIPE_MS else SWIPE_MS
            if (resetAt == null && s.level >= rules.resetLevel && resetWorks()) resetAt = levels.size
            if (SECOND_RUN && s.level >= rules.resetLevel && resetWorks() && s.backup.resets < 3) {   // go on into the next runs, every backup file spent
                read(session.reset(now)); while (read(session.buyBackup("all", now)) && files != s.backup.filesExact) files = s.backup.filesExact
                resets += levels.size
            }
            spend()
        }
        minutes = (now - MORNING) / 60_000.0
        return this
    }

    /** The reset button on a copy of the game: level, files and all. */
    private fun resetWorks(): Boolean {
        val copy = WebSession(engine, s, now)
        return ok(copy.reset(now)) && copy.state.backup.resets > s.backup.resets   // a reset that pays no file does not count
    }

    /** Ads while the shop has any left, then the phone goes down until ten cells are back. */
    private fun recharge() {
        if (ads < BATTERY_ADS && read(session.watchAd("Battery", "$seed-$ads", now))) { ads++; now += AD_MS } else now += BREAK_MS
        read(session.snapshot(now))
    }

    private fun swipe() {
        val before = s
        val free = if (novice && hand.nextBoolean()) s.rows.random(hand).id else null
        if (free == null || !read(session.swipe(free, now))) {
            val hint = Json.parseToJsonElement(session.hint(now)).jsonObject.getValue("id").jsonPrimitive.long
            check(read(session.swipe(hint, now))) { "refused hint" }
        }
        levels += s.level
        paid += s.runEarned - before.runEarned
        if (s.runEarned == engine.firstRunFloor(before, before.swipes + 1)) lifted += levels.size
        if (trace) println("${levels.size} Lv${s.level} +${short(paid.last())} P${short(s.wallet)} 배터리 ${s.energy} 덱 ${s.active.map { it + s.appLevels[it] }}")
    }

    private fun spend() {
        when (style) {
            DayStyle.Novice -> {
                buyEverything()
                if (hand.nextInt(5) == 0) { read(session.upgradeN("", "all", now)); place() }
            }
            DayStyle.Follower -> follow(1)
            DayStyle.Careful, DayStyle.NoviceHands -> follow(12)
            DayStyle.Hoarder -> if (s.appLevels.values.sortedDescending().take(5).let { it.sum() / it.size } < 30) follow(12) { it != "buy" } else { buyEverything(); follow(12) { it != "buy" } }
            DayStyle.Collector -> { buyEverything(); follow(12) { it != "buy" } }
        }
    }

    private fun buyEverything() {
        while (true) {
            val app = Catalog.forRules(rules).filter { engine.canBuy(s, it.id) }.minByOrNull { engine.appPrice(s, it.id) } ?: break
            val better = engine.asBought(s, app.id)?.let { engine.deckOffer(it, app.id) }?.let { it.after > it.before } == true
            check(read(session.buy(app.id, now)))
            if (better || app.id in s.active) helped++
            bought += levels.size to app.id
        }
        place()
    }

    /** Puts stored apps in the deck while one of them shows ▲. */
    private fun place() {
        repeat(8) {
            val offer = (s.appLevels.keys - s.active.toSet()).mapNotNull { engine.deckOffer(s, it) }
                .filter { it.permille > 0 }.maxByOrNull { it.after } ?: return
            check(read(session.setDeck(offer.apps, now)))
        }
    }

    private fun follow(taps: Int, wanted: (String) -> Boolean = { true }) {
        repeat(taps) {
            val next = (state["nextActions"]?.jsonArray ?: return).map { it.jsonObject }
                .firstOrNull { wanted(it.text("kind")) && it.text("kind") in FREE_KINDS } ?: return
            if (trace) println("   ${next.text("kind")} ${next.text("id")} ${next["n"] ?: ""} +${next["gainPct"]}%")
            if (!tap(next)) return
        }
    }

    private fun tap(action: JsonObject): Boolean {
        val id = action.text("id")
        return read(when (action.text("kind")) {
            "claim" -> session.claimAll(now)
            "upgrade" -> session.upgradeN(id, action["n"]?.jsonPrimitive?.content ?: "1", now)
            "upgradeAll" -> session.upgradeN("", "all", now)
            "buy" -> session.buy(id, now, equip = true).also { if (ok(it)) bought += levels.size to id }
            "pro" -> session.buyPro(id, now)
            "card" -> session.buyEvent(id, now)
            "assist" -> session.buyAssist(id, now)
            else -> {
                val old = action["replaced"]?.jsonPrimitive?.content
                session.setDeck(if (old == null) s.active + id else s.active.map { if (it == old) id else it }, now)
            }
        })
    }

    private fun read(reply: String): Boolean {
        val json = Json.parseToJsonElement(reply).jsonObject
        state = json["state"]?.jsonObject ?: json
        return json["ok"]?.jsonPrimitive?.boolean != false
    }

    private fun ok(reply: String) = Json.parseToJsonElement(reply).jsonObject["ok"]?.jsonPrimitive?.boolean == true
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private companion object {
        /** SIM_SECOND_RUN=1: `first-day-trace` factory resets at the first chance, three times, instead of playing on. */
        val SECOND_RUN = System.getenv("SIM_SECOND_RUN") == "1"
        /** What P or nothing pays for. Stars and mutations cost data or a ticket, and a reset ends the day's run. */
        val FREE_KINDS = setOf("claim", "upgrade", "upgradeAll", "buy", "pro", "card", "assist", "deck")
    }
}

private fun short(p: BigInteger): String = short(p.toDouble())
private fun short(p: Double): String = when {
    p < 1e3 -> "%.0f".format(p); p < 1e6 -> "%.1fK".format(p / 1e3); p < 1e9 -> "%.1fM".format(p / 1e6); else -> "%.1fB".format(p / 1e9)
}

/** `first-day <csv> [seeds] [swipes]`: every style on seeds 1..n. SIM_RULES replaces single numbers. */
fun firstDay(out: File, seeds: Int, swipes: Int) {
    val rules = simRules()
    require(swipes >= 150 && rules.growthEdition == 1)
    val runs = DayStyle.entries.flatMap { style -> (1L..seeds).map { style to it } }.parallelStream()
        .map { (style, seed) -> FirstDayRun(rules, style, seed).play(swipes) }.toList()
    out.absoluteFile.parentFile.mkdirs()
    csv(out, listOf("style", "seed", "level_10", "lv13_at", "lv16_at", "lv19_at", "reset_at", "level_150", "level_174", "p_100_150", "lifted", "ads", "minutes", "deck", "helped", "longest_wait", "bought"),
        runs.asSequence().map { r ->
            listOf(r.style, r.seed, r.levels[9], r.levelAt(13), r.levelAt(16), r.levelAt(19), r.resetAt, r.levels[149], r.levels.getOrNull(173),
                "%.0f".format(r.perSwipe(100, 150)), r.lifted.size, r.ads, "%.0f".format(r.minutes), r.s.active.size, r.helped, r.longestWait(), r.bought.joinToString(" ") { "${it.second}@${it.first}" })
        })
    fun at(xs: List<Int?>): String { val sorted = xs.map { it ?: Int.MAX_VALUE }.sorted()
        fun show(n: Int) = if (n == Int.MAX_VALUE) ">$swipes" else "$n"
        return "${show(sorted[(sorted.size - 1) / 2])} (${show(sorted.first())}~${show(sorted.last())})" }
    val reference = p50(runs.filter { it.style == DayStyle.Careful }.map { it.perSwipe(100, 150) })
    println("style | level-ups per swipe, first 10 | Lv 13 at | within 45 | Lv 16 at | reset at | within 174 | P/swipe 100~150 | of careful | swipes at the floor")
    for ((style, group) in runs.groupBy { it.style }) {
        val p = p50(group.map { it.perSwipe(100, 150) })
        println(listOf("${style.label} (${style.name})", "%.2f".format(group.map { (it.levels[9] - 1) / 10.0 }.average()),
            at(group.map { it.levelAt(13) }), "${group.count { (it.levelAt(13) ?: 999) <= 45 }}/$seeds", at(group.map { it.levelAt(16) }),
            at(group.map { it.resetAt }), "${group.count { (it.resetAt ?: 999) <= 174 }}/$seeds", short(p), "%.0f%%".format(100 * p / reference), "%.0f".format(group.map { it.lifted.size }.average())).joinToString(" | "))
    }
}

/** `first-day-trace <style> <seed> <swipes>`: one player, swipe by swipe. */
fun firstDayTrace(style: String, seed: Long, swipes: Int) {
    val run = FirstDayRun(simRules(), DayStyle.valueOf(style), seed, trace = true).play(swipes)
    println("resets ${run.resets} reset ${run.resetAt} ads ${run.ads} minutes ${run.minutes} bought ${run.bought}")
}
