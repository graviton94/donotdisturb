package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/** A manual cut only. It cannot change a resting board or a subsequent falling seam. */
data class MutationLink(val app: String, val partner: String, val rowId: Long, val upper: Long, val lower: Long) {
    fun json() = buildJsonObject {
        put("app", app)
        put("partner", partner)
        put("rowId", rowId)
        putJsonArray("matchIds") { add(JsonPrimitive(upper)); add(JsonPrimitive(lower)) }
    }
}

internal fun Engine.mutationLink(s: GameState, i: Int, now: Long? = null): MutationLink? {
    if (!rules.mutationLinks || !rules.skillPlay || s.challengeBoard || i !in 1 until s.rows.lastIndex) return null
    val gap=s.rows[i]
    if (gap.kind!=RowKind.App && gap.kind!=RowKind.Spam) return null
    val a=s.rows[i-1]
    val b=s.rows[i+1]
    if (a.kind!=RowKind.App || b.kind!=RowKind.App || a.app==b.app || a.count+b.count<rules.threshold) return null
    if (now!=null && gap.kind==RowKind.Spam && stageLive(s,now) && s.rhythm.kind(now)=="spam_rush") return null
    val m=PrestigeExchange.activeMutation(rules,s) ?: MutationTrials.active(rules,s) ?: return null
    val other=when (m.appId) { a.app -> b.app; b.app -> a.app; else -> null } ?: return null
    if (other !in s.active || Catalog.app(other).category!=m.category) return null
    if (other=="maps" && Catalog.app(other).region!=Catalog.app(m.appId).region) return null
    return MutationLink(m.appId,other,gap.id,a.id,b.id)
}

internal fun Engine.mutationLinks(s: GameState, now: Long) =
    s.rows.indices.mapNotNull { mutationLink(s,it,now) }
