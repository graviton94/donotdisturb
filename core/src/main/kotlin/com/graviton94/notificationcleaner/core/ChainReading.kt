package com.graviton94.notificationcleaner.core

/** Per-session hints for the existing board. No rewards, moves, or saved progress are changed. */
internal class ChainReading {
    data class Cue(val phase: String, val matchIds: List<Long>, val firstId: Long? = null)
    data class Result(val kind: String, val matchIds: List<Long>)

    private data class Prepared(val setup: ChainSetup, val atSwipe: Int, val rows: List<Row>, val active: List<String>) {
        fun matches(s: GameState) = s.swipes == atSwipe && s.rows == rows && s.active == active
    }

    private var run: String? = null
    private var dryMoves = 0
    private var cueUsed = false
    private var prepared: Prepared? = null

    fun clear() {
        run = null
        dryMoves = 0
        cueUsed = false
        prepared = null
    }

    fun cue(s: GameState, currentRun: String, setup: ChainSetup?): Cue? {
        if (run != currentRun) return null
        val wait = prepared
        if (wait?.matches(s) == true) return Cue("prepared", wait.setup.matchIds)
        if (cueUsed || dryMoves < 2 || setup == null) return null
        return Cue("first", setup.matchIds, setup.firstId)
    }

    fun record(s: GameState, outcome: SwipeOutcome, currentRun: String, available: () -> ChainSetup?): Result? {
        if (run != currentRun) {
            clear()
            run = currentRun
        }
        val row = outcome.beats.filterIsInstance<Beat.Swiped>().firstOrNull()?.row ?: return null
        val burst = outcome.beats.any { it is Beat.Burst }
        val wait = prepared?.takeIf { it.matches(s) }
        prepared = null
        val result = if (wait != null) {
            val setup = wait.setup
            val joined = outcome.beats.any { beat ->
                beat is Beat.Merged && beat.into.id == setup.matchIds[0] && beat.fromId == setup.matchIds[1]
            }
            val blewUp = outcome.beats.any { beat -> beat is Beat.Burst && beat.row.id == setup.matchIds[0] }
            if (row.id == setup.nextId && joined && blewUp) Result("completed", setup.matchIds) else null
        } else if (!cueUsed && dryMoves >= 2) {
            available()?.let { setup ->
                cueUsed = true
                val after = outcome.state
                if (row.id == setup.firstId && !burst && preparedRows(after.rows, setup)) {
                    prepared = Prepared(setup, after.swipes, after.rows, after.active)
                    Result("prepared", setup.matchIds)
                } else null
            }
        } else null
        if (burst) {
            dryMoves = 0
            cueUsed = false
        } else if (row.kind == RowKind.App || row.kind == RowKind.Wild || row.kind == RowKind.Spam) {
            dryMoves = (dryMoves + 1).coerceAtMost(2)
        }
        return result
    }

    private fun preparedRows(rows: List<Row>, setup: ChainSetup): Boolean {
        val next = rows.indexOfFirst { it.id == setup.nextId }
        return rows.getOrNull(next - 1)?.id == setup.matchIds[0] && rows.getOrNull(next + 1)?.id == setup.matchIds[1]
    }
}
