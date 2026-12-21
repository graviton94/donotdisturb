package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable

/** The promised move is valid for exactly one input and only on these same three rows. */
@Serializable
data class SkillSetup(val upper: Long, val gap: Long, val lower: Long, val swipe: Int,
                      val outerUpper: Long? = null, val outerLower: Long? = null) {
    fun intact(s: GameState): Boolean {
        val i = s.rows.indexOfFirst { it.id == gap }
        return s.swipes == swipe && i in 1 until s.rows.lastIndex &&
            s.rows[i-1].id == upper && s.rows[i+1].id == lower
    }
}

internal object SkillPlay {
    const val EXTENSION_CAP = 5000L
    const val PLAYBACK_CAP = 6000L
    const val PLAYBACK_BUDGET = 4000L

    fun bonus(combo: Int) = when {
        combo >= 80 -> 200
        combo >= 40 -> 160
        combo >= 20 -> 120
        combo >= 10 -> 80
        combo >= 6 -> 50
        combo >= 3 -> 30
        else -> 0
    }

    private fun pair(s: GameState, i: Int, j: Int, threshold: Int): Boolean {
        val a = s.rows.getOrNull(i) ?: return false
        val b = s.rows.getOrNull(j) ?: return false
        return a.kind == RowKind.App && b.kind == RowKind.App && a.app == b.app && a.count+b.count >= threshold
    }

    fun setup(s: GameState, index: Int, threshold: Int): SkillSetup? {
        for (left in listOf(index-2,index-1)) {
            if (!pair(s,left,left+3,threshold)) continue
            val gap = s.rows[2*left+3-index]
            if (gap.kind == RowKind.App || gap.kind == RowKind.Spam) {
                val layered = pair(s,left-1,left+4,threshold)
                return SkillSetup(s.rows[left].id,gap.id,s.rows[left+3].id,s.swipes+1,
                    if (layered) s.rows[left-1].id else null, if (layered) s.rows[left+4].id else null)
            }
        }
        return null
    }

    // Check physical identities, not the scoring chain, app names or later falling copies.
    private fun burst(beats: List<Beat>, a: Long, b: Long): Int {
        val merge = beats.indexOfFirst { it is Beat.Merged &&
            ((it.into.id == a && it.fromId == b) || (it.into.id == b && it.fromId == a)) }
        if (merge < 0) return -1
        val into = (beats[merge] as Beat.Merged).into.id
        return (merge+1 until beats.size).firstOrNull {
            val beat = beats[it]
            beat is Beat.Burst && beat.row.id == into
        } ?: -1
    }

    fun judge(s: GameState, index: Int, threshold: Int, beats: List<Beat>, raw: ChoiceJudge,
              planned: Boolean, forecast: Boolean, fever: Boolean, forced: Boolean): ChoiceJudge {
        val r = s.rhythm
        val removed = s.rows[index]
        val bursts = beats.count { it is Beat.Burst }
        val merged = beats.any { it is Beat.Merged }
        val inner = if (pair(s,index-1,index+1,threshold))
            burst(beats,s.rows[index-1].id,s.rows[index+1].id) else -1
        val nested = inner >= 0 && pair(s,index-2,index+2,threshold) &&
            burst(beats,s.rows[index-2].id,s.rows[index+2].id)>inner
        val setup = !merged && r.setup == null && setup(s,index,threshold)!=null
        val completed = inner >= 0 && r.setup?.let { it.gap==removed.id && it.intact(s) } == true
        val designed = completed || (planned && inner >= 0)
        // A refill after the first move may coincidentally supply a matching outer row.
        val designedNested = completed && nested && r.setup?.outerUpper == s.rows[index-2].id &&
            r.setup?.outerLower == s.rows[index+2].id
        val techniqueBonus = when {
            designedNested -> 350
            designed -> 150
            else -> 0
        }
        val success = merged || bursts>0
        val keep = !success && (forced || setup || removed.kind !in setOf(RowKind.App,RowKind.Wild))
        val action = when {
            success -> "advance"
            keep -> "hold"
            r.missed -> "break"
            else -> "halve"
        }
        val combo = when (action) {
            "advance" -> r.combo.coerceIn(0,Int.MAX_VALUE-1)+1
            "hold" -> r.combo
            "halve" -> r.combo/2
            else -> 0
        }
        val tags = buildList {
            if (setup) add("setup")
            if (designed) add("double")
            if (nested) add(if (designedNested) "nested" else "layer")
            if (forecast) add("forecast")
            if (removed.kind==RowKind.Spam && bursts>0) add("counter")
            if (bursts>=9) add("cascade")
        }
        val skill = when {
            !success -> if (keep) "hold" else "miss"
            designedNested && forecast -> "legendary"
            designed -> "amazing"
            else -> raw.grade
        }
        val extra = when {
            !fever || !success -> 0L
            bursts>=9 -> 1000L
            designedNested -> 700L
            raw.grade=="perfect" && inner>=0 -> 300L
            else -> 0L
        }.coerceAtMost(EXTENSION_CAP-s.feverExtendedMs.coerceIn(0,EXTENSION_CAP))
        return raw.copy(combo=combo,comboBonusPermille=if (success) bonus(combo) else 0,
            skillGrade=skill,comboAction=action,techniques=tags,extendedMs=extra,techniqueBonusPermille=techniqueBonus)
    }
}

internal fun GameState.extendFever(ms: Long): GameState {
    if (ms <= 0 || feverUntil <= 0) return this
    val until = feverUntil + ms
    val job = recoveryJob
    return copy(feverUntil=until,recoveryJob=if (job!=null && job.feverUntil==feverUntil)
        job.copy(feverUntil=until) else job)
}

internal fun GameState.protectPlayback(ms: Long): GameState {
    if (feverUntil <= 0 || ms <= 0) return this
    val spent = feverPlaybackMs.coerceIn(0L, SkillPlay.PLAYBACK_BUDGET)
    val credit = minOf(ms, SkillPlay.PLAYBACK_BUDGET - spent)
    return extendFever(credit).copy(feverPlaybackMs = spent + credit)
}
