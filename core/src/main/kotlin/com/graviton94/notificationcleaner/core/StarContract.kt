package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.security.MessageDigest

/** Rendering numbers are decimal strings in the unit of the matching copy template. */
internal object StarContract {
    private fun scale(n: Int, digits: Int) =
        BigDecimal.valueOf(n.toLong(), digits).stripTrailingZeros().toPlainString()

    fun amount(kind: String, n: Int): String = when (kind) {
        "conditionalPermille", "rollFloorPermille", "windowPermille", "specialMergePermille",
        "depositScalePermille", "milliMinutes" -> scale(n,3)
        "regionScalePercent", "gaugeBp", "memberGaugeBp", "clearSpamGaugeBp", "blockedGaugeBp" -> scale(n,2)
        "perMemberPermille", "perStackPermille", "echoPermille", "discountPermille" -> scale(n,1)
        "sandwichPctPoints", "copyPercent", "extraCategoryCount", "extraLinkPercent",
        "extraPatternPercent", "extraCountPercent", "extraCellPercent", "extraRankPercent",
        "extraFreePercent" -> n.toString()
        else -> error("Missing star unit for $kind")
    }

    fun step(r: RuleSet, id: String, n: Int) = buildJsonObject {
        val curve = StarEvolution.curves.getValue(id)
        put("stars",n)
        put("amount",amount(curve.kind,curve.values[n]))
        put("condition", (n downTo 1).firstNotNullOfOrNull { StarEvolution.feature(id,it) } ?: "base")
        if (id in GrowthPath.chargeApps) put("chainPoints",scale(GrowthPath.charge(r,id,n),2))
    }

    fun JsonObjectBuilder.display(r: RuleSet, s: GameState, id: String) {
        if (r.growthEdition != 1 || s.challengeBoard || id !in StarEvolution.curves) return
        val n = s.account.stars(id).coerceIn(0,r.premiumMaxStars)
        putJsonObject("starDisplay") {
            put("chance", StarEvolution.curves.getValue(id).kind in setOf(
                "rollFloorPermille","sandwichPctPoints","copyPercent","extraLinkPercent",
                "extraPatternPercent","extraCountPercent","extraCellPercent","extraRankPercent","extraFreePercent"))
            put("app",id)
            put("current",step(r,id,n))
            if (n < r.premiumMaxStars) {
                put("next",step(r,id,n+1))
                if (r.deepSteps) {
                    val target = if (n < 3) 3 else 5
                    putJsonObject("breakpoint") {
                        put("effect",step(r,id,target))
                        put("requiredPeak",GrowthPath.required(target))
                        put("dataTotal",(n+1..target).sumOf { r.premiumCost(Catalog.app(id),it) })
                        put("ticketTotal",(n+1..target).sumOf { GrowthPath.units(Catalog.app(id).tier,it) })
                    }
                }
            }
        }
    }

    /** Valid while the run, app, target, means of payment and quoted cost are unchanged. */
    data class Offer(val app: String, val target: Int, val generation: Long, val data: Long, val vouchers: Int) {
        fun quote(voucher: Boolean): String {
            val terms = "star1:$generation:$app:$target:" + if (voucher) "voucher:$vouchers" else "data:$data"
            return MessageDigest.getInstance("SHA-256").digest(terms.toByteArray(Charsets.UTF_8)).toHexString()
        }

        fun json(s: GameState) = buildJsonObject {
            put("targetStar",target)
            putJsonObject("data") {
                put("cost",data)
                put("canPay",s.account.credits >= data)
                put("quoteId",quote(false))
            }
            putJsonObject("vouchers") {
                put("cost",vouchers)
                put("canPay",s.account.starVouchers >= vouchers)
                put("quoteId",quote(true))
            }
        }
    }

    fun offer(r: RuleSet, shop: Shop, s: GameState, id: String): Offer? {
        if (r.growthEdition != 1 || s.challengeBoard || !Catalog.hasApp(id)) return null
        val n = shop.voucherCost(s,id) ?: return null
        return Offer(id,s.account.stars(id)+1,s.account.prestigeExchange?.generation ?: 0L,shop.premiumPrice(s,id),n)
    }
}
