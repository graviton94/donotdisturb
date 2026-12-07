import com.graviton94.notificationcleaner.core.Backup
import com.graviton94.notificationcleaner.core.BackupItem
import com.graviton94.notificationcleaner.core.Beat
import com.graviton94.notificationcleaner.core.BoardTools
import com.graviton94.notificationcleaner.core.ChainEndReason
import com.graviton94.notificationcleaner.core.Cloud
import com.graviton94.notificationcleaner.core.Engine
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.Rng
import com.graviton94.notificationcleaner.core.Row
import com.graviton94.notificationcleaner.core.RowKind
import com.graviton94.notificationcleaner.core.RuleSet
import com.graviton94.notificationcleaner.core.SwipeOutcome
import com.graviton94.notificationcleaner.core.withAccount
import java.io.File
import java.math.BigInteger

private const val BOARD_TEST_START = 86_400_000L * 60
private const val BOARD_TEST_LEVEL = 58

private fun boardFixture(engine: Engine, deck: List<String>, seed: Long, rank: Int): GameState {
    val base = engine.newGame(BOARD_TEST_START, seed, Backup(resets = 5, bestLevel = BOARD_TEST_LEVEL,
        items = mapOf(BackupItem.SpamFilter to rank), cloud = Cloud(syncs = 2)))
    val rng = Rng(seed)
    val rows = mutableListOf<Row>()
    repeat(base.rows.size) { index ->
        val choices = deck.filterNot { it == rows.lastOrNull()?.app }
        rows += if (index == 3) Row(index + 1L, RowKind.Spam) else
            Row(index + 1L, RowKind.App, choices[rng.next(choices.size)], count = rng.next(3) + 1, threshold = engine.rules.threshold)
    }
    return base.copy(level = BOARD_TEST_LEVEL, runEarned = engine.rules.levelP(BOARD_TEST_LEVEL), rng = rng.seed,
        appLevels = deck.associateWith { 20 }, active = deck, rows = rows, nextId = rows.size + 1L)
        .withAccount { it.copy(notificationSwapUnlocked = true, notificationSwapChargeCycle = 2) }
}

private fun physical(o: SwipeOutcome) = o.beats.count { it is Beat.Burst }

fun boardToolsAudit(out: File, seeds: Int) {
    require(seeds > 0)
    out.mkdirs()
    val live = Engine(RuleSet.live())
    val pilot = Engine(live.rules.copy(notificationSwapPilot = true, spamFilterStepsPilot = true, spamShieldPilot = true))
    val decks = mapOf(
        "mixed" to listOf("memo", "alarm", "dance", "ott", "game_blocks", "game_monster", "career", "jobs"),
        "media" to listOf("dance", "ott", "beat", "edit", "bigo", "joox", "memo", "alarm"),
    )
    val filterRows = mutableListOf<List<Any?>>()
    val swapRows = mutableListOf<List<Any?>>()
    for ((deckId, deck) in decks) for (seed in 1L..seeds.toLong()) {
        for ((mode, engine) in listOf("current" to live, "steps" to pilot, "shield" to pilot)) {
            for (rank in if (mode == "shield") listOf(10) else listOf(0, 10, 20, 30)) {
                var s = boardFixture(engine, deck, seed, rank)
                if (mode == "shield") s = checkNotNull(BoardTools.startShield(engine.rules, s, BOARD_TEST_START))
                val end = BOARD_TEST_START + BoardTools.shieldDurationMs
                val controls = SessionControls(BOARD_TEST_START, end - 1)
                var t = BOARD_TEST_START
                var swipes = 0
                var chain3 = 0
                var chain6 = 0
                var chain9 = 0
                var spamEnds = 0
                var blocked = 0
                var capEnds = 0
                var paid = BigInteger.ZERO
                var capped = BigInteger.ZERO
                while (t < end) {
                    val wait = if (engine.canSwipe(s, t) || s.feverGaugeBp >= 10_000) t else maxOf(s.nextChargeAt, t + 1)
                    t = controls.next(t, 3_000L, wait) ?: break
                    s = engine.startFever(engine.tick(s, t), t)
                    val target = engine.bestTarget(s, t) ?: continue
                    val result = engine.swipe(s, target, t) ?: continue
                    controls.dispatched(t, result)
                    swipes++
                    val bursts = physical(result)
                    if (bursts >= 3) chain3++
                    if (bursts >= 6) chain6++
                    if (bursts >= 9) chain9++
                    val endReason = result.beats.filterIsInstance<Beat.ChainEnd>().lastOrNull()?.reason
                    if (endReason == ChainEndReason.Spam) spamEnds++
                    if (endReason == ChainEndReason.Cap) capEnds++
                    blocked += result.beats.count { it is Beat.SpamBlocked }
                    paid += result.walletPaid
                    capped += result.capped
                    s = result.state
                }
                filterRows += listOf(deckId, seed, mode, rank, swipes, chain3, chain6, chain9, spamEnds, blocked, capEnds, paid, capped)
            }
        }
        var s = boardFixture(pilot, deck, seed, 10)
        val pending = mutableListOf("first", "double")
        for (move in 0..30) {
            val t = BOARD_TEST_START + move * 6_000L
            s = pilot.tick(s, t)
            val normalTarget = pilot.bestTarget(s, t) ?: break
            val ordinary = pilot.swipe(s, normalTarget, t) ?: break
            val pair = pilot.notificationSwapOptions(s).firstOrNull()
            if (pair != null && pending.isNotEmpty()) {
                val compared = pending.filter { it == "first" || pair.burstContacts >= 2 }
                if (compared.isNotEmpty()) {
                    val exchanged = checkNotNull(pilot.swapNotifications(s, pair.first, pair.second, t))
                    for (policy in compared) swapRows += listOf(deckId, seed, policy, true, move, pair.burstContacts,
                        physical(ordinary), physical(exchanged), ordinary.walletPaid, exchanged.walletPaid)
                    pending.removeAll(compared.toSet())
                }
            }
            if (pending.isEmpty()) break
            s = ordinary.state
        }
        for (policy in pending) swapRows += listOf(deckId, seed, policy, false, null, null, null, null, null, null)
    }
    csv(out.resolve("filter.csv"), listOf("deck", "seed", "mode", "filter_rank", "swipes", "physical_3_plus", "physical_6_plus",
        "physical_9_plus", "spam_ends", "auto_blocked", "cap_ends", "paid_p", "capped_p"), filterRows.asSequence())
    csv(out.resolve("swap.csv"), listOf("deck", "seed", "policy", "available", "swipes_before_swap", "burst_contacts", "ordinary_bursts", "swap_bursts",
        "ordinary_p", "swap_p"), swapRows.asSequence())
}
