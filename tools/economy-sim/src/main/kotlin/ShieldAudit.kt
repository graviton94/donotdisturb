import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

internal data class ShieldTouch(
    val ms: Long, val kind: RowKind, val cell: Boolean, val count: Int, val blocked: Int,
    val gain: BigInteger, val capped: BigInteger, val floor: BigInteger, val energy: Int,
    val fever: Boolean, val ended: Boolean,
    val chain: Int, val feverStart: Boolean,
)

internal object ShieldAudit {
    val fields = listOf("swipes","cells","spam","spam_cells","spam_cells_no_burst","other_cells",
        "burst_moves","bursts","triples","spam_ends","auto_removed","energy_after","fever",
        "p","capped","floor","peak_p","spam_p","fever_p","big_chain_p")

    fun summarize(t: List<ShieldTouch>): List<Any?> {
        val spam = t.filter { it.kind == RowKind.Spam }
        return listOf(t.size,t.count { it.cell },spam.size,spam.count { it.cell },
            spam.count { it.cell && it.count==0 },t.count { it.cell && it.kind!=RowKind.Spam },
            t.count { it.count>0 },t.sumOf { it.count },t.count { it.count>=3 },t.count { it.ended },
            t.sumOf { it.blocked },t.lastOrNull()?.energy,t.count { it.fever },
            t.sumOf { it.gain },t.sumOf { it.capped },t.sumOf { it.floor },t.maxOfOrNull { it.gain } ?: 0,
            spam.sumOf { it.gain },t.filter { it.fever }.sumOf { it.gain },t.filter { it.count>=6 }.sumOf { it.gain })
    }

    fun paired(label: List<Any?>,start: Long,base: List<ShieldTouch>,paid: List<ShieldTouch>): List<List<Any?>> {
        val stop = start + BoardTools.shieldDurationMs
        check(base.takeWhile { it.ms<start } == paid.takeWhile { it.ms<start })
        return listOf("first","shield","after","total").flatMap { phase ->
            listOf("Save" to base,"Rescue" to paid).map { (mode,trace) ->
                val slice = trace.filter { when(phase) {
                    "first" -> it.ms==start
                    "shield" -> it.ms in start until stop
                    "after" -> it.ms>=stop
                    else -> true
                } }
                label + listOf(start,phase,mode) + summarize(slice)
            }
        }
    }
}
