import com.graviton94.notificationcleaner.core.AppEffectPilot
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.ChainEndReason
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SaveCodec
import java.io.File
import java.math.BigInteger
import kotlin.random.Random

private val boardApps = listOf("maps", "game_jelly", "food", "flash", "pay")
private val replayFields = listOf("swipes_45s", "paid_p_45s", "swipes_15m", "paid_p_15m", "physical_bursts",
    "physical_3_plus_swipes", "spam_end_swipes", "final_battery")

/** Compare deck choices through actual board play rather than through their score quote. */
fun appEffectReplay(output: File, inputs: List<File>) {
    require(screenOnly && simLiveRules && inputs.isNotEmpty())
    val engine = Engine(simRules())
    val arms = listOf(
        "income" to emptyList(),
        "board" to boardApps,
        "return" to listOf("agoda", "ott", "mall", "airbnb", "momo"),
    )
    val rows = sequence {
        for (file in inputs) {
            val saved = SaveCodec.decode(file.readText())
            require(saved.lastActiveSwipeAt >= 0)
            for ((arm, pool) in arms) {
                val forced = pool.filter { it in saved.appLevels }.take(3)
                val deck = fillDeck(engine, saved, forced)
                val selected = checkNotNull(engine.setDeck(saved, deck))
                yield(listOf(file.nameWithoutExtension, saved.level, arm, deck.joinToString("|"), forced.joinToString("|")) +
                    playReturn(engine, selected).metrics)
            }
        }
    }
    csv(output, listOf("save", "level", "policy", "deck", "forced") + replayFields, rows)
}

/** Keep every other app and position fixed, using the best available replacement by the normal score quote. */
fun appEffectSlotReplay(output: File, seeds: Int, inputs: List<File>) {
    require(screenOnly && simLiveRules && seeds > 0 && inputs.isNotEmpty())
    val engine = Engine(simRules())
    val rows = sequence {
        for (file in inputs) {
            val saved = SaveCodec.decode(file.readText())
            require(saved.lastActiveSwipeAt >= 0)
            val forced = boardApps.filter { it in saved.appLevels }.take(3)
            val deck = fillDeck(engine, saved, forced)
            val valuation = engine.deckValuation(saved, BigInteger.valueOf(1_000))
            val replacements = forced.mapNotNull { id ->
                val alternatives = saved.appLevels.keys.filter { it !in deck }.map { other ->
                    other to deck.map { if (it == id) other else it }
                }
                alternatives.maxByOrNull { valuation(it.second) }?.let { id to it }
            }
            for (seed in 0 until seeds) {
                val state = saved.copy(rng = saved.rng xor (seed.toLong() * 0x1E35A7BD3F451F5DL))
                val control = playReturn(engine, checkNotNull(engine.setDeck(state, deck)), trackEffects = true)
                for ((removed, swap) in replacements) {
                    val (replacement, newDeck) = swap
                    val swapped = playReturn(engine, checkNotNull(engine.setDeck(state, newDeck)), trackEffects = true)
                    val common = listOf(file.nameWithoutExtension, saved.level, seed, removed, replacement)
                    yield(common + listOf("keep", deck.joinToString("|")) + control.metrics + control.effectMetrics(removed))
                    yield(common + listOf("replace", newDeck.joinToString("|")) + swapped.metrics + swapped.effectMetrics(removed))
                }
            }
        }
    }
    csv(output, listOf("save", "level", "refill_seed", "removed", "replacement", "arm", "deck") + replayFields +
        listOf("non_fever_free_swipes", "fever_swipes", "app_effect_bursts"), rows)
}

fun jellyRescueReplay(output: File, seeds: Int, inputs: List<File>) {
    require(screenOnly && simLiveRules && seeds > 0 && inputs.isNotEmpty())
    val rules = simRules()
    val baseline = Engine(rules.copy(appEffectRefresh = AppEffectPilot.Off))
    val arms = listOf(AppEffectPilot.Off, AppEffectPilot.Jelly, AppEffectPilot.JellyRescue, AppEffectPilot.JellyGuide)
        .associateWith { Engine(rules.copy(appEffectRefresh = it)) }
    val rows = sequence {
        for (file in inputs) {
            val saved = SaveCodec.decode(file.readText())
            require("game_jelly" in saved.appLevels)
            val deck = fillDeck(baseline, saved, boardApps.filter { it in saved.appLevels }.take(3))
            val decks = mutableMapOf("standard" to deck)
            if ("maps" in deck) {
                val valuation = baseline.deckValuation(saved, BigInteger.valueOf(1_000))
                (saved.appLevels.keys - deck.toSet()).map { app -> deck.map { if (it == "maps") app else it } }
                    .maxByOrNull(valuation)?.let { decks["without_maps"] = it }
            }
            for ((deckMode, apps) in decks) for (input in listOf(InputPolicy.Best, InputPolicy.Novice)) {
                val equipped = checkNotNull(baseline.setDeck(saved, apps))
                for (seed in 0 until seeds) {
                    val start = equipped.copy(rng = equipped.rng xor (seed.toLong() * 0x1E35A7BD3F451F5DL))
                    for ((arm, engine) in arms) {
                        val guideChoices = if (input == InputPolicy.Novice && arm == AppEffectPilot.JellyGuide)
                            listOf(false, true) else listOf(false)
                        for (followGuide in guideChoices) {
                            val audit = JellyReplayAudit()
                            val session = playReturn(engine, start, trackEffects = true, jellyAudit = audit,
                                input = input, inputSeed = seed.toLong() xor 0x52554c4542L, followGuide = followGuide)
                            val label = if (followGuide) "JellyGuideFollow" else arm.name
                            yield(listOf(file.nameWithoutExtension, saved.level, seed, deckMode, input, label, apps.joinToString("|")) +
                                session.metrics + session.effectMetrics("game_jelly") + audit.values())
                        }
                    }
                }
            }
        }
    }
    csv(output, listOf("save", "level", "refill_seed", "deck_mode", "input", "arm", "deck") + replayFields +
        listOf("non_fever_free_swipes", "fever_swipes", "jelly_effect_bursts", "no_immediate_burst_swipes",
            "no_burst_swipes", "longest_no_burst_streak", "jelly_cues", "hinted_rows_swiped", "hinted_pairs_burst"), rows)
}

