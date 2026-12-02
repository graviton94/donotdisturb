package com.graviton94.notificationcleaner.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigInteger

/** Big numbers are saved as decimal strings (07 architecture: exact, never floating point). */
object BigIntegerSerializer : KSerializer<BigInteger> {
    override val descriptor = PrimitiveSerialDescriptor("BigInteger", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: BigInteger) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder) = BigInteger(decoder.decodeString())
}

/**
 * The whole game save: one JSON document, written as a transaction after every swipe, purchase and reset
 * (18 meta-and-ops). Unknown keys are ignored and missing keys take their defaults, so older saves load into
 * newer rules; [SAVE_VERSION] marks format breaks that need a migration.
 */
object SaveCodec {
    const val SAVE_VERSION = 1
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }

    fun encode(s: GameState): String = """{"save":$SAVE_VERSION,"economy":2,"packs":${json.encodeToString(Catalog.packs.map { it.name })},"state":${json.encodeToString(GameState.serializer(), s)}}"""

    fun decode(text: String): GameState {
        val root = json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject
        val version = root["save"]?.toString()?.toInt() ?: 0
        require(version <= SAVE_VERSION) { "save $version is newer than this build ($SAVE_VERSION)" }
        val saved = root.getValue("state").jsonObject
        val state = if (root["economy"]?.jsonPrimitive?.intOrNull == 2)
            json.decodeFromJsonElement(GameState.serializer(), saved) else migrateEconomy(saved)
        if ("알림 해일" !in state.account.titles) return state
        return state.withAccount { it.copy(titles = it.titles - "알림 해일" + Achievement.Wave9.title) }
    }

    private fun migrateEconomy(saved: JsonObject): GameState {
        val backup = saved["backup"]?.jsonObject ?: JsonObject(emptyMap())
        val cloud = backup["cloud"]?.jsonObject ?: JsonObject(emptyMap())
        val backupItems = backup["items"]?.jsonObject ?: JsonObject(emptyMap())
        val cloudItems = cloud["items"]?.jsonObject ?: JsonObject(emptyMap())
        // The original purchase discount was not saved. Refund the old undiscounted catalog price.
        val files = retiredCost(backupItems["AutoClean"]?.jsonPrimitive?.intOrNull ?: 0, 10, 4, 1_500)
        val gb = retiredCost(cloudItems["CloudAuto"]?.jsonPrimitive?.intOrNull ?: 0, 3, 8, 2_000)
        val cleanedCloud = JsonObject(cloud + ("items" to JsonObject(cloudItems - "CloudAuto")))
        val cleanedBackup = JsonObject(backup + mapOf("items" to JsonObject(backupItems - "AutoClean"), "cloud" to cleanedCloud))
        val state = json.decodeFromJsonElement(GameState.serializer(), JsonObject(saved + ("backup" to cleanedBackup)))
        val balance = state.backup.filesExact + files
        val cloudBalance = state.backup.cloud.gbExact + gb
        val rules = RuleSet()
        val energy = state.energy.coerceIn(0, rules.energyCap + state.powerBankReserve.coerceAtLeast(0))
        val gauge = (saved["gauge"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 100) * 100
        return state.copy(
            energy = energy,
            powerBankReserve = (energy - rules.energyCap).coerceAtLeast(0),
            nextChargeAt = if (energy >= rules.energyCap) 0 else state.nextChargeAt,
            feverGaugeBp = maxOf(state.feverGaugeBp, gauge),
            backup = state.backup.copy(files = balance.legacyPrestige(), filesWide = balance.widePrestige(),
                cloud = state.backup.cloud.copy(gb = cloudBalance.legacyPrestige(), gbWide = cloudBalance.widePrestige())),
        )
    }

    private fun retiredCost(ranks: Int, maxRank: Int, base: Long, growth: Int): BigInteger {
        val rules = RuleSet()
        return (0 until ranks.coerceIn(0, maxRank)).fold(BigInteger.ZERO) { total, rank ->
            total + rules.prestigePriceExact(base, growth, rank)
        }
    }
}
