package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

enum class StarMode {
    Off, Evolved, Sets, RankSets, Path, PathTen;
    val path get() = this == Path || this == PathTen
    val hasSets get() = this == Sets || this == RankSets || path
}

data class StarCurve(val kind: String, val values: List<Int>) {
    init {
        require(values.size == 6 && values.zipWithNext().all { it.second > it.first })
    }
}

data class StarSet(val id: String, val members: List<String>, val unit: String, val low: Int, val high: Int) {
    private val lowRanks = listOf(3,3)
    private val highRanks = listOf(5,4,4)
    fun targets(tier: Int) = when (tier) {
        1 -> lowRanks
        2 -> highRanks
        else -> error("Unknown set tier")
    }
    fun tier(s: GameState): Int {
        if (s.challengeBoard) return 0
        for (tier in 2 downTo 1) {
            val ranks = targets(tier)
            if (ranks.indices.all { members[it] in s.active && s.account.stars(members[it]) >= ranks[it] }) return tier
        }
        return 0
    }
    // A personal record belongs to its app. Moving a star right never moves its P record.
    fun depth(s: GameState): Int {
        if (s.challengeBoard || members.any { s.account.stars(it) < 5 }) return 0
        val hundred = members.minOf { GrowthPath.peak(s,it) } / 100
        return Int.SIZE_BITS - hundred.countLeadingZeroBits()
    }

    /** Mastery grows a share. A count (rows answered, spam to stop) stays what the card says. */
    val deepens get() = unit != "replyCount" && unit != "guardNeed"
    fun boosted(depth: Int) = if (deepens) high + high * depth / 10 else high

    fun amount(s: GameState, deep: Boolean = false) = when (tier(s)) { 2 -> if (deep) boosted(depth(s)) else high; 1 -> low; else -> 0 }
}

object StarEvolution {
    val chain = StarSet("cascade", listOf("game_match","mail","tube"), "burstPermille", 250, 750)
    val fever = StarSet("ignition", listOf("settings","game_arena","green"), "gaugeBp", 20, 55)
    val guard = StarSet("firewall", listOf("flash","secret","phone"), "gaugeBp", 35, 85)
    val sets = listOf(chain, fever, guard)
    val phoneGuard = guard.copy(members=listOf("flash","phone","secret"))
    private val accessible = listOf(chain,fever,phoneGuard)
    val relay = StarSet("relay",listOf("game_match","edit","game_dash"),"burstPermille",250,750)
    private val withRelay = accessible + relay
    /** The fourth base set since 12-28. It keeps the id "relay" that saves, pictures and events already use. */
    val talk = StarSet("relay",listOf("sms","reddit","chat"),"replyCount",1,2)
    /** One effect a set (docs/balance/set-redesign.md). */
    val baseBook = SetBook(firstResetLevel=22,guard=SetPerk("battery",4,3),fever=SetPerk("blaze",1000,3000),relay=SetPerk("reply",1,2),chain=SetPerk("rate",250,750))
    private val base = listOf(chain,fever.copy(unit="feverPermille",low=1000,high=3000),phoneGuard.copy(unit="guardNeed",low=4,high=3),talk)
    fun set(r: RuleSet, id: String) = setsFor(r).single { it.id == id }
    fun setsFor(r: RuleSet): List<StarSet> = when {
        r.phoneGuard && r.relay === talk && r.setPlay?.let { it.guard == baseBook.guard && it.fever == baseBook.fever && it.chain == baseBook.chain && it.relay == baseBook.relay } == true -> base
        !r.phoneGuard -> sets
        r.relay == null -> accessible
        r.relay === relay -> withRelay
        else -> accessible + r.relay
    }

