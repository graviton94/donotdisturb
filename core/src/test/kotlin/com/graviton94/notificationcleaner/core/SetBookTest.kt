package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.*
import kotlin.test.*

/** X12: one effect per set. Off by default until JY signs the numbers off. */
class SetBookTest {
    private val base = RuleSet.oldSets()
    private val now = 100 * DAY_MS
    private fun load(kind: String) = checkNotNull(growthFixture(Engine(base),kind+"Play",now))
    private fun engine(book: SetBook, relay: StarSet = StarEvolution.relay) = Engine(base.copy(setPlay=book,relay=relay))
    private fun off(set: String) = Engine(base.copy(excludedSetForAudit=set))
    private fun Engine.go(s: GameState, row: Long = 4) = checkNotNull(swipe(s,row,now,true))
    private fun low(s: GameState) = s.withAccount { it.copy(premium=s.active.associateWith { 3 }) }

    @Test fun theGameRunsTheFourBaseSets() {
        val r = RuleSet.growthV1()
        assertEquals(StarEvolution.baseBook,r.setPlay)
        assertEquals(0,r.counterBp)
        assertEquals(listOf("cascade" to listOf("game_match","mail","tube"),"ignition" to listOf("settings","game_arena","green"),
            "firewall" to listOf("flash","phone","secret"),"relay" to listOf("sms","reddit","chat")),StarEvolution.setsFor(r).map { it.id to it.members })
        // No app belongs to two base sets, so finishing one never blocks another.
        assertEquals(12,StarEvolution.setsFor(r).flatMap { it.members }.distinct().size)
        // The card reads the same numbers the engine runs.
        for (set in StarEvolution.setsFor(r)) {
            val perk = StarEvolution.baseBook.of(set.id)!!
            assertEquals(perk.low to perk.high,set.low to set.high,set.id)
        }
        for (kind in listOf("guard","relay","cascade","ignition"))
            assertEquals(emptyMap(),SetPlay.read(base,load(kind)).perks)
    }

    @Test fun receiptsCarryWhatTheScreenShows() {
        val growth = Engine(RuleSet.growthV1())
        fun start(kind: String) = checkNotNull(growthFixture(growth,kind+"Play",now))
        fun json(s: String) = Json.parseToJsonElement(s).jsonObject
        fun source(s: GameState, id: String) = json(WebSession.growthV1(s,now).swipe(4,now)).getValue("effectSources").jsonArray
            .map { it.jsonObject }.single { it["id"]==JsonPrimitive(id) }
        val guard = WebSession.growthV1(start("guard").copy(guardWait=1),now)
        fun play(x: JsonObject) = x.getValue("setPlay").jsonObject
        assertEquals(json("""{"guardCount":1,"guardNeed":3}"""),play(json(guard.snapshot(now))))
        assertEquals(JsonPrimitive(1),source(start("guard").copy(guardWait=2),"firewall")["refundedCells"])
        assertEquals(json("{}"),play(json(WebSession.growthV1(start("cascade"),now).snapshot(now))))
        assertTrue(source(start("cascade"),"cascade").getValue("addedBeforeScaleP").toString()!="\"0\"")
        assertNotNull(source(growth.startFever(start("ignition"),now),"ignition")["addedBeforeScaleP"])
        val talk = source(start("relay"),"relay")
        assertEquals(JsonPrimitive("replyCount") to JsonPrimitive(2),talk["unit"] to talk["value"])
    }

    @Test fun guardChargesByTheSpamItStopsAndReplacesTheGauge() {
        val e = engine(SetBook(guard=SetPerk("battery",4,3)))
        val s = load("guard").copy(guardWait=0,feverGaugeBp=0)
        val first = e.go(s)
        // The swiped spam counts once. Nothing is paid before the third.
        assertEquals(1,first.state.guardWait)
        assertEquals(0,first.guardRefund)
        assertNull(first.setGaugeAdded["firewall"])
        val paid = e.go(s.copy(guardWait=2))
        assertEquals(1,paid.guardRefund)
        assertEquals(0,paid.state.guardWait)
        assertEquals(e.go(s.copy(guardWait=0)).state.energy+1,paid.state.energy)
        assertEquals(0,e.go(low(s).copy(guardWait=2)).guardRefund)
        assertEquals(1,e.go(low(s).copy(guardWait=3)).guardRefund)
        // An app row stops nothing, and the count survives a save.
        assertEquals(2,SaveCodec.decode(SaveCodec.encode(e.go(s.copy(guardWait=2),1).state)).guardWait)
        assertEquals(0,e.go(s.copy(guardWait=2,challengeBoard=true)).guardRefund)
    }

    @Test fun flashlightKillsCountAndOneSwipePaysOnce() {
        val e = engine(SetBook(guard=SetPerk("battery",1,1)))
        val s = load("guard")
        // Swiping the call away while 손전등 deletes the spam: two stopped, one battery.
        fun app(id: Long, name: String) = Row(id,RowKind.App,name,count=1,threshold=base.threshold)
        val rows = listOf(app(1,"flash"),Row(2,RowKind.Call),app(3,"flash"),app(4,"phone"),
            Row(5,RowKind.Spam,copyAt=300),app(6,"secret"),app(7,"phone"))
        val two = engine(SetBook(guard=SetPerk("battery",3,3))).go(s.copy(rows=rows,guardWait=0),2)
        assertTrue(two.beats.any { it is Beat.Burst })
        assertEquals(2,two.state.guardWait)
        val once = e.go(s.copy(rows=rows,guardWait=0),2)
        assertEquals(1,once.guardRefund)
        assertEquals(0,once.state.guardWait)
    }

