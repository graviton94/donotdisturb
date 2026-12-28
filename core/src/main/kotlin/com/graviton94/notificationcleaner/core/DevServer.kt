package com.graviton94.notificationcleaner.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.math.BigInteger.ONE
import java.math.BigInteger.TEN
import java.math.BigInteger.ZERO
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Desktop stand-in for the Android bridge: serves the game page and answers the same calls from one [WebSession],
 * so the page can be played and screenshotted in a browser. `gradle -p core run --args="serve 8765 ../app/src/main/assets/game"`
 * Query `?seed=` on /api/new restarts with a fixed seed.
 */
fun serve(
    port: Int, root: File, initialSave: File? = null, saveTo: File? = null,
    mutationTrial: Boolean = false, prestigeExchange: Boolean = false, deckUpgrades: Boolean = false,
    recoveryJobs: Boolean = false,
    notificationSwap: Boolean = false, spamFilterSteps: Boolean = false, spamShield: Boolean = false,
    starMode: StarMode = StarMode.Off, growthV1: Boolean = false,
    appEffectRefresh: AppEffectPilot = AppEffectPilot.Off, skillPlay: Boolean = false, mutationLinks: Boolean = false,
) {
    val assets = root.canonicalFile.toPath()
    val saveFile = saveTo?.canonicalFile
    require(saveFile == null || !saveFile.toPath().startsWith(assets)) { "Save outside the served assets" }
    val live = Engine(if (System.getenv("DND_DUNGEON_TEST") == "1" && saveFile == null && initialSave == null)
        RuleSet.growthV1().let { it.copy(setPlay=it.setPlay!!.copy(dungeon=DungeonRules())) }
        else if (skillPlay) RuleSet.growthV1().copy(skillPlay=true,mutationLinks=mutationLinks,relayPair=true) else if (growthV1) RuleSet.growthV1() else RuleSet.play().copy(starMode = starMode, mutationTrialPilot = mutationTrial, prestigeExchangePilot = prestigeExchange,
        deckUpgradePilot = deckUpgrades, recoveryJobPilot = recoveryJobs, notificationSwapPilot = notificationSwap,
        spamFilterStepsPilot = spamFilterSteps, spamShieldPilot = spamShield, appEffectRefresh = appEffectRefresh))
    fun sessionFor(state: GameState? = null, now: Long = System.currentTimeMillis()) = WebSession(live, state, now)
    val source = saveFile?.takeIf { it.exists() } ?: initialSave
    var session = sessionFor(source?.readText()?.let(SaveCodec::decode))
    var persisted = session.saveState()
    if (saveFile != null) writeDevSave(saveFile, persisted)
    var clockOffset = 0L
    var friends = DevFriends()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
    server.createContext("/api/") { ex ->
        val q = (ex.requestURI.rawQuery ?: "").split("&").filter { "=" in it }
            .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        val route = ex.requestURI.path.removePrefix("/api/")
        if (route == "new" || route == "wipe") { clockOffset = 0L; friends = DevFriends() }
        val now = q["now"]?.toLongOrNull() ?: System.currentTimeMillis() + clockOffset
        val generation = q["generation"]?.toLongOrNull()
        val app = q["app"].orEmpty()
        val body = when (route) {
            "v19Fixture" -> {
                val stamp = java.time.LocalDate.parse(q["day"] ?: "2026-12-10").toEpochDay() * DAY_MS + 36_000_000
                clockOffset = stamp - System.currentTimeMillis()
                val engine = Engine()
                val tier = q["level"]?.toInt() ?: 140
                val p = engine.rules.levelP(tier)
                val demo = engine.newGame(stamp - 100 * DAY_MS, 5).copy(level = tier, runEarned = p, wallet = p,
                    earnRate = p / java.math.BigInteger.valueOf(100),
                    appLevels = mapOf("alarm" to 599,"weather" to 438,"memo" to 606))
                    .withAccount {
                        it.copy(installDay = dayOf(stamp) - 100, pieces = 200, titles = setOf(Achievement.FirstReset.title),
                            achievementCounts = mapOf(Achievement.FirstReset.name to 6),
                            ownedCosmetics = Cosmetics.items.filter { c -> c.season == 0 }.map { c -> c.id }.toSet())
                    }
                var ready = GrowthProgress.lockPeriodAtEntry(GrowthProgress.begin(demo, stamp), stamp)
                ready = ready.withAccount { it.copy(dailyGoals = it.dailyGoals?.let { goal -> goal.copy(progress = goal.goals) }) }
                session = sessionFor(ready, stamp)
                session.snapshot(stamp)
            }
            "new" -> {
                val seed = q["seed"]?.toLongOrNull() ?: now
                session = sessionFor(live.newGame(now, seed), now)
                session.snapshot(now)
            }
            "snapshot" -> session.snapshot(now)
            "startMutationTrial" -> session.startMutationTrial(q["app"].orEmpty(), now)
            "startRecoveryJob" -> session.startRecoveryJob(q["kind"].orEmpty(), q["run"].orEmpty(), now)
            "swapNotifications" -> session.swapNotifications(q["first"]?.toLongOrNull() ?: -1, q["second"]?.toLongOrNull() ?: -1,
                q["run"].orEmpty(), now)
            "startSpamShield" -> session.startSpamShield(now)
            "buyDeckUpgrade" -> session.buyDeckUpgrade(q["id"].orEmpty(), q["rank"]?.toIntOrNull() ?: -1,
                q["n"]?.toIntOrNull() ?: 0, q["run"].orEmpty(), now)
            "researchMutation" -> session.researchMutation(app, now)
            "assignPrestigeStar" -> session.assignPrestigeStar(generation ?: -1, q["id"].orEmpty(), app, now)
            "assignPrestigeMutation" -> session.assignPrestigeMutation(generation ?: -1, q["grade"]?.toIntOrNull() ?: 0, app, now)
            "meta" -> session.meta(now)
            "dungeon" -> session.dungeon(q["op"].orEmpty(),q,now)
            "challengeStartV2" -> session.challengeStartV2(now)
            "claimGrowthMission" -> session.claimGrowthMission(q["period"].orEmpty(), now)
            "claimAchievementRank" -> session.claimAchievementRank(q["id"].orEmpty(), now)
            "challengeEnd" -> session.challengeEnd(now)
            "contestStart" -> session.contestStart(now, practice = q["practice"] == "1")
            "contestEnd" -> session.contestEnd(now, counted = q["counted"] == "1")   // the phone decides this itself; there is no server here
            "answerCall" -> session.answerCall(q["id"]?.toLongOrNull() ?: -1, now)
            "buyCloud" -> session.buyCloud(q.getValue("item"), now)
            "info" -> """{"version":"dev","package":"devserver"}"""
            "wipe" -> { session = sessionFor(now = now); session.snapshot(now) }
            "swipe" -> session.swipe(q.getValue("id").toLong(), now, q["playback"]=="1")
            "feverInputReady" -> session.feverInputReady(q["token"].orEmpty(),now)
            "fever" -> session.fever(now)
            "hint" -> session.hint(now)
            "resumeBatteryGoal" -> session.resumeBatteryGoal(now)
            "setBatteryGoal" -> session.setBatteryGoal(q["app"]?.takeIf(String::isNotBlank), now)
            "growthFixture" -> {
                val fixture = growthFixture(live, q["kind"].orEmpty(), now)
                if (fixture == null) """{"ok":false,"reason":"invalid_fixture"}"""
                else {
                    session = sessionFor(fixture, now)
                    if (q["kind"] == "challenge") session.challengeStartV2(now)
                    session.snapshot(now)
                }
            }
            "batteryReturnFixture" -> {
                val fixture = batteryReturnFixture(live, q["kind"].orEmpty(), now)
                if (fixture == null) """{"ok":false,"reason":"invalid_fixture"}"""
                else {
                    session = sessionFor(fixture, now)
                    session.snapshot(now)
                }
            }
            "panel" -> session.panel(now)
            "bm" -> session.bm(now)
            "buyData" -> session.buyData(q.getValue("pack"), "fake-" + System.nanoTime(), now)
            "buyStarter" -> session.buyStarter("fake-" + System.nanoTime(), now)
            "buyRookie" -> session.buyRookie("fake-" + System.nanoTime(), now)
            "claimRookie" -> session.claimRookie(now)
            "buyItem" -> session.buyItem(q.getValue("item"), now, q["quoteId"])
            "watchAd" -> session.watchAd(q.getValue("slot"), "fakead-" + System.nanoTime(), now)
            "buyPass" -> session.buyPass(q.getValue("kind"), "fake-" + System.nanoTime(), now)
            "recordMiruBond" -> session.recordMiruBond(q["event"].orEmpty(),now)
            "claimMiruDare" -> session.claimMiruDare(now)
            "profile" -> session.profile(now)
            "wearProfile" -> session.wearProfile(q["picture"], q["frame"], now)
            "buyPicture" -> session.buyPicture(q["id"].orEmpty(), now)
            "devSocial" -> friends.call(q, session, now)   // the server's part, played by DevFriends
            "rankForStar" -> session.rankForStar(app,q["quoteId"].orEmpty(),now)
            "premium" -> session.premium(q.getValue("app"), q["voucher"] == "1", now, q["targetStar"]?.toIntOrNull(),q["quoteId"])
            "claimMissions" -> session.claimMissions(now)
            "claimAll" -> session.claimAll(now)
            "claimOpening" -> session.claimOpening(now)
            "attend" -> session.attend(now)
            "drill" -> session.tapDrill(now)
            "upgradeN" -> session.upgradeN(q["app"] ?: "", q["n"] ?: "1", now)
            "deckPreview" -> session.deckPreview((q["apps"] ?: "").split(",").filter { it.isNotBlank() })
            "setDeck" -> session.setDeck((q["apps"] ?: "").split(",").filter { it.isNotBlank() }, now)
            "buyBackup" -> session.buyBackup(q.getValue("item"), now)
            "buyPro" -> session.buyPro(q.getValue("app"), now)
            "claimBook" -> session.claimBook(q.getValue("at").toInt(), now)
            "buyCosmetic" -> session.buyCosmetic(q.getValue("id"), now)
            "equipCosmetic" -> session.equipCosmetic(q.getValue("id"), now)
            // dev only: pieces to try the exchange
            "givePieces" -> { session = sessionFor(session.state.withAccount { it.copy(pieces = it.pieces + (q["n"]?.toInt() ?: 50)) }, now = now); session.snapshot(now) }
            // dev only: what the app passes from Remote Config (docs/balance/remote-tuning.md), e.g. an active chain_week
            "tune" -> session.applyTuning(q.getValue("json"))
            "buyEvent" -> session.buyEvent(q.getValue("card"), now)
            "buyAssist" -> session.buyAssist(q.getValue("item"), now)
            "dnd" -> session.dnd(now)
            "setCards" -> session.setCards((q["cards"] ?: "").split(",").filter { it.isNotBlank() }, now)
            // dev only: put a special row on top (Call, Spam, Lotto or any EventCard / Alert name)
            "row" -> { val k = q["kind"] ?: "Call"; val st = session.state; val id = st.nextId
                val row = when {
                    k == "Call" -> Row(id, RowKind.Call); k == "Spam" -> Row(id, RowKind.Spam)
                    Alert.entries.any { it.name == k } -> Row(id, RowKind.Alert, alert = Alert.valueOf(k))
                    else -> Row(id, RowKind.Event, event = EventCard.valueOf(k)) }
                session = sessionFor(st.copy(rows = listOf(row) + st.rows.drop(1), nextId = id + 1, lastEarned = st.lastEarned.max(java.math.BigInteger.TEN)), now = now); session.snapshot(now) }
            // dev only: a huge wallet (10^digits) to check the screen never turns amounts into floats
            "bigWallet" -> { val d = q["digits"]?.toInt() ?: 400
                session = sessionFor(session.state.copy(wallet = java.math.BigInteger.TEN.pow(d) + java.math.BigInteger.valueOf(123_456_789)), now = now); session.snapshot(now) }
            // dev only: jump to a level with its run P (and wallet), to try the late panels
            // A full battery and nothing else, for testers: a cheat rewrites the level.
            "refill" -> { session = sessionFor(session.saveState().let { it.copy(energy = live.energyCap(it)) }, now); session.snapshot(now) }
            "cheat" -> { val lv = q["level"]?.toInt() ?: 30; val r = session.engine.rules; val p = r.levelCeil(lv, 0)
                session = sessionFor(session.state.copy(level = lv, runEarned = p, wallet = p * java.math.BigInteger.valueOf((q["wallet"] ?: "3").toLong()), appLevels = q["apps"]?.split(",")?.mapIndexed { i, v -> session.state.appLevels.keys.elementAtOrNull(i) to v.toInt() }?.filter { it.first != null }?.associate { it.first!! to it.second }?.let { session.state.appLevels + it } ?: session.state.appLevels,
                    backup = q["syncs"]?.toInt()?.let { n -> session.state.backup.copy(resets = 1, bestLevel = lv, cloud = session.state.backup.cloud.copy(syncs = n)) } ?: session.state.backup), now = now); session.snapshot(now) }
            "buy" -> session.buy(q.getValue("app"), now, equip = q["equip"] == "1")
            "upgrade" -> session.upgrade(q.getValue("app"), now)
            "syncPlan" -> session.syncPlan(now)
            "reset", "sync", "syncConfirmed", "syncWithUpgrade" -> {
                val selected = if (listOf("generation", "stars", "mutation").any(q::containsKey))
                    PrestigeExchangeSelection(generation ?: -1, q["stars"].orEmpty().split(",").filter(String::isNotBlank).toSet(),
                        q["mutation"] == "1")
                else null
                when (route) {
                    "reset" -> session.reset(now, selected)
                    "sync" -> session.sync(now, selected)
                    "syncConfirmed" -> session.sync(now, selected, quoteId = q["quoteId"].orEmpty())
                    else -> cloudUpgradeSelection(q)?.let { session.sync(now, selected, it, q["quoteId"].orEmpty()) }
                        ?: """{"ok":false,"reason":"sync_selection"}"""
                }
            }
            "offline" -> session.offline(q.getValue("ms").toLong(), now)
            else -> "{}"
        }.toByteArray()
        val state = session.saveState()
        val saved = try {
            if (saveFile != null && state != persisted) {
                writeDevSave(saveFile, state)
                persisted = state
            }
            true
        } catch (e: IOException) {
            System.err.println("Dev save write failed: ${e.message}")
            session = sessionFor(persisted, now)
            false
        }
        val response = if (saved) body else """{"ok":false,"reason":"save_failed"}""".toByteArray()
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(if (saved) 200 else 500, response.size.toLong())
        ex.responseBody.use { it.write(response) }
    }
    server.createContext("/") { ex ->
        val path = ex.requestURI.path.trimStart('/').ifEmpty { "index.html" }
        val f = File(root, path).canonicalFile
        if (path == "favicon.ico" && !f.isFile) { ex.sendResponseHeaders(204, -1); ex.close(); return@createContext }
        if (!f.toPath().startsWith(assets) || !f.isFile) { ex.sendResponseHeaders(404, -1); ex.close(); return@createContext }
        val type = when (f.extension) { "html" -> "text/html; charset=utf-8"; "js" -> "text/javascript"; "json" -> "application/json"; "svg" -> "image/svg+xml"; "png" -> "image/png"; "ogg" -> "audio/ogg"; "css" -> "text/css"; "woff2" -> "font/woff2"; else -> "application/octet-stream" }
        ex.responseHeaders.add("Content-Type", type)
        val bytes = f.readBytes(); ex.sendResponseHeaders(200, bytes.size.toLong()); ex.responseBody.use { it.write(bytes) }
    }
    server.start()
    println("serving ${root.canonicalPath} on http://127.0.0.1:$port")
}

