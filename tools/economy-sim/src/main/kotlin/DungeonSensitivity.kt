import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Offline upper-bound injections only. Does not implement a dungeon. */
internal class DungeonSensitivity(private val mode: String) {
    private val best = mutableMapOf<String,Int>()
    private val kinds = Category.entries.filter { it != Category.Game }
    private val pairs = kinds.flatMapIndexed { i,a -> kinds.drop(i+1).map { b -> setOf(a,b) } }
    private var paid = -1
    private var amount = BigInteger.ZERO
    private var firstPair = 0
    private var firstSingle = 0

    fun record(s: GameState) {
        for (id in s.appLevels.keys + s.account.collectedApps) {
            if (Catalog.hasApp(id)) best[id] = maxOf(1, GrowthPath.peak(s,id), best[id] ?: 0)
        }
    }

    fun end(engine: Engine, s: GameState, day: Int, tl: Timeline): GameState {
        record(s)
        val groups = best.keys.groupBy { Catalog.app(it).category }
        val counts = kinds.map { groups[it].orEmpty().size }.sorted()
        if (counts[0]+counts[1] >= 5 && firstPair == 0) firstPair = day
        if (counts[0] >= 5 && firstSingle == 0) firstSingle = day
        val build = RankedBuild.of(s).copy(appLevels=best.toMap(), events=emptySet(), equipped=emptyList(),
            assists=emptyMap(), deckUpgrades=null, pro=emptySet())
        val powers = (pairs + kinds.map { setOf(it) }).mapNotNull { pair ->
            val ids = pair.flatMap { groups[it].orEmpty() }
            if (ids.size < 5) return@mapNotNull null
            val deck = ids.sortedWith(compareByDescending<String> { Catalog.app(it).tier }
                .thenByDescending { best[it] }.thenBy { it }).take(5)
            RankedBuild.power(engine,build.copy(active=deck))
        }.sorted()
        val week = (day-1)/7
        var result = s
        val reduced = mode.endsWith("-half")
        val eligible = firstPair > 0 && paid != week && (!reduced || firstSingle > 0)
        val divisor = BigInteger.valueOf(if (reduced) 2 else 1)
        if (eligible && mode in setOf("wallet","wallet-half") && day >= 7 && s.earnRate.signum()>0) {
            val bonus = s.earnRate * BigInteger.valueOf(3) / divisor
            amount += bonus
            result = s.copy(wallet=s.wallet+bonus)
            paid = week
        }
        if (eligible && mode in setOf("files","files-half") && day >= 9 && (!reduced || day >= firstSingle+2) && tl.resetDays.isNotEmpty()) {
            val bonus = engine.backupFilesExact(s) * BigInteger.valueOf(15) / BigInteger.valueOf(100) / divisor
            if (bonus.signum()>0) {
                val n = s.backup.filesExact + bonus
                val cap = BigInteger.valueOf(Long.MAX_VALUE)
                result = s.copy(backup=s.backup.copy(files=n.min(cap).toLong(),filesWide=n.takeIf { it>cap }))
                amount += bonus
                paid = week
            }
        }
        tl.dungeonRows += listOf(day,firstPair,firstSingle,counts[0],counts[0]+counts[1],powers.size,
            powers.firstOrNull() ?: "",powers.lastOrNull() ?: "",amount,powers.joinToString("|")).joinToString(",")
        return result
    }
}
