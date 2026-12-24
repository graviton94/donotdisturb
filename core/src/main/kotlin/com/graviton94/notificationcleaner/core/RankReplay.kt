package com.graviton94.notificationcleaner.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val RANK_RUN_MS = 60_000L

@Serializable
data class RankMove(val rowId: Long, val atMs: Long)

@Serializable
data class RankRun(val utcDay: Long, val moves: List<RankMove>, val build: String)

/** [gained]: weekly contest only, the points the swipes earned. The server stores this one, never the phone's. */
@Serializable
data class RankReplayResult(val points: Int, val cap: Int, val swipeLimit: Int, val league: Int, val face: String = "", val gained: Int? = null, val power: Int? = null)

object RankReplay {
    fun verify(run: RankRun): RankReplayResult {
        require(run.utcDay in 0..100_000)
        val play = DailyPlay(run.utcDay, RankedBuild.decode(run.build))
        return RankReplayResult(play.replay(run.moves), ChallengeRule.MAX_WEEKLY_POINTS, play.swipeLimit, RankLeague.of(play.power), RankedBuild.face(play.build), power = play.power)
    }
}

/** Moves plus the player's build, escaped inside JSON. */
private const val RUN_BYTES = 96_000

/** Cloud Run owns authentication and permits only the Functions service account. */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    HttpServer.create(InetSocketAddress(port), 32).apply {
        executor = Executors.newFixedThreadPool(4)
        jsonEndpoint("/verify", RUN_BYTES) { payload ->
            Json.encodeToString(RankReplay.verify(Json.decodeFromString<RankRun>(payload)))
        }
        jsonEndpoint("/contest/verify", RUN_BYTES) { payload ->
            Json.encodeToString(Contest.verify(Json.decodeFromString<ContestRun>(payload)))
        }
        jsonEndpoint("/save/check", 900_000) { payload ->
            val save = SaveCodec.decode(payload)
            """{"level":${save.level}}"""
        }
        start()
    }
}

private fun HttpServer.jsonEndpoint(path: String, limit: Int, operation: (String) -> String) {
    createContext(path) { exchange ->
        exchange.use {
            val (status, body) = try {
                require(it.requestMethod == "POST" && it.requestURI.path == path)
                val payload = it.requestBody.readNBytes(limit + 1)
                require(payload.size <= limit)
                200 to operation(payload.decodeToString())
            } catch (_: IllegalArgumentException) {
                422 to "{}"
            } catch (_: NoSuchElementException) {
                422 to "{}"
            }
            val bytes = body.encodeToByteArray()
            it.responseHeaders.set("Content-Type", "application/json")
            it.sendResponseHeaders(status, bytes.size.toLong())
            it.responseBody.write(bytes)
        }
    }
}
