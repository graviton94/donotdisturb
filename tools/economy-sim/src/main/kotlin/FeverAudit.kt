import com.graviton94.notificationcleaner.core.Catalog
import com.graviton94.notificationcleaner.core.Engine
import java.io.File
import kotlin.random.Random

fun feverAudit(out: File) {
    val engine = Engine(simRules())
    out.parentFile?.mkdirs()
    out.printWriter().use { csv ->
        csv.println("pattern,seed,gauge_at_30_bp,paid_swipes_to_ready,ready_within_60")
        for (pattern in listOf("beginner", "intermediate", "expert")) {
            for (seed in 1L..30) {
                var time = 1_700_000_000_000L
                val random = Random(seed)
                val base = engine.newGame(time, seed)
                val level = when (pattern) {
                    "beginner" -> 1
                    "intermediate" -> 25
                    else -> 80
                }
                val unlocked = Catalog.apps.filter { it.unlockLevel <= level && it.minResets == 0 }
                val deck = (base.active + unlocked.takeLast(5).map { it.id }).distinct().take(engine.maxSlots(base.copy(level = level)))
                var state = engine.setDeck(base.copy(level = level, swipes = engine.rules.firstRunFreeSwipes, runEarned = engine.rules.levelP(level),
                    appLevels = deck.associateWith { 1 }), deck)!!
                var firstReady: Int? = null
                var firstGauge = 0
                repeat(60) { index ->
                    if (index == 30) {
                        time += 30 * 60_000
                        state = engine.tick(state, time)
                        check(state.energy == 30)
                    }
                    val id = when (pattern) {
                        "beginner" -> state.rows.random(random).id
                        "intermediate" -> engine.mergeTargets(state).lastOrNull()?.id ?: state.rows.last().id
                        else -> checkNotNull(engine.bestTarget(state, time))
                    }
                    state = checkNotNull(engine.swipe(state, id, time)).state
                    if (index == 29) firstGauge = state.feverGaugeBp
                    if (state.feverGaugeBp == 10_000 && firstReady == null) firstReady = index + 1
                    time += 500
                }
                csv.println("$pattern,$seed,$firstGauge,${firstReady ?: ""},${firstReady != null}")
            }
        }
    }
}
