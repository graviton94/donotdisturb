package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MiruMigrationTest {
    private val t = 1_800_000_000_000L
    private val base = Engine(RuleSet.live()).newGame(5, t)
    private val oldHistory = MiruSceneHistory(
        seen = setOf("miru_first_reset"), season = 2, events = mapOf("chain_week" to 80L), pendingPurchase = "starter_pack",
    )
    private val saved = base.withAccount {
        it.copy(miruSceneHistory = oldHistory, ownedCosmetics = setOf("miru_outfit_raincoat"), pieces = 12,
            equippedCosmetics = mapOf("miru_outfit" to "miru_outfit_raincoat"))
    }

    @Test
    fun oldCloudAndCheckedSaveRoundTrip() {
        for (checked in listOf(false, true)) {
            val old = SaveCodec.encode(saved, checked = checked, legacyMiruCloud = true)
            assertTrue("alli_outfit_raincoat" in old)
            assertTrue("alli_first_reset" in old)
            assertTrue("alliSceneHistory" in old)
            val restored = SaveCodec.decode(old)
            assertEquals(saved.account, restored.account)
            assertFalse("alli_" in SaveCodec.encode(restored))
            assertFalse("alliSceneHistory" in SaveCodec.encode(restored))
        }
    }

    @Test
    fun mixedSaveMergesSeenAndKeepsOwnedOutfit() {
        val root = Json.parseToJsonElement(SaveCodec.encode(saved, legacyMiruCloud = true)).jsonObject
        val state = root.getValue("state").jsonObject
        val backup = state.getValue("backup").jsonObject
        val cloud = backup.getValue("cloud").jsonObject
        val account = cloud.getValue("account").jsonObject
        val mixed = JsonObject(account + Json.parseToJsonElement("""
            {"miruSceneHistory":{"seen":["miru_first_sync","miru_first_reset"],"season":3,
            "events":{"chain_week":50,"new_event":90}},"ownedCosmetics":["alli_outfit_raincoat","miru_outfit_raincoat"],
            "equippedCosmetics":{"alli_outfit":"alli_outfit_raincoat","miru_outfit":"miru_outfit_missing"}}
        """).jsonObject)
        val changed = JsonObject(root + ("state" to JsonObject(state + ("backup" to JsonObject(
            backup + ("cloud" to JsonObject(cloud + ("account" to mixed)))
        )))))
        val restored = SaveCodec.decode(changed.toString())
        val history = assertNotNull(restored.account.miruSceneHistory)
        assertEquals(setOf("miru_first_sync", "miru_first_reset"), history.seen)
        assertEquals(3L, history.season)
        assertEquals(mapOf("chain_week" to 80L, "new_event" to 90L), history.events)
        assertEquals("starter_pack", history.pendingPurchase)
        assertEquals(saved.account.ownedCosmetics, restored.account.ownedCosmetics)
        assertEquals(saved.account.equippedCosmetics, restored.account.equippedCosmetics)
        assertEquals(12, restored.account.pieces)
    }

    @Test
    fun firstChallengeLineFollowsCompletionRatherThanEntry() {
        val before = base.withAccount {
            it.copy(challengeDay = dayOf(t), miruSceneHistory = MiruSceneHistory())
        }
        val scenes = MiruScenes(Engine(RuleSet.live()))
        val (_, unrelated) = scenes.take(before, before, t, "app_buy")
        assertFalse(unrelated.any { "miru_unlock_daily_challenge" in it.toString() })
        val (after, finished) = scenes.take(before, before, t, "challenge_end")
        assertTrue(finished.any { "miru_unlock_daily_challenge" in it.toString() })
        assertFalse(scenes.take(after, after, t, "challenge_end").second.any { "miru_unlock_daily_challenge" in it.toString() })
    }
}
