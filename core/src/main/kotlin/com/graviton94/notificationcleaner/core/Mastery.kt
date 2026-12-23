package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/**
 * Skill records for the main game: what the player did well, never how strong the account is.
 * The four medals are followed by endless stars: every further [step] is one more, so practice never runs out.
 * Tiers give titles only (no P, data or pieces), so nothing here enters the economy.
 */
enum class Mastery(val id: String, val goals: List<Long>, private val starStep: Long = 0) {
    TwoMove("two_move", listOf(1, 10, 40, 120)),
    BigPlan("big_plan", listOf(1, 5, 20, 60)),
    Forecast("forecast", listOf(10, 100, 500, 2_000)),
    Combo("combo", listOf(5, 12, 20, 30), 5),
    Note("note", listOf(1, 5, 20, 60)),
    SpamTurn("spam_turn", listOf(5, 50, 200, 800));

    /** What one star past the last medal takes: another last medal's worth, or five more in a row for the combo. */
    val step get() = if (starStep > 0) starStep else goals.last()

    fun tier(value: Long): Int = if (value < goals.last()) goals.count { value >= it }
        else (goals.size + (value - goals.last()) / step).coerceAtMost(MAX_TIER).toInt()

    /** The count that earns the [tier]th medal or star. */
    fun goal(tier: Int): Long = if (tier <= goals.size) goals[tier - 1] else goals.last() + step * (tier - goals.size)

    companion object { const val MAX_TIER = 9_999L }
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

    fun tier(r: SkillRecord, m: Mastery): Int = m.tier(r.counts[m.id] ?: 0L)

    /** Every medal and star together: the player's mastery level. */
    fun level(r: SkillRecord): Int = Mastery.entries.sumOf { tier(r, it) }

    /** Medals this swipe earned. */
    fun ups(before: SkillRecord, after: SkillRecord) = buildJsonArray {
        if (before != after) Mastery.entries.forEach { m ->
            val t = tier(after, m)
            if (t > tier(before, m)) add(buildJsonObject { put("id", m.id); put("tier", t) })
        }
    }

    /** Medals this swipe brought into reach: the last tenth of the way, never more than [NEAR] to go. Said once per medal. */
    fun near(before: SkillRecord, after: SkillRecord) = buildJsonArray {
        if (before != after) Mastery.entries.forEach { m ->
            val t = tier(after, m)
            val goal = m.goal(t + 1)
            val span = goal - if (t == 0) 0L else m.goal(t)
            val close = (span / 10).coerceIn(1, NEAR)
            val left = goal - (after.counts[m.id] ?: 0L)
            if (span >= 4 && t == tier(before, m) && left <= close && goal - (before.counts[m.id] ?: 0L) > close)
                add(buildJsonObject { put("id", m.id); put("tier", t + 1); put("left", left) })
        }
    }
    private const val NEAR = 10L

    fun json(r: SkillRecord) = buildJsonArray {
        Mastery.entries.forEach { m ->
            val t = tier(r, m)
            add(buildJsonObject {
                put("id", m.id); put("now", r.counts[m.id] ?: 0L); put("tier", t); put("tiers", m.goals.size)
                put("goal", m.goal(t + 1)); put("from", if (t == 0) 0L else m.goal(t))
            })
        }
    }
}
