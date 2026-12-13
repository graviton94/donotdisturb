import com.graviton94.notificationcleaner.core.*
import java.io.File
import java.math.BigInteger

private val packs = linkedMapOf(
    "cascade" to "game_match mail tube match music calc game_blocks game_jelly",
    "ignition" to "settings game_arena green ai search bigo ride zalo",
    "firewall" to "flash secret phone game_royale pay grab meet game_dash",
    "high" to "robin match tube mail calc maps ctaxi pin",
    "category" to "game_match game_dash game_arena game_royale game_blocks game_kingdom game_monster game_jelly",
    "return" to "ott agoda mall game_kingdom airbnb momo recorder gallery"
).mapValues { it.value.split(' ') }

private val spread = mapOf("cascade" to "24334122", "ignition" to "11224322", "firewall" to "23333132")
private val focus = listOf(5,4,4)
private fun ranks(deck: String, policy: String) = packs.getValue(deck).zip(when (policy) {
    "Focus", "NoSet" -> focus
    "Spread" -> spread.getValue(deck).map(Char::digitToInt)
    "Max" -> List(8) { 5 }
    "Single" -> listOf(5)
    else -> emptyList()
}).toMap()

private fun price(rules: RuleSet, stars: Map<String, Int>) = stars.entries.sumOf { (id, n) ->
    (1..n).sumOf { rules.premiumCost(Catalog.app(id), it) }
}

// A controlled returning-owner experiment. No new cash or minted data enters play.
internal val starOwner = System.getenv("SIM_STAR_OWNER")?.also { require(it in listOf("Focus","Spread")) }
internal val starDeck = packs.getValue("cascade")
internal fun inheritedStars(s: GameState, rules: RuleSet): GameState {
    val policy = starOwner ?: return s
    require(rules.starMode == StarMode.Sets)
    val stars = ranks("cascade", policy)
    check(price(rules, stars) == 8720L)
    return s.withAccount { it.copy(premium = stars) }
}

private const val epoch = 1_700_000_000_000L
private fun fixture(e: Engine, active: List<String>, seed: Long): GameState {
    val apps = Catalog.forRules(e.rules).associate { it.id to 80 }
    val start = e.newGame(epoch, seed, Backup(bestLevel = 124, resets = 5, cloud = Cloud(syncs = 2)))
    val s = start.copy(appLevels = apps, level = 124, runEarned = e.rules.levelP(124),
        swipes = 15, returnSwipes = 3, returnBurst = true, nightSwipes = 3)
        .withAccount { it.copy(collectedApps = apps.keys, streak = 30) }
    val deck = checkNotNull(e.setDeck(s, active))
    val pattern = listOf(0,3,0,1,4,1,2,5,2)
    val rows = List(e.rowCount(deck)) { i ->
        val id = active[pattern[i % pattern.size]]
        Row(i + 1L, RowKind.App, id, count = 1, threshold = e.rules.threshold)
    }
    return e.tick(deck.copy(rows = rows, nextId = rows.size + 1L), epoch)
}

private fun purchase(e: Engine, start: GameState, stars: Map<String, Int>): GameState {
    val shop = Shop(e)
    var s = shop.credit(start, price(e.rules, stars), bought = true)
    for ((id, n) in stars) repeat(n) { s = checkNotNull(shop.upgradePremium(s, id)) }
    check(s.account.credits == start.account.credits)
    return s
}

