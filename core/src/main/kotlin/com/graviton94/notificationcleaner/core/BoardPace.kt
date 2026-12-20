package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

@Serializable
data class RunTimes(val lv10: Long? = null, val lv25: Long? = null, val lv50: Long? = null, val bestChain: Int = 0) {
    fun mark(s: GameState): RunTimes {
        val ms = s.prestigeRhythm.activeMs
        return RunTimes(lv10 ?: ms.takeIf { s.level >= 10 }, lv25 ?: ms.takeIf { s.level >= 25 },
            lv50 ?: ms.takeIf { s.level >= 50 }, s.bestChain)
    }
}

@Serializable
data class BoardGoal(val id: Int = 1, val progress: Int = 0) {
    val target get() = if (id % 2 == 1) 22 else 14
    val chain get() = if (id % 2 == 1) 1 else 3
}

fun Engine.forecast(s: GameState, offset: Int = 0): String? {
    if (!rules.choiceBoard || !rules.fallingChains || s.challengeBoard || s.active.isEmpty()) return null
    // A prepared copy lasts exactly one move. Never rotate or consume a later slot.
    if (offset == 0) s.rhythm.plan?.let { if (it.sourceSlot>2 && it.valid(this,s)) return it.app }
    return s.active[Math.floorMod(s.swipes + offset, s.active.size)]
}

@Serializable
data class MiruBond(
    val hearts: Int = 0, val memories: Map<String, Long> = emptyMap(), val dareStreak: Int = 0,
    val activityDay: Long = -1, val touches: Map<String, Int> = emptyMap(),
    val day: Long = -1, val paid: Int = 0, val lastAt: Long = -1,
) {
    val level get() = listOf(0,5,15,30,50,80,120,170,230,300).count { hearts >= it }
    fun left(now: Long) = if (dayOf(now) > day) 3 else (3-paid).coerceAtLeast(0)
    fun remember(event: String, now: Long): MiruBond {
        if (event in memories) return this
        return copy(memories=memories + (event to now))
    }

    fun interact(event: String, now: Long): MiruBond? {
        if (event == "dareFailed") return copy(dareStreak=0).takeIf { dareStreak > 0 }
        val max = when (event) { "hello" -> 1; "pat" -> 3; "praise" -> 5; else -> return null }
        val today = dayOf(now)
        if (today < activityDay) return null
        val counts = if (today == activityDay) touches else emptyMap()
        val count = counts[event] ?: 0
        if (count >= max) return null
        return copy(hearts=hearts+1,activityDay=today,touches=counts+(event to count+1)).remember(event,now)
    }

    fun claim(s: GameState, now: Long): MiruBond? {
        if (s.level < 3 || s.challengeBoard || s.lastActiveSwipeAt <= lastAt || now-s.lastActiveSwipeAt !in 0..60_000L || dayOf(now) < day ||
            left(now) == 0 || lastAt >= 0 && now-lastAt < 480_000) return null
        return copy(hearts=hearts+3, dareStreak=dareStreak+1,
            day=dayOf(now), paid=4-left(now), lastAt=now).remember("dare",now)
    }
}
