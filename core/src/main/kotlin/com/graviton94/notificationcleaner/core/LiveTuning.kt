package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Scheduled content packs for ordinary play. The catalog and saved content version stay independent. */
enum class LiveEvent(val id: String, val title: String, val bonusPermille: Int) {
    ChainWeek("chain_week", "연쇄 주간", 120),
    AsiaWeek("asia_week", "아시아권 시너지 주간", 180),
    ReturnWeekend("return_weekend", "복귀 정산 주말", 0);

    internal fun qualifies(deck: List<String>, bursts: List<Row>): Boolean = when (this) {
        ReturnWeekend -> false
        ChainWeek -> bursts.size >= 3
        AsiaWeek -> deck.count { Catalog.app(it).region == Region.Asia } >= 2 &&
            bursts.any { it.app?.let { app -> Catalog.app(app).region == Region.Asia } == true }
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
            return startAt >= 0 && endAt > startAt && endAt - startAt <= days * DAY_MS
        }
    }
}

data class LiveTuning(
    val veteranOfflinePercentDelta: Int = 0,
    val eventBonusScalePermille: Int = 1_000,
    val event: LiveEventWindow? = null,
    val openingUpgradeScalePermille: Int = 1_000,
) {
    init {
        require(veteranOfflinePercentDelta in -1..1 && eventBonusScalePermille in 900..1_100)
        require(supportedOpeningPrice(openingUpgradeScalePermille))
    }

    fun eventAt(now: Long): LiveEventWindow? = event?.takeIf { it.active(now) }

    fun bonusBasisPoints(event: LiveEvent): Int = event.bonusPermille * eventBonusScalePermille / 100

    companion object {
        internal const val VETERAN_LEVEL = 124
        internal const val OPENING_PILOT_PERMILLE = 990

        private fun supportedOpeningPrice(scale: Int) = scale == OPENING_PILOT_PERMILLE || scale == 1_000
        /** A fetched document replaces the last one. Each invalid or absent field falls back independently. */
        fun parse(json: String): LiveTuning {
            val root = runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject ?: return LiveTuning()
            fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }
            val offline = root.number("veteranOfflinePercentDelta")?.intOrNull?.takeIf { it in -1..1 } ?: 0
            val scale = root.number("eventBonusScalePermille")?.intOrNull?.takeIf { it in 900..1_100 } ?: 1_000
            val window = (root["event"] as? JsonObject)?.let { obj ->
                val id = (obj["id"] as? JsonPrimitive)?.contentOrNull
                val event = LiveEvent.entries.firstOrNull { it.id == id } ?: return@let null
                val from = obj.number("startAt")?.longOrNull ?: return@let null
                val to = obj.number("endAt")?.longOrNull ?: return@let null
                if (LiveEventWindow.valid(event, from, to)) LiveEventWindow(event, from, to) else null
            }
            val opening = root.number("openingUpgradeScalePermille")?.intOrNull
                ?.takeIf(::supportedOpeningPrice) ?: 1_000
            return LiveTuning(offline, scale, window, opening)
        }
    }
}
