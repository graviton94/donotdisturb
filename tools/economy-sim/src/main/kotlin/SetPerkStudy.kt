import com.graviton94.notificationcleaner.core.*
import java.io.File

/**
 * X12: replacement effects for the four sets. Same account, same deck, same 15 minutes, only the effect changes.
 * The set's apps are granted at the stars the tier asks for and put in the deck, so an effect never wins on price.
 */
internal val editTrio = listOf("camera","edit","dance")

private fun edit(members: List<String>) = StarSet("relay",members,"burstPermille",250,750)

internal class PerkCase(val set: String, val name: String, val book: SetBook, val relay: StarSet = StarEvolution.relay)

/** Every effect that was tried. The picks are the first replacement of each set. */
internal val perkCases = buildList {
    fun set(id: String, relay: StarSet, book: (SetPerk) -> SetBook, vararg perks: SetPerk) {
        add(PerkCase(id,"shipped",SetBook(),relay))
        for (p in perks) add(PerkCase(id,"${p.kind} ${p.low}/${p.high}",book(p),relay))
    }
    val shipped = StarEvolution.relay
    set("firewall",shipped,{ SetBook(guard=it) },SetPerk("battery",4,3),SetPerk("battery",4,2),SetPerk("battery",5,3),
        SetPerk("clean",200,500),SetPerk("wild",5,3))
    set("ignition",shipped,{ SetBook(fever=it) },SetPerk("blaze",1000,3000),SetPerk("blaze",500,1500),SetPerk("carry",3000,5000),
        SetPerk("time",3000,6000),SetPerk("gauge",20,55),SetPerk("gauge",40,80),SetPerk("extend",500,1000))
    set("cascade",shipped,{ SetBook(chain=it) },SetPerk("rate",250,750),SetPerk("climb",100,300),SetPerk("echo",1000,2000))
    set("relay",edit(editTrio),{ SetBook(relay=it) },SetPerk("pasteAt",4,3),SetPerk("pasteAt",3,2),SetPerk("copy",50,100),
        SetPerk("twin",30,60),SetPerk("stack",1,2),SetPerk("paste",1,2),SetPerk("queue",1,2))
    // The fourth set again (JY: editing does not fit). Each trio already does what its condition asks for.
    for (trio in listOf(listOf("sms","reddit","chat"),listOf("sms","chat","michat")))
        set("talk",edit(trio),{ SetBook(relay=it) },SetPerk("reply",1,2),SetPerk("reply",1,3))
    set("copy",edit(listOf("alarm","camera","dance")),{ SetBook(relay=it) },SetPerk("again",1,2))
    set("media",edit(listOf("camera","gallery","dance")),{ SetBook(relay=it) },SetPerk("media",500,1500),SetPerk("media",300,1000))
}

internal val picks = SetBook(SetPerk("battery",4,3),SetPerk("blaze",1000,3000),SetPerk("pasteAt",4,3),SetPerk("rate",250,750))

/** Two finished sets at once: today's effects against the picks, both from the same account. */
internal fun setPairStudy(folder: File, out: File) {
    val rules = simRules()
    val ids = listOf("firewall","ignition","relay","cascade")
    val rows = folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }.parallelStream().map { file ->
        val (profile,seed,day,time) = file.nameWithoutExtension.split("-")
        val s = SaveCodec.decode(file.readText())
        val results = mutableListOf<List<Any>>()
        for (i in ids.indices) for (j in i+1 until ids.size) {
            fun play(r: RuleSet): Pair<RunResult,java.math.BigInteger>? {
                val sets = listOf(ids[i],ids[j]).map { id -> StarEvolution.setsFor(r).single { it.id==id } }
                val members = sets.flatMap { it.members }.distinct()
                val level = s.active.map { s.appLevels.getValue(it) }.sorted()[s.active.size/2]
                val all = StarEvolution.setsFor(r).flatMap { it.members }.toSet()
                val stars = s.account.premium.mapValues { (id,n) -> if (id in all) minOf(n,2) else n } + members.associateWith { 5 }
                val deck = (members + s.active.filter { it !in members }).take(maxOf(s.active.size,members.size))
                val start = Engine(r).setDeck(s.copy(appLevels=s.appLevels+members.associateWith { level })
                    .withAccount { it.copy(premium=stars) },deck) ?: return null
                var burst = java.math.BigInteger.ZERO
                val run = playWindow(Engine(r),RunPoint(start,time.toLong()),"Save",null,settled={ o ->
                    burst += o.beats.sumOf { if (it is Beat.Burst) it.earned else java.math.BigInteger.ZERO }
                })
                return run to burst
            }
            val old = play(rules) ?: continue
            val new = play(rules.copy(setPlay=picks,relay=edit(editTrio))) ?: continue
            results += listOf(profile,seed,day,s.level,ids[i]+"+"+ids[j],2,"Save","picks",old.first.swipes,new.first.swipes,
                old.first.fever,new.first.fever,old.first.triples,new.first.triples,old.first.bursts,new.first.bursts,0,0,old.second,new.second,0,0)
        }
        results
    }.toList().flatten()
    csv(out,"profile,seed,day,level,set,tier,policy,perk,swipes0,swipes,fever0,fever,triples0,triples,bursts0,bursts,fired,most,p0,p,wallet0,wallet".split(","),rows.asSequence())
}

