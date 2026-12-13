package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.security.MessageDigest
import kotlinx.serialization.json.*

/** A P-only stop at the next eligibility gate. Never buys stars or mutation rights. */
internal data class RankGoal(
    val id: String, val kind: String, val fromRank: Int, val toRank: Int,
    val cost: BigInteger, val quoteId: String
) {
    fun json(s: GameState) = buildJsonObject {
        put("app",id)
        put("kind",kind)
        put("fromRank",fromRank)
        put("toRank",toRank)
        put("costP",cost.toString())
        put("costPShort",short(cost))
        put("canBuy",s.wallet>=cost)
        put("quoteId",quoteId)
    }

    companion object {
        fun quote(e: Engine, s: GameState, app: String): RankGoal? {
            if (e.rules.growthEdition != 1 || s.challengeBoard || app !in StarEvolution.curves) return null
            val rank = s.appLevels[app] ?: return null
            val stars = s.account.stars(app)
            val required = when {
                stars in 0 until e.rules.premiumMaxStars -> GrowthPath.required(stars+1)
                stars == e.rules.premiumMaxStars && app in MutationTrials.choices -> GrowthPath.mutationRank
                else -> return null
            }
            if (GrowthPath.peak(s,app) >= required || required > e.rankCap(s)) return null
            val cost = e.upgradeCost(s,app,required-rank)
            val generation = s.account.prestigeExchange?.generation ?: 0L
            val terms = "$generation:$app:$stars:$rank:$required:$cost"
            val key = MessageDigest.getInstance("SHA-256").digest(terms.toByteArray(Charsets.UTF_8)).toHexString()
            return RankGoal(app, if (required == GrowthPath.mutationRank) "mutation" else "star",
                rank,required,cost,key)
        }
    }
}