internal fun Beat.AppSetup.availableOn(s: GameState): Boolean {
    if (s.rows.any { it.kind == RowKind.Call }) return false
    val index = s.rows.indexOfFirst { it.id == nextId }
    return listOf(s.rows.getOrNull(index - 1)?.id, s.rows.getOrNull(index + 1)?.id) == matchIds
}

internal fun Beat.AppSetup.pairBurst(beats: List<Beat>): Boolean {
    val joined = beats.filterIsInstance<Beat.Merged>().firstOrNull { listOf(it.into.id, it.fromId) == matchIds }
    return joined != null && beats.any { it is Beat.Burst && it.row.id == joined.into.id }
}

private class JellyReplayAudit {
    private var stalled = 0
    private var dry = 0
    private var dryStreak = 0
    private var longestDryStreak = 0
    private var cues = 0
    private var followed = 0
    private var completed = 0
    private var pending: Beat.AppSetup? = null

    fun validHint(s: GameState): Long? = pending?.takeIf { it.availableOn(s) }?.nextId

    fun record(engine: Engine, before: GameState, rowId: Long, beats: List<Beat>, bursts: List<Beat.Burst>) {
        if (before.rows.none { it.kind == RowKind.Call } && engine.immediateBurst(before) == null) stalled++
        if (bursts.isEmpty()) {
            dry++
            longestDryStreak = maxOf(longestDryStreak, ++dryStreak)
        } else dryStreak = 0
        pending?.takeIf { it.nextId == rowId }?.let { cue ->
            followed++
            if (cue.pairBurst(beats)) completed++
        }
        pending = beats.filterIsInstance<Beat.AppSetup>().singleOrNull { it.app == "game_jelly" }
        if (pending != null) cues++
    }

    fun values() = listOf(stalled, dry, longestDryStreak, cues, followed, completed)
}

private fun fillDeck(engine: Engine, state: GameState, forced: List<String>): List<String> {
    val size = engine.maxSlots(state).coerceAtMost(state.appLevels.size)
    val valuation = engine.deckValuation(state, BigInteger.valueOf(1_000))
    val picked = forced.take(size).toMutableList()
    repeat(size - picked.size) {
        picked += state.appLevels.keys.asSequence().filter { it !in picked }.maxBy { valuation(picked + it) }
    }
    return picked
}

private data class ReturnReplay(val metrics: List<Any>, val free: Int, val fever: Int, val effects: Map<String, Int>) {
    fun effectMetrics(app: String) = listOf(free, fever, effects[app] ?: 0)
}

private fun playReturn(engine: Engine, chosen: GameState, trackEffects: Boolean = false,
    jellyAudit: JellyReplayAudit? = null, input: InputPolicy = InputPolicy.Best, inputSeed: Long = 0,
    followGuide: Boolean = false): ReturnReplay {
    val away = 15 * 60_000L
    val start = chosen.lastActiveSwipeAt + away
    val end = start + away
    val controls = SessionControls(start, end)
    val meta = Meta(engine)
    val inputRandom = Random(inputSeed)
    var at = start
    var state = engine.settleOfflineWithBonus(chosen, away, start).state
    var paid = BigInteger.ZERO
    var paid45 = BigInteger.ZERO
    var swipes = 0
    var swipes45 = 0
    var physical = 0
    var triple = 0
    var spam = 0
    var free = 0
    var fever = 0
    val effects = mutableMapOf<String, Int>()
    while (at < end) {
        val ready = engine.canSwipe(state, at) || state.feverGaugeBp >= 10_000
        at = controls.next(at, 3_000, if (ready) at else state.nextChargeAt) ?: break
        state = engine.startFever(engine.tick(state, at), at)
        val defaultTarget = manualTarget(engine, state, at, input, inputRandom, prioritizeCall = true)
        val id = (if (followGuide) jellyAudit?.validHint(state) ?: defaultTarget else defaultTarget) ?: continue
        val usedFreeSwipe = state.freeSwipes > 0 && !engine.feverActive(state, at)
        val out = engine.swipe(state, id, at, visuals = trackEffects) ?: continue
        controls.dispatched(at, out)
        val bursts = out.beats.filterIsInstance<Beat.Burst>()
        jellyAudit?.record(engine, state, id, out.beats, bursts)
        state = meta.record(out.state, out, at)
        swipes++
        paid += out.walletPaid
        if (at - start <= 45_000) {
            swipes45++
            paid45 += out.walletPaid
        }
        physical += bursts.size
        if (bursts.size >= 3) triple++
        if (usedFreeSwipe) free++
        if (out.fever) fever++
        if (trackEffects) for (burst in bursts) burst.effects.forEach { effects.merge(it, 1, Int::plus) }
        if (out.beats.any { it is Beat.ChainEnd && it.reason == ChainEndReason.Spam }) spam++
    }
    return ReturnReplay(listOf(swipes45, paid45, swipes, paid, physical, triple, spam, state.energy), free, fever, effects)
}
