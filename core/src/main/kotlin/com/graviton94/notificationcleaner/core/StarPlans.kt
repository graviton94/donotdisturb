package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/** Only on explicit preview of the current deck. No work on the panel/snapshot hot path. */
internal fun starPlans(e: Engine, s: GameState, history: SetHistory, run: String): JsonArray = buildJsonArray {
    val planner = StarDeck(e,s)
    val routes = StarRoute(e)
    fun route(r: StarRoute.Route) = buildJsonObject {
        put("tickets",r.units)
        put("data",r.data)
        putJsonArray("payData") {
            for (step in r.dataSteps) addJsonObject { put("app",step.id); put("star",step.star) }
        }
    }
    for (set in StarEvolution.sets) for (tier in 1..2) {
        val q = routes.quote(s,set,tier) ?: continue
        addJsonObject {
            put("id",set.id); put("tier",tier); put("activeTier",set.tier(s))
            put("unit",set.unit); put("value",if (tier==1) set.low else set.high)
            put("recentMoves",history.size(run)); put("opportunities",history.hits(run,set))
            putJsonArray("members") {
                for (member in q.members) addJsonObject {
                    put("app",member.id); put("stars",s.account.stars(member.id)); put("target",member.target)
                    put("gate",member.gate.name); put("nextRank",member.nextRank)
                    if (member.gate == StarRoute.Gate.AppRank)
                        RankGoal.quote(e,s,member.id)?.let { put("rankGoal",it.json(s)) }
                }
            }
            put("keepData",route(q.keepData)); put("shortfall",q.shortfall)
            put("keepTickets",q.keepTickets?.let(::route) ?: JsonNull)
            fun show(name: String, deck: List<String>) = putJsonObject(name) {
                val proposed = s.copy(active=deck)
                put("lostSustain",JsonArray((planner.sustain - deck.toSet()).map(::JsonPrimitive)))
                put("apps",JsonArray(deck.map(::JsonPrimitive)))
                put("removed",JsonArray((s.active - deck.toSet()).map(::JsonPrimitive)))
                val power = planner.power(deck)
                put("power",power.toString()); put("powerShort",short(power))
                with(StarEvolution) { describeSets(proposed) }
                putJsonArray("lost") {
                    for (other in StarEvolution.sets) if (other.tier(proposed)<other.tier(s)) add(other.id)
                }
            }
            val base = planner.candidate(set,tier)
            if (base != null) {
                show("preview",base)
                if (!base.containsAll(planner.sustain))
                    planner.candidate(set,tier,true)?.let { show("sustainPreview",it) }
            }
        }
    }
}

/** Cheap eligibility signal. The replacement deck and trade-offs stay on explicit preview. */
internal fun readyStarSets(e: Engine, s: GameState): JsonArray = buildJsonArray {
    if (s.challengeBoard || e.rules.growthEdition != 1 || !e.canSetDeck(s,s.active)) return@buildJsonArray
    for (set in StarEvolution.sets) {
        val active = set.tier(s)
        for (tier in 2 downTo (active+1)) {
            val ranks = set.targets(tier)
            if (ranks.size > e.maxSlots(s) || ranks.indices.any {
                val id = set.members[it]
                id !in s.appLevels || s.account.stars(id) < ranks[it]
            }) continue
            addJsonObject {
                put("id",set.id)
                put("tier",tier)
                put("activeTier",active)
                putJsonArray("toEquip") {
                    for (i in ranks.indices) if (set.members[i] !in s.active) add(set.members[i])
                }
            }
            break
        }
    }
}
