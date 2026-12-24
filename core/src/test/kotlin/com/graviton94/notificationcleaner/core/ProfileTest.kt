package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class ProfileTest {
    private val now = 20_800L * DAY_MS + 5_000
    private val engine = Engine(RuleSet.growthV1())
    private val shop = Shop(engine)
    private val new = engine.newGame(now, 3)

    @Test fun picturesOpenByPlayingOrCostData() {
        val first = Catalog.apps.first { it.unlockLevel > 20 }
        assertFalse(Profiles.owns(new, "app:${first.id}"))
        assertTrue(Profiles.owns(new.copy(backup = new.backup.copy(bestLevel = first.unlockLevel)), "app:${first.id}"), "a reset keeps it")
        assertTrue(Profiles.owns(new, "miru:hello"))
        for (bad in listOf("", "hello", "miru:nobody", "app:nobody", "miru:night", "a:b:c")) assertNull(Profiles.wear(new, bad, null), bad)
        assertNull(Profiles.buy(new, "night", shop), "no data")
        assertNull(Profiles.buy(new, "medal", shop), "earned, not sold")
        val rich = new.withAccount { it.copy(credits = 150) }
        val bought = assertNotNull(Profiles.buy(rich, "night", shop))
        assertEquals(50L to "miru:night", bought.account.credits to bought.account.profile.picture)
        assertNull(Profiles.buy(bought.withAccount { it.copy(credits = 500) }, "night", shop), "once")
    }

    @Test fun framesComeFromLevelsAndRankings() {
        assertNull(Profiles.wear(new, null, "lv20"))
        assertEquals("lv20", Profiles.wear(new.copy(level = 20), null, "lv20")?.account?.profile?.frame)
        assertNull(Profiles.wear(new.copy(level = 200), null, "rank_first"))
        val won = Profiles.won(new, "top10")
        assertEquals("rank_top10", Profiles.wear(won, null, "rank_top10")?.account?.profile?.frame)
        assertTrue(Profiles.owns(won, "miru:trophy"))
        assertSame(new, Profiles.won(new, "participant"))
    }

    @Test fun friendsBatteriesArePaidOnceHoweverOftenTheAnswerArrives() {
        val day = now / DAY_MS
        fun pay(s: GameState, d: Long, taken: Int, invited: Int = 0, welcomed: Boolean = false) = Profiles.settle(engine, s, d, taken, invited, welcomed, now)
        val (one, got) = pay(new, day, 2)
        assertEquals(6 to new.energy + 6, got to one.energy)
        assertEquals(one to 0, pay(one, day, 2))
        val (all, more) = pay(one, day, 5_000)
        assertEquals(9, more)
        assertEquals(0, pay(all, day - 1, 5).second, "yesterday's answer arrives late")
        assertEquals(0, pay(all, day + 400, 5).second, "no day far from today")
        assertEquals(15, pay(all, day + 1, 5).second)
        val (friends, thanks) = pay(all, day, 5, invited = 400, welcomed = true)
        assertEquals(130, thanks)
        assertEquals(0, pay(friends, day, 5, invited = 400, welcomed = true).second)
        assertTrue(Profiles.owns(friends, "miru:big_heart"))
    }

    @Test fun theSessionSaysHowMuchArrivedAndAChallengeWaits() {
        val s = WebSession(new.copy(level = 60), Tuning.Current, growthV1 = true)
        val out = Json.parseToJsonElement(s.settleSocial(now / DAY_MS, 1, 0, false, now)).jsonObject
        assertEquals(3, out.getValue("battery").jsonPrimitive.int)
        val list = Json.parseToJsonElement(s.profile(now)).jsonObject
        assertTrue(list.getValue("apps").jsonArray.any { it.jsonObject.getValue("owned").jsonPrimitive.boolean })
        assertTrue(Json.parseToJsonElement(s.wearProfile("miru:hello", "lv20", now)).jsonObject.getValue("ok").jsonPrimitive.boolean)
        assertEquals(s.saveState().account.profile, SaveCodec.decode(SaveCodec.encode(s.saveState())).account.profile)
    }
}
