package com.graviton94.notificationcleaner.core

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RankPageTest {
    @Test fun rungsKeepTwoDigits() {
        assertEquals(listOf(0L, 0L, 7L, 99L, 100L, 120L, 12_000L, 990_000L), listOf(-3L, 0L, 7L, 99L, 100L, 129L, 12_345L, 999_999L).map(RankPage::rung))
    }

    @Test fun thePlaceIsCloseAndNeverInsideTheList() {
        val r = Random(5); val all = List(4_000) { (Math.exp(r.nextDouble(4.0, 11.0))).toLong() }.sortedDescending()
        val steps = all.groupingBy(RankPage::rung).eachCount().mapValues { it.value.toLong() }
        for (at in 50 until all.size step 97) {
            val said = RankPage.place(steps, all[at], 50)
            assertTrue(said > 50 && abs(said - (at + 1)) <= maxOf(6, at / 25), "$at said $said")
        }
        assertEquals(51L, RankPage.place(mapOf(500L to 3L), 500, 50))
    }
}
