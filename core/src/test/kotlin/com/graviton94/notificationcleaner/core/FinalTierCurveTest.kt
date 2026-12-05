package com.graviton94.notificationcleaner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FinalTierCurveTest {
    @Test fun finalTierWindowNeverChangesEarlyThresholdsOrV2() {
        val base = RuleSet(progressionV3 = true)
        val adjusted = base.copy(v3FinalTierCurvePermille = 700)
        val v2 = RuleSet()
        val v2Probe = v2.copy(v3FinalTierCurvePermille = 700)
        assertEquals(base.levelP(100), adjusted.levelP(100))
        assertTrue(adjusted.levelP(101) < base.levelP(101))
        assertTrue(adjusted.levelP(124) < base.levelP(124))
        assertEquals(v2.levelP(124), v2Probe.levelP(124))
        for (level in 100..135) {
            assertTrue(adjusted.levelP(level + 1) > adjusted.levelP(level))
        }
        val adjustedRatio = adjusted.levelP(125).toBigDecimal().divide(adjusted.levelP(124).toBigDecimal(), 6, java.math.RoundingMode.HALF_UP)
        val baseRatio = base.levelP(125).toBigDecimal().divide(base.levelP(124).toBigDecimal(), 6, java.math.RoundingMode.HALF_UP)
        assertEquals(baseRatio, adjustedRatio)
    }
}
