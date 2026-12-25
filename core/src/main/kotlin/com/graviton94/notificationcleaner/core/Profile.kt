package com.graviton94.notificationcleaner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** How this player looks to others. The name and the friends live on the server (functions/social.py); pictures and frames are earned here. */
@Serializable
data class PlayerProfile(
    val picture: String = "",
    val frame: String = "",
    val bought: Set<String> = emptySet(),
    /** Frames won in the weekly rankings. */
    val frames: Set<String> = emptySet(),
    /** What the server's totals have already been paid for: batteries from friends on [giftDay] (the server's UTC day), friends who came by invitation. */
    val giftDay: Long = -1,
    val gifts: Int = 0,
    val invited: Int = 0,
    val thanked: Boolean = false,
)

/** Miru pictures: [need] is what earns one. [art] is the drawing's file name on the page. */
enum class MiruPicture(val id: String, val art: String, val need: Need, val goal: Int = 0) {
    Hello("hello", "a01", Need.Free),
    Box("box", "g02", Need.Reset, 1),
    Cloud("cloud", "g06", Need.Sync, 1),
    Think("think", "a08", Need.Mastery, 5),
    Watch("watch", "j03", Need.Mastery, 10),
    Medal("medal", "j04", Need.Mastery, 18),
    Trophy("trophy", "b09", Need.Top10, 1),
    Heart("heart", "n05", Need.Invite, 1),
    Friends("friends", "i03", Need.Invite, 3),
    Present("present", "i07", Need.Invite, 5),
    BigHeart("big_heart", "n08", Need.Invite, 10),
    Night("night", "c11", Need.Data, 100),
    Sleepy("sleepy", "g12", Need.Data, 100),
    Headphones("headphones", "p01", Need.Data, 150),
    Cards("cards", "g07", Need.Data, 150),
    Glasses("glasses", "k02", Need.Data, 200),
    Star("star", "k03", Need.Data, 200);

    enum class Need(val id: String) { Free("free"), Reset("reset"), Sync("sync"), Mastery("mastery"), Top10("top10"), Invite("invite"), Data("data") }
}

object Profiles {
    const val GIFT_BATTERY = 3
    const val GIFTS_A_DAY = 5
    const val INVITED_MOST = 10
    const val INVITE_BATTERY = 10
    const val WELCOME_BATTERY = 30
    /** Frames by the highest level ever reached; the rest are [RANK_FRAMES]. */
    val LEVEL_FRAMES = listOf(20, 40, 60, 90, 120)
    val RANK_FRAMES = listOf("rank_top100", "rank_top10", "rank_first")
    /** Comes with the Ultra pass and stays. */
    const val ULTRA_FRAME = "ultra"

    private fun best(s: GameState) = maxOf(s.level, s.backup.bestLevel)

    fun progress(s: GameState, p: MiruPicture): Int = when (p.need) {
        MiruPicture.Need.Free -> 0
        MiruPicture.Need.Reset -> everResets(s).toInt()
        MiruPicture.Need.Sync -> s.backup.cloud.syncs
        MiruPicture.Need.Mastery -> SkillBook.level(s.account.skill)
        MiruPicture.Need.Top10 -> if (s.account.profile.frames.any { it == "rank_top10" || it == "rank_first" }) 1 else 0
        MiruPicture.Need.Invite -> s.account.profile.invited
        MiruPicture.Need.Data -> 0
    }

    fun owns(s: GameState, picture: String): Boolean {
        val (kind, id) = picture.split(":").takeIf { it.size == 2 } ?: return false
        if (kind == "app") return Catalog.apps.any { it.id == id && it.unlockLevel <= best(s) }
        val miru = MiruPicture.entries.firstOrNull { kind == "miru" && it.id == id } ?: return false
        return if (miru.need == MiruPicture.Need.Data) id in s.account.profile.bought else progress(s, miru) >= miru.goal
    }

    fun ownsFrame(s: GameState, frame: String) =
        frame.isEmpty() || frame in s.account.profile.frames || LEVEL_FRAMES.any { frame == "lv$it" && best(s) >= it }

