import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

internal data class RunPoint(val state: GameState,val stamp: Long)
internal data class RunResult(
    val cost: Long, val startMs: Long?, val swipes: Int, val triples: Int, val bursts: Int,
    val spam: Int, val fever: Int, val paid: BigInteger, val capped: BigInteger,
    val immediate: BigInteger, val rescued: Int, val goalMs: Long?, val remainingMs: Long, val direct: BigInteger,
)

internal fun playWindow(e: Engine, sample: RunPoint, mode: String, trace: MutableList<ShieldTouch>?, duration: Long = 900_000L,
    settled: ((SwipeOutcome) -> Unit)? = null,
    observe: ((RunPoint,Int) -> Unit)? = null): RunResult {
    val shop = Shop(e)
    val offers = RunSpend(e)
    val meta = Meta(e)
    var s = sample.state
    val start = sample.stamp
    val end = start + duration
    val controls = SessionControls(start,end)
    val action = RunSpend.Action.entries.find { it.name == mode }
    var t = start
    var charge: Long? = null
    var swipes = 0
    var triples = 0
    var bursts = 0
    var spam = 0
    var fever = 0
    var direct = BigInteger.ZERO
    var capped = BigInteger.ZERO
    var immediate = BigInteger.ZERO
    var rescued = 0
    val goal = e.openShopApps(s).filter { !e.canBuy(s,it.id) }.minByOrNull { e.appPrice(s,it.id) }?.id
    var ready: Long? = null
    while (t < end) {
        observe?.invoke(RunPoint(s,t),swipes)
        if (!e.canSwipe(s,t) && s.feverGaugeBp < 10000) {
            val free = shop.useTicket(s,CreditItem.Battery,t)
            if (free != null) s = free
            else if (charge == null && mode == "Battery") shop.buyItem(s,CreditItem.Battery,t)?.let {
                s = it
                charge = t-start
            }
        }
        val wait = if (e.canSwipe(s,t) || s.feverGaugeBp >= 10000) t else maxOf(s.nextChargeAt,t+1)
        t = controls.next(t,3000,wait) ?: break
        val beforeFever = s.feverUntil
        s = e.startFever(e.tick(s,t),t)
        val guard = if (mode=="Guard" && (s.guardWait==0 || e.rules.setPlay?.guard!=null) && !e.feverActive(s,t))
            e.mergeTargets(s).firstOrNull { it.kind==RowKind.Spam }?.id else null
        val row = s.rows.firstOrNull { it.kind == RowKind.Call }?.id ?: guard ?:
            // "Random" swipes any row that may be swiped: the player who is not reading the board.
            (if (mode=="Random") s.rows[Math.floorMod(s.rng xor s.swipes.toLong(),s.rows.size.toLong()).toInt()].id else e.bestTarget(s,t)) ?: break
        val ordinary = e.swipe(s,row,t,visuals=settled!=null) ?: break
        val bought = if (charge == null && action != null) offers.trySwipe(s,row,t,action) else null
        if (bought != null) {
            charge = t-start
            immediate = bought.state.wallet - ordinary.state.wallet
            rescued = bought.beats.count { it is Beat.Burst } - ordinary.beats.count { it is Beat.Burst }
        }
        val outcome = bought ?: ordinary
        settled?.invoke(outcome)
        controls.dispatched(t,outcome)
        val n = outcome.beats.count { it is Beat.Burst }
        trace?.let {
            val kind = s.rows.first { it.id==row }.kind
            val cell = !s.challengeBoard && !outcome.fever && !e.guideSwipe(s) && s.freeSwipes<=0
            it += ShieldTouch(t-start,kind,cell,n,outcome.beats.count { b -> b is Beat.SpamBlocked },
                outcome.state.wallet-s.wallet,outcome.capped,outcome.catchUpPaid,outcome.state.energy,
                outcome.fever,outcome.beats.any { b -> b is Beat.ChainEnd && b.reason==ChainEndReason.Spam }, outcome.chain,s.feverUntil>beforeFever)
        }
        swipes++
        bursts += n
        if (n >= 3) triples++
        if (outcome.fever) fever++
        if (outcome.beats.any { it is Beat.ChainEnd && it.reason==ChainEndReason.Spam }) spam++
        direct += outcome.earned - outcome.catchUpPaid
        capped += outcome.capped
        s = meta.record(outcome.state,outcome,t)
        if (ready==null && goal!=null && e.canBuy(s,goal)) ready=t-start
    }
    val cost = s.account.creditsSpent - sample.state.account.creditsSpent
    check(cost == if (charge==null) 0L else action?.cost ?: CreditItem.Battery.price)
    val remaining = if (charge==null) 0L else when(mode) {
        "Rescue" -> s.runShieldUntil
        "Boost" -> s.account.boostUntil
        "Surge" -> s.feverUntil
        else -> 0L
    }
    return RunResult(cost,charge,swipes,triples,bursts,spam,fever,s.wallet-sample.state.wallet,capped,
        immediate,rescued,ready,(remaining-end).coerceAtLeast(0),direct)
}

