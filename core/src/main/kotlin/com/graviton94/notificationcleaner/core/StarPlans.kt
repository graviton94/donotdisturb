package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/** Only on explicit preview of the current deck. No work on the panel/snapshot hot path. */
internal fun starPlans(e: Engine, s: GameState, history: SetHistory, run: String): JsonArray = buildJsonArray {
    val planner = StarDeck(e,s)
    val routes = StarRoute(e)
    val currentPower by lazy { e.shownPower(s, planner.power(s.active)) }
    fun route(r: StarRoute.Route) = buildJsonObject {
        put("tickets",r.units)
        put("data",r.data)
        putJsonArray("payData") {
            for (step in r.dataSteps) addJsonObject { put("app",step.id); put("star",step.star) }
        }
    }
    for (set in StarEvolution.setsFor(e.rules)) for (tier in 1..2) {
        val q = routes.quote(s,set,tier) ?: continue
        addJsonObject {
            put("id",set.id); put("tier",tier); put("activeTier",set.tier(s))
            put("unit",set.unit); put("value",if (tier==1) set.low else if (e.rules.deepSteps) set.boosted(set.depth(s)) else set.high)
            if (e.rules.deepSteps && tier == 2 && set.deepens) {
                val depth = set.depth(s)
                val next = 100L shl depth
                putJsonObject("mastery") {
                    put("depth",depth)
                    put("active",depth > 0 && set.tier(s)==2)
                    if (next <= Int.MAX_VALUE) {
                        put("nextPeak",next)
                        put("nextValue",set.boosted(depth+1))
                        putJsonArray("members") {
                            for (id in set.members) addJsonObject {
                                put("app",id)
                                put("peak",GrowthPath.peak(s,id))
                                put("starsLeft",5-s.account.stars(id))
                                put("equipped",id in s.active)
                            }
                        }
                    }
                }
            }
            if (e.rules.growthEdition==1) {
                val prep = routes.preparation(s,q)
                putJsonObject("preparation") {
                    put("blocked",prep.blocked?.name)
                    put("costP",prep.cost?.toString())
                    put("costPShort",prep.cost?.let { short(it) })
                    put("slotsOk",e.maxSlots(s)>=q.members.size)
                    put("funded",prep.blocked==null && q.shortfall==0L && e.maxSlots(s)>=q.members.size)
                }
            }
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
                val power = e.shownPower(s, planner.power(deck))
                if (e.rules.growthEdition==1) {
                    planner.lostMutation(deck)?.let { put("lostMutation",it) }
                    put("lowerBasePower",power<currentPower)
                }
                put("power",power.toString()); put("powerShort",short(power))
                with(StarEvolution) { describeSets(proposed,e.rules) }
                putJsonArray("lost") {
                    for (other in StarEvolution.setsFor(e.rules)) if (other.tier(proposed)<other.tier(s)) add(other.id)
                }
            }
            val base = planner.candidate(set,tier)
            if (base != null) {
                show("preview",base)
                val sustain = if (!base.containsAll(planner.sustain)) planner.candidate(set,tier,true) else null
                sustain?.let { show("sustainPreview",it) }
                if (e.rules.growthEdition==1 && set.tier(s)<tier) {
                    val extension = planner.extend(set,tier,true) ?: planner.extend(set,tier)
                    when {
                        extension == null -> Unit
                        extension == base -> put("preservesBuild","preview")
                        extension == sustain -> put("preservesBuild","sustainPreview")
                        else -> {
                            show("combinedPreview",extension)
                            put("preservesBuild","combinedPreview")
                        }
                    }
                }
            }
        }
    }
}

/** Cheap eligibility signal. The replacement deck and trade-offs stay on explicit preview. */
internal fun readyStarSets(e: Engine, s: GameState): JsonArray = buildJsonArray {
    if (s.challengeBoard || e.rules.growthEdition != 1 || !e.canSetDeck(s,s.active)) return@buildJsonArray
    for (set in StarEvolution.setsFor(e.rules)) {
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

// Each shared member has a single target and is charged once across all selected pairs.
internal fun starCombinations(e: Engine, s: GameState): JsonArray = buildJsonArray {
    val routes = StarRoute(e)
    val planner = StarDeck(e,s)
    val currentPower by lazy { e.shownPower(s, planner.power(s.active)) }
    val catalog = StarEvolution.setsFor(e.rules).asReversed()
    for (mask in 1 until (1 shl catalog.size)) {
        if (mask.countOneBits()<2) continue
        val sets = catalog.filterIndexed { i,_ -> mask and (1 shl i) != 0 }
        val q = routes.pairs(s,sets) ?: continue
        if (q.members.size>e.maxSlots(s) || q.members.any { it.id !in s.appLevels }) continue
        val prep = routes.preparation(s,q)
        addJsonObject {
            put("ids",JsonArray(sets.map { JsonPrimitive(it.id) }))
            put("blocked",prep.blocked?.name)
            put("costP",prep.cost?.toString())
            put("costPShort",prep.cost?.let { short(it) })
            if (sets.any { it.id=="firewall" } && sets.any { it.id=="ignition" } && e.rules.counterBp>0) put("counterBp",e.rules.counterBp)
            putJsonArray("payData") {
                for (step in q.keepData.dataSteps) addJsonObject { put("app",step.id); put("star",step.star) }
            }
            put("tickets",q.keepData.units)
            put("data",q.keepData.data)
            put("shortfall",q.shortfall)
            put("funded",prep.blocked==null && q.shortfall==0L)
            put("ready",q.steps.isEmpty())
            if (q.steps.isEmpty()) {
                val deck = planner.pairs(sets,true) ?: planner.pairs(sets,false) ?: return@addJsonObject
                put("apps",JsonArray(deck.map(::JsonPrimitive)))
                put("lostSustain",JsonArray((planner.sustain - deck.toSet()).map(::JsonPrimitive)))
                val proposed = s.copy(active=deck)
                val proposedPower = e.shownPower(s, planner.power(deck))
                put("beforePowerShort",short(currentPower))
                put("powerShort",short(proposedPower))
                put("lowerBasePower",proposedPower<currentPower)
                put("lost",JsonArray(StarEvolution.setsFor(e.rules).filter { it.tier(proposed)<it.tier(s) }.map { JsonPrimitive(it.id) }))
                with(StarEvolution) { describeSets(proposed,e.rules) }
            }
        }
    }
}

/** Distance only. Resolve cost, eligibility and replacement losses on explicit deck preview. */
internal fun nearStarSet(e: Engine, s: GameState): JsonObject? {
    if (s.challengeBoard || e.rules.growthEdition != 1 || e.maxSlots(s)<2 || !e.canSetDeck(s,s.active)) return null
    var best: StarSet? = null
    var distance = 3
    for (set in StarEvolution.setsFor(e.rules)) {
        val targets = set.targets(1)
        val missing = targets.indices.sumOf { (targets[it]-s.account.stars(set.members[it])).coerceAtLeast(0) }
        if (missing == 0) return null
        if (missing < distance && targets.indices.all { set.members[it] in s.appLevels }) {
            best = set
            distance = missing
        }
    }
    val chosen = best ?: return null
    return buildJsonObject {
        put("id",chosen.id)
        put("tier",1)
        put("stepsLeft",distance)
        putJsonArray("missing") {
            chosen.targets(1).forEachIndexed { i,target ->
                val id = chosen.members[i]
                val current = s.account.stars(id)
                if (current < target) addJsonObject {
                    put("app",id)
                    put("current",current)
                    put("target",target)
                }
            }
        }
    }
}