    @Test fun ignitionPaysOnlyInFever() {
        val e = engine(SetBook(fever=SetPerk("blaze",1000,3000)))
        val s = load("ignition")
        assertEquals(10000L,e.startFever(s,now).feverUntil-now)
        assertEquals(emptyMap(),e.go(s.copy(feverGaugeBp=0)).setShare)
        val hot = e.startFever(s,now)
        val plain = off("ignition").go(hot)
        val on = e.go(hot)
        fun sum(o: SwipeOutcome) = o.beats.filterIsInstance<Beat.Burst>().sumOf { it.earned }
        assertTrue(sum(plain).signum()>0)
        assertEquals(sum(plain)*BigInteger.valueOf(4),sum(on))
        assertEquals(plain.beats.count { it is Beat.Burst },on.beats.count { it is Beat.Burst })
    }

    @Test fun cascadeKeepsTheThirdBurstBonusAndDropsTheStreak() {
        val e = engine(SetBook(chain=SetPerk("rate",250,750)))
        val s = load("cascade").copy(feverGaugeBp=0)
        val on = e.go(s).beats.filterIsInstance<Beat.Burst>()
        val plain = off("cascade").go(s).beats.filterIsInstance<Beat.Burst>()
        assertTrue(plain.size>=3)
        for (i in plain.indices) assertEquals(
            if (i<2) plain[i].earned else plain[i].earned*BigInteger.valueOf(1750)/BigInteger.valueOf(1000),on[i].earned)
        assertFalse(e.go(s).state.cascadeReady)
    }

    @Test fun editPastesTheBurstAppTwiceOnceASwipe() {
        val trio = StarEvolution.relay.copy(members=listOf("camera","edit","dance"))
        val e = engine(SetBook(relay=SetPerk("pasteAt",4,3)),trio)
        val s = load("cascade").copy(feverGaugeBp=0)
        val deck = s.active + trio.members
        val ready = s.copy(active=deck,appLevels=deck.associateWith { 80 })
            .withAccount { it.copy(premium=trio.members.associateWith { 5 }) }
        val o = e.go(ready)
        val bursts = o.beats.filterIsInstance<Beat.Burst>()
        assertTrue(bursts.size>=4)
        val third = o.beats.indexOf(bursts[2])
        val pasted = o.beats.drop(third+1).filterIsInstance<Beat.Spawn>().take(2)
        assertEquals(listOf(bursts[2].row.app,bursts[2].row.app),pasted.map { it.row.app })
        // A seam that was already waiting goes first, then the pasted pair bursts.
        assertTrue(bursts.drop(3).any { it.row.app==bursts[2].row.app })
        assertTrue("relay" in o.effectSources)
        // The board still ends inside its usual size, and the same input always gives the same result.
        assertTrue(o.state.rows.size<=e.rowCount(o.state))
        assertEquals(o.state,e.swipe(ready,4,now)!!.state)
    }

    @Test fun talkAnswersOnEveryRowThatIsLeft() {
        val trio = StarEvolution.relay.copy(members=listOf("sms","reddit","chat"))
        val e = engine(SetBook(relay=SetPerk("reply",1,2)),trio)
        fun app(id: Long, name: String) = Row(id,RowKind.App,name,count=1,threshold=base.threshold)
        val rows = listOf(app(1,"memo"),app(2,"alarm"),app(3,"chat"),Row(4,RowKind.Spam,copyAt=300),app(5,"chat"),app(6,"chat"),app(7,"alarm"))
        val s = load("cascade").copy(rows=rows,feverGaugeBp=0,active=trio.members+listOf("memo","alarm"),
            appLevels=(trio.members+listOf("memo","alarm")).associateWith { 80 })
        fun counts(tier: Int): List<Int> {
            val o = e.go(s.withAccount { it.copy(premium=trio.members.associateWith { tier }) })
            assertTrue(o.beats.any { it is Beat.Burst && it.row.app=="chat" })
            return listOf(1L,2L,7L).mapNotNull { id -> o.state.rows.find { it.id==id }?.count }
        }
        // Three stars on the first two apps is tier 1, 5·4·4 is tier 2.
        val low = counts(3)
        assertTrue(low.isNotEmpty())
        assertEquals(low.map { it+1 },counts(5))
    }

    @Test fun allFourTogetherStayBounded() {
        val trio = StarEvolution.relay.copy(members=listOf("camera","edit","dance"))
        val e = engine(SetBook(SetPerk("battery",4,3),SetPerk("blaze",1000,3000),SetPerk("pasteAt",4,3),SetPerk("rate",250,750)),trio)
        val deck = (trio.members+StarEvolution.chain.members+StarEvolution.fever.members+StarEvolution.phoneGuard.members).distinct()
        var s = load("cascade").copy(active=deck,appLevels=deck.associateWith { 80 },energy=30,feverGaugeBp=0)
            .withAccount { it.copy(premium=deck.associateWith { 5 }) }
        var moves = 0
        while (moves<5000 && e.canSwipe(s,now)) {
            s = checkNotNull(e.swipe(s,e.bestTarget(s,now) ?: s.rows.first().id,now)).state
            assertTrue(s.pattern.size<200)
            moves++
        }
        // No waiting and no fever button: the battery has to run out on its own.
        assertTrue(moves in 30..400,"$moves moves from 30 cells")
    }
}
