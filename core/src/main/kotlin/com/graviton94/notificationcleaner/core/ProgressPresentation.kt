package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigInteger
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Closed-test instrumentation and the data needed to present an actual level transition. */
internal object ProgressPresentation {
    private data class Unlock(val id: String, val kind: String, val icon: String, val at: Int) {
        private val key = "${kind}_${id.lowercase(java.util.Locale.ROOT)}"
        /** [seen]: opened in an earlier run already. */
        fun json(seen: Boolean) = buildJsonObject {
            if (seen) put("seen", true)
            put("id", id); put("kind", kind); put("icon", icon); put("atLevel", at)
            put("nameKey", "unlock_name_$key"); put("descKey", "unlock_desc_$key")
        }
    }

    fun levelUp(engine: Engine, before: GameState, after: GameState, now: Long, source: String): JsonObject? {
        if (after.challengeBoard || after.level <= before.level) return null
        val unlocks = buildList {
            for (app in Catalog.forRules(engine.rules)) {
                if (!engine.unlocked(before, app.id) && engine.unlocked(after, app.id))
                    add(Unlock(app.id, "app", "app:${app.id}", engine.rules.appUnlockLevel(app)))
                val proLevel = engine.proLevel(after, app.id)
                if (app.id in after.appLevels && app.id !in after.pro && proLevel in before.level + 1..after.level)
                    add(Unlock(app.id, "pro", "app:${app.id}", proLevel))
            }
            for (card in EventCard.entries) if (card.unlockLevel in before.level + 1..after.level)
                add(Unlock(card.name, "card", "card:${card.name}", card.unlockLevel))
            for (assist in Assist.entries) if (assist.unlockLevel in before.level + 1..after.level)
                add(Unlock(assist.name, "assist", "assist:${assist.name}", assist.unlockLevel))
            val maxBefore = engine.maxSlots(before)
            if (engine.maxSlots(after) > maxBefore) {
                val at = (before.level + 1..after.level).first { engine.maxSlots(after.copy(level = it)) > maxBefore }
                add(Unlock("deck_slot", "feature", "deck", at))
            }
            val eventsBefore = engine.eventSlots(before)
            if (engine.eventSlots(after) > eventsBefore) {
                val at = (before.level + 1..after.level).first { engine.eventSlots(after.copy(level = it)) > eventsBefore }
                add(Unlock("event_slot", "feature", "deck", at))
            }
            if (engine.resetLevelFor(before) in before.level + 1..after.level)
                add(Unlock("reset", "feature", "reset", engine.resetLevelFor(before)))
            if (!engine.canSync(before, now) && engine.canSync(after, now))
                add(Unlock("sync", "feature", "cloud", after.level))
            if (!GrowthProgress.active(before, now, engine.rules) && GrowthProgress.active(after, now, engine.rules))
                add(Unlock("growth", "feature", "up", after.level))
        }
        return buildJsonObject {
            put("from", before.level); put("to", after.level); put("source", source)
            val best = before.backup.bestLevel
            if (after.level <= best) put("again", true)   // still climbing back to where the player has been
            put("unlocks", JsonArray(unlocks.sortedWith(compareBy(Unlock::at, Unlock::kind, Unlock::id)).map { it.json(seen = it.kind != "pro" && it.at <= best) }))
            // Crossing a level threshold does not mint a separate reward. Swipe/offline/claim payouts are reported by their source.
            put("rewards", JsonArray(emptyList()))
        }
    }

    fun telemetry(engine: Engine, s: GameState, now: Long, gbNow: BigInteger) = buildJsonObject {
        put("mode", if (s.challengeBoard) "challenge" else "normal")
        put("level", s.level)
        put("highest", maxOf(s.level, s.backup.bestLevel))
        s.wallet.takeIf { it.signum() > 0 }?.let { put("walletLog10", RuleSet.log10(it)) }
        put("energy", s.energy)
        if (!s.challengeBoard) {
            put("lifetimeSwipes", s.account.stats[Stat.Swipes.name] ?: s.swipes.toLong())
            put("runActiveMs", s.runActiveMs)
            put("cycleActiveMs", s.cycleActiveMs)
            put("resets", s.backup.resets)
            put("syncCount", s.backup.cloud.syncs)
            put("syncGate", syncGate(engine, s, now, gbNow))
        }
    }

    private fun syncGate(engine: Engine, s: GameState, now: Long, gbNow: BigInteger) = buildJsonObject {
        val rules = engine.rules
        val repeat = s.backup.cloud.syncs > 0
        val from = s.prestigeRhythm.cycleStartedAt ?: s.account.growthEpochDay.takeIf { it >= 0 && !repeat }?.times(DAY_MS)
        val age = from?.let { (now - it).coerceAtLeast(0) }
        val min = (if (repeat) rules.v3RepeatSyncMinDays else rules.v3FirstSyncMinDays) * DAY_MS
        val level = if (rules.progressionV3) maxOf(s.level, s.prestigeRhythm.latestRun?.level ?: 0) else s.level
        val unlocked = engine.canSync(s, now)
        val blockers = buildList {
            if (s.backup.resets < rules.syncMinResets) add("reset_count")
            if (level < engine.syncEntryLevel(s)) add("entry_level")
            if (rules.progressionV3) {
                if (age != null && age < min) add("min_age")
                addAll(engine.syncStallBlockers(s))
            }
            if (unlocked && gbNow.signum() <= 0) add("no_payout")
        }
        put("canSync", unlocked)
        put("blocked", JsonArray(blockers.map(::JsonPrimitive)))
        put("minResets", rules.syncMinResets)
        put("entryLevel", engine.syncEntryLevel(s))
        age?.let { put("cycleAgeMs", it) }
        if ("min_age" in blockers && age != null) put("waitDays", (min - age + DAY_MS - 1) / DAY_MS)
        s.prestigeRhythm.levelImprovement()?.let { put("levelDelta", it) }
        s.prestigeRhythm.fileYieldImprovementPermille()?.let { put("yieldDeltaPermille", it) }
    }
}

/** Lifetime scene keys plus bounded high-water marks for recurring UTC offerings. */
@Serializable
data class MiruSceneHistory(
    val seen: Set<String> = emptySet(),
    val season: Long = 0,
    val events: Map<String, Long> = emptyMap(),
    val pendingPurchase: String? = null,
)
