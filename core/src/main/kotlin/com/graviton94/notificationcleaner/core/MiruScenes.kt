package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Presentation signals. The account ledger survives both prestiges and keeps recurring events bounded. */
internal class MiruScenes(private val engine: Engine) {
    private fun swipes(s: GameState) = s.account.stats[Stat.Swipes.name] ?: s.swipes.toLong()
    private fun upgrades(s: GameState) = s.account.stats[Stat.Upgrades.name] ?: 0L
    private fun highest(s: GameState) = maxOf(s.level, s.backup.bestLevel)
    private fun owned(s: GameState) = CollectionRewards.owned(s)

    /** Older saves already past a stage should not replay a backlog of tutorials after an update. */
    fun initialize(s: GameState, now: Long): GameState {
        if (s.account.miruSceneHistory != null) return s
        val seen = buildSet {
            if (swipes(s) > 0 || highest(s) > 1 || engine.paidFactoryResets(s) > 0) {
                addAll(eligible(s, now))
                if (s.account.rankedBestDay >= 0 || s.account.challengeBest != "0") add("miru_unlock_daily_challenge")
                add("miru_tutorial_swipe")
                if (s.bestChain > 0 || (s.account.stats[Stat.Bursts.name] ?: 0) > 0) {
                    add("miru_tutorial_chain"); add("miru_tutorial_goal")
                }
                if (owned(s).size > Catalog.starter.size) add("miru_tutorial_buy")
                if (upgrades(s) > 0 || engine.paidFactoryResets(s) > 0) {
                    add("miru_tutorial_upgrade"); add("miru_tutorial_offline"); add("miru_tutorial_done")
                }
            }
            if (engine.paidFactoryResets(s) > 0) add("miru_first_reset")
            if (s.backup.cloud.syncs > 0) {
                add("miru_unlock_cloud"); add("miru_first_sync")
            }
            if ((s.account.stats[Stat.CrashRestarts.name] ?: 0) > 0) add("miru_first_down")
            if (s.account.creditsBought > 0 || s.account.rookieDay >= 0 || s.account.firstBuys.isNotEmpty())
                add("miru_purchase_thanks")
        }
        return s.withAccount { it.copy(miruSceneHistory = MiruSceneHistory(seen)) }
    }

    fun purchase(s: GameState, product: String): GameState {
        val h = requireNotNull(s.account.miruSceneHistory)
        if ("miru_purchase_thanks" in h.seen || h.pendingPurchase != null) return s
        return s.withAccount { it.copy(miruSceneHistory = h.copy(pendingPurchase = product)) }
    }

    /** Read-only snapshots pick up calendar changes and durable purchase receipts. Gameplay signals follow the committing response. */
    fun take(s: GameState, before: GameState, now: Long, source: String, swipe: SwipeOutcome? = null): Pair<GameState, List<JsonObject>> {
        val h = requireNotNull(s.account.miruSceneHistory)
        val seen = h.seen.toMutableSet()
        val result = mutableListOf<JsonObject>()
        fun once(key: String, condition: Boolean, detail: String? = null) {
            if (condition && seen.add(key)) result += signal(key, key, detail)
        }
        var next = h
        if (source == "snapshot") {
            val season = Cosmetics.rotation(now)
            if (season > h.season) {
                result += signal("miru_season_start", "season:$season", season.toString())
                next = next.copy(season = season)
            }
            engine.tuning.eventAt(now)?.let { window ->
                val id = window.event.id
                if (window.startAt > (h.events[id] ?: -1)) {
                    result += signal("miru_event_start", "event:$id:${window.startAt}", id)
                    next = next.copy(events = next.events + (id to window.startAt))
                }
            }
            once("miru_unlock_cloud", engine.canSync(s, now) || s.backup.cloud.syncs > 0)
            h.pendingPurchase?.let {
                once("miru_purchase_thanks", true, it)
                next = next.copy(pendingPurchase = null)
            }
        } else {
            once("miru_tutorial_swipe", swipe != null && swipes(s) == 1L)
            val matched = swipe != null && swipe.chain > 0 && swipe.beats.any { it is Beat.Merged }
            once("miru_tutorial_chain", matched)
            once("miru_tutorial_goal", matched)
            once("miru_tutorial_buy", source == "app_buy")
            once("miru_tutorial_upgrade", source == "upgrade_buy")
            once("miru_tutorial_offline", source == "upgrade_buy" && upgrades(s) > 0L)
            once("miru_tutorial_done", "miru_tutorial_offline" in seen && (source == "offline" || swipe != null))
            for (key in eligible(s, now, seen)) once(key, true)
            once("miru_unlock_daily_challenge", source == "challenge_end")
            once("miru_first_reset", source == "reset" && engine.paidFactoryResets(before) == 0L &&
                engine.paidFactoryResets(s) == 1L)
            once("miru_first_sync", source == "sync" && before.backup.cloud.syncs == 0 && s.backup.cloud.syncs == 1)
            val crash = if ("miru_first_down" in seen) null else
                swipe?.beats?.filterIsInstance<Beat.Swiped>()?.firstOrNull { it.row.alert == Alert.Crash }?.row
                    ?: s.rows.firstOrNull { it.alert == Alert.Crash }
            once("miru_first_down", crash != null, crash?.app)
        }
        next = next.copy(seen = seen)
        return if (next == h) s to result else s.withAccount { it.copy(miruSceneHistory = next) } to result
    }

