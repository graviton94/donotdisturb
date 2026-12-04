package com.graviton94.notificationcleaner.core

import com.sun.net.httpserver.HttpServer
import java.math.BigInteger
import java.net.InetSocketAddress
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

/** Cloud Run owns authentication and permits only the ranking Functions service account. */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    HttpServer.create(InetSocketAddress(port), 0).apply {
        createContext("/verify") { exchange ->
            val (status, body) = try {
                require(exchange.requestMethod == "POST")
                val payload = exchange.requestBody.readNBytes(8_193)
                require(payload.size <= 8_192)
                val result = RankReplay.verify(Json.decodeFromString<RankRun>(payload.decodeToString()))
                200 to Json.encodeToString(result)
            } catch (_: IllegalArgumentException) {
                422 to "{}"
            }
            exchange.use {
                val bytes = body.encodeToByteArray()
                it.responseHeaders.set("Content-Type", "application/json")
                it.sendResponseHeaders(status, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        start()
    }
}