internal fun setPerkStudy(folder: File, out: File, only: String?) {
    val rules = simRules()
    require(screenOnly && rules==RuleSet.growthV1())
    val files = folder.listFiles()!!.filter { it.extension=="json" }.sortedBy { it.name }
    check(files.isNotEmpty())
    val cases = perkCases.filter { only==null || it.set in only.split(",") }
    val rows = files.parallelStream().map { file ->
        val (profile,seed,day,time) = file.nameWithoutExtension.split("-")
        val original = SaveCodec.decode(file.readText())
        val results = mutableListOf<List<Any>>()
        for (tier in 1..2) for ((key,group) in cases.groupBy { it.set to it.relay.members }) {
            val set = if (key.first in listOf("relay","talk","copy","media")) group.first().relay else
                StarEvolution.setsFor(rules).single { it.id==key.first }
            val start = granted(Engine(rules),original,set,tier) ?: continue
            for (policy in listOf("Save","Random") + if (key.first=="firewall") listOf("Guard") else emptyList()) {
                fun burstP(o: SwipeOutcome) = o.beats.sumOf { if (it is Beat.Burst) it.earned else java.math.BigInteger.ZERO } +
                    (o.setShare["echo"] ?: java.math.BigInteger.ZERO)
                var burst0 = java.math.BigInteger.ZERO
                val control = playWindow(Engine(rules.copy(relay=group.first().relay,excludedSetForAudit=set.id)),RunPoint(start,time.toLong()),policy,null,settled={ burst0 += burstP(it) })
                for (case in group) {
                    val engine = Engine(rules.copy(setPlay=case.book,relay=case.relay))
                    var fired = 0
                    var most = 0
                    var burst = java.math.BigInteger.ZERO
                    val r = playWindow(engine,RunPoint(start,time.toLong()),policy,null,settled={ o ->
                        if (set.id in o.effectSources) fired++
                        most = maxOf(most,o.beats.count { it is Beat.Burst })
                        burst += burstP(o)
                    })
                    results += listOf(profile,seed,day,start.level,if (key.first in listOf("talk","copy","media")) key.second.joinToString("+") else set.id,tier,policy,case.name,
                        control.swipes,r.swipes,control.fever,r.fever,control.triples,r.triples,control.bursts,r.bursts,
                        fired,most,burst0,burst,start.wallet+control.paid,start.wallet+r.paid)
                }
            }
        }
        results
    }.toList().flatten()
    csv(out,"profile,seed,day,level,set,tier,policy,perk,swipes0,swipes,fever0,fever,triples0,triples,bursts0,bursts,fired,most,p0,p,wallet0,wallet".split(","),rows.asSequence())
}

/** The set's apps at exactly the tier's stars, in the deck, at the level the rest of the deck has. */
internal fun granted(e: Engine, s: GameState, set: StarSet, tier: Int): GameState? {
    val ranks = set.targets(tier)
    val apps = set.members.take(ranks.size)
    val level = s.active.map { s.appLevels.getValue(it) }.sorted()[s.active.size/2]
    val others = s.active.filter { it !in set.members }
    val deck = apps + others.take((s.active.size-apps.size).coerceAtLeast(0))
    val old = StarEvolution.setsFor(e.rules).flatMap { it.members }.toSet()
    // No other set may be on: a set's own effect is what is being measured.
    val stars = s.account.premium.mapValues { (id,n) -> if (id in old) minOf(n,2) else n } + apps.zip(ranks)
    return e.setDeck(s.copy(appLevels=s.appLevels+apps.associateWith { level })
        .withAccount { it.copy(premium=stars) },deck)
}
