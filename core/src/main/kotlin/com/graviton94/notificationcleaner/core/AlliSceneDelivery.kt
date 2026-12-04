package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put

/** The key and id still cover eligibility and the save ledger. Delivery controls presentation only. */
internal object AlliSceneDelivery {
    private val full = setOf(
        "alli_unlock_event_cards", "alli_unlock_fever",
        "alli_milestone_25", "alli_milestone_50", "alli_milestone_75",
        "alli_first_reset", "alli_first_sync", "alli_first_down", "alli_season_start", "alli_event_start",
    )
    private val sd = mapOf(
        "alli_unlock_deck" to "g07", "alli_unlock_synergy" to "b04", "alli_unlock_battery" to "c03",
        "alli_unlock_power_bank" to "c04", "alli_unlock_game_apps" to "d11", "alli_unlock_book" to "g09",
        "alli_unlock_missions" to "a08", "alli_unlock_achievements" to "b09", "alli_unlock_daily_challenge" to "b08",
        "alli_unlock_cosmetics" to "d11", "alli_unlock_spam_filter" to "c06", "alli_unlock_interrupt_block" to "c11",
        "alli_unlock_growth" to "a07", "alli_unlock_reset" to "g05", "alli_unlock_cloud" to "g06",
        "alli_purchase_thanks" to "d12",
    )
    private val merged = mapOf(
        "alli_tutorial_swipe" to "ftue:swipe",
        "alli_tutorial_chain" to "ftue:chain",
        "alli_tutorial_goal" to "ftue:goal",
        "alli_tutorial_buy" to "ftue:buy",
        "alli_tutorial_upgrade" to "ftue:upgrade",
        "alli_tutorial_offline" to "ftue:offline",
        "alli_tutorial_done" to "ftue:handoff",
        "alli_unlock_shop" to "ftue:buy",
        "alli_unlock_upgrade" to "ftue:upgrade",
        "alli_unlock_assists" to "level_up:unlocks",
        "alli_unlock_pro" to "level_up:unlocks",
        "alli_unlock_inbox" to "sheet:inbox",
        "alli_unlock_attendance" to "sheet:inbox",
        "alli_unlock_leaderboard" to "challenge:result",
        "alli_unlock_dnd" to "sheet:deck",
        "alli_unlock_backup_shop" to "alli_first_reset",
        "alli_unlock_cloud_shop" to "alli_first_sync",
        "alli_unlock_premium" to "sheet:premium",
        "alli_unlock_ads" to "sheet:inbox",
        "alli_unlock_data_shop" to "sheet:data",
        "alli_unlock_pass" to "sheet:pass",
    )
    val keys: Set<String> = full + sd.keys + merged.keys

    fun putIn(builder: JsonObjectBuilder, key: String) = with(builder) {
        val sprite = sd[key]
        val anchor = merged[key]
        when {
            key in full -> put("tier", "full")
            sprite != null -> {
                put("tier", "sd")
                put("art", sprite)
            }
            anchor != null -> {
                put("tier", "merged")
                put("mergeInto", anchor)
            }
            else -> error("Missing scene delivery: $key")
        }
    }
}
