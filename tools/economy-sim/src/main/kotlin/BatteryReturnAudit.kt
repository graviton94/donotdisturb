import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.WebSession
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private class FirstDepletion : DailyAudit {
    override val throughDay = 1
    var saved: Pair<GameState, Long>? = null
        private set
    var oldGoalAvailable = false
        private set

    override fun swipe(engine: Engine, before: GameState, outcome: SwipeOutcome, now: Long) {
        if (saved == null && before.energy > 0 && outcome.state.energy == 0 && outcome.state.batteryGoalApp != null) {
            oldGoalAvailable = before.batteryGoalApp != null || engine.openShopApps(before).isNotEmpty()
            saved = Meta(engine).record(outcome.state, outcome, now) to now
        }
    }

    override fun prestige(kind: String, before: GameState, after: GameState, now: Long, gain: Double, stalls: Int, sessions: Int) = Unit
    override fun endDay(day: Int, state: GameState) = Unit
}

private fun parseReturn(value: String) = Json.parseToJsonElement(value).jsonObject
private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

private fun replayReturn(engine: Engine, source: GameState, leftAt: Long, minutes: Int, planned: Boolean): List<Any?> {
    val target = checkNotNull(source.batteryGoalApp)
    val session = WebSession(engine, if (planned) source else source.copy(batteryGoalApp = null), leftAt)
    val away = 15 * 60_000L
    val start = leftAt + away
    val returned = parseReturn(session.offline(away, start))
    val state = returned.getValue("state").jsonObject
    val goal = if (planned) returned["resumeGoal"]?.jsonObject else null
    val locked = !engine.unlocked(session.state, target)
    val actions = state.getValue("nextActions").jsonArray
    val action = goal?.get("nextAction")?.jsonObject ?: actions.firstOrNull()?.jsonObject
    val move = goal?.get("move")?.jsonObject
    val preferredRow = move?.takeUnless { it.text("kind") == "setup" }?.get("rowId")?.jsonPrimitive?.longOrNull
    val first = action?.text("kind")
    val firstId = action?.text("id")
    when (first) {
        "buy" -> session.buy(checkNotNull(firstId), start, equip = true)
        "upgrade" -> session.upgradeN(checkNotNull(firstId), action?.text("n") ?: "1", start)
        "pro" -> session.buyPro(checkNotNull(firstId), start)
        "claim" -> session.claimAll(start)
        "fever" -> session.fever(start)
    }
    var now = start
    var swipes = 0
    var bursts = 0
    var bought = if (target in session.state.appLevels) 0L else null
    val window = if (minutes == 0) 45_000L else minutes * 60_000L
    while (bought == null && now < start + window && (minutes > 0 || swipes < 3)) {
        val current = engine.tick(session.state, now)
        if (engine.canBuy(current, target)) {
            if (parseReturn(session.buy(target, now, equip = true)).getValue("ok").jsonPrimitive.boolean) bought = now - start
            break
        }
        if (!engine.canSwipe(current, now)) {
            now = maxOf(now + 3_000, current.nextChargeAt)
            continue
        }
        val row = (preferredRow?.takeIf { swipes == 0 } ?: engine.tutorialTarget(current, now)) ?: break
        val swipe = parseReturn(session.swipe(row, now))
        check(swipe.getValue("ok").jsonPrimitive.boolean)
        swipes++
        bursts += swipe["beats"]?.jsonArray?.count { it.jsonObject.text("t") == "burst" } ?: 0
        if (engine.canBuy(session.state, target)) {
            if (parseReturn(session.buy(target, now + 3_000, equip = true)).getValue("ok").jsonPrimitive.boolean)
                bought = now + 3_000 - start
            break
        }
        now += 3_000
    }
    return listOf(target, if (minutes == 0) "45s_3swipes" else "15min", if (planned) "goal" else "normal", locked,
        first, firstId, move?.text("kind"), bought, swipes, bursts, session.state.wallet)
}

fun batteryReturnAudit(output: File, seeds: Int) {
    require(screenOnly && simLiveRules && seeds > 0)
    val engine = Engine(simRules())
    val rows = sequence {
        for (input in listOf(InputPolicy.Best, InputPolicy.Novice)) for (seed in 1..seeds) {
            val capture = FirstDepletion()
            playDays(seed.toLong(), 1, DayPlan(), resets = true, payer = Payer.Free, audit = capture, input = input)
            val (state, at) = checkNotNull(capture.saved) { "No saved goal at first depletion for $input/$seed" }
            for (minutes in listOf(0, 15)) for (planned in listOf(false, true))
                yield(listOf(input.name, seed, capture.oldGoalAvailable) + replayReturn(engine, state, at, minutes, planned))
        }
    }
    csv(output, listOf("input", "seed", "old_goal_available", "app", "window", "policy", "locked_at_return", "first_kind", "first_id", "move_kind",
        "purchase_ms", "swipes", "bursts", "end_wallet_p"), rows)
}
