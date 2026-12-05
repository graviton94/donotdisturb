package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** The old names survive only at the save boundary while older cloud clients still write. */
internal object MiruSaveNames {
    fun read(state: GameState, payload: JsonObject, json: Json): GameState {
        val backup = payload["backup"] as? JsonObject
        val cloud = backup?.get("cloud") as? JsonObject
        val account = cloud?.get("account") as? JsonObject
        val legacy = (account?.get("alliSceneHistory") as? JsonObject)?.let {
            json.decodeFromJsonElement(MiruSceneHistory.serializer(), it)
        }
        val current = state.account
        val history = current.miruSceneHistory
        fun canonical(id: String) = if (id.startsWith("alli_")) "miru_" + id.removePrefix("alli_") else id
        val owned = current.ownedCosmetics.map(::canonical).toSet()
        val equipped = current.equippedCosmetics.toMutableMap()
        val oldOutfit = equipped.remove("alli_outfit")?.let(::canonical)
        val newOutfit = equipped.remove("miru_outfit")?.let(::canonical)
        val selected = newOutfit?.takeIf { it in owned } ?: oldOutfit?.takeIf { it in owned }
        selected?.let { equipped["miru_outfit"] = it }
        val merged = if (history == null && legacy == null) null else MiruSceneHistory(
            seen = (history?.seen.orEmpty() + legacy?.seen.orEmpty()).map(::canonical).toSet(),
            season = maxOf(history?.season ?: 0, legacy?.season ?: 0),
            events = buildMap {
                putAll(legacy?.events.orEmpty())
                history?.events?.forEach { (key, at) -> put(key, maxOf(get(key) ?: at, at)) }
            },
            pendingPurchase = (history?.pendingPurchase ?: legacy?.pendingPurchase)?.let(::canonical),
        )
        val normalized = current.copy(miruSceneHistory = merged, ownedCosmetics = owned, equippedCosmetics = equipped)
        return if (normalized == current) state else state.withAccount { normalized }
    }

    fun cloudProjection(state: GameState, json: Json): String {
        fun legacy(id: String) = if (id.startsWith("miru_")) "alli_" + id.removePrefix("miru_") else id
        val oldNames = state.withAccount { account ->
            account.copy(
                miruSceneHistory = account.miruSceneHistory?.let { old ->
                    old.copy(seen = old.seen.map(::legacy).toSet(), pendingPurchase = old.pendingPurchase?.let(::legacy))
                },
                ownedCosmetics = account.ownedCosmetics.map(::legacy).toSet(),
                equippedCosmetics = account.equippedCosmetics.mapKeys { legacy(it.key) }.mapValues { legacy(it.value) },
            )
        }
        val root = json.encodeToJsonElement(GameState.serializer(), oldNames) as JsonObject
        val backup = root["backup"] as? JsonObject ?: return root.toString()
        val cloud = backup["cloud"] as? JsonObject ?: return root.toString()
        val account = cloud["account"] as? JsonObject ?: return root.toString()
        val history = account["miruSceneHistory"] ?: return root.toString()
        val projected = JsonObject(account - "miruSceneHistory" + ("alliSceneHistory" to history))
        return JsonObject(root + ("backup" to JsonObject(backup + ("cloud" to JsonObject(cloud + ("account" to projected)))))).toString()
    }
}
