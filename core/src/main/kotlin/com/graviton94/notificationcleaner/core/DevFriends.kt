package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*

/** A few made-up friends for the browser build, answering like functions/social.py so the page can be played and tested without the server. */
internal class DevFriends {
    private class Friend(val code: String, val name: String, val picture: String, val frame: String, var sent: Boolean = false, var gift: Boolean = false)
    private val code = "MRU7K2PQ"
    private var name = ""; private var picture = ""; private var frame = ""
    private var taken = 0; private var invited = 1; private var inviter = false; private var notes = 0
    private val friends = mutableListOf(Friend("AAAA2222", "잠꾸러기", "miru:sleepy", "lv60", gift = true), Friend("BBBB3333", "민트초코", "app:tube", "rank_top10", gift = true),
        Friend("CCCC4444", "Loop99", "app:alarm", "lv20", sent = true))
    private val requests = mutableListOf(Friend("DDDD5555", "야근요정", "miru:think", "lv40"))
    private var asked = 0

    fun call(q: Map<String, String>, session: WebSession, now: Long): String {
        val one = q["code"].orEmpty()
        val reason: String? = when (q["do"]) {
            "home", "joined", "frames", "report" -> null
            "profile" -> q["name"].let { n -> if (n != null && !Regex("[가-힣A-Za-z0-9]{2,10}").matches(n)) "name" else { n?.let { name = it }; q["picture"]?.let { picture = it }; q["frame"]?.let { frame = it }; null } }
            "ask" -> when { one == code -> "self"; friends.any { it.code == one } -> "already"; one == "EEEE6666" -> { asked++; null }; else -> "code" }
            "invite" -> if (inviter) "invite_closed" else if (one == "EEEE6666") { inviter = true; null } else "code"
            "accept" -> { requests.firstOrNull { it.code == one }?.let { requests -= it; friends += it }; null }
            "drop", "block" -> { friends.removeAll { it.code == one }; requests.removeAll { it.code == one }; null }
            "send" -> { friends.filter { one.isEmpty() || it.code == one }.forEach { it.sent = true }; null }
            "take" -> { friends.filter { it.gift }.take(Profiles.GIFTS_A_DAY - taken).forEach { it.gift = false; taken++ }; null }
            "feedback" -> if (notes++ < 3) null else "tomorrow"
            else -> "code"
        }
        fun who(f: Friend) = buildJsonObject { put("code", f.code); put("name", f.name); put("picture", f.picture); put("frame", f.frame); put("sent", f.sent); put("gift", f.gift) }
        val day = now.floorDiv(DAY_MS)
        val view = buildJsonObject {
            put("ok", reason == null); reason?.let { put("reason", it) }
            put("day", day); put("code", code); put("name", name); put("hidden", false); put("nameDays", 0); put("picture", picture); put("frame", frame)
            put("frames", JsonArray(emptyList())); put("slots", 10 + invited); put("friends", JsonArray(friends.map(::who))); put("requests", JsonArray(requests.map(::who))); put("asked", asked)
            putJsonObject("taken") { put("day", day); put("n", taken) }; put("takeMost", Profiles.GIFTS_A_DAY)
            put("invited", invited); put("invitedMost", Profiles.INVITED_MOST); put("inviter", inviter); put("canInvite", !inviter); put("counted", false)
        }
        return JsonObject(view + ("paid" to Json.parseToJsonElement(session.settleSocial(day, taken, invited, inviter, now)))).toString()
    }
}
