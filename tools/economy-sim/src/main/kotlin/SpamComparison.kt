import com.graviton94.notificationcleaner.core.*
import java.io.File

internal fun spamComparison(input: File,out: File) {
    val rules = simRules()
    require(screenOnly && simLiveRules && rules.commerceTrial && rules.starMode==StarMode.PathTen)
    val files = input.walk().filter { it.name.startsWith("session-") && it.extension=="json" }.sortedBy { it.path }.toList()
    require(files.size==160)
    val window = BoardTools.shieldDurationMs
    val modes = listOf("Save","Suppress","Clear","Combo")
    val rows = files.parallelStream().map { file ->
        val (profile,seed) = file.parentFile.name.split("-")
        val (_,band,_,stamp) = file.nameWithoutExtension.split("-")
        val point = RunPoint(SaveCodec.decode(file.readText()),stamp.toLong())
        val data = mutableListOf<List<Any?>>()
        fun report(rank: Int,mode: String,phase: String,ms: Long?,t: List<ShieldTouch>) {
            data += listOf(profile,seed,band,rank,mode,phase,ms) + ShieldAudit.summarize(t) +
                listOf(4,6,9).map { threshold -> t.count { it.count>=threshold } } +
                listOf(4,6,9).map { threshold -> t.count { it.chain>=threshold } } + t.count { it.feverStart }
        }
        val base = mutableListOf<ShieldTouch>()
        playWindow(Engine(rules),point,"Save",base)
        for (mode in modes.drop(1)) {
            val touch = mutableListOf<ShieldTouch>()
            val result = playWindow(Engine(rules.copy(runSpamTreatment=SpamTreatment.valueOf(mode))),point,"Rescue",touch)
            val start = result.startMs
            report(-1,mode,"session",start,touch)
            if (start==null) {
                check(base==touch)
                continue
            }
            check(result.immediate.signum()>0 && result.rescued>0)
            check(touch.takeWhile { it.ms<start }==base.takeWhile { it.ms<start })
            val active = touch.filter { it.ms in start until start+window }
            check(active.none { it.ended })
            report(-1,mode,"active",start,active)
            report(-1,mode,"control",start,base.filter { it.ms in start until start+window })
        }
        report(-1,"Save","session",null,base)
        // Exposure stress: fixed start, no shop gate, same state except the specified filter rank.
        for (rank in listOf(0,10,20,30)) for (mode in modes) {
            val e = Engine(rules.copy(runSpamTreatment=if (mode=="Save") SpamTreatment.Suppress else SpamTreatment.valueOf(mode)))
            val b = point.state.backup
            val s = point.state.copy(backup=b.copy(items=b.items+(BackupItem.SpamFilter to rank)),
                runShieldUntil=if (mode=="Save") 0 else point.stamp+window)
            val trace = mutableListOf<ShieldTouch>()
            playWindow(e,point.copy(state=s),"Save",trace,window-1)
            if (mode!="Save") check(trace.none { it.ended })
            report(rank,mode,"filter",0,trace)
        }
        data
    }.toList().flatten()
    out.mkdirs()
    csv(File(out,"spam.csv"),listOf("profile","seed","band","rank","mode","phase","start_ms")+
        ShieldAudit.fields+listOf("four","six","nine","score4","score6","score9","fevers"),rows.asSequence())
}
