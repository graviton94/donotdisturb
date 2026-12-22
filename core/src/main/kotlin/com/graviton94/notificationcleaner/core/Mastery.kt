package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/**
 * Skill records for the main game: what the player did well, never how strong the account is.
 * Tiers give titles only (no P, data or pieces), so nothing here enters the economy.
 */
enum class Mastery(val id: String, val goals: List<Long>) {
    TwoMove("two_move", listOf(1, 10, 40, 120)),
    BigPlan("big_plan", listOf(1, 5, 20, 60)),
    Forecast("forecast", listOf(10, 100, 500, 2_000)),
    Combo("combo", listOf(5, 12, 20, 30)),
    Note("note", listOf(1, 5, 20, 60)),
    SpamTurn("spam_turn", listOf(5, 50, 200, 800)),
}

@Serializable
data class SkillRecord(val counts: Map<String, Long> = emptyMap())

internal val SwipeOutcome.burstCount get() = beats.count { it is Beat.Burst }
internal val SwipeOutcome.spamSwiped get() = beats.any { it is Beat.Swiped && it.row.kind == RowKind.Spam }

object SkillBook {
    /** Count one main-game swipe. */
    fun record(s: GameState, o: SwipeOutcome): GameState {
        if (s.challengeBoard) return s
        val old = s.account.skill.counts
        val next = old.toMutableMap()
        fun hit(m: Mastery) { val v = next[m.id] ?: 0L; if (v < Long.MAX_VALUE) next[m.id] = v + 1 }
        if (o.planBonusPermille > 0) {
            hit(Mastery.TwoMove)
            if (o.burstCount >= 3) hit(Mastery.BigPlan)
        }
        if (o.forecastHit) hit(Mastery.Forecast)
        if (o.noteCompleted) hit(Mastery.Note)
        if (o.spamSwiped && o.burstCount > 0) hit(Mastery.SpamTurn)
        val combo = o.judge?.combo?.toLong() ?: 0L
        if (combo > (next[Mastery.Combo.id] ?: 0L)) next[Mastery.Combo.id] = combo
        return if (next == old) s else s.withAccount { it.copy(skill = SkillRecord(next)) }
    }

    fun tier(r: SkillRecord, m: Mastery): Int = m.goals.count { (r.counts[m.id] ?: 0L) >= it }

    /** Medals this swipe earned. */
    fun ups(before: SkillRecord, after: SkillRecord) = buildJsonArray {
        if (before != after) Mastery.entries.forEach { m ->
            val t = tier(after, m)
            if (t > tier(before, m)) add(buildJsonObject { put("id", m.id); put("tier", t) })
        }
    }

    fun json(r: SkillRecord) = buildJsonArray {
        Mastery.entries.forEach { m ->
            val t = tier(r, m)
            add(buildJsonObject {
                put("id", m.id); put("now", r.counts[m.id] ?: 0L); put("tier", t); put("tiers", m.goals.size)
                put("goal", m.goals[t.coerceAtMost(m.goals.lastIndex)])
                put("from", if (t == 0) 0L else m.goals[t - 1])
            })
        }
    }
}
