package com.graviton94.notificationcleaner.core

/** A quote for one chosen deck goal. It cannot spend, assign a deck or bypass a rank gate. */
internal class StarRoute(private val engine: Engine) {
    enum class Gate { Acquire, PlayerLevel, AppRank, Ready, Equip, Complete }
    data class Member(val id: String, val target: Int, val nextRank: Int?, val gate: Gate)
    data class Step(val id: String, val star: Int, val units: Int, val data: Long)
    data class Route(val units: Int, val data: Long, val dataSteps: List<Step>)
    data class Quote(val members: List<Member>, val steps: List<Step>, val keepTickets: Route?, val keepData: Route, val shortfall: Long)

    fun quote(s: GameState, set: StarSet, tier: Int): Quote? {
        if (engine.rules.starMode!=StarMode.PathTen ||
            s.challengeBoard || tier !in 1..2 || set !in StarEvolution.setsFor(engine.rules)) return null
        return price(s,set.members.zip(set.targets(tier)))
    }

    fun pairs(s: GameState, sets: List<StarSet>): Quote? {
        if (engine.rules.starMode!=StarMode.PathTen || s.challengeBoard || sets.isEmpty() ||
            sets.any { it !in StarEvolution.setsFor(engine.rules) }) return null
        return price(s,sets.flatMap { it.members.zip(it.targets(1)) }.distinct())
    }

    /** Collection cost only. Shared apps pay once at the highest targeted rank. */
    fun collection(s: GameState, complete: Boolean): Quote? {
        if (s.challengeBoard || engine.rules.growthEdition!=1) return null
        val goals=linkedMapOf<String,Int>()
        for (set in StarEvolution.setsFor(engine.rules)) {
            for ((id,target) in set.members.zip(set.targets(2))) {
                goals[id]=if (complete) 5 else maxOf(target,goals[id] ?: 0)
            }
        }
        return price(s,goals.toList())
    }

    data class Preparation(val ranks: Map<String,Int>, val blocked: Gate?, val cost: java.math.BigInteger?)
    fun preparation(s: GameState, quote: Quote): Preparation {
        val ranks = mutableMapOf<String,Int>()
        if (quote.members.any { it.id !in s.appLevels }) return Preparation(ranks,Gate.Acquire,null)
        for (m in quote.members) {
            val goal = GrowthPath.required(m.target)
            if (s.account.stars(m.id)>=m.target || GrowthPath.peak(s,m.id)>=goal) continue
            if (engine.rankCap(s)<goal) return Preparation(emptyMap(),Gate.PlayerLevel,null)
            ranks[m.id] = goal-s.appLevels.getValue(m.id)
        }
        val cost = ranks.entries.sumOf { (id,n) -> engine.upgradeCost(s,id,n) }
        return Preparation(ranks,if (cost>s.wallet) Gate.AppRank else null,cost)
    }

    private fun price(s: GameState, targets: List<Pair<String,Int>>): Quote {
        val steps = mutableListOf<Step>()
        val members = targets.map { (id,target) ->
            val current = s.account.stars(id)
            val required = if (current<target) GrowthPath.required(current+1) else null
            val gate = when {
                id !in s.appLevels -> Gate.Acquire
                required==null -> if (id in s.active) Gate.Complete else Gate.Equip
                GrowthPath.peak(s,id)>=required -> Gate.Ready
                engine.rankCap(s)<required -> Gate.PlayerLevel
                else -> Gate.AppRank
            }
            val app=Catalog.app(id)
            for (star in current+1..target) {
                steps += Step(id,star,GrowthPath.units(app.tier,star),engine.rules.premiumCost(app,star))
            }
            Member(id,target,required,gate)
        }
        // One set or a collection. Keep one minimum-data route for each exact ticket expenditure.
        var routes = mapOf(0 to Route(0,0,emptyList()))
        val budget = s.account.starVouchers.coerceIn(0,steps.sumOf { it.units })
        for (step in steps) {
            val next=mutableMapOf<Int,Route>()
            fun retain(route: Route) {
                if (route.data < (next[route.units]?.data ?: Long.MAX_VALUE)) next[route.units]=route
            }
            for (route in routes.values) {
                retain(route.copy(data=route.data+step.data,dataSteps=route.dataSteps+step))
                if (route.units+step.units<=budget) retain(route.copy(units=route.units+step.units))
            }
            routes=next
        }
        val cheapest=routes.values.minWith(compareBy<Route> { it.data }.thenBy { it.units })
        val fewest=routes.values.filter { it.data<=s.account.credits }.minByOrNull { it.units }
        return Quote(members,steps,fewest,cheapest,(cheapest.data-s.account.credits).coerceAtLeast(0L))
    }
}
