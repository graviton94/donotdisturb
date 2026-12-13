import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

internal fun adviceComparison(input: File, output: File) {
    val rules = simRules().copy(runSpamTreatment=SpamTreatment.Combo)
    require(screenOnly && simLiveRules && rules.commerceTrial && rules.starMode==StarMode.PathTen)
    val files = input.walk().filter { it.extension=="json" && !it.name.startsWith("warp-") }.sortedBy { it.path }.toList()
    require(files.size==320)
    val rows = files.parallelStream().map { file ->
        val e = Engine(rules)
        val shop = Shop(e)
        val advice = SpendAdvice(e)
        val (profile,seed) = file.parentFile.name.split("-")
        val (kind,band,day,time) = file.nameWithoutExtension.split("-")
        val s = SaveCodec.decode(file.readText())
        val now = time.toLong()
        val result = mutableListOf<List<Any?>>()
        fun label(at: GameState,point: String) = listOf(profile,seed,band,day,point,at.level,at.backup.cloud.syncs,
            at.backup.lv(BackupItem.SpamFilter),at.account.credits)
        if (kind=="reset") {
            val options = advice.resetOptions(s,now)
            val reset = RunSpend(e).resetWithBoost(s,now)
            val normal = checkNotNull(Meta(e).reset(s,now))
            if (reset!=null) for (item in options) {
                check(e.buyBackup(normal,item)==normal && e.buyBackup(reset,item)!=reset)
            }
            result += label(s,"reset")+listOf(reset!=null,options.size,options.joinToString("|") { it.name })
        } else {
            val history = mutableListOf<ShieldTouch>()
            val samples = linkedMapOf<String,Pair<RunPoint,List<Boolean>>>()
            playWindow(e,RunPoint(s,now),"Save",history) { point,n ->
                val empty = !e.canSwipe(point.state,point.stamp) && point.state.feverGaugeBp<10000
                if (n==10) samples["ten"]=point to history.map { it.ended }
                if (empty && "empty" !in samples) samples["empty"]=point to history.takeLast(10).map { it.ended }
            }
            for ((stage,record) in samples) {
                val (point,recent) = record
                val at=point.state
                val goal=e.openShopApps(at).filterNot { e.canBuy(at,it.id) }.minByOrNull { e.appPrice(at,it.id) }?.id
                val reserve=at.active.filter { shop.premiumOpen(at,it) && (shop.voucherCost(at,it) ?: Int.MAX_VALUE)>at.account.starVouchers }
                    .minOfOrNull { shop.premiumPrice(at,it) } ?: 0L
                val income = if (stage=="ten") (at.wallet-s.wallet)*BigInteger.valueOf(60000) /
                    BigInteger.valueOf((point.stamp-now).coerceAtLeast(1)) else BigInteger.ZERO
                fun suggest(budget: Long) = advice.choose(at,point.stamp,recent,goal,profile=="Ads",income,budget)
                val offer=suggest(0)
                val protected=suggest(reserve)
                val common=label(at,stage)+listOf(recent.count { it },goal,offer.pick,offer.source,reserve,protected.pick,protected.source)
                val modes=if (stage=="empty") listOf("Save","Battery") else listOf("Save","Rescue","Boost")
                var base: RunResult?=null
                for (mode in modes) {
                    val r=playWindow(e,point,mode,null)
                    if (mode=="Save") base=r
                    if (r.cost==0L) check(r==base)
                    result += common+listOf(mode,r.cost,r.swipes,r.bursts,r.triples,r.paid,r.goalMs)
                }
            }
        }
        result
    }.toList().flatten()
    output.mkdirs()
    val fields=listOf("profile","seed","band","day","checkpoint","level","syncs","filter","balance")
    csv(File(output,"reset.csv"),fields+listOf("eligible","options","items"),rows.asSequence().filter { it[4]=="reset" })
    csv(File(output,"advice.csv"),fields+listOf("ends","goal","pick","source","reserve","protected","protected_source",
        "mode","spent","swipes","bursts","triples","p","goal_ms"),rows.asSequence().filter { it[4]!="reset" })
}
