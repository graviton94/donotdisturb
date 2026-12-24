package com.graviton94.notificationcleaner.core

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively

class RankedSizeTest {
    private val deck = listOf("alarm", "weather", "memo")
    private val honest = GameState(rulesVersion = 5, rows = listOf(Row(1, RowKind.App, "alarm")), rng = 0, nextId = 2, energy = 1, level = 90,
        appLevels = deck.associateWith { 80 }, active = deck,
        backup = Backup(items = mapOf(BackupItem.Value to 70), resets = 6, bestLevel = 90,
            cloud = Cloud(items = mapOf(CloudItem.SyncValue to 34, CloudItem.ValueCap to 3), syncs = 5)))

    @Test fun `what a player really bought is counted as it is`() {
        val b = RankedBuild.of(honest)
        assertEquals(honest.appLevels, b.appLevels)
        assertEquals(honest.backup.items, b.backup.items)
        assertEquals(honest.backup.cloud.items, b.backup.cloud.items)
    }

    @Test fun `a forged level cannot keep the server busy`() {
        val engine = Engine(RuleSet.growthV1())
        val most = Int.MAX_VALUE
        val forged = listOf(honest.copy(appLevels = honest.appLevels + ("alarm" to most))) +
            BackupItem.entries.map { honest.copy(backup = honest.backup.copy(items = mapOf(it to most))) } +
            CloudItem.entries.map { honest.copy(backup = honest.backup.copy(cloud = honest.backup.cloud.copy(items = mapOf(it to most)))) }
        for (state in forged) assertTimeoutPreemptively(Duration.ofSeconds(3)) { RankedBuild.power(engine, RankedBuild.of(state)) }
        assertEquals(CloudItem.AiBoost.max, RankedBuild.of(forged.last { CloudItem.AiBoost in it.backup.cloud.items }).backup.cloud.items[CloudItem.AiBoost])
    }
}
