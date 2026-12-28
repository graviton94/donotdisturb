package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.*
import kotlin.test.*

class ResumeBoundaryTest {
    private val engine = Engine(RuleSet.growthV1())
    private val at = 100 * DAY_MS
    private val state = engine.newGame(at, 17)
    private fun reload(s: GameState) = SaveCodec.decode(SaveCodec.encode(s, checked = true))

    @Test fun sameRowsAfterCheckedResumeGiveTheSamePointsAndBoard() {
        var live = state
        var resumed = state
        repeat(12) { i ->
            val t = at + 800L * (i + 1)
            val row = live.rows[i % live.rows.size].id
            val a = assertNotNull(engine.swipe(live, row, t))
            val b = assertNotNull(engine.swipe(reload(resumed), row, t))
            assertEquals(a.earned, b.earned)
            assertEquals(a.state, b.state)
            live = a.state
            resumed = b.state
        }
    }

    @Test fun attendanceAcrossMidnightCannotRepeatAfterRollbackAndRestore() {
        val shop = Shop(engine)
        val midnight = at + DAY_MS
        val first = shop.claimAttendance(state, midnight - 1)
        val second = shop.claimAttendance(reload(first), midnight)
        assertEquals(2, second.account.streak)
        assertEquals(second, shop.claimAttendance(reload(second), midnight - 1))
        assertEquals(second, shop.claimAttendance(reload(second), midnight + 1))
    }

    @Test fun yearBoundaryKeepsBothWeeklyReceiptsInRecoveredBackup() {
        val user = "synthetic"
        fun grant(w: WebSession, key: String) =
            Json.parseToJsonElement(w.grantWeekly(key, "first", at, user)).jsonObject.getValue("ok").jsonPrimitive.boolean
        val w = WebSession(now = at)
        assertTrue(w.bindWeeklyAccount(user))
        val keys = listOf("2026-W53-L1", "2027-W01-L1")
        keys.forEach { assertTrue(grant(w, it)) }
        val previous = w.saveChecked()
        val backup = assertNotNull(SaveCodec.recover(previous.dropLast(5), previous).state)
        val restored = WebSession(state = backup, now = at)
        assertTrue(restored.bindWeeklyAccount(user))
        keys.forEach { assertFalse(grant(restored, it)) }
        assertEquals(backup.account.pieces, restored.state.account.pieces)
    }

    @Test fun legacyLargeWalletPreservesLowDigitsAfterCheckedUpgrade() {
        val n = BigInteger.TEN.pow(1024) + BigInteger.valueOf(73)
        val old = SaveCodec.encode(state.copy(wallet = n, runEarned = n)).replace("\"save\":1,", "")
        val saved = reload(SaveCodec.decode(old))
        assertEquals(n, saved.wallet)
        assertEquals(n, saved.runEarned)
        assertEquals(saved, reload(saved))
    }

    @Test fun invalidLongOffsetsCannotWrapIntoAValidReplay() {
        val build = RankedBuild.encode(RankedBuild.of(state))
        for (t in listOf(Long.MIN_VALUE, -1L, Long.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> {
                RankReplay.verify(RankRun(100, listOf(RankMove(1, t)), build))
            }
        }
    }
}
