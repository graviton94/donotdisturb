package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeelParamsTest {
    @Test fun mainSnapshotExportsBoundedTimingsAndChallengeKeepsItsOwnRules() {
        val now = 1_800_000_000_000L
        val session = WebSession(now = now)
        fun at(time: Long) = Json.parseToJsonElement(session.snapshot(time)).jsonObject
        val config = at(now).getValue("feelParams").jsonObject
        assertEquals(1, config.getValue("version").jsonPrimitive.int)
        val chain = config.getValue("chain").jsonObject
        val swipe = config.getValue("swipe").jsonObject
        fun n(name: String) = chain.getValue(name).jsonPrimitive.int
        assertTrue(n("clearMs") + n("firstMergeMs") + n("burstLeadMs") +
            swipe.getValue("bridgeP95BudgetMs").jsonPrimitive.int <= swipe.getValue("firstBurstP95BudgetMs").jsonPrimitive.int)
        val hitStops = chain.getValue("hitStops").jsonArray.map { it.jsonObject }
        assertTrue(hitStops.all { it.getValue("ms").jsonPrimitive.int + it.getValue("entryMs").jsonPrimitive.int <= 120 })
        session.challengeStartV2(now)
        assertNull(at(now + 1)["feelParams"])
        session.challengeEnd(now + 2)
        assertEquals(config, at(now + 3)["feelParams"])
    }
}
