import com.graviton94.notificationcleaner.core.*
import java.io.File

internal enum class Budget { Now, Stars, Reserve, Tickets }

internal class ChoiceStudy(private val policy: Budget, private val preset: Boolean, private val focusRanks: Boolean,
    private val payer: Payer, private val seed: Int, override val throughDay: Int, private val integrated: Boolean = false, continueMastery: Boolean = false, private val samples: File? = null) : DailyAudit {
    private val engine = Engine(simRules())
    private val shop = Shop(engine)
    private val offers = RunSpend(engine)
    // SIM_GOAL_SET: which set the account works towards. The shipped studies always chased relay.
    private val set = System.getenv("SIM_GOAL_SET")?.let { id -> StarEvolution.setsFor(engine.rules).single { it.id==id } }
        ?: if (integrated) checkNotNull(engine.rules.relay) else StarEvolution.chain
    private val sampleDays = System.getenv("SIM_SAMPLE_DAYS")?.split("-")?.map(String::toInt)
    private val mastery = if (continueMastery) MasteryGoal(engine,set) else null
    private var recordedDay = 0
    override fun startSession(day: Int, state: GameState, now: Long) {
        val folder = samples ?: return
        if (recordedDay == day) return
        if (if (sampleDays!=null) day !in sampleDays[0]..sampleDays[1] else day <= 112 || set.tier(state) != 2) return
        recordedDay = day
        folder.resolve("$payer-$seed-$day-$now.json").writeText(SaveCodec.encode(state,checked=true))
    }
    private var deckBuys = 0
    private var deckSpent = java.math.BigInteger.ZERO
    private var usedTickets = 0
    private var checks = 0
    private var largestSave = 0
    private var hits = 0
    private var upperHits = 0
    private var retained = 0

    private fun deckStep(s: GameState): GameState {
        val line = DeckUpgrades.lines(engine,s).filter { it.active && it.unlockLevel<=s.level }
            .minWithOrNull(compareBy<DeckUpgrades.Line> { it.rank }.thenByDescending { it.members.size }) ?: return s
        val count = DeckUpgrades.ranksToStep(line.rank)
        val quote = DeckUpgrades.quote(engine,s,line,count) ?: return s
        if (quote.cost>s.wallet/java.math.BigInteger.TEN) return s
        val after = DeckUpgrades.buy(engine,s,line.id,line.rank,count)
        check(s.wallet-after.wallet==quote.cost && after.deckUpgrades==quote.ranks)
        deckSpent+=quote.cost
        deckBuys++
        return after
    }

    override fun ticketUsed(item: CreditItem) { usedTickets++ }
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
        return if (earnedTop!=null) mastery?.next(s) else null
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
        val equipped=equip(s)
        return if (earnedTop!=null) mastery?.invest(equipped,day) ?: equipped else equipped
    }

    var focusedSteps = 0
        private set
    private val peaks = IntArray(3)
    fun prepare(input: GameState): GameState {
        if (!focusRanks) return input
        var s=input
        val budget=s.wallet/java.math.BigInteger.TEN
        val advanced = if (earnedTop!=null) mastery?.targets() else null
        val members=advanced ?: set.members
        for (i in (if (integrated) 0 else 1)..members.lastIndex) {
            val id=members[i]
            val target=if (advanced!=null) GrowthPath.mutationRank else GrowthPath.required(goal[i])
            if (id !in s.appLevels || GrowthPath.peak(s,id)>=target) continue
            while (engine.canRank(s,id) && s.appLevels.getValue(id)<target) {
                if (input.wallet-s.wallet+engine.upgradePrice(s,id)>budget) break
                s=engine.upgrade(s,id)
                focusedSteps++
            }
        }
        return s
    }

    fun equip(s: GameState): GameState {
        val next=wearSet(s)
        return if (earnedTop!=null) mastery?.equip(next) ?: next else next
    }

    private fun wearSet(s: GameState): GameState {
        if (!preset || earnedLow==null) return s
        val focus=set.members.take(if (earnedTop!=null && (!integrated || s.appLevels.keys.containsAll(set.members))) 3 else 2)
        if (!s.appLevels.keys.containsAll(focus) || s.active.containsAll(focus) || s.active.size<focus.size) return s
        if (integrated) {
            val planner = StarDeck(engine,s)
            val tier = if (earnedTop!=null && s.appLevels.keys.containsAll(set.members)) 2 else 1
            val deck = planner.candidate(set,tier,true) ?: planner.candidate(set,tier) ?: return s
            return checkNotNull(engine.setDeck(s,deck))
        }
        return checkNotNull(engine.setDeck(s,(focus+s.active).distinct().take(s.active.size)))
    }

    fun open(input: GameState,t: Long): GameState {
        day=((t-1_000_000L)/86_400_000L).toInt()+1
        charged=false
        history.clear()
        val s=invest(if (integrated) deckStep(input) else input,true)
        reserve=if (policy==Budget.Reserve) next(s)?.let { shop.premiumPrice(s,it) } ?: 0L else 0L
        if (can(s,CreditItem.Boost.price) && !shop.boostActive(s,t) &&
            (s.account.tickets[CreditItem.Boost] ?: 0)==0 && (integrated || s.backup.lv(BackupItem.SpamFilter)>=10)) {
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
        if (integrated || !can(s,RunSpend.Action.Rescue.cost) || s.backup.lv(BackupItem.SpamFilter)>=10 ||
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
        if (integrated) {
            mastery?.observe(before,tier)
            if (tier>0) setUses++
            if (tier==2) topUses++
            if (outcome.relayAddedBeforeScale.signum()>0) {
                check(tier>0 && n>=2)
                hits++
                if (tier==2) upperHits++
            }
            return
        }
        if (tier>0 && n>=3) setUses++
        if (tier==2 && n>=3) topUses++
    }

    override fun prestige(kind: String,before: GameState,after: GameState,now: Long,gain: Double,stalls: Int,sessions: Int) {
        if (!integrated) return
        check(before.account.premium==after.account.premium && before.account.credits==after.account.credits &&
            before.account.starVouchers==after.account.starVouchers && after.deckUpgrades==null)
        check(before.appLevels.all { (id,rank) -> rank<10 || GrowthPath.peak(after,id)>=rank })
        if (kind=="sync") check(after.backup.resets==0)
        retained++
    }
    override fun endDay(day: Int,state: GameState) = Unit
    override fun dayEconomy(day: Int,state: GameState,timeline: Timeline) {
        val a=state.account
        val spent=starCost+(mastery?.cost ?: 0L)+battery*CreditItem.Battery.price+boost*CreditItem.Boost.price+rescue*RunSpend.Action.Rescue.cost
        check(a.creditsSpent==spent && a.creditsFree+a.creditsBought==a.credits+spent)
        if (integrated) {
            check(a.starVouchers+units==timeline.vouchersEarned)
            check(a.premium.values.all { it in 1..5 })
            val save=SaveCodec.encode(state,checked=true)
            largestSave=maxOf(largestSave,save.toByteArray().size)
            val restored=SaveCodec.decode(save)
            check(restored==state)
            checks++
        }
        if (day !in listOf(7,14,28,56,84,throughDay)) return
        val tl=timeline
        rows+=listOf(payer,seed,policy,preset,day,earnedLow,earnedTop,wornLow,wornTop,
            set.members.joinToString("-") { a.stars(it).toString() },setUses,topUses,swipes,triples,nine,
            tl.resetDays.size,tl.syncDays.size,tl.syncDays.firstOrNull(),tl.lastAppDay,
            RuleSet.log10(tl.activeP+tl.offlineP),a.creditsFree,a.creditsBought,a.credits,starCost,units,a.starVouchers,battery,boost,rescue) +
            (if (focusRanks) listOf(focusedSteps,peaks.joinToString("-")) else emptyList()) +
            (if (integrated) listOf(hits,upperHits,deckBuys,deckSpent,usedTickets,checks,largestSave,retained,
                timeline.vouchersEarned,battery*CreditItem.Battery.price+boost*CreditItem.Boost.price,
                state.backup.cloud.lifetimeExact,tl.ads) else emptyList()) + mastery?.row(state).orEmpty()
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

internal fun integrated(out: File,days: Int,seeds: Int,mastery: Boolean,samples: File? = null) {
    samples?.let { require(mastery && it.mkdir()) }
    require(screenOnly && simLiveRules && (simRules()==RuleSet.growthV1() || System.getenv("SIM_SET_BOOK")!=null) && starOwner==null && pathTarget==null)
    require(days>0 && seeds>0)
    out.mkdirs()
    val jobs=Payer.entries.flatMap { p -> (1..seeds).map { p to it } }
    jobs.parallelStream().forEach { (payer,seed) ->
        val file=File(out,"$payer-$seed-$days.csv")
        val audit=ChoiceStudy(Budget.Reserve,true,true,payer,seed,days,true,mastery,samples)
        playDays(seed.toLong(),days,DayPlan(4,15),true,payer=payer,audit=audit)
        csv(file,listOf("profile","seed","policy","preset","day","low","top","worn_low","worn_top",
            "stars","set_uses","top_uses","swipes","triples","nine","resets","syncs","first_sync","last_app",
            "log_p","free","bought","balance","star_cost","units","units_left","battery","boost","rescue",
            "focus_steps","peak_ranks","hits","upper_hits","deck_buys","deck_p","tickets_used","checked_days",
            "largest_save","retained","issued","items_cost","lifetime_gb","ads") + (if (mastery) MasteryGoal.fields else emptyList()),audit.rows.asSequence())
        println("checked $file")
    }
}