    private fun signal(key: String, id: String, detail: String?) = buildJsonObject {
        put("key", key)
        put("id", id)
        MiruSceneDelivery.putIn(this, key)
        detail?.let { put("detail", it) }
    }

    private fun eligible(s: GameState, now: Long, seen: Set<String> = emptySet()): List<String> = buildList {
        fun addWhen(suffix: String, condition: () -> Boolean) {
            val key = "miru_unlock_$suffix"
            if (key !in seen && condition()) add(key)
        }
        val started = swipes(s) > 0L
        val firstBuy by lazy { owned(s).any { it !in Catalog.starter } }
        val top = highest(s)
        val resets = engine.paidFactoryResets(s)
        val synced = s.backup.cloud.syncs > 0
        addWhen("shop") { started && (firstBuy || Catalog.forRules(engine.rules).any { engine.canBuy(s, it.id) }) }
        addWhen("upgrade") { started && (upgrades(s) > 0 || s.active.any { engine.canRank(s, it) && s.wallet >= engine.upgradePrice(s, it) }) }
        addWhen("deck") { started && firstBuy }
        addWhen("synergy") { started && s.active.any { it !in Catalog.starter } && engine.activeSets(s) > 0 }
        addWhen("battery") { started && !s.challengeBoard && s.energy < engine.energyCap(s) }
        addWhen("power_bank") { s.powerBankReserve > 0 || (s.account.tickets[CreditItem.Battery] ?: 0) > 0 }
        addWhen("fever") { s.feverGaugeBp >= 10_000 || engine.feverActive(s, now) }
        addWhen("event_cards") { engine.eventSlots(s) > 0 }
        addWhen("assists") { top >= Assist.Overload.unlockLevel }
        addWhen("pro") { s.appLevels.keys.any { s.level >= engine.proLevel(s, it) } }
        addWhen("game_apps") { engine.rules.gameExpansion && Catalog.forRules(engine.rules).any { it.gameExpansion && engine.unlocked(s, it.id) } }
        addWhen("inbox") { started && (s.account.attendDay < dayOf(now) || OpeningRewards.earned(s, now, engine.rules) > 0) }
        addWhen("book") { started && firstBuy }
        addWhen("attendance") { started && s.account.attendDay < dayOf(now) }
        addWhen("missions") {
            if (!started) false else Meta(engine).let { meta ->
                meta.missionsFor(now).any { meta.missionProgress(s, it, now) >= it.goal }
            }
        }
        addWhen("achievements") { s.account.titles.isNotEmpty() }
        addWhen("leaderboard") { s.account.rankedBestDay >= 0 || s.account.challengeBest != "0" }
        addWhen("cosmetics") { s.account.pieces > 0 }
        addWhen("spam_filter") { engine.backupVisible(BackupItem.SpamFilter) && engine.backupOpen(s, BackupItem.SpamFilter) }
        addWhen("interrupt_block") { engine.cloudVisible(CloudItem.QuietHours) && engine.cloudOpen(s, CloudItem.QuietHours) }
        addWhen("dnd") { EventCard.Dnd in s.events }
        addWhen("growth") { GrowthProgress.active(s, now, engine.rules) }
        addWhen("reset") { s.level >= engine.rules.resetLevel || resets > 0 }
        addWhen("cloud") { synced || engine.canSync(s, now) }
        addWhen("backup_shop") { s.backup.resets > 0 }
        addWhen("cloud_shop") { synced }
        addWhen("premium") { s.account.starVouchers > 0 || s.account.premium.isNotEmpty() }
        addWhen("ads") { started && s.account.adUses.values.any { it > 0 } }
        addWhen("data_shop") { started && s.account.credits > 0 }
        addWhen("pass") { s.account.passUntil > now }
        for (level in listOf(25, 50, 75)) if (top >= level) add("miru_milestone_$level")
    }
}
