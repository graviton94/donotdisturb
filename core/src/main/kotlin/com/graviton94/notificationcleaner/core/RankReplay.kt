package com.graviton94.notificationcleaner.core

import com.sun.net.httpserver.HttpServer
import java.math.BigInteger
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val RANK_RUN_MS = 60_000L

@Serializable
data class RankMove(val rowId: Long, val atMs: Long)

@Serializable
data class RankRun(val utcDay: Long, val moves: List<RankMove>)

@Serializable
data class RankReplayResult(val points: Int, val cap: Int, val swipeLimit: Int)

object RankReplay {
    fun verify(run: RankRun): RankReplayResult {
        require(run.utcDay in 0..100_000)
        val start = run.utcDay * DAY_MS
        val rules = RuleSet(firstRunFreeSwipes = 0)
        val engine = Engine(rules)
        var board = Meta(engine).challengeBoard(start)
        val rule = ChallengeRule.today(start)
        require(run.moves.size in 1..rule.swipeLimit)
        var last = -1L
        var raw = BigInteger.ZERO
        for ((id, ms) in run.moves) {
            require(id > 0 && ms in 0 until RANK_RUN_MS && ms >= last)
            val outcome = requireNotNull(engine.swipe(board, id, start + ms))
            last = ms
            board = outcome.state
            raw += rule.points(outcome)
        }
        return RankReplayResult(rule.normalized(raw), ChallengeRule.MAX_WEEKLY_POINTS, rule.swipeLimit)
    }
}

/** Cloud Run owns authentication and permits only the Functions service account. */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    HttpServer.create(InetSocketAddress(port), 32).apply {
        executor = Executors.newFixedThreadPool(4)
        jsonEndpoint("/verify", 8_192) { payload ->
            Json.encodeToString(RankReplay.verify(Json.decodeFromString<RankRun>(payload)))
        }
        jsonEndpoint("/contest/verify", 8_192) { payload ->
            """{"points":${Contest.replay(Json.decodeFromString<ContestRun>(payload))},"swipeLimit":${Contest.SWIPES}}"""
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
