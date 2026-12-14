import com.graviton94.notificationcleaner.core.*
import java.math.BigInteger

/** Split the trial P budget equally. No changes to the account or production pricing. */
internal fun rebuildProbe(e: Engine,input: GameState,ids: List<String>,budget: BigInteger): GameState {
    require(ids.isNotEmpty() && ids.distinct()==ids)
    val share=budget.divide(ids.size.toBigInteger())
    var state=input
    for (id in ids) {
        var lo=0
        var hi=(e.rankCap(state)-state.appLevels.getValue(id)).coerceAtLeast(0)
        while (lo<hi) {
            val m=lo+(hi-lo+1)/2
            if (e.upgradeCost(state,id,m)<=share) lo=m else hi=m-1
        }
        if (lo==0) continue
        val cost=e.upgradeCost(state,id,lo)
        val (next,count)=e.upgradeMany(state,id,lo)
        check(count==lo && cost==state.wallet-next.wallet && cost<=share)
        state=next
    }
    check(input.wallet-state.wallet<=budget)
    return state
}
