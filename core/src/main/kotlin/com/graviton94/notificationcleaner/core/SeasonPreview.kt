package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/** Offline proposal only. No change to the active ranking, rewards or account. */
internal object SeasonPreview {
    data class Standing(val league:Int, val score:Long?)
    data class Result(val original:Int, val next:Int?, val revision:Long, val reason:String)

    /** One league and one season per call. Null score means no accepted record. */
    fun settle(table:Map<String,Standing>, revision:Long, final:Boolean,
               previous:Map<String,Result> = emptyMap(), closed:Boolean=false):Map<String,Result> {
        require(revision>=0 && table.values.all { it.league in 0..RankLeague.LAST && (it.score ?: 0L)>=0 })
        if (closed) return previous
        val groups=table.values.mapNotNull { it.score }.groupingBy { it }.eachCount()
        val count=groups.values.sum()
        val cut=count/5
        var ahead=0
        val ranges=groups.keys.sortedDescending().associateWith { score ->
            val start=ahead+1
            ahead+=groups.getValue(score)
            start..ahead
        }
        return table.mapValues { (id,row) ->
            val old=previous[id]
            if (old!=null && (old.revision>=revision || (!final && old.next!=null))) return@mapValues old
            val start=old?.original ?: row.league
            val span=row.score?.let { ranges.getValue(it) }
            val reason=when {
                !final -> "pending"
                span==null -> "absent"
                count<5 -> "small"
                span.last<=cut -> "up"
                span.first>count-cut -> "down"
                span.first<=cut || span.last>count-cut -> "tieAcrossCut"
                else -> "keep"
            }
            val change=when(reason) { "up" -> 1; "down" -> -1; else -> 0 }
            Result(start,if(final) (start+change).coerceIn(0,RankLeague.LAST) else null,revision,reason)
        }
    }
    fun next(power:Int):JsonObject? {
        require(power>=0)
        val target=RankLeague.opens.firstOrNull { it>power } ?: return null
        return buildJsonObject {
            put("id","power$target");put("unit","power");put("current",power.toString())
            put("target",target.toString());put("remaining",(target-power).toString())
        }
    }
}
