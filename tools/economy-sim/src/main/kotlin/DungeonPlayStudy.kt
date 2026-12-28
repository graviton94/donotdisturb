import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Exercise the board with deterministic hint swipes. Keep ordinary play time constant for the
 * paired reward sensitivity; dungeon time is additional and reported as an action count. */
internal class DungeonPlayStudy(private val mode: String) {
    private val config = DungeonRules(halveFiles = mode != "play-full")
    private val best = mutableMapOf<String,Int>()
    private var high = 0
    private var book = DungeonBook()
    private val boardEngine = RankedBuild.engine()
    fun record(s: GameState) {
        high = maxOf(high,s.level,s.backup.bestLevel)
        for (id in s.appLevels.keys + s.account.collectedApps)
            if (Catalog.hasApp(id)) best[id] = maxOf(1,GrowthPath.peak(s,id),best[id] ?: 0)
    }
    fun end(engine: Engine, s: GameState, day: Int, tl: Timeline): GameState {
        record(s)
        val now=(day-1L)*DAY_MS+1000000L
        var main = Dungeon.current(s.withAccount { it.copy(dungeon=book.copy(high=high,peaks=best.toMap())) },now,config)
        book=main.account.dungeon!!
        for ((id,level) in config.levels) {
            if (high<level) continue
            val deck=Dungeon.eligible(main,id).take(config.slots)
            if (deck.isEmpty()) continue
            val done=book.spent[id]?:0
            for (n in done until config.entries) {
                val floor=(1..Dungeon.goals.size).firstOrNull { "$id:$it" !in book.claimed } ?: Dungeon.goals.size
                val target=Dungeon.goals[floor-1]
                val build=Dungeon.build(main,deck)
                val sid="${book.week}-$id-${book.revision}"
                var state=RankedBuild.board(boardEngine,build,DAY_MS,sid.hashCode().toLong())
                var moves=0
                while (moves<config.moves && state.runEarned<target) {
                    val at=DAY_MS+(moves+1)*1000L
                    val row=boardEngine.playHint(boardEngine.tick(state,at),at).id ?: state.rows.first().id
                    state=boardEngine.swipe(state,row,at)?.state ?: break
                    moves++
                }
                val win=state.runEarned>=target
                val bp=(state.runEarned*10000.toBigInteger()/target).min(10000.toBigInteger()).toInt()
                val full=Dungeon.amount(engine,main,config,id,floor)
                val amount=if(win) full else Dungeon.partial(full,bp)
                val token="$id:$floor"
                val bonus=if(win && token !in book.claimed && id in listOf("data","pieces")) BigInteger.ONE else BigInteger.ZERO
                val paid=if(mode=="play-p" && id!="p") BigInteger.ZERO else amount+bonus
                main=Dungeon.pay(main,id,paid)
                book=book.copy(revision=book.revision+1+moves,spent=book.spent+(id to n+1),
                    claimed=if(win) book.claimed+token else book.claimed)
                main=main.withAccount { it.copy(dungeon=book) }
                tl.dungeonRows+=listOf(day,id,floor,moves,bp,if(win)1 else 0,paid,high,deck.size).joinToString(",")
            }
        }
        if(tl.dungeonRows.isEmpty()) tl.dungeonRows += "$day,none,0,0,0,0,0,$high,0"
        return main.withAccount { it.copy(dungeon=null) }
    }
}
