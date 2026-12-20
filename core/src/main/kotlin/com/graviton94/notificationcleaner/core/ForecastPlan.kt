package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** A visible A-X-Y-A becomes A-Y-A or A-X-A. Never use unseen drops to propose a move. */
@Serializable
data class ForecastPlan(val app: String, val top: Long, val gap: Long, val bottom: Long, val atSwipe: Int) {
    fun valid(engine: Engine,s: GameState): Boolean {
        if (!engine.rhythmOn(s) || s.swipes!=atSwipe || s.pattern.isNotEmpty() || engine.forecast(s)!=app) return false
        val i = s.rows.indexOfFirst { it.id==gap }
        if (i !in 1 until s.rows.lastIndex) return false
        val a = s.rows[i-1]
        val b = s.rows[i+1]
        return a.id==top && b.id==bottom && a.kind==RowKind.App && b.kind==RowKind.App &&
            a.app==app && b.app==app && a.count+b.count>=engine.rules.threshold && s.rows[i].plainGap()
    }
}

private fun Row.plainGap() = kind==RowKind.App || kind==RowKind.Spam

internal fun Engine.plans(s: GameState,now: Long): List<Pair<Long,ForecastPlan>> {
    if (!rhythmOn(s) || rules.planPermille<=0 || s.swipes<6 || s.pattern.isNotEmpty() ||
        stageLive(s,now) || s.rhythm.untilStage<=1 || s.rhythm.plan!=null || s.rows.size<4) return emptyList()
    val guideLeft = if (guideSwipe(s)) rules.firstRunFreeSwipes-s.swipes else 0
    if (!feverActive(s,now) && s.energy.toLong()+s.freeSwipes+guideLeft<2) return emptyList()
    val app = forecast(s,1) ?: return emptyList()
    val r = s.rows
    val result = mutableListOf<Pair<Long,ForecastPlan>>()
    val contacts = mergeTargets(s)
    if (contacts.isEmpty()) return emptyList()
    for (i in r.size-4 downTo 0) {
        val top=r[i]
        val bottom=r[i+3]
        if (top.kind!=RowKind.App || bottom.kind!=RowKind.App || top.app!=app || bottom.app!=app ||
            top.count+bottom.count<rules.threshold || !r[i+1].plainGap() || !r[i+2].plainGap()) continue
        for (j in 2 downTo 1) {
            val first = r[i+j]
            if (first in contacts) continue
            result += first.id to ForecastPlan(app,top.id,r[i+3-j].id,bottom.id,s.swipes+1)
        }
    }
    return result
}

internal fun JsonObjectBuilder.putPlan(engine: Engine,s: GameState,now: Long) {
    val ready = s.rhythm.plan?.takeIf { it.valid(engine,s) }
    val plan = ready ?: engine.plans(s,now).firstOrNull()?.second ?: return
    putJsonObject("forecastPlan") {
        put("phase",if (ready!=null) "ready" else "possible")
        put("app",plan.app)
        put("atSwipe",s.swipes)
        putJsonArray("matchIds") { add(JsonPrimitive(plan.top)); add(JsonPrimitive(plan.bottom)) }
        put("bonusPermille",engine.rules.planPermille)
    }
}
