package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put

/** The key and id still cover eligibility and the save ledger. Delivery controls presentation only. */
internal object MiruSceneDelivery {
    private val full = setOf(
        "miru_unlock_event_cards", "miru_unlock_fever",
        "miru_milestone_25", "miru_milestone_50", "miru_milestone_75",
        "miru_first_reset", "miru_first_sync", "miru_first_down", "miru_season_start", "miru_event_start",
    )
    private val sd = mapOf(
        "miru_unlock_deck" to "g07", "miru_unlock_synergy" to "b04", "miru_unlock_battery" to "c03",
        "miru_unlock_power_bank" to "c04", "miru_unlock_game_apps" to "d11", "miru_unlock_book" to "g09",
        "miru_unlock_missions" to "a08", "miru_unlock_achievements" to "b09", "miru_unlock_daily_challenge" to "b08",
        "miru_unlock_cosmetics" to "d11", "miru_unlock_spam_filter" to "c06", "miru_unlock_interrupt_block" to "c11",
        "miru_unlock_growth" to "a07", "miru_unlock_reset" to "g05", "miru_unlock_cloud" to "g06",
        "miru_purchase_thanks" to "d12",
    )
    private val merged = mapOf(
        "miru_tutorial_swipe" to "ftue:swipe",
        "miru_tutorial_chain" to "ftue:chain",
        "miru_tutorial_goal" to "ftue:goal",
        "miru_tutorial_buy" to "ftue:buy",
        "miru_tutorial_upgrade" to "ftue:upgrade",
        "miru_tutorial_offline" to "ftue:offline",
        "miru_tutorial_done" to "ftue:handoff",
        "miru_unlock_shop" to "ftue:buy",
        "miru_unlock_upgrade" to "ftue:upgrade",
        "miru_unlock_assists" to "level_up:unlocks",
        "miru_unlock_pro" to "level_up:unlocks",
        "miru_unlock_inbox" to "sheet:inbox",
        "miru_unlock_attendance" to "sheet:inbox",
        "miru_unlock_leaderboard" to "challenge:result",
        "miru_unlock_dnd" to "sheet:deck",
        "miru_unlock_backup_shop" to "miru_first_reset",
        "miru_unlock_cloud_shop" to "miru_first_sync",
        "miru_unlock_premium" to "sheet:premium",
        "miru_unlock_ads" to "sheet:inbox",
        "miru_unlock_data_shop" to "sheet:data",
        "miru_unlock_pass" to "sheet:pass",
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
