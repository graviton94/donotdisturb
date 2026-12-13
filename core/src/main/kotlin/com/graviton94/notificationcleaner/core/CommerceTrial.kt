package com.graviton94.notificationcleaner.core

/** Design IDs only. No mapping to Play, Billing or live entitlements. */
data class TrialOffer(
    val id: String, val family: String, val won: Int,
    val data: Int = 0, val units: Int = 0, val banks: Int = 0,
    val claims: Int = 0, val dailyData: Int = 0, val dailyBanks: Int = 0,
    val dailyUnits: Int = 0, val minLevel: Int = 1,
    val directBonus: Int = 0, val skin: Boolean = false,
    val speed: SpeedPass? = null,
) {
    fun total(n: Int = claims, first: Boolean = false): TrialGrant {
        require(n in 0..claims)
        return TrialGrant(data * (if (first && family == "pack") 2 else 1) + n * dailyData,
            units + n * dailyUnits, banks + n * dailyBanks)
    }
}

data class TrialGrant(val data: Int, val units: Int, val banks: Int) {
    fun equivalent(unitPrice: Long) = data + units * unitPrice + banks * CreditItem.Battery.price
}

object CommerceTrial {
    val base = TrialOffer("basic","pass",5900,150,6,claims=30,dailyData=10,dailyBanks=1,directBonus=200)
    val season = base.copy(id="season",won=9900,skin=true)
    val turbo = season.copy(id="turbo",won=24900,data=300,units=30,dailyData=30,dailyBanks=2,
        directBonus=600,speed=SpeedPass.Turbo)
    val ultra = season.copy(id="ultra",won=54900,data=600,units=75,dailyData=70,dailyBanks=3,
        directBonus=1200,speed=SpeedPass.Ultra)
    val offers = listOf(
        TrialOffer("top100","pack",2200,100), TrialOffer("top360","pack",5900,360),
        TrialOffer("top800","pack",12000,800), TrialOffer("top2400","pack",33000,2400),
        TrialOffer("top5200","pack",69000,5200), TrialOffer("top9600","pack",119000,9600),
        TrialOffer("stars10","stars",2900,units=10),
        TrialOffer("starter","intro",2500,100,6,3),
        TrialOffer("level5","level",1500,50,4,2,minLevel=5),
        TrialOffer("level15","level",3900,150,10,4,minLevel=15),
        TrialOffer("level35","level",6900,250,20,6,minLevel=35),
        TrialOffer("checkin","checkin",4900,100,4,claims=20,dailyData=10,dailyUnits=1),
        base,season,turbo,ultra
    )
    fun plan(speed: SpeedPass?) = when (speed) {
        null -> base
        SpeedPass.Turbo -> turbo
        SpeedPass.Ultra -> ultra
    }
    fun directBonus(s: GameState, now: Long): Long {
        val a = s.account
        if (s.challengeBoard || now >= a.passUntil) return 0
        return plan(a.speedPass.takeIf { now < a.speedPassUntil }).directBonus.toLong()
    }
}

/** Offline quote ledger. Purchases in this ledger cannot mint any production entitlement. */
data class TrialLedger(
    val day: Int = 0, val peak: Int = 1, val firstPackUsed: Boolean = false,
    val once: Set<String> = emptySet(), val activePlan: String? = null, val until: Int = 0,
    val checkinUntil: Int = 0, val counts: Map<String,Int> = emptyMap(),
    val claimed: Map<String,Int> = emptyMap(), val won: Long = 0,
    val data: Long = 0, val units: Long = 0, val banks: Long = 0,
) {
    fun advance(to: Int, level: Int = peak): TrialLedger {
        require(to >= day && level >= 1)
        return copy(day=to,peak=maxOf(peak,level))
    }
    private fun add(grant: TrialGrant) = copy(data=data+grant.data,units=units+grant.units,banks=banks+grant.banks)
    fun buy(id: String): TrialLedger? {
        val offer = CommerceTrial.offers.singleOrNull { it.id == id } ?: return null
        if (peak < offer.minLevel || id in once) return null
        val next = when (offer.family) {
            "pass" -> if (day < until) return null else copy(activePlan=id,until=day+30)
            "checkin" -> if (day < checkinUntil) return null else copy(checkinUntil=day+30)
            "intro","level" -> copy(once=once+id)
            "pack" -> copy(firstPackUsed=true)
            "stars" -> this
            else -> error("Unknown offer family")
        }
        return next.copy(won=won+offer.won,counts=counts-id).add(offer.total(0,!firstPackUsed))
    }
    fun claim(id: String): TrialLedger? {
        val offer = CommerceTrial.offers.singleOrNull { it.id == id } ?: return null
        val active = if (id == "checkin") day < checkinUntil else id == activePlan && day < until
        val count = counts[id] ?: 0
        if (!active || claimed[id] == day || count >= offer.claims) return null
        return copy(counts=counts+(id to (count+1)),claimed=claimed+(id to day))
            .add(TrialGrant(offer.dailyData,offer.dailyUnits,offer.dailyBanks))
    }
}
