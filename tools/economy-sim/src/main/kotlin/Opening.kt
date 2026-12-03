import com.graviton94.notificationcleaner.core.*
import java.io.File

private class OpeningAudit : DailyAudit {
    override val throughDay = 1
    var start = -1L
    private val seen = mutableSetOf<String>()
    val moments = sortedMapOf<Long, MutableList<String>>()
    private var lastObservedAt = 0L

    private fun note(key: String, now: Long) {
        if (seen.add(key) && now > start) moments.getOrPut(now - start) { mutableListOf() } += key
    }

    override fun observe(engine: Engine, state: GameState, now: Long) {
        if (start < 0) start = now
        lastObservedAt = now
        fun note(key: String) = note(key, now)
        for (level in 1..state.level) note("level:$level")
        for (app in Catalog.forRules(engine.rules)) {
            if (engine.unlocked(state, app.id)) note("unlock:${app.id}")
            if (engine.canBuy(state, app.id)) note("affordable:${app.id}")
            val rank = state.appLevels[app.id] ?: continue
            note("bought:${app.id}")
            if (rank > 1) note("upgrade:${app.id}")
            for (step in engine.rules.levelMilestones) if (rank >= step) note("rank:${app.id}:$step")
            if (engine.rules.v3AppCurve && rank >= engine.rules.earlyAppStep(app)) note("early-rank:${app.id}")
        }
        for (card in EventCard.entries) {
            if (state.level >= card.unlockLevel) note("card:${card.name}")
            if (state.level >= card.unlockLevel && state.wallet >= engine.rules.cardPrice(card))
                note("card-affordable:${card.name}")
            if (card in state.events) note("card-bought:${card.name}")
        }
        for (assist in Assist.entries) if (state.level >= assist.unlockLevel) note("assist:${assist.name}")
        for (app in Catalog.apps) if (app.id in state.appLevels && state.level >= engine.proLevel(state, app.id)) {
            note("pro:${app.id}")
            if (app.id in state.pro || state.wallet >= engine.proPrice(state, app.id)) note("pro-affordable:${app.id}")
        }
        for (slot in 1..engine.maxSlots(state)) note("slot:$slot")
        for (at in 1..OpeningRewards.earned(state, now, engine.rules)) note("opening-reward:$at")
    }

    override fun untilInput(engine: Engine, state: GameState, from: Long, to: Long) {
        // The host wakes at openingRewardNextAt even while the player is waiting for a cell.
        var clock = from
        while (true) {
            val next = OpeningRewards.nextAt(state, clock, engine.rules) ?: return
            if (next > to) return
            note("opening-reward:${OpeningRewards.earned(state, next, engine.rules)}", next)
            clock = next
        }
    }
    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) = Unit
    override fun screenAction(action: String, item: String) {
        if (action == "fever") note("fever:first", lastObservedAt)
    }
    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

fun opening(out: File, seeds: Int, minutes: Int = 60, input: InputPolicy = InputPolicy.Best) {
    require(screenOnly)
    out.parentFile?.mkdirs()
    out.printWriter().use { csv ->
        csv.println("seed,elapsed_ms,events")
        for (seed in 1..seeds) {
            val audit = OpeningAudit()
            playDays(seed.toLong(), 1, DayPlan(sessions = 1, sessionMin = minutes, manualFloorMs = 4_500),
                resets = false, audit = audit, input = input)
            for ((time, events) in audit.moments) csv.println("$seed,$time,${events.joinToString("|")}")
        }
    }
}