    fun wear(s: GameState, picture: String?, frame: String?): GameState? {
        val old = s.account.profile
        val next = old.copy(picture = picture ?: old.picture, frame = frame ?: old.frame)
        if (next == old || picture != null && !owns(s, picture) || frame != null && !ownsFrame(s, frame)) return null
        return s.withAccount { it.copy(profile = next) }
    }

    fun buy(s: GameState, id: String, shop: Shop): GameState? {
        val item = MiruPicture.entries.firstOrNull { it.id == id && it.need == MiruPicture.Need.Data } ?: return null
        if (id in s.account.profile.bought) return null
        return shop.spend(s, item.goal.toLong())?.withAccount {
            it.copy(profile = it.profile.copy(bought = it.profile.bought + id, picture = "miru:$id"))
        }
    }

    internal fun won(s: GameState, tier: String): GameState {
        val frame = when (tier) { "first" -> "rank_first"; "top10" -> "rank_top10"; "top100" -> "rank_top100"; else -> return s }
        return s.withAccount { it.copy(profile = it.profile.copy(frames = it.profile.frames + frame)) }
    }

    /**
     * Pays what the server's totals say beyond what was already paid, so a repeated or lost answer changes nothing.
     * The limits are kept here too: whatever arrives, a day gives at most [GIFTS_A_DAY] batteries and a save [INVITED_MOST] thanks.
     */
    fun settle(engine: Engine, s: GameState, day: Long, taken: Int, invited: Int, welcomed: Boolean, now: Long): Pair<GameState, Int> {
        val old = s.account.profile
        val sane = kotlin.math.abs(day - now.floorDiv(DAY_MS)) <= 1 && day >= old.giftDay
        val had = if (day == old.giftDay) old.gifts else 0
        val gifts = if (sane) taken.coerceIn(had, GIFTS_A_DAY) else had
        val friends = invited.coerceIn(old.invited, INVITED_MOST)
        val battery = (gifts - had) * GIFT_BATTERY + (friends - old.invited) * INVITE_BATTERY + if (welcomed && !old.thanked) WELCOME_BATTERY else 0
        val next = old.copy(giftDay = if (sane) day else old.giftDay, gifts = if (sane) gifts else old.gifts, invited = friends, thanked = old.thanked || welcomed)
        if (next == old) return s to 0
        val paid = if (battery > 0) engine.addEnergy(s, battery, now, allowReserve = true) else s
        return paid.withAccount { it.copy(profile = next) } to battery
    }

    fun json(s: GameState) = buildJsonObject {
        val worn = s.account.profile
        put("picture", worn.picture.ifEmpty { "miru:hello" }); put("frame", worn.frame); put("data", s.account.credits); put("level", s.level); put("best", best(s))
        putJsonArray("miru") {
            MiruPicture.entries.forEach { p -> add(buildJsonObject {
                put("id", "miru:${p.id}"); put("art", p.art); put("need", p.need.id); put("goal", p.goal)
                put("now", minOf(p.goal, progress(s, p))); put("owned", owns(s, "miru:${p.id}")) }) }
        }
        putJsonArray("apps") {
            Catalog.apps.sortedBy { it.unlockLevel }.forEach { a -> add(buildJsonObject {
                put("id", "app:${a.id}"); put("level", a.unlockLevel); put("owned", owns(s, "app:${a.id}")) }) }
        }
        putJsonArray("frames") {
            LEVEL_FRAMES.forEach { add(buildJsonObject { put("id", "lv$it"); put("level", it); put("owned", ownsFrame(s, "lv$it")) }) }
            (RANK_FRAMES + ULTRA_FRAME).forEach { add(buildJsonObject { put("id", it); put("owned", ownsFrame(s, it)) }) }
        }
        put("giftBattery", GIFT_BATTERY); put("inviteBattery", INVITE_BATTERY); put("welcomeBattery", WELCOME_BATTERY)
    }
}
