import com.graviton94.notificationcleaner.core.*
import java.io.File

/** Conditional replay. Ownership and board are real, stars are a controlled endowment, never a sale. */
internal fun deckStudy(input: File, out: File) {
    val rules = simRules()
    require(screenOnly && simLiveRules && rules.commerceTrial && rules.starMode == StarMode.PathTen)
    val files = input.walk().filter { it.name.startsWith("session-") && it.extension == "json" }.sortedBy { it.path }.toList()
    require(files.size == 160)
    val rows = files.parallelStream().map { file ->
        val e = Engine(rules)
        val s = SaveCodec.decode(file.readText())
        val (_,band,_,time) = file.nameWithoutExtension.split("-")
        val now = time.toLong()
        val result = mutableListOf<List<Any?>>()
        for (set in StarEvolution.setsFor(rules)) for (tier in 1..2) {
            val targets = set.members.zip(set.targets(tier)).toMap()
            if (!s.appLevels.keys.containsAll(targets.keys)) continue
            val ranks = targets.all { (id,n) -> GrowthPath.peak(s,id)>=GrowthPath.required(n) }
            val start = s.withAccount { it.copy(premium = it.premium + targets) }
            val planner = StarDeck(e,start)
            val best = planner.candidate(set,tier) ?: continue
            val direct = (targets.keys + start.active).take(best.size)
            val sustain = planner.candidate(set,tier,true) ?: best
            val mute = Engine(rules.copy(excludedSetForAudit=set.id))
            val decks = linkedMapOf("current" to start.active,"first" to direct,"choice" to best,"muted" to best,"sustain" to sustain)
            val windows = mutableMapOf<List<String>,RunResult>()
            for ((kind,deck) in decks) {
                val state = checkNotNull(e.setDeck(start,deck))
                if (kind != "current") check(set.tier(state)>=tier)
                val w = if (kind=="muted") playWindow(mute,RunPoint(state,now),"Save",null) else windows.getOrPut(deck) { playWindow(e,RunPoint(state,now),"Save",null) }
                result += listOf(file.parentFile.name,band,set.id,tier,ranks,kind,deck.joinToString("+"),
                    planner.power(deck),w.paid,w.swipes,w.triples,w.fever,w.bursts,w.capped)
            }
        }
        result
    }.toList().flatten()
    csv(out,listOf("player","day","set","tier","rank_ready","deck","apps","base","paid","swipes","triples","fever","bursts","capped"),rows.asSequence())
}
