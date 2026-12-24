import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger
import kotlin.random.Random

/** What each way of choosing a row earns, on the same boards: hint, any burst, the best sight-only result. */
object HintStudy {
    @JvmStatic fun main(args: Array<String>) {
        val e = Engine(RuleSet.growthV1().copy(skillPlay = true)); val seeds = args[0].toInt()
        val t0 = 100 * DAY_MS
        for (level in listOf(20, 45, 80)) for (policy in listOf("random", "burst", "hint", "best", "pay")) {
            var sum = 0.0; var bursts = 0; var chains = 0
            for (seed in 1..seeds) {
                val rnd = Random(seed); var now = t0
                val apps = Catalog.apps.filter { it.unlockLevel <= level }.takeLast(6).take(5)
                var s = e.newGame(now, 1000L + seed, Backup(resets = 1, bestLevel = 40)).copy(level = level, energy = 10000)
                s = s.copy(appLevels = s.appLevels + apps.associate { it.id to 10 }, active = apps.map { it.id }.toMutableList())
                val from = s
                repeat(6) { e.swipe(s, s.rows.random(rnd).id, now)?.let { o -> s = o.state }; now += 1500 }
                var got = 0.0
                repeat(40) {
                    now += 2500; s = e.tick(s, now)
                    fun out(id: Long) = e.swipe(s, id, now)
                    val id = when (policy) {
                        "random" -> s.rows.random(rnd).id
                        "burst" -> s.rows.filter { r -> (out(r.id)?.chain ?: 0) > 0 }.let { if (it.isEmpty()) s.rows.random(rnd) else it.random(rnd) }.id
                        "hint" -> e.playHint(s, now).id!!
                        "best" -> e.bestTarget(s, now)!!
                        else -> s.rows.maxBy { r -> out(r.id)?.earned ?: BigInteger.ZERO }.id
                    }
                    val o = e.swipe(s, id, now)!!
                    got += o.earned.toDouble(); if (o.chain > 0) bursts++; chains += o.chain; s = o.state.copy(energy = 10000)
                }
                sum += got
            }
            println("Lv$level $policy avg ${"%.3g".format(sum / seeds)} bursts ${"%.1f".format(bursts / seeds.toDouble())} chain ${"%.1f".format(chains / seeds.toDouble())}")
        }
    }
}
