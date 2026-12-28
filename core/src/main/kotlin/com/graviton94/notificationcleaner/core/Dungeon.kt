package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** Only the isolated developer server and synthetic accounts supply this configuration. */
data class DungeonRules(
    val levels: Map<String,Int> = linkedMapOf("p" to 25, "files" to 40, "pieces" to 60, "data" to 80),
    val entries: Int = 3, val slots: Int = 5, val moves: Int = 10,
    val singleFrom: Int = 80, val halveFiles: Boolean = true
)

@Serializable data class DungeonBook(
    val week: Long = -1, val revision: Long = 0, val high: Int = 0,
    val single: Boolean = false, val peaks: Map<String,Int> = emptyMap(),
    val decks: Map<String,List<String>> = emptyMap(),
    val spent: Map<String,Int> = emptyMap(), val cleared: Set<String> = emptySet(),
    val claimed: Set<String> = emptySet(), val run: DungeonRun? = null,
    val lastKey: String = "", val lastResult: JsonObject? = null
)

@Serializable data class DungeonRun(
    val sessionId: String, val dungeonId: String, val floor: Int,
    val movesLeft: Int, val board: String, val reward: String,
    val earned: String = "0", val paused: Boolean = false
)

internal object Dungeon {
    val goals = listOf(
        "31623",
        "707946",
        "15848932",
        "354813390",
        "7943282348",
        "177827941004",
        "3981071705535",
        "89125093813375",
        "1995262314968880",
        "44668359215096312",
        "1000000000000000000",
        "22387211385683396120",
        "501187233627272285002",
        "11220184543019634355911",
        "251188643150958011108504",
        "5623413251903490803949511",
        "125892541179416721042395411",
        "2818382931264453819101923700",
        "63095734448019324943436013663",
        "1412537544622754302155607863931",
    ).map { it.toBigInteger() }
    fun week(now: Long) = (now / DAY_MS + 3) / 7
    fun partial(value: BigInteger, bp: Int) = value * bp.coerceIn(0,10000).toBigInteger() / 20000.toBigInteger()

