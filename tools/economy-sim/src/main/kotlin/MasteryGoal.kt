import com.graviton94.notificationcleaner.core.*

/** Continue an earned relay trio. No granted apps, currency, ranks, trial or research. */
internal class MasteryGoal(private val engine: Engine, private val set: StarSet) {
    private val id="game_blocks"
    private val order=set.members+id
    private val shop=Shop(engine)
    var studyDay: Int?=null
    private var trialDay: Int?=null
    private var fullDay: Int?=null
    private var depth=0
    private var trialMoves=0
    private var researchMoves=0
    private var masteryMoves=0
    val cost get()=if (studyDay!=null) PrestigeExchange.researchCost else 0L

    fun next(s: GameState) = order.firstOrNull { shop.premiumOpen(s,it) }
    fun targets() = order
    fun equip(s: GameState): GameState {
        if (id !in s.appLevels || s.account.stars(id)<5 || s.backup.cloud.syncs<2 ||
            id in s.active || !MutationTrials.hasPartner(s,id)) return s
        val deck=if (s.active.size<engine.maxSlots(s)) s.active+id else {
            val replace=s.active.lastOrNull { it !in set.members } ?: return s
            s.active.map { if (it==replace) id else it }
        }
        return engine.setDeck(s,deck) ?: s
    }

    fun invest(s: GameState,day: Int): GameState {
        if (fullDay==null && set.members.all { s.account.stars(it)==5 }) fullDay=day
        if (studyDay!=null) return s
        MutationTrials.start(engine.rules,s,id)?.let {
            trialDay=day
            return it
        }
        if (trialDay==null || trialMoves==0) return s
        val paid=shop.researchMutation(s,id) ?: return s
        check(s.account.credits-paid.account.credits==PrestigeExchange.researchCost)
        studyDay=day
        return paid
    }

    fun observe(s: GameState,tier: Int) {
        if (tier==2) {
            val current=set.depth(s)
            if (current>0) masteryMoves++
            depth=maxOf(depth,current)
        }
        if (MutationTrials.active(engine.rules,s)!=null) trialMoves++
        if (PrestigeExchange.activeMutation(engine.rules,s)!=null) researchMoves++
    }

    fun row(s: GameState): List<Any?> {
        check(trialMoves<=30)
        check(studyDay==null || s.account.prestigeExchange?.mutation?.app==id)
        return listOf(fullDay,depth,masteryMoves,s.account.stars(id),GrowthPath.peak(s,id),trialDay,trialMoves,studyDay,cost,researchMoves)
    }

    companion object {
        val fields=listOf("full_day","mastery_depth","mastery_moves","mutation_stars","mutation_peak","trial_day",
            "trial_moves","research_day","research_cost","research_moves")
    }
}
