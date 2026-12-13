import com.graviton94.notificationcleaner.core.*
import java.io.File

internal fun commerceCatalog(out: File) {
    out.mkdirs()
    val r = RuleSet.live().copy(starMode=StarMode.PathTen)
    val unit = CommerceOffers().voucherValue(r)
    val basis = CommerceTrial.offers.first()
    val fields = listOf("id","family","won","min_level","data_now","units_now","banks_now","daily_data",
        "daily_units","daily_banks","max_claims","claims","data","units","banks","equiv","liquid_pct",
        "bundle_pct","first_pack_data","direct_bonus_permille","speed_permille","prestige_permille","skin")
    csv(File(out,"catalog.csv"),fields,CommerceTrial.offers.asSequence().flatMap { offer ->
        listOf(0,7,14,20,30).filter { it <= offer.claims }.map { days ->
            val grant = offer.total(days)
            val equivalent = grant.equivalent(unit)
            var ledger = checkNotNull(TrialLedger(peak=offer.minLevel,firstPackUsed=true).buy(offer.id))
            repeat(days) { ledger = checkNotNull(ledger.advance(it).claim(offer.id)) }
            check(ledger.data == grant.data.toLong() && ledger.units == grant.units.toLong() && ledger.banks == grant.banks.toLong())
            fun percent(value: Long) = "%.1f".format(java.util.Locale.ROOT,100.0*value*basis.won/basis.data/offer.won)
            with(offer) {
                listOf(id,family,won,minLevel,data,units,banks,dailyData,dailyUnits,dailyBanks,claims,days,
                    grant.data,grant.units,grant.banks,equivalent,percent(grant.data.toLong()),percent(equivalent),
                    if (family=="pack") total(first=true).data else null,directBonus,
                    speed?.speedPermille ?: 1000,speed?.prestigePermille ?: 1000,skin)
            }
        }
    })
    csv(File(out,"sinks.csv"),listOf("id","tier","step","units","data","won_basis","data_per_unit"),
        sequence {
            for (tier in 1..10) for (step in 1..5) {
                val cost = r.premiumCost(Catalog.apps.first { it.tier==tier },step)
                val n = GrowthPath.units(tier,step)
                yield(listOf("star",tier,step,n,cost,cost*basis.won/basis.data,cost.toDouble()/n))
            }
            for (item in CreditItem.entries)
                yield(listOf(item.name,null,null,null,item.price,item.price*basis.won/basis.data,null))
        })
}
