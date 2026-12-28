package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class DungeonTest {
    private val rules=RuleSet.growthV1()
    private val cfg=DungeonRules()
    private val e=Engine(rules.copy(setPlay=rules.setPlay!!.copy(dungeon=cfg)))
    private val now=Contest.start(400)
    private fun account(level:Int=90,rank:Int=100): GameState {
        val s=e.newGame(now,7)
        return s.copy(level=level,appLevels=Catalog.forRules(e.rules).associate { it.id to rank },
            runEarned=e.rules.levelP(level),earnRate=100.toBigInteger())
    }
    private fun parse(x:String)=Json.parseToJsonElement(x).jsonObject
    private fun session(s:GameState=account())=WebSession(e,s,now).also { it.meta(now) }
    private fun WebSession.book()=state.account.dungeon!!
    private fun WebSession.args()=mapOf("dungeonId" to "data","revision" to book().revision.toString(),
        "sessionId" to book().run?.sessionId.orEmpty(),"floor" to "1")
    private fun WebSession.doOp(op:String,q:Map<String,String> = args(),t:Long=now)=parse(dungeon(op,q,t))
    private fun WebSession.move(): JsonObject {
        val r=book().run!!
        return doOp("move",args()+("id" to SaveCodec.decode(r.board).rows.first().id.toString()))
    }
    @Test fun gatesAndRank() {
        assertFalse("dungeon" in parse(WebSession(Engine(rules),account(),now).meta(now)))
        for ((id,lv) in cfg.levels) for (n in listOf(lv-1,lv)) {
            val w=session(account(n))
            val d=parse(w.meta(now))["dungeon"]?.jsonObject
            assertEquals(n>=lv,d?.get("dungeons")?.jsonArray?.single { it.jsonObject["dungeonId"]!!.jsonPrimitive.content==id }?.jsonObject?.get("unlocked")?.jsonPrimitive?.boolean ?: false)
            val reset=e.factoryReset(w.state,now)!!
            assertEquals(n,reset.account.dungeon!!.high)
            assertEquals(1,session(reset).state.level)
        }
        val w=session()
        val before=RankedBuild.encode(RankedBuild.of(w.state))
        w.doOp("start")
        assertEquals(before,RankedBuild.encode(RankedBuild.of(w.state)))
        assertTrue(before.toByteArray().size<=48000)
    }
    @Test fun singleDebit() {
        val w=session()
        repeat(3) {
            w.doOp("start");w.doOp("pause");w.doOp("resume");w.doOp("finish")
            assertEquals(it+1,w.book().spent["data"])
        }
        for(op in listOf("start","sweep")) assertEquals("entries",w.doOp(op)["reason"]!!.jsonPrimitive.content)
    }
    @Test fun partial() {
        for ((bp,n) in listOf(7500 to 3,4999 to 1,0 to 0)) assertEquals(n.toBigInteger(),Dungeon.partial(8.toBigInteger(),bp))
        val w=session();w.doOp("start")
        val r=w.doOp("finish")["result"]!!.jsonObject
        assertTrue(r["received"]!!.jsonObject.isEmpty() && r["first"]!!.jsonObject.isEmpty())
        assertTrue(w.book().claimed.isEmpty())
    }
    @Test fun winAndSweep() {
        val w=session()
        w.doOp("start")
        val r=generateSequence { w.move() }.take(10).first { "result" in it }
        assertTrue("dungeonRun" in r["state"]!!.jsonObject)
        val result=r["result"]!!.jsonObject
        assertEquals("2",result["received"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertEquals("1",result["first"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertTrue(w.doOp("sweep")["result"]!!.jsonObject["first"]!!.jsonObject.isEmpty())
        assertEquals(5L,w.state.account.credits)
    }
    @Test fun retryAndRace() {
        val w=session()
        val q=w.args()
        assertEquals(w.doOp("start",q),w.doOp("start",q))
        val end=w.args()
        val result=w.doOp("finish",end)
        assertEquals(result,w.doOp("finish",end))
        assertEquals(result["result"],session(SaveCodec.decode(w.save())).doOp("finish",end)["result"])
        assertFalse(w.doOp("move",end)["ok"]!!.jsonPrimitive.boolean)
    }
    @Test fun monday() {
        val w=session();w.doOp("start")
        val a=w.doOp("move",w.args(),now+7*DAY_MS)
        assertEquals("week",a["reason"]!!.jsonPrimitive.content)
        assertTrue("result" in a)
        assertTrue(w.book().spent.isEmpty());assertNull(w.book().run)
    }
    @Test fun frozenDeck() {
        val w=session(account(rank=7).withAccount { it.copy(premium=account().appLevels.keys.associateWith { 3 }) })
        w.doOp("start");w.doOp("pause")
        val before=w.book().run!!.board
        val reset=e.factoryReset(w.state.withAccount { it.copy(premium=emptyMap()) },now)!!
        val restored=session(reset);restored.doOp("resume")
        assertEquals(before,restored.book().run!!.board)
        assertTrue(SaveCodec.decode(before).account.premium.values.all { it==3 })
    }
    @Test fun isolation() {
        val w=session();val initial=w.state
        w.doOp("start");w.move()
        assertEquals(initial,w.state.withAccount { initial.account })
    }
    @Test fun resume() {
        assertNull(SaveCodec.decode(SaveCodec.encode(account())).account.dungeon)
        val w=session();w.doOp("start")
        val x=session(SaveCodec.decode(w.saveChecked()))
        assertFalse("dungeonRun" in parse(x.snapshot(now)))
        w.doOp("resume");x.doOp("resume")
        assertEquals(w.move(),x.move())
    }
    @Test fun mutationAndDuplicates() {
        val start=account().withAccount { it.copy(prestigeExchange=PrestigeExchangeInventory(mutation=MutationResearchRight("game_blocks"))) }
        for (i in 0..12) {
            val s=Dungeon.current(start,now+i*7*DAY_MS,cfg)
            val pool=Dungeon.eligible(s,"p")
            assertEquals(Category.Media in Dungeon.kinds(s.account.dungeon!!,"p"),"game_blocks" in pool)
            assertEquals(pool.distinct(),pool)
        }
        val w=session();w.doOp("autoDeck")
        val id=w.book().decks.getValue("data").first()
        assertFalse(w.doOp("saveDeck",w.args()+("ids" to "$id,$id"))["ok"]!!.jsonPrimitive.boolean)
    }
}