internal fun runComparison(input: File,out: File) {
    val e = Engine(simRules())
    require(screenOnly && e.rules.commerceTrial && e.rules.starMode==StarMode.PathTen)
    val shop = Shop(e)
    val offers = RunSpend(e)
    val shields = mutableListOf<List<Any?>>()
    val sessions = mutableListOf<List<Any?>>()
    val warps = mutableListOf<List<Any?>>()
    val resets = mutableListOf<List<Any?>>()
    val fields = listOf("profile","seed","band","day","level","balance")
    for (file in input.walk().filter { it.extension=="json" }.sortedBy { it.path }) {
        val (profile,seed) = file.parentFile.name.split("-")
        val (kind,band,day,time) = file.nameWithoutExtension.split("-")
        val s = SaveCodec.decode(file.readText())
        val now = time.toLong()
        val label = listOf(profile,seed,band,day,s.level,s.account.credits)
        when (kind) {
            "session" -> {
                val sample = RunPoint(s,now)
                val control = mutableListOf<ShieldTouch>()
                val rescue = mutableListOf<ShieldTouch>()
                val base = playWindow(e,sample,"Save",control)
                for (mode in listOf("Save","Rescue","Surge","Boost","Battery")) {
                    val r = if (mode=="Save") base else playWindow(e,sample,mode,if (mode=="Rescue") rescue else null)
                    if (mode=="Rescue" && r.startMs!=null)
                        shields.addAll(ShieldAudit.paired(label,r.startMs,control,rescue))
                    if (r.cost==0L) check(r==base)
                    sessions += label + listOf(mode,r.cost,r.startMs,r.swipes,r.triples,r.bursts,r.spam,r.fever,
                        r.paid,r.capped,r.immediate,r.rescued,r.goalMs,r.remainingMs)
                }
            }
            "reset" -> {
                val before = checkNotNull(Meta(e).reset(s,now))
                val after = offers.resetWithBoost(s,now)
                fun levels(x: GameState) = spendBackup(x).backup.items.values.sum() - x.backup.items.values.sum()
                if (after!=null) check(after.account.creditsSpent-s.account.creditsSpent==CreditItem.BackupBoost.price)
                resets += label + listOf(before.backup.filesExact-s.backup.filesExact,
                    after?.let { it.backup.filesExact-s.backup.filesExact },levels(before),after?.let(::levels))
            }
            "warp" -> {
                val goal = e.openShopApps(s).filterNot { e.canBuy(s,it.id) }.minByOrNull { e.appPrice(s,it.id) } ?: continue
                val gap = e.appPrice(s,goal.id)-s.wallet
                val quote = shop.warpQuote(s).paid
                val funded = offers.warpToApp(s,goal.id,now)
                if (funded!=null) check(funded.account.creditsSpent-s.account.creditsSpent==CreditItem.Warp.price)
                val natural = if (quote>=gap) replayPurchase(e,s,now) { e.buy(it,goal.id) } else null
                warps += label + listOf(goal.id,gap,quote,funded!=null,natural?.reason,natural?.elapsedMs)
            }
        }
    }
    out.mkdirs()
    csv(File(out,"shield.csv"),fields+listOf("start_ms","phase","mode")+ShieldAudit.fields,shields.asSequence())
    csv(File(out,"sessions.csv"),fields+listOf("mode","spent","start_ms","swipes","triples","bursts",
        "spam_ends","fever_swipes","wallet_gain","capped","first_extra_p","first_extra_bursts","goal_ms","remaining_ms"),sessions.asSequence())
    csv(File(out,"warps.csv"),fields+listOf("app","gap","quote","bought","natural","elapsed_ms"),warps.asSequence())
    csv(File(out,"resets.csv"),fields+listOf("files","boosted","levels","boost_levels"),resets.asSequence())
}
