package com.graviton94.notificationcleaner.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveRecoveryTest {
    private val state = Engine().newGame(0, 7)
    private val legacy = SaveCodec.encode(state)
    private val checked = SaveCodec.encode(state, checked = true)

    @Test fun readsEveryEnvelopeAndExistingEconomyMigration() {
        assertEquals(state, SaveCodec.decode(legacy.replace("\"save\":1,", "")))
        assertEquals(state, SaveCodec.decode(legacy))
        assertEquals(state, SaveCodec.decode(checked))
        assertTrue("\"save\":1" in WebSession(state = state, now = 0).save())
        assertTrue("\"save\":2" in WebSession(state = state, now = 0).saveChecked())
        assertFails { SaveCodec.decode(legacy.replace("\"save\":1", "\"save\":-1")) }
        assertFails { SaveCodec.decode(legacy.replace("\"save\":1", "\"save\":\"1\"")) }
    }

    @Test fun damagedPrimaryRecoversWithoutTreatingAFutureSaveAsMissing() {
        assertEquals(SaveCodec.RecoverySource.MISSING, SaveCodec.recover(null, null).source)
        assertEquals(SaveCodec.RecoverySource.PRIMARY, SaveCodec.recover(checked, "}").source)
        val result = SaveCodec.recover(checked.dropLast(4), legacy)
        assertEquals(SaveCodec.RecoverySource.PREVIOUS, result.source)
        assertEquals(state, result.state)
        val future = checked.replace("\"save\":2", "\"save\":3")
        assertEquals(SaveCodec.RecoverySource.UNREADABLE, SaveCodec.recover(future, legacy).source)
        assertNull(SaveCodec.recover("{}", "{").state)
    }

    @Test fun fixedSeedCorruptionNeverOverwritesTheRecoveryGeneration() {
        val random = Random(18)
        val payloadStart = checked.indexOf("\"state\":") + "\"state\":".length
        val checksumStart = checked.indexOf(",\"sha256\"")
        repeat(2_000) {
            val at = random.nextInt(payloadStart, checksumStart)
            val mutated = when (it % 3) {
                0 -> checked.removeRange(at, at + 1)
                1 -> checked.substring(0, at)
                else -> checked.replaceRange(at, at + 1, "~")
            }
            val result = SaveCodec.recover(mutated, legacy)
            assertEquals(state, result.state)
        }
        assertFails { SaveCodec.decode("[".repeat(70) + "]".repeat(70)) }
    }
}
