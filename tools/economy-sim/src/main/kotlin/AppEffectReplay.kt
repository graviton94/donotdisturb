import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.ChainEndReason
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Meta
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.SaveCodec
import java.io.File
import java.math.BigInteger

/** Compare deck choices through actual board play rather than through their score quote. */
fun appEffectReplay(output: File, inputs: List<File>) {
    require(screenOnly && simLiveRules && inputs.isNotEmpty())
    val engine = Engine(simRules())
    val arms = listOf(
        "income" to emptyList(),
        "board" to listOf("maps", "game_jelly", "food", "flash", "pay"),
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
                    playReturn(engine, selected))
            }
        }
    }
    csv(output, listOf("save", "level", "policy", "deck", "forced", "swipes_45s", "paid_p_45s", "swipes_15m",
        "paid_p_15m", "physical_bursts", "physical_3_plus_swipes", "spam_end_swipes", "final_battery"), rows)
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

private fun playReturn(engine: Engine, chosen: GameState): List<Any> {
    val away = 15 * 60_000L
    val start = chosen.lastActiveSwipeAt + away
    val end = start + away
    val controls = SessionControls(start, end)
    val meta = Meta(engine)
    var at = start
    var state = engine.settleOfflineWithBonus(chosen, away, start).state
    var paid = BigInteger.ZERO
    var paid45 = BigInteger.ZERO
    var swipes = 0
    var swipes45 = 0
    var physical = 0
    var triple = 0
    var spam = 0
    while (at < end) {
        val ready = engine.canSwipe(state, at) || state.feverGaugeBp >= 10_000
        at = controls.next(at, 3_000, if (ready) at else state.nextChargeAt) ?: break
        state = engine.startFever(engine.tick(state, at), at)
        val id = state.rows.firstOrNull { it.kind == RowKind.Call }?.id ?: engine.bestTarget(state, at) ?: continue
        val out = engine.swipe(state, id, at) ?: continue
        controls.dispatched(at, out)
        state = meta.record(out.state, out, at)
        swipes++
        paid += out.walletPaid
        if (at - start <= 45_000) {
            swipes45++
            paid45 += out.walletPaid
        }
        val bursts = out.beats.count { it is Beat.Burst }
        physical += bursts
        if (bursts >= 3) triple++
        if (out.beats.any { it is Beat.ChainEnd && it.reason == ChainEndReason.Spam }) spam++
    }
    return listOf(swipes45, paid45, swipes, paid, physical, triple, spam, state.energy)
}