internal fun starStudy(out: File) {
    out.mkdirs()
    val rules = RuleSet.live().copy(starMode = StarMode.Sets)
    val engine = Engine(rules)
    val fixtures = File(out, "fixtures").apply { mkdirs() }
    val catalog = Catalog.forRules(rules)
    check(catalog.map { it.id }.toSet() == StarEvolution.curves.keys)
    csv(File(out, "curves.csv"), listOf("app","tier","level","resets","kind","stars","value","step_data","total_data"),
        catalog.asSequence().flatMap { app ->
            val c = StarEvolution.curves.getValue(app.id)
            (0..5).asSequence().map { n ->
                listOf(app.id, app.tier, rules.appUnlockLevel(app), app.minResets, c.kind, n, c.values[n], if (n == 0) 0 else rules.premiumCost(app,n),
                    price(rules,mapOf(app.id to n)))
            }
        })
    val rows = mutableListOf<List<Any?>>()
    for ((deck, active) in packs) {
        if (deck in spread) check(price(rules, ranks(deck,"Spread")) == price(rules, ranks(deck,"Focus")))
        val policies = if (deck in spread) listOf("Zero","Single","Focus","Spread","NoSet","Max") else listOf("Zero","Max")
        for (policy in policies) for (seed in 1L..8L) {
            val e = if (policy == "NoSet") Engine(rules.copy(starMode = StarMode.Evolved)) else engine
            val stars = ranks(deck, policy)
            val s = purchase(e, fixture(e, active, seed), stars)
            if (policy == "Focus" && seed == 1L) File(fixtures,"$deck.json").writeText(SaveCodec.encode(s))
            for (stats in playFixed(e, s, deck))
                rows += listOf(deck,policy,seed,stats.minutes,price(rules,stars)) + stats.values

        }
    }
    csv(File(out,"fixed.csv"), listOf("deck","policy","seed","minutes","credits","swipes","triples","set_hits",
        "fevers","gauge_bp","recovered","gross_p"),rows.asSequence())
    starCensus(out, engine, catalog)
}

// Counterfactual: replay the very same input at all six ranks; no other app has stars.
private fun starCensus(out: File, e: Engine, catalog: List<AppDef>) {
    val results = mutableListOf<List<Any?>>()
    for (app in catalog) {
        val id = app.id
        val members = catalog.filter { it.id != id }.sortedByDescending { it.category == app.category }
        val active = listOf(id) + members.take(7).map { it.id }
        val steps = IntArray(5)
        var changes = 0
        var hits = 0
        var total = 0
        var positive = BigInteger.ZERO
        var baseP = BigInteger.ZERO
        var bp = 0
        var cells = 0
        var boards = 0
        for (seed in 1L..8L) {
            var s = fixture(e, active, seed)
            repeat(100) { i ->
                val now = epoch + i * 3000L
                s = e.tick(s.copy(energy = minOf(s.energy, 7).coerceAtLeast(2)), now)
                if (s.feverGaugeBp >= 10_000) s = e.startFever(s, now)
                val target = checkNotNull(e.bestTarget(s, now))
                val o = checkNotNull(e.swipe(s, target, now, visuals = true))
                var x = o
                var previous = o.state
                for (rank in 1..5) {
                    val hot = s.withAccount { it.copy(premium = mapOf(id to rank)) }
                    x = checkNotNull(e.swipe(hot, target, now, visuals = true))
                    val next = x.state.withAccount { o.state.account }
                    if (next != previous) steps[rank-1]++
                    previous = next
                }
                baseP += o.earned
                positive += x.earned - o.earned
                bp += x.state.feverGaugeBp - o.state.feverGaugeBp
                cells += x.state.energy - o.state.energy
                if (x.state.rows != o.state.rows || x.state.pattern != o.state.pattern) boards++
                if (x.state.withAccount { o.state.account } != o.state) changes++
                if (id in x.effectSources) hits++
                total++
                s = o.state
            }
        }
        results += listOf(id,total,hits,changes,baseP,positive,bp,cells,boards) + steps.toList()
    }
    csv(File(out,"census.csv"),listOf("app","inputs","source_hits","changed_inputs","zero_p","delta_p","delta_bp","delta_cells","board_changes") + (1..5).map { "changed_at_$it" }, results.asSequence())
}

private data class FixedStats(val minutes: Int, val values: List<Number>)

private fun playFixed(e: Engine, initial: GameState, setId: String): List<FixedStats> {
    var s = initial
    val result = mutableListOf<FixedStats>()
    var hits = 0
    var fevers = 0
    var firstFever = -1
    var spike = 0
    var gauge = 0
    var energy = 0
    var gross = BigInteger.ZERO
    var elapsed = 0L
    for (minutes in listOf(15,60)) {
        while (elapsed < 60_000L * minutes) {
            val now = epoch + elapsed
            s = e.tick(s, now)
            if (s.feverGaugeBp >= 10_000 && !e.feverActive(s, now)) {
                s = e.startFever(s, now)
                if (fevers == 0) firstFever = s.swipes - 15
                fevers++
            }
            val id = e.bestTarget(s, now)
            if (id == null) {
                elapsed += (s.nextChargeAt - now).coerceIn(1, 60_000L)
                continue
            }
            val o = checkNotNull(e.swipe(s, id, now, visuals = true))
            if (setId in o.effectSources) hits++
            if (o.beats.count { it is Beat.Burst } >= 3) spike++
            gauge += o.state.feverGaugeBp - s.feverGaugeBp
            energy += (o.state.energy - s.energy + if (!o.fever && s.freeSwipes == 0) 1 else 0).coerceAtLeast(0)
            gross += o.walletPaid
            s = o.state
            elapsed += 3000
        }
        result += FixedStats(minutes,listOf(s.swipes-15,spike,hits,fevers,gauge,energy,gross) + if (setId.isEmpty()) listOf(firstFever) else emptyList())
    }
    return result
}

