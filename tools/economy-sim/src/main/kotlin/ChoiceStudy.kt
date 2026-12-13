import com.graviton94.notificationcleaner.core.*
import java.io.File

internal enum class Budget { Now, Stars, Reserve, Tickets }

internal class ChoiceStudy(private val policy: Budget, private val preset: Boolean, private val focusRanks: Boolean,
    private val payer: Payer, private val seed: Int, override val throughDay: Int) : DailyAudit {
    private val engine = Engine(simRules())
    private val shop = Shop(engine)
    private val offers = RunSpend(engine)
    private val set = StarEvolution.chain
    private val order = listOf(0,1,0,1,0,1,2,2,2,1,2,0,0)
    private val goal = listOf(5,4,4)
    private val history = ArrayDeque<Boolean>()
    private var charged = false
    private var reserve = 0L
    private var day = 0
    private var swipes = 0
    private var triples = 0
    private var nine = 0
    private var setUses = 0
    private var topUses = 0
    private var earnedLow: Int? = null
    private var earnedTop: Int? = null
    private var wornLow: Int? = null
    private var wornTop: Int? = null
    private var starCost = 0L
    private var units = 0
    private var battery = 0
    private var boost = 0
    private var rescue = 0
    val rows = mutableListOf<List<Any?>>()

    private fun next(s: GameState): String? {
        val seen = IntArray(3)
        for (i in order) {
            val id=set.members[i]
            if (++seen[i]>s.account.stars(id) && shop.premiumOpen(s,id)) return id
        }
        return null
    }

    fun invest(input: GameState, ticketsOnly: Boolean = false): GameState {
        var s=input
        while (true) {
            val id=next(s) ?: break
            val ticket=shop.useStarVoucher(s,id)
            if (ticket!=null) {
                units+=s.account.starVouchers-ticket.account.starVouchers
                s=ticket
            } else {
                if (ticketsOnly || policy==Budget.Tickets) break
                val paid=shop.upgradePremium(s,id) ?: break
                starCost+=s.account.credits-paid.account.credits
                s=paid
            }
        }
        if (earnedLow==null && set.members.take(2).all { s.account.stars(it)>=3 }) earnedLow=day
        if (earnedTop==null && set.members.indices.all { s.account.stars(set.members[it])>=goal[it] }) earnedTop=day
        return equip(s)
    }

    var focusedSteps = 0
        private set
    private val peaks = IntArray(3)
    fun prepare(input: GameState): GameState {
        if (!focusRanks) return input
        var s=input
        val budget=s.wallet/java.math.BigInteger.TEN
        for (i in 1..2) {
            val id=set.members[i]
            if (id !in s.appLevels || GrowthPath.peak(s,id)>=GrowthPath.required(goal[i])) continue
            while (engine.canRank(s,id) && s.appLevels.getValue(id)<GrowthPath.required(goal[i])) {
                if (input.wallet-s.wallet+engine.upgradePrice(s,id)>budget) break
                s=engine.upgrade(s,id)
                focusedSteps++
            }
        }
        return s
    }

    fun equip(s: GameState): GameState {
        if (!preset || earnedLow==null) return s
        val focus=set.members.take(if (earnedTop!=null) 3 else 2)
        if (!s.appLevels.keys.containsAll(focus) || s.active.containsAll(focus) || s.active.size<focus.size) return s
        return checkNotNull(engine.setDeck(s,(focus+s.active).distinct().take(s.active.size)))
    }

    fun open(input: GameState,t: Long): GameState {
        day=((t-1_000_000L)/86_400_000L).toInt()+1
        charged=false
        history.clear()
        val s=invest(input,true)
        reserve=if (policy==Budget.Reserve) next(s)?.let { shop.premiumPrice(s,it) } ?: 0L else 0L
        if (can(s,CreditItem.Boost.price) && !shop.boostActive(s,t) &&
            (s.account.tickets[CreditItem.Boost] ?: 0)==0 && s.backup.lv(BackupItem.SpamFilter)>=10) {
            shop.buyItem(s,CreditItem.Boost,t)?.let { charged=true; boost++; return it }
        }
        return s
    }

    private fun can(s: GameState,cost: Long) = !charged && policy!=Budget.Stars && s.account.credits>=cost+reserve

    fun bank(s: GameState,t: Long): GameState {
        if (!can(s,CreditItem.Battery.price) || s.feverGaugeBp>=10000 || engine.canSwipe(s,t) ||
            (s.account.tickets[CreditItem.Battery] ?: 0)>0) return s
        val paid=shop.buyItem(s,CreditItem.Battery,t) ?: return s
        charged=true
        battery++
        return paid
    }

    fun rescue(s: GameState,row: Long,t: Long): SwipeOutcome? {
        if (!can(s,RunSpend.Action.Rescue.cost) || s.backup.lv(BackupItem.SpamFilter)>=10 ||
            history.size<10 || history.count { it }<2 ||
            BoardTools.shieldMoveEstimate(engine,s,t)<BoardTools.shieldRecommendedMoves) return null
        val paid=offers.trySwipe(s,row,t,RunSpend.Action.Rescue) ?: return null
        charged=true
        rescue++
        return paid
    }

    override fun swipe(engine: Engine,before: GameState,outcome: SwipeOutcome,now: Long) {
        if (history.size==10) history.removeFirst()
        history.addLast(outcome.beats.any { it is Beat.ChainEnd && it.reason==ChainEndReason.Spam })
        if (focusRanks) set.members.forEachIndexed { i,id -> peaks[i]=maxOf(peaks[i],GrowthPath.peak(before,id)) }
        val n=outcome.beats.count { it is Beat.Burst }
        swipes++
        if (n>=3) triples++
        if (n>=9) nine++
        val tier=set.tier(before)
        if (tier>0 && wornLow==null) wornLow=day
        if (tier==2 && wornTop==null) wornTop=day
        if (tier>0 && n>=3) setUses++
        if (tier==2 && n>=3) topUses++
    }

    override fun prestige(kind: String,before: GameState,after: GameState,now: Long,gain: Double,stalls: Int,sessions: Int) = Unit
    override fun endDay(day: Int,state: GameState) = Unit
    override fun dayEconomy(day: Int,state: GameState,timeline: Timeline) {
        val a=state.account
        val spent=starCost+battery*CreditItem.Battery.price+boost*CreditItem.Boost.price+rescue*RunSpend.Action.Rescue.cost
        check(a.creditsSpent==spent && a.creditsFree+a.creditsBought==a.credits+spent)
        if (day !in listOf(7,14,28,56,84,throughDay)) return
        val tl=timeline
        rows+=listOf(payer,seed,policy,preset,day,earnedLow,earnedTop,wornLow,wornTop,
            set.members.joinToString("-") { a.stars(it).toString() },setUses,topUses,swipes,triples,nine,
            tl.resetDays.size,tl.syncDays.size,tl.syncDays.firstOrNull(),tl.lastAppDay,
            RuleSet.log10(tl.activeP+tl.offlineP),a.creditsFree,a.creditsBought,a.credits,starCost,units,a.starVouchers,battery,boost,rescue) +
            if (focusRanks) listOf(focusedSteps,peaks.joinToString("-")) else emptyList()
    }
}

