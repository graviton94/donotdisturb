package com.graviton94.notificationcleaner.core

internal data class PlayHint(val id: Long?, val kind: String? = null, val matchIds: List<Long> = emptyList())

/** Read a ticked board. Hint selection never participates in scoring or consumes a move. */
internal fun Engine.playHint(s: GameState, now: Long): PlayHint {
    if (!rules.skillPlay || !rhythmOn(s) || s.swipes == 0)
        return PlayHint(tutorialTarget(s, now))
    if (!canSwipe(s, now)) return PlayHint(null, "wait")

    s.rhythm.plan?.takeIf { it.valid(this, s) }?.let {
        return PlayHint(it.gap, "finish", listOf(it.top, it.bottom))
    }
    s.rhythm.setup?.takeIf { it.intact(s) }?.let {
        val i = s.rows.indexOfFirst { row -> row.id == it.gap }
        val a = s.rows[i-1]
        val b = s.rows[i+1]
        if (a.kind == RowKind.App && b.kind == RowKind.App && a.app == b.app &&
            a.count + b.count >= rules.threshold && s.rows[i].kind in setOf(RowKind.App, RowKind.Spam))
            return PlayHint(it.gap, "finish", listOf(it.upper, it.lower))
    }
    val best = bestTarget(s, now)
    val i = s.rows.indexOfFirst { it.id == best }
    if (i in 1 until s.rows.lastIndex && s.rows[i] in mergeTargets(s)) {
        val a = s.rows[i-1]
        val b = s.rows[i+1]
        if (a.count + b.count >= rules.threshold && s.rows[i].kind in setOf(RowKind.App, RowKind.Spam, RowKind.Wild))
            return PlayHint(best, "burst", listOf(a.id, b.id))
    }
    immediateBurst(s)?.let { return PlayHint(it.first, "burst", it.second) }
    chainSetup(s)?.let { return PlayHint(it.firstId, "prepare", it.matchIds) }
    return PlayHint(best, "clear")
}
