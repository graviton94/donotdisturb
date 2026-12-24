package com.graviton94.notificationcleaner.core

/** Far above any level the game can be played to. Without a ceiling one forged number keeps the server multiplying for minutes. */
private const val TOP_RANK = 100_000

internal fun <K> countable(ranks: Map<K, Int>): Map<K, Int> =
    if (ranks.values.all { it <= TOP_RANK }) ranks else ranks.mapValues { minOf(it.value, TOP_RANK) }

/** Cloud items sold without an end stay as they are; the others count up to the most the shop sells. */
internal fun sold(items: Map<CloudItem, Int>): Map<CloudItem, Int> = countable(items).mapValues { (item, n) ->
    if (item == CloudItem.SyncValue || item == CloudItem.CloudOffline || item == CloudItem.Compression) n else minOf(n, item.max)
}