internal fun choiceStudy(out: File,days: Int,seeds: Int,deck: String) {
    val rules=simRules()
    require(simLiveRules && screenOnly && rules.commerceTrial && rules.starMode==StarMode.PathTen &&
        rules.runSpamTreatment==SpamTreatment.Combo && starOwner==null && pathTarget==null)
    require(deck in listOf("auto","preset","focus") && days>0 && seeds>0)
    val jobs=Payer.entries.flatMap { p -> (1..seeds).flatMap { i -> Budget.entries.map { b ->
        ChoiceStudy(b,deck!="auto",deck=="focus",p,i,days) to (p to i)
    } } }
    val rows=jobs.parallelStream().map { (audit,job) ->
        playDays(job.second.toLong(),days,DayPlan(4,15),true,payer=job.first,audit=audit)
        println("finished $job")
        audit.rows
    }.toList().flatten()
    out.mkdirs()
    csv(File(out,"$deck.csv"),listOf("profile","seed","policy","preset","day","low","top","worn_low","worn_top",
        "stars","set_uses","top_uses","swipes","triples","nine","resets","syncs","first_sync","last_app",
        "log_p","free","bought","balance","star_cost","units","units_left","battery","boost","rescue") +
        (if (deck=="focus") listOf("focus_steps","peak_ranks") else emptyList()),rows.asSequence())
}