    fun remember(s: GameState): GameState {
        val b = s.account.dungeon ?: DungeonBook()
        val high = maxOf(b.high,s.level,s.backup.bestLevel)
        val peaks = b.peaks.toMutableMap()
        for (id in s.account.collectedApps + s.appLevels.keys) {
            peaks[id] = maxOf(peaks[id] ?: 1, GrowthPath.peak(s,id))
        }
        return if (high == b.high && peaks == b.peaks) s else s.withAccount { it.copy(dungeon=b.copy(high=high,peaks=peaks)) }
    }
    fun current(s: GameState, now: Long, cfg: DungeonRules): GameState {
        val main = remember(s)
        val b = main.account.dungeon!!
        val w = week(now)
        if (w <= b.week) return main
        return main.withAccount { it.copy(dungeon=b.copy(week=w, revision=b.revision+1, single=b.high>=cfg.singleFrom,
            spent=emptyMap(),cleared=emptySet(),run=null,lastKey="",lastResult=null)) }
    }
    fun kinds(b: DungeonBook,id: String): List<Category> {
        val bag = Category.entries.filter { it != Category.Game }.toMutableList()
        val rng = Rng(17L + b.week*1009L + id.hashCode())
        val first = bag.removeAt(rng.next(bag.size))
        return if (b.single && rng.next(2)==0) listOf(first) else listOf(first,bag[rng.next(bag.size)])
    }
    fun eligible(s: GameState,id: String): List<String> {
        val b = s.account.dungeon!!
        val draw = kinds(b,id)
        val mutation = s.account.prestigeExchange?.mutation?.app
        return Catalog.forRules(RuleSet.growthV1()).filter { a -> a.id in b.peaks &&
            (a.category in draw || (mutation==a.id && MutationTrials.choices[a.id] in draw)) }
            .sortedByDescending { b.peaks.getValue(it.id) }.map { it.id }
    }
    fun build(s: GameState, ids: List<String>): GameState {
        val b = s.account.dungeon!!
        val mutation = s.account.prestigeExchange?.mutation?.takeIf { it.app in ids }
        return GameState(rulesVersion=s.rulesVersion, rows=listOf(Row(1,RowKind.App,ids.first())), rng=0,nextId=2,
            level=b.high,energy=1,active=ids,appLevels=ids.associateWith { b.peaks.getValue(it) },
            backup=Backup(cloud=Cloud(account=Account(premium=ids.associateWith { s.account.stars(it) },
                prestigeExchange=mutation?.let { PrestigeExchangeInventory(mutation=it) }))))
    }
    fun amount(e: Engine,s: GameState,cfg: DungeonRules,id: String,f: Int): BigInteger = when(id) {
        "p" -> s.earnRate * f.toBigInteger() / 40.toBigInteger()
        "files" -> e.backupFilesExact(s) * f.toBigInteger() / (if (cfg.halveFiles) 800 else 400).toBigInteger()
        "pieces" -> ((f+4)/5).toBigInteger()
        "data" -> ((3*f+1)/2).toBigInteger()
        else -> error("unknown dungeon")
    }
    fun pay(s: GameState,id: String,n: BigInteger): GameState = when(id) {
        "p" -> s.copy(wallet=s.wallet+n)
        "files" -> (s.backup.filesExact+n).let { s.copy(backup=s.backup.copy(files=it.legacyPrestige(),filesWide=it.widePrestige())) }
        "pieces" -> s.withAccount { it.copy(pieces=(it.pieces.toLong()+n.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
        "data" -> s.withAccount { it.copy(credits=(it.credits.toBigInteger()+n).legacyPrestige()) }
        else -> error("unknown dungeon")
    }
    fun reward(id: String,n: BigInteger) = buildJsonObject { if (n.signum()>0) put(id,n.toString()) }
    fun runJson(run: DungeonRun,cfg: DungeonRules) = buildJsonObject {
        put("sessionId",run.sessionId); put("dungeonId",run.dungeonId);put("floor",run.floor)
        put("movesTotal",cfg.moves);put("movesLeft",run.movesLeft)
        put("earnedP",run.earned);put("goalP",goals[run.floor-1].toString())
    }
    private fun app(s: GameState,id: String,peak: Int) = buildJsonObject {
        put("id",id);put("baseCategory",Catalog.app(id).category.name)
        put("currentLevel",s.appLevels[id] ?: 0);put("peak",peak);put("stars",s.account.stars(id))
        val m = s.account.prestigeExchange?.mutation
        val kind = MutationTrials.choices[id]
        if (m?.app == id && kind != null) putJsonObject("mutation") {
            put("grade",m.grade);put("category",kind.name);put("synergyActive",MutationTrials.hasPartner(s,id))
        } else put("mutation",JsonNull)
    }
    fun list(e: Engine,s: GameState,cfg: DungeonRules): JsonObject {
        val b=s.account.dungeon!!
        return buildJsonObject {
            put("revision",b.revision);put("weekId",b.week.toString())
            put("nextResetUtc",java.time.Instant.ofEpochMilli(((b.week+1)*7-3)*DAY_MS).toString())
            putJsonArray("dungeons") {
                for ((id,lv) in cfg.levels) add(buildJsonObject {
                    val pool=eligible(s,id)
                    val auto=pool.take(cfg.slots)
                    val selected=b.decks[id]?.filter { it in pool } ?: auto
                    val best=goals.indices.lastOrNull { "$id:${it+1}" in b.claimed }?.plus(1) ?: 0
                    put("dungeonId",id);put("unlocked",b.high>=lv);put("unlockLevel",lv)
                    putJsonObject("eligibility") {
                        put("highestLevel",b.high);put("reason",if(b.high>=lv) "ready" else "level")
                        putJsonObject("baseCounts") { Category.entries.filter { it!=Category.Game }.forEach { k ->
                            put(k.name,Catalog.forRules(e.rules).count { it.category==k && it.id in b.peaks })
                        } }
                    }
                    putJsonArray("categories") { kinds(b,id).forEach { add(it.name) } }
                    put("entriesTotal",cfg.entries);put("entriesLeft",cfg.entries-(b.spent[id]?:0))
                    put("floorCount",goals.size);put("bestEver",best)
                    putJsonArray("floors") { goals.forEachIndexed { i,g -> add(buildJsonObject {
                        val f=i+1;val key="$id:$f"
                        put("floor",f);put("goalP",g.toString());put("recommendedPower",4500+1350*i)
                        put("reward",reward(id,amount(e,s,cfg,id,f)));put("gate",f%5==0)
                        put("weeklyCleared",key in b.cleared);put("claimedFirst",key in b.claimed);put("canSweep",key in b.cleared)
                    }) } }
                    putJsonObject("deck") {
                        put("slots",cfg.slots);putJsonArray("eligibleApps") { pool.forEach { add(app(s,it,b.peaks.getValue(it))) } }
                        putJsonArray("selectedIds") { selected.forEach { add(it) } };putJsonArray("autoDeck") { auto.forEach { add(it) } }
                        put("power",if(selected.isEmpty()) 0 else RankedBuild.power(e,build(s,selected)))
                        putJsonArray("synergyKinds") { selected.groupBy { Catalog.app(it).category }.filterValues { it.size>=2 }.keys.forEach { add(it.name) } }
                    }
                    b.run?.takeIf { it.dungeonId==id }?.let { run ->
                        val board=SaveCodec.decode(run.board)
                        putJsonObject("session") {
                            runJson(run,cfg).forEach { (k,v)-> put(k,v) }
                            put("status",if(run.paused) "paused" else "playing");put("canResume",true)
                            putJsonArray("snapshot") { board.active.forEach { add(app(board,it,board.appLevels.getValue(it))) } }
                        }
                    }
                })
            }
        }
    }
}

/** A separate board and clock. Only completion rewards may cross into the main account. */
internal class DungeonSession(private val cfg: DungeonRules, private val engine: Engine) {
    var active: String? = null
    private var last: Pair<String,String>? = null
    private val boardEngine = RankedBuild.engine()
    private fun clock(r: DungeonRun) = DAY_MS + (cfg.moves-r.movesLeft)*1000L
    private fun view(r: DungeonRun): WebSession = WebSession(boardEngine,SaveCodec.decode(r.board),clock(r))
    fun snapshot(s: GameState,now: Long): JsonObject? {
        val r=s.account.dungeon?.run ?: return null
        if (active!=r.sessionId || r.paused || Dungeon.week(now)!=s.account.dungeon?.week) return null
        return JsonObject(Json.parseToJsonElement(view(r).snapshot(clock(r))).jsonObject +
            ("dungeonRun" to Dungeon.runJson(r,cfg)))
    }
    fun act(input: GameState,op: String,q: Map<String,String>,now: Long): Pair<GameState,String> {
        val id=q["dungeonId"].orEmpty()
        val old=input.account.dungeon
        var s=Dungeon.current(input,now,cfg)
        var b=s.account.dungeon!!
        val key=JsonObject(q.filterKeys { it in setOf("dungeonId","sessionId","floor","ids","revision","id","weekId","requestId") }
            .toSortedMap().mapValues { JsonPrimitive(it.value) } + ("op" to JsonPrimitive(op))).toString()
        var result: JsonObject?=null
        var board: JsonObject?=null
        var swipe: JsonObject?=null
        fun response(reason: String?=null): Pair<GameState,String> {
            val obj=buildJsonObject {
                swipe?.forEach { (k,v)->put(k,v) }
                put("ok",reason==null)
                reason?.let { put("reason",it) }
                put("dungeon",Dungeon.list(engine,s,cfg))
                result?.let { put("result",it) }
                (board ?: snapshot(s,now))?.let { put("state",it) }
            }
            return s to obj.toString()
        }
        if (old?.week!=b.week || b.week!=Dungeon.week(now) || (q["weekId"]!=null && q["weekId"]!=b.week.toString())) {
            old?.run?.takeIf { it.sessionId==q["sessionId"] && old.week!=b.week }?.let { r ->
                result=buildJsonObject {
                    put("sessionId",r.sessionId);put("dungeonId",r.dungeonId);put("floor",r.floor)
                    put("cleared",false);put("ratioBp",0);putJsonObject("received"){};putJsonObject("first"){}
                }
                active=null
            }
            return response("week")
        }
        if (key==b.lastKey) {
            last?.takeIf { it.first==key }?.let { return s to it.second }
            result=b.lastResult
            return response()
        }
        if (q["revision"]?.toLongOrNull()!=b.revision) return response("revision")
        if (id !in cfg.levels || b.high<cfg.levels.getValue(id)) return response("locked")
        val run=b.run
        val floor=q["floor"]?.toIntOrNull() ?: 0
        val pool=Dungeon.eligible(s,id)
        val auto=pool.take(cfg.slots)
        var next=b
        fun settle(r:DungeonRun,clear:Boolean,sweep:Boolean=false) {
            val token="$id:${r.floor}"
            val target=Dungeon.goals[r.floor-1]
            val ratio=(r.earned.toBigInteger()*10000.toBigInteger()/target).min(10000.toBigInteger()).toInt()
            val pay=if(clear) r.reward.toBigInteger() else Dungeon.partial(r.reward.toBigInteger(),ratio)
            // Only cosmetics and data have a first bonus in this isolated trial.
            val first=if(clear && !sweep && token !in b.claimed && id in listOf("pieces","data")) BigInteger.ONE else BigInteger.ZERO
            result=buildJsonObject {
                put("sessionId",r.sessionId);put("dungeonId",id);put("floor",r.floor)
                put("cleared",clear);put("ratioBp",ratio);put("received",Dungeon.reward(id,pay));put("first",Dungeon.reward(id,first))
            }
            s=Dungeon.pay(s,id,pay+first)
            next=next.copy(run=null,claimed=if(clear) b.claimed+token else b.claimed,cleared=if(clear) b.cleared+token else b.cleared)
            active=null
        }
        when(op) {
            "saveDeck","autoDeck" -> {
                if(run!=null) return response("busy")
                val ids=if(op=="autoDeck") auto else q["ids"].orEmpty().split(",").filter { it.isNotBlank() }
                if(ids.size>cfg.slots || ids.distinct()!=ids || !pool.containsAll(ids)) return response("deck")
                next=b.copy(decks=b.decks+(id to ids))
            }
            "start","sweep" -> {
                if(run!=null) return response("busy")
                val used=b.spent[id]?:0
                if(used>=cfg.entries) return response("entries")
                if(floor !in 1..Dungeon.goals.size || (floor>1 && "$id:${floor-1}" !in b.claimed)) return response("floor")
                val sid="${b.week}-$id-${b.revision}"
                val reward=Dungeon.amount(engine,s,cfg,id,floor).toString()
                next=b.copy(spent=b.spent+(id to used+1))
                if(op=="sweep") {
                    if("$id:$floor" !in b.cleared) return response("clear")
                    settle(DungeonRun(sid,id,floor,0,"",reward,Dungeon.goals[floor-1].toString()),true,true)
                } else {
                    val ids=b.decks[id]?.filter { it in pool } ?: auto
                    if(ids.isEmpty()) return response("deck")
                    val game=RankedBuild.board(boardEngine,Dungeon.build(s,ids),DAY_MS,sid.hashCode().toLong())
                    next=next.copy(run=DungeonRun(sid,id,floor,cfg.moves,SaveCodec.encode(game),reward))
                    active=sid
                }
            }
            "move","finish","pause","resume" -> {
                if(run==null || run.dungeonId!=id || run.sessionId!=q["sessionId"]) return response("session")
                when(op) {
                    "pause","resume" -> {
                        active=if(op=="pause") null else run.sessionId
                        next=b.copy(run=run.copy(paused=op=="pause"))
                    }
                    "finish" -> settle(run,false)
                    else -> {
                        if(active!=run.sessionId || run.paused) return response("resume")
                        val row=q["id"]?.toLongOrNull() ?: return response("row")
                        val w=view(run)
                        val raw=Json.parseToJsonElement(w.swipe(row,clock(run)+1000)).jsonObject
                        if(raw["ok"]?.jsonPrimitive?.booleanOrNull!=true) return response("row")
                        swipe=raw
                        val r=run.copy(movesLeft=run.movesLeft-1,board=w.save(),earned=w.state.runEarned.toString())
                        board=JsonObject(raw.getValue("state").jsonObject+("dungeonRun" to Dungeon.runJson(r,cfg)))
                        val won=r.earned.toBigInteger()>=Dungeon.goals[run.floor-1]
                        if(won || r.movesLeft==0) settle(r,won) else next=b.copy(run=r)
                    }
                }
            }
            else -> return response("operation")
        }
        next=next.copy(revision=b.revision+1,lastKey=key,lastResult=result)
        s=s.withAccount { it.copy(dungeon=next) }
        return response().also { last=key to it.second }
    }
}
