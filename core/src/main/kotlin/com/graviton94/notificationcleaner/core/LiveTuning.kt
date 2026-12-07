package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Scheduled content packs for ordinary play. The catalog and saved content version stay independent. */
enum class LiveEvent(val id: String, val title: String, val bonusPermille: Int, val rewardMilliMinutes: Int = 0) {
    ChainWeek("chain_week", "연쇄 주간", 120),
    AsiaWeek("asia_week", "아시아권 시너지 주간", 180),
    ReturnWeekend("return_weekend", "복귀 정산 주말", 0),
    CleanRelay("clean_relay", "정리 릴레이", 0, 30),
    QuietInbox("quiet_inbox", "고요한 알림창", 0, 40),
    MixedDesk("mixed_desk", "다섯 색 책상", 0, 30),
    BurstWorkshop("burst_workshop", "낙하 연쇄 실험실", 0, 50);

    internal fun qualifies(deck: List<String>, bursts: List<Row>, swiped: Row?): Boolean = when (this) {
        ReturnWeekend -> false
        ChainWeek -> bursts.size >= 3
        AsiaWeek -> deck.count { Catalog.app(it).region == Region.Asia } >= 2 &&
            bursts.any { it.app?.let { app -> Catalog.app(app).region == Region.Asia } == true }
        CleanRelay -> bursts.size >= 3
        QuietInbox -> swiped?.kind == RowKind.Spam || swiped?.kind == RowKind.Alert
        MixedDesk -> bursts.size >= 2 && deck.map { Catalog.app(it).category }.distinct().size >= 5
        BurstWorkshop -> bursts.size >= 5
    }
}

data class LiveEventWindow(val event: LiveEvent, val startAt: Long, val endAt: Long) {
    init {
        require(valid(event, startAt, endAt))
    }

    fun active(now: Long) = now >= startAt && now < endAt

    companion object {
        internal fun valid(event: LiveEvent, startAt: Long, endAt: Long): Boolean {
            val days = if (event == LiveEvent.ReturnWeekend) 2 else 7
            return startAt >= 0 && endAt > startAt && endAt <= 8_640_000_000_000_000 && endAt - startAt <= days * DAY_MS
        }
    }
}

data class LiveTuning(
    val veteranOfflinePercentDelta: Int = 0,
    val eventBonusScalePermille: Int = 1_000,
    val event: LiveEventWindow? = null,
    val openingUpgradeScalePermille: Int = 1_000,
    val schedule: List<LiveEventWindow> = emptyList(),
    val offlineMinimumMinutes: Int = DEFAULT_OFFLINE_MINUTES,
) {
    init {
        require(veteranOfflinePercentDelta in -1..1 && eventBonusScalePermille in 900..1_100)
        require(supportedOpeningPrice(openingUpgradeScalePermille))
        require(offlineMinimumMinutes in DEFAULT_OFFLINE_MINUTES..15)
    }

    fun eventAt(now: Long): LiveEventWindow? = event?.takeIf { it.active(now) } ?: schedule.firstOrNull { it.active(now) }

    fun bonusBasisPoints(event: LiveEvent): Int = event.bonusPermille * eventBonusScalePermille / 100
    val offlineMinimumMs: Long get() = offlineMinimumMinutes * 60_000L

    companion object {
        internal const val MAX_CONFIG_LENGTH = 16_384
        private val numericKeys = mapOf(
            "veteranOfflinePercentDelta" to (-1..1),
            "eventBonusScalePermille" to (900..1_100),
            "offlineMinimumMinutes" to (5..15),
        )
        private val windowKeys = setOf("id", "startAt", "endAt")
        internal fun document(text: String): JsonObject? = if (text.length <= MAX_CONFIG_LENGTH)
            runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject else null
        private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }

        private fun readWindow(obj: JsonObject): LiveEventWindow? {
            val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val event = LiveEvent.entries.firstOrNull { it.id == id } ?: return null
            val from = obj.number("startAt")?.longOrNull ?: return null
            val to = obj.number("endAt")?.longOrNull ?: return null
            return if (LiveEventWindow.valid(event, from, to)) LiveEventWindow(event, from, to) else null
        }

        internal fun validated(root: JsonObject): LiveTuning? {
            if (root.keys.any { it !in numericKeys && it !in setOf("openingUpgradeScalePermille", "event", "schedule") }) return null
            if (numericKeys.any { (key, range) -> key in root && root.number(key)?.intOrNull !in range }) return null
            if ("openingUpgradeScalePermille" in root &&
                root.number("openingUpgradeScalePermille")?.intOrNull?.let(::supportedOpeningPrice) != true) return null
            if ("event" in root && "schedule" in root) return null
            fun window(value: kotlinx.serialization.json.JsonElement?): LiveEventWindow? =
                (value as? JsonObject)?.takeIf { it.keys == windowKeys }?.let(::readWindow)
            if ("event" in root && window(root["event"]) == null) return null
            if ("schedule" in root) {
                val list = (root["schedule"] as? JsonArray)?.takeIf { it.size <= 8 } ?: return null
                val windows = list.map { window(it) ?: return null }.sortedBy { it.startAt }
                if (windows.zipWithNext().any { (a, b) -> a.endAt > b.startAt }) return null
            }
            return parse(root)
        }

        const val DEFAULT_OFFLINE_MINUTES = 5
        internal const val VETERAN_LEVEL = 124
        internal const val OPENING_PILOT_PERMILLE = 990

        private fun supportedOpeningPrice(scale: Int) = scale == OPENING_PILOT_PERMILLE || scale == 1_000
        /** A fetched document replaces the last one. Each invalid or absent field falls back independently. */
        fun parse(json: String): LiveTuning = document(json)?.let(::parse) ?: LiveTuning()

        private fun parse(root: JsonObject): LiveTuning {
            val offline = root.number("veteranOfflinePercentDelta")?.intOrNull?.takeIf { it in -1..1 } ?: 0
            val scale = root.number("eventBonusScalePermille")?.intOrNull?.takeIf { it in 900..1_100 } ?: 1_000
            val window = (root["event"] as? JsonObject)?.let(::readWindow)
            val schedule = (root["schedule"] as? kotlinx.serialization.json.JsonArray)?.takeIf { it.size <= 8 }
                ?.mapNotNull { (it as? JsonObject)?.let(::readWindow) }?.sortedBy { it.startAt }.orEmpty()
            val nonOverlapping = schedule.takeIf { it.zipWithNext().all { (a, b) -> a.endAt <= b.startAt } }.orEmpty()
            val opening = root.number("openingUpgradeScalePermille")?.intOrNull
                ?.takeIf(::supportedOpeningPrice) ?: 1_000
            val minimum = root.number("offlineMinimumMinutes")?.intOrNull
                ?.takeIf { it in DEFAULT_OFFLINE_MINUTES..15 } ?: DEFAULT_OFFLINE_MINUTES
            return LiveTuning(offline, scale, window, opening, nonOverlapping, minimum)
        }
    }
}
