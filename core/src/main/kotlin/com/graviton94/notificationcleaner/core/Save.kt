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
import java.security.MessageDigest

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
    const val SAVE_VERSION = 2
    private const val LEGACY_WRITE_VERSION = 1
    private const val MAX_BYTES = 900_000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }

    fun encode(s: GameState, checked: Boolean = false, legacyMiruCloud: Boolean = false): String {
        val payload = if (legacyMiruCloud) MiruSaveNames.cloudProjection(s, json) else json.encodeToString(GameState.serializer(), s)
        val version = if (checked) SAVE_VERSION else LEGACY_WRITE_VERSION
        val integrity = if (checked) ",\"sha256\":\"${digest(payload)}\"" else ""
        return """{"save":$version,"economy":2,"packs":${json.encodeToString(Catalog.packs.map { it.name })},"state":$payload$integrity}"""
    }

    fun decode(text: String): GameState = readState(text, true)

    private fun readState(text: String, allowDungeon: Boolean): GameState {
        require(text.length < MAX_BYTES && text.toByteArray().size < MAX_BYTES) { "save too large" }
        requireSafeNesting(text)
        val root = json.parseToJsonElement(text).jsonObject
        val version = root["save"]?.let {
            val scalar = it.jsonPrimitive
            require(!scalar.isString)
            requireNotNull(scalar.intOrNull)
        } ?: 0
        require(version in 0..SAVE_VERSION) { "unsupported save version" }
        val saved = root.getValue("state").jsonObject
        if (version == 2) {
            require(root["economy"]?.jsonPrimitive?.intOrNull == 2) { "unsupported economy version" }
            require(root["sha256"]?.jsonPrimitive?.content == digest(saved.toString())) { "save checksum mismatch" }
        }
        val state = if (root["economy"]?.jsonPrimitive?.intOrNull == 2)
            json.decodeFromJsonElement(GameState.serializer(), saved) else migrateEconomy(saved)
        require(state.level > 0 && state.energy >= 0 && state.wallet.signum() >= 0 && state.runEarned.signum() >= 0)
        require(state.rows.isNotEmpty() && state.rows.size <= 256 && state.active.isNotEmpty())
        if (version == 2) {
            require(state.active.all { (state.appLevels[it] ?: 0) > 0 })
            require(state.rows.all { it.kind != RowKind.App || it.app != null })
        }
        state.account.dungeon?.let { book ->
            require(allowDungeon && book.revision >= 0 && book.high >= 0)
            require(book.peaks.values.all { it > 0 } && book.spent.values.all { it >= 0 })
            book.run?.let { run ->
                require(run.dungeonId in DungeonRules().levels && run.floor in 1..Dungeon.goals.size)
                require(run.movesLeft > 0 && run.reward.toBigInteger().signum() >= 0)
                val board = readState(run.board, false)
                require(board.runEarned.toString() == run.earned && board.active.distinct() == board.active)
            }
        }
        val named = MiruSaveNames.read(state, saved, json)
        if ("알림 해일" !in named.account.titles) return named
        return named.withAccount { it.copy(titles = it.titles - "알림 해일" + Achievement.Wave9.title) }
    }

    enum class RecoverySource { PRIMARY, PREVIOUS, MISSING, UNREADABLE }
    data class Recovery(val source: RecoverySource, val state: GameState?)

    /** The caller must retain both inputs on unreadable saves. A future schema should wait for an app update. */
    fun recover(primary: String?, previous: String?): Recovery {
        if (primary == null && previous == null) return Recovery(RecoverySource.MISSING, null)
        val state = primary?.let { runCatching { decode(it) }.getOrNull() }
        if (state != null) return Recovery(RecoverySource.PRIMARY, state)
        if (primary != null && runCatching {
                require(primary.length < MAX_BYTES)
                requireSafeNesting(primary)
                json.parseToJsonElement(primary).jsonObject["save"]?.jsonPrimitive?.intOrNull
            }
                .getOrNull()?.let { it > SAVE_VERSION } == true) return Recovery(RecoverySource.UNREADABLE, null)
        val backup = previous?.let { runCatching { decode(it) }.getOrNull() }
        return if (backup == null) Recovery(RecoverySource.UNREADABLE, null) else Recovery(RecoverySource.PREVIOUS, backup)
    }

    private fun digest(payload: String): String = MessageDigest.getInstance("SHA-256")
        .digest(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun requireSafeNesting(text: String) {
        var depth = 0
        var quoted = false
        var escaped = false
        for (char in text) {
            if (quoted) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') quoted = false
            } else when (char) {
                '"' -> quoted = true
                '{', '[' -> require(++depth <= 64) { "save nesting too deep" }
                '}', ']' -> require(--depth >= 0) { "unbalanced save" }
            }
        }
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