// Hold the board, ranks and owned deck constant. Rotate the anchor to avoid
// treating one tier-ten app's specific trigger as the value of the entire tier.
internal fun voucherStudy(out: File, protect: Boolean = false, charge: Int? = null) {
    out.mkdirs()
    val e = Engine(if (charge == null) RuleSet.live().copy(starMode = StarMode.PathTen, starGaugeOverflow = protect)
        else RuleSet.growthV1().copy(starChainChargeBp = charge))
    val shop = Shop(e)
    val all = Catalog.forRules(e.rules)
    fun group(tier: Int) = all.filter { it.tier == tier }.map { it.id }
    val rows = mutableListOf<List<Any?>>()
    for ((i,top) in group(10).withIndex()) {
        val low = group(1).filterIndexed { j, _ -> i != j }
        val mid = List(2) { group(5)[(2*i+it) % group(5).size] }
        val deck = low + mid + top
        check(deck.size == 8)
        val policies = mapOf("save" to emptyList(), "wide" to low, "pair" to mid, "single" to listOf(top))
        for (seed in 1L..8L) {
            val start = fixture(e,deck,seed).withAccount { it.copy(starVouchers=10) }
            for ((name,ids) in policies) {
                val s = ids.fold(start) { state, id -> checkNotNull(shop.useStarVoucher(state,id)) }
                check(s.account.starVouchers == if (ids.isEmpty()) 10 else 0)
                for (stats in playFixed(e,s,"")) {
                    rows += listOf(top,seed,name,deck.joinToString("|"),stats.minutes,s.account.starVouchers,
                        price(e.rules,s.account.premium)) + stats.values
                }
            }
        }
    }
    csv(File(out,"vouchers.csv"),listOf("anchor","seed","policy","deck","minutes","left","data_saved",
        "swipes","triples","set_hits","fevers","gauge_bp","recovered","gross_p","first_fever_swipe"),rows.asSequence())
}

// Paired returning accounts: same board, current ranks and stars. Only past rank records change.
internal fun deepSteps(out: File) {
    out.mkdirs()
    val r = RuleSet.growthV1()
    val e = Engine(r)
    val old = Engine(r.copy(deepSteps=false))
    val samples = mutableListOf<List<Any?>>()
    val income = mutableListOf<List<Any?>>()
    for (set in StarEvolution.sets) {
        val deck = packs.getValue(set.id)
        for (seed in 1L..8L) {
            val state = purchase(e,fixture(e,deck,seed),set.members.associateWith { 5 })
            for (peak in listOf(80,100,200,400,800)) {
                val s = state.withAccount { it.copy(rankRecords=set.members.associateWith { peak }) }
                for (stats in playFixed(e,s,set.id)) samples += listOf(set.id,seed,peak,set.amount(s,true),stats.minutes)+stats.values
            }
        }
    }
    val base = fixture(e,packs.getValue("cascade"),1)
    for (app in Catalog.forRules(r)) {
        for (rank in listOf(99,100,110,149,150,160,199,200,210,249,250,299,300,400,500,600,800,1000)) {
            fun value(engine: Engine, at: Int) = engine.earn(base.copy(appLevels=base.appLevels+(app.id to at)),
                app.id,BigInteger.valueOf(1000000),0)
            val before = value(old,rank)
            val now = value(e,rank)
            val prior = value(e,rank-1)
            check(now >= before && now > prior)
            income += listOf(app.id,rank,before,now,prior,r.appMilestonePermille(app,rank,base.backup))
        }
    }
    csv(File(out,"steps.csv"),listOf("app","rank","old","new","prior_rank","factor_permille"),income.asSequence())
    csv(File(out,"trios.csv"),listOf("set","seed","peak","effect","minutes","swipes","triples","hits","fevers","gauge","cells","gross_p"),samples.asSequence())
}