/** Desktop-only accounts for rehearsing the two separate confirmation steps. */
internal fun growthFixture(engine: Engine, kind: String, now: Long): GameState? {
    if (engine.rules.growthEdition != 1) return null
    return when (kind) {
        "challenge" -> engine.newGame(now, 5)
        "ticket" -> Shop(engine).credit(engine.newGame(now,5).copy(energy=1),2000L)
            .withAccount { it.copy(tickets=mapOf(CreditItem.Battery to 1)) }
        "trial", "research" -> growthFixture(engine,"mutation",now)?.let { it.copy(appLevels=it.appLevels+("game_blocks" to GrowthPath.mutationRank)) }
        "voucher" -> engine.newGame(now,5).withAccount { it.copy(rankRecords=mapOf("alarm" to 35),
            prestigeExchange=PrestigeExchangeInventory(nextStarId=2,starVouchers=listOf(
                StarExchangeVoucher("star-1",Catalog.app("alarm").tier,1)))) }
        "syncRelease" -> engine.factoryReset(syncOfferFixture(engine,now),now)
            ?.withAccount { it.copy(premium=mapOf("alarm" to 1)) }
        "hunt", "rush", "note" -> {
            val start = checkNotNull(growthFixture(engine,"relayPlay",now))
            if (kind=="note") start.copy(swipes=108,feverGaugeBp=0)
            else start.copy(feverGaugeBp=0,rhythm=Rhythm(untilStage=2,stageNo=if (kind=="rush") 1 else 0))
        }
        "planStage" -> growthFixture(engine,"planRelay",now)?.copy(rhythm=Rhythm(untilStage=2))
        "planRelay" -> {
            val deck = listOf("alarm","weather","memo") + StarEvolution.relay.members
            val rows = listOf("game_match","memo","weather","game_match","weather","memo","weather","alarm","game_dash","edit")
            engine.newGame(now,5,Backup(bestLevel=124,resets=6)).copy(level=124,runEarned=engine.rules.levelP(124),
                swipes=17,active=deck,appLevels=deck.associateWith { 80 },nextId=40,
                rows=rows.mapIndexed { i,id -> Row(i+1L,RowKind.App,id,count=1,threshold=engine.rules.threshold) })
                .withAccount { it.copy(premium=StarEvolution.relay.members.associateWith { 5 }) }
        }
        "plan" -> engine.newGame(now,5).copy(swipes=8,rows=
            listOf("alarm","memo","weather","alarm","weather","memo","weather","alarm","memo")
                .mapIndexed { i,id -> Row(i+1L,RowKind.App,id,count=1,threshold=engine.rules.threshold) })
        "relayPair" -> {
            if (!engine.rules.relayPair) return null
            val s = checkNotNull(growthFixture(engine,"cascadePlay",now))
            val deck = (s.active + StarEvolution.relay.members).distinct()
            s.copy(active=deck,appLevels=deck.associateWith {80},cascadeReady=true,feverGaugeBp=0)
                .withAccount { it.copy(premium=deck.associateWith {5}) }
        }
        "guardPlay", "relayPlay", "cascadePlay", "ignitionPlay" -> {
            val set = when(kind) {
                "guardPlay" -> StarEvolution.phoneGuard
                "relayPlay" -> engine.rules.relay ?: StarEvolution.relay
                "cascadePlay" -> StarEvolution.chain
                else -> StarEvolution.fever
            }
            val deck = set.members
            val side = deck.reversed()
            val rows = (side + listOf("") + deck).mapIndexed { i, id ->
                if (id.isEmpty()) Row(4,RowKind.Spam,copyAt=300)
                else Row(i+1L,RowKind.App,id,count=1,threshold=engine.rules.threshold)
            }
            engine.newGame(now,5,Backup(bestLevel=124,resets=6,cloud=Cloud(syncs=2))).copy(
                level=124,runEarned=engine.rules.levelP(124),active=deck,appLevels=deck.associateWith { 80 },
                rows=rows,swipes=120,nextId=40,energy=10,feverGaugeBp=10000
            ).withAccount { it.copy(premium=deck.associateWith { 5 }) }
        }
        "setFire" -> {
            val base = checkNotNull(growthFixture(engine,"set",now))
            val deck = checkNotNull(StarDeck(engine,base).pairs(listOf(StarEvolution.set(engine.rules,"firewall")),true))
            // One stopped spam short of the guard set's battery, so the next swipe shows it.
            checkNotNull(engine.setDeck(base,deck)).copy(swipes=120,nextId=10,guardWait=3,
                rows=listOf(Row(1,RowKind.App,"flash"),Row(2,RowKind.Spam),Row(3,RowKind.App,"alarm")))
        }
        "first" -> {
            val start = engine.newGame(now, 5)
            val goal = checkNotNull(RankGoal.quote(engine,start,"alarm"))
            start.copy(wallet=goal.cost).withAccount { it.copy(starVouchers=GrowthPath.units(1,1)) }
        }
        "set" -> {
            val base = engine.newGame(now,5)
            val pair = StarEvolution.setsFor(engine.rules).single { it.id=="firewall" }.members.take(2)
            val deck = base.active + listOf("calc","recorder")
            base.copy(level=20, runEarned=engine.rules.levelP(20),active=deck,
                appLevels=deck.associateWith { 1 }+pair.associateWith { 35 })
                .withAccount { it.copy(premium=pair.associateWith { 3 }) }
        }
        "linkMedia", "linkDaily" -> {
            if (!engine.rules.mutationLinks) return null
            val (app,partner) = if (kind=="linkMedia") "game_blocks" to "ott" else "game_monster" to "weather"
            val deck=listOf("alarm","memo","flash",app,partner,"settings","phone","mail")
            val rows=listOf("alarm",app,"memo",partner,"flash","settings","phone","mail","memo","alarm")
            engine.newGame(now,5,Backup(cloud=Cloud(syncs=2))).copy(level=85,swipes=80,nextId=20,
                active=deck,appLevels=deck.associateWith { 100 },
                rows=rows.mapIndexed { i,id -> Row(i+1L,RowKind.App,id,count=1,threshold=engine.rules.threshold) })
                .withAccount { it.copy(premium=mapOf(app to 5),prestigeExchange=PrestigeExchangeInventory(
                    mutation=MutationResearchRight(app))) }
        }
        "mutation" -> {
            val base = syncOfferFixture(engine,now)
            val deck = base.active + listOf("calc","recorder","flash","game_blocks","ott")
            val s = base.copy(wallet=engine.rules.levelP(120),active=deck,
                appLevels=deck.associateWith { if (it == "game_blocks") 80 else 1 })
                .withAccount { it.copy(premium=mapOf("game_blocks" to 5)) }
            Shop(engine).credit(s,PrestigeExchange.researchCost)
        }
        else -> null
    }
}