    // Values are in the unit named by kind, not a second blanket income multiplier.
    val curves = buildMap {
        fun add(ids: String, kind: String, vararg v: Int) {
            val curve = StarCurve(kind, v.toList())
            for (id in ids.split(' ')) require(put(id, curve) == null)
        }
        add("memo portal", "conditionalPermille", 2000,2200,2400,2800,3100,3800)
        add("calc joox mail", "conditionalPermille", 1500,1600,1700,1900,2100,2500)
        add("pin jobs", "conditionalPermille", 1200,1250,1300,1400,1500,1700)
        add("contacts photo", "perMemberPermille", 150,180,210,260,300,380)
        add("career", "perMemberPermille", 100,120,140,180,210,260)
        add("beat game_match", "conditionalPermille", 1300,1380,1460,1600,1750,2100)
        add("game_kingdom game_monster", "conditionalPermille", 1250,1320,1390,1510,1650,1950)
        add("game_blocks", "conditionalPermille", 1120,1150,1180,1250,1310,1430)
        add("duo why", "perStackPermille", 20,24,28,36,42,54)
        add("robin", "rollFloorPermille", 500,625,750,1000,1150,1400)
        add("papago", "regionScalePercent", 110,113,116,122,127,135)
        add("momo travel agoda", "windowPermille", 3000,3200,3400,3800,4200,5000)
        add("airbnb", "windowPermille", 5000,5300,5600,6200,6800,8000)
        add("ott mall", "windowPermille", 2000,2150,2300,2600,2850,3400)
        add("recorder gallery", "echoPermille", 100,115,130,160,185,230)
        add("glints paypal shopee", "discountPermille", 100,115,130,160,185,230)
        add("feed", "sandwichPctPoints", 10,12,14,18,21,26)
        add("lazada dance", "copyPercent", 25,30,35,45,52,65)
        add("search settings ai", "gaugeBp", 5,7,9,13,16,22)
        add("game_arena", "gaugeBp", 25,30,35,45,55,75)
        add("game_royale", "gaugeBp", 50,60,70,90,105,140)
        add("bigo green", "gaugeBp", 15,18,21,27,32,42)
        add("zalo line", "memberGaugeBp", 2,3,4,6,7,9)
        add("ride", "gaugeBp", 10,13,16,22,27,36)
        add("meet", "milliMinutes", 1000,1100,1200,1400,1550,1850)
        add("mega", "depositScalePermille", 1000,1100,1200,1400,1550,1850)
        add("superapp", "extraCategoryCount", 0,1,2,4,6,10)
        add("secret", "clearSpamGaugeBp", 0,5,10,20,25,40)
        add("flash", "blockedGaugeBp", 0,6,12,24,32,48)
        add("maps ctaxi", "specialMergePermille", 1000,1120,1240,1500,1700,2100)
        add("tube music match", "extraLinkPercent", 0,10,20,40,55,85)
        add("alarm camera", "extraPatternPercent", 0,8,16,30,40,60)
        add("weather sms chat michat reddit edit game_jelly", "extraCountPercent", 0,12,24,45,60,100)
        add("pay game_dash phone grab", "extraCellPercent", 0,5,10,18,24,35)
        add("store", "extraRankPercent", 0,10,20,40,60,100)
        add("food", "extraFreePercent", 0,5,10,20,30,50)
    }

    fun value(s: GameState, id: String) = curves.getValue(id).values[s.account.stars(id).coerceIn(0, 5)]

    // Explicit conditions that change at an evolution step. Other steps change strength.
    fun feature(id: String, n: Int): String? = when (id to n) {
        "pin" to 3 -> "pile_two"
        "mail" to 5 -> "chain_one"
        "game_match" to 3 -> "any_count"
        "game_match" to 5 -> "second_chain"
        "game_monster" to 3 -> "collection_twelve"
        "game_blocks" to 3 -> "two_games"
        "game_kingdom" to 3 -> "three_return_swipes"
        else -> null
    }

    fun JsonObjectBuilder.describe(s: GameState, id: String) {
        val curve = curves[id] ?: return
        val n = s.account.stars(id).coerceIn(0, 5)
        putJsonObject("starEffect") {
            put("kind", curve.kind)
            put("stars", n)
            put("value", curve.values[n])
            put("next", curve.values.getOrNull(n+1)?.let(::JsonPrimitive) ?: JsonNull)
        }
        putJsonArray("starEvolution") {
            for (i in listOf(3,5)) addJsonObject {
                put("stars", i); put("value", curve.values[i]); put("reached", n >= i)
                feature(id, i)?.let { put("condition", it) }
            }
        }
    }

    fun JsonObjectBuilder.describeSets(s: GameState, rules: RuleSet) {
        val deep = rules.deepSteps
        if (rules.counterBp>0 && phoneGuard.tier(s)>0 && fever.tier(s)>0) put("activeCounterBp",rules.counterBp)
        putJsonArray("deckSynergies") {
            for (set in setsFor(rules)) if (set.tier(s) > 0) addJsonObject {
                put("id", set.id); put("tier", set.tier(s)); put("unit", set.unit); put("value", set.amount(s,deep))
                if (deep && set.tier(s)==2) put("depth",set.depth(s))
            }
        }
        putJsonArray("deckSynergyProgress") {
            for (set in setsFor(rules)) if (set.tier(s) < 2) addJsonObject {
                val next = set.tier(s) + 1
                put("id", set.id); put("nextTier", next)
                putJsonArray("missing") {
                    val ranks = set.targets(next)
                    for ((id, rank) in set.members.zip(ranks)) {
                        if (id !in s.active || s.account.stars(id) < rank) addJsonObject {
                            put("id", id); put("required", rank); put("stars", s.account.stars(id))
                            put("equipped", id in s.active)
                        }
                    }
                }
            }
        }
    }
}
