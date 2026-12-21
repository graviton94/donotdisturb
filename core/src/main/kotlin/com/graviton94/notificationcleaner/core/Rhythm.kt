package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class Rhythm(
    val plan: ForecastPlan? = null,
    val combo: Int = 0,
    val missed: Boolean = false,
    val setup: SkillSetup? = null,
    val noteNext: String? = null,
    val untilStage: Int = 48,
    val stageEnd: Long = 0,
    val stageNo: Int = 0,
    val prizes: Int = 0,
) {
    fun active(now: Long) = stageEnd > now && stageEnd - now <= 30_000L
    fun kind(now: Long) = if ((stageNo + if (active(now)) 0 else 1) % 2 == 1) "forecast_hunt" else "spam_rush"
}

data class ChoiceJudge(val grade: String, val combo: Int, val comboBonusPermille: Int,
    val skillGrade: String? = null, val comboAction: String? = null,
    val techniques: List<String> = emptyList(), val extendedMs: Long = 0, val techniqueBonusPermille: Int = 0) {
    fun json() = buildJsonObject {
        if (skillGrade!=null) {
            put("skillGrade",skillGrade)
            put("comboAction",comboAction)
            put("techniques", JsonArray(techniques.map(::JsonPrimitive)))
            put("feverAddedMs",extendedMs)
            put("techniqueBonusPermille",techniqueBonusPermille)
        }
        put("grade",grade); put("combo",combo); put("comboBonusPermille",comboBonusPermille)
    }
    companion object {
        fun rate(score: BigInteger, best: BigInteger, previous: Int): ChoiceJudge {
            val grade = when {
                score.signum() <= 0 -> "good"
                score * BigInteger.TEN >= best * 9.toBigInteger() -> "perfect"
                score * BigInteger.TEN >= best * 6.toBigInteger() -> "great"
                else -> "good"
            }
            val combo = if (grade=="good") 0 else previous.coerceIn(0,Int.MAX_VALUE-1)+1
            return ChoiceJudge(grade,combo,5*(combo-1).coerceIn(0,6))
        }
    }
}

internal fun Engine.rhythmOn(s: GameState) = rules.rhythm && rules.choiceBoard && !s.challengeBoard
internal fun Engine.stageLive(s: GameState, now: Long) = rhythmOn(s) && s.rhythm.active(now)

internal data class RhythmMove(val next: Rhythm, val note: Boolean, val prize: Int, val board: Int) {
    val bonus get() = (if (note) 150 else 0) + prize + board
}

internal fun Engine.rhythmMove(s: GameState, now: Long, hit: Boolean, clearedSpam: Boolean): RhythmMove {
    val r = s.rhythm
    val live = r.active(now)
    val start = !live && r.untilStage <= 1
    val correct = hit && s.pattern.isEmpty()
    val note = correct && s.swipes%16==13 && r.noteNext==forecast(s)
    val prize = if (live && r.prizes < 5 && (if (r.kind(now)=="forecast_hunt") correct else clearedSpam)) 250 else 0
    return RhythmMove(Rhythm(
        noteNext = if (correct && s.swipes%16==12) forecast(s,1) else null,
        untilStage = when { live -> r.untilStage; start -> 48; else -> r.untilStage-1 },
        stageEnd = when { live -> r.stageEnd; start -> now+30_000L; else -> 0L },
        stageNo = r.stageNo + if (start) 1 else 0,
        prizes = if (live) r.prizes + if (prize>0) 1 else 0 else 0,
    ),note,prize,if (correct) forecastBonus(s) else 0)
}

internal fun forecastBonus(s: GameState) =
    (if (s.assist(Assist.Board)>0) 50 else 0) + (if (s.backup.lv(BackupItem.Board)>0) 50 else 0)

internal fun JsonObjectBuilder.putRhythm(e: Engine, s: GameState, now: Long) {
    if (!e.rhythmOn(s)) return
    val r = s.rhythm
    put("forecastBonusPermille",forecastBonus(s))
    putPlan(e,s,now)
    put("combo",r.combo)
    val live = r.active(now)
    if (live || r.untilStage in 1..4) putJsonObject("specialStage") {
        put("kind",r.kind(now))
        put("startsInSwipes",if (live) 0 else r.untilStage)
        put("activeMs",if (live) r.stageEnd-now else 0L)
        put("bonusLeft",if (live) 5-r.prizes else 5)
    }
    if (s.pattern.isNotEmpty()) return
    val slot = 12 - s.swipes%16
    val continued = slot == -1 && r.noteNext!=null && r.noteNext==e.forecast(s)
    if (slot in 0..3 || continued) putJsonObject("patternNote") {
        put("id",s.swipes/16+1)
        put("startsAtSlot",slot.coerceAtLeast(0))
        put("progress",if (continued) 1 else 0)
        putJsonArray("apps") {
            for (i in slot.coerceAtLeast(0)..slot+1) e.forecast(s,i)?.let { add(JsonPrimitive(it)) }
        }
        putJsonObject("reward") { put("bonusPermille",150) }
    }
}