internal fun syncOfferFixture(engine: Engine, now: Long): GameState {
    val activeMs = 7_200_000L
    val ready = engine.newGame(now, 12, Backup(resets = engine.rules.syncMinResets - 1,
        lifetime = 500, cloud = Cloud(gb = 75, syncs = 4))).copy(level = 126,
        runEarned = engine.rules.levelCeil(126, 0), prestigeRhythm = PrestigeRhythm(activeMs = activeMs,
            latestRun = PrestigeRun(125, TEN, activeMs, ZERO),
            cycleStartedAt = now - 7 * DAY_MS))
    return Shop(engine).buySpeedPass(ready, now, SpeedPass.Ultra)
}

internal fun batteryReturnFixture(engine: Engine, kind: String, now: Long): GameState? {
    val level = when (kind) {
        "locked", "purchase_in_one" -> 7
        "burst", "setup" -> 32
        else -> return null
    }
    val base = engine.newGame(now, 5).copy(
        level = level,
        runEarned = engine.rules.levelCeil(level, 0),
        energy = 2,
        nextChargeAt = now + 60_000,
        swipes = engine.rules.firstRunFreeSwipes + 1,
    ).withAccount { it.copy(firstBatteryDepletedAtMs = now - 5 * 60_000, missionDay = dayOf(now)) }
    fun app(id: Long, app: String, count: Int = 1) = Row(id, RowKind.App, app, count = count)
    return when (kind) {
        "locked" -> {
            val state = base.copy(appLevels = base.appLevels + engine.openShopApps(base).associate { it.id to 1 })
            val goal = engine.nextLockedShopApp(state)?.id ?: return null
            state.copy(batteryGoalApp = goal, energy = 0, wallet = engine.appPrice(state, goal))
        }
        "purchase_in_one" -> base.copy(
            batteryGoalApp = "flash",
            wallet = engine.appPrice(base, "flash") - ONE,
            rows = listOf(app(20, "alarm", 60), app(21, "memo"), app(22, "weather"), app(23, "memo")),
            nextId = 24,
        )
        "burst" -> base.copy(batteryGoalApp = "meet", nextId = 23,
            rows = listOf(app(20, "memo"), app(21, "weather"), app(22, "memo")))
        else -> base.copy(batteryGoalApp = "meet", nextId = 24,
            rows = listOf(app(20, "alarm"), app(21, "memo"), Row(22, RowKind.Spam), app(23, "alarm")))
    }
}

private fun cloudUpgradeSelection(q: Map<String, String>): CloudUpgradeSelection? {
    val run = q["run"] ?: return null
    val item = CloudItem.entries.firstOrNull { it.name == q["id"] } ?: return null
    val rank = q["rankAfter"]?.toIntOrNull() ?: return null
    val paid = q["paidGb"]?.toBigIntegerOrNull() ?: return null
    val wallet = q["gbAfterSync"]?.toBigIntegerOrNull() ?: return null
    val cost = q["costGb"]?.toBigIntegerOrNull() ?: return null
    return CloudUpgradeSelection(run, item, rank, paid, wallet, cost)
}

private fun writeDevSave(file: File, state: GameState) {
    val temp = Files.createTempFile(file.parentFile.toPath(), ".dev-save-", ".tmp")
    try {
        Files.writeString(temp, SaveCodec.encode(state, checked = true))
        Files.move(temp, file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temp)
    }
}
