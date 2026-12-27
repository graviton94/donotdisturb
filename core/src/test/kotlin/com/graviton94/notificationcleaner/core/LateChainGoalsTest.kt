package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import java.math.BigInteger.ONE
import java.math.BigInteger.ZERO
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LateChainGoalsTest {
    private val now = 60 * DAY_MS
    private val rules = RuleSet.live().copy(lateChainGoalMoves = 2, fallingChains = false)
    private val engine = Engine(rules)
    private val control = Engine(rules.copy(lateChainGoalMoves = 0))
    private val apps = listOf("alarm", "weather", "memo", "flash")

    private fun record(level: Int = 91) = engine.newGame(now, 6, Backup(bestLevel = 90, cloud = Cloud(syncs = 1))).copy(
        level = level, runEarned = rules.levelCeil(level, 0), appLevels = apps.associateWith { 1 }, active = apps,
    )

    private fun chain(s: GameState): GameState {
        val board = listOf("alarm", "weather", "memo", "flash", "memo", "weather", "alarm")
        val firstId = s.nextId
        return s.copy(rows = board.mapIndexed { i, app ->
            Row(firstId + i, RowKind.App, app, count = rules.threshold, threshold = rules.threshold)
        }, nextId = firstId + board.size)
    }

    @Test fun qualifyingSwipesRestoreAndPayOnlyTheNextLevelOutsideOrdinaryIncome() {
        val start = chain(record())
        val first = assertNotNull(engine.swipe(start, start.rows[3].id, now))
        assertEquals(3, first.beats.count { it is Beat.Burst })
        assertEquals(ZERO, first.lateChainPaid)
        assertEquals(1, first.state.lateChainGoal?.qualifyingMoves)
        val restored = SaveCodec.decode(SaveCodec.encode(first.state, checked = true))
        assertEquals(first.state, restored)

        val ready = chain(restored)
        val ordinary = assertNotNull(control.swipe(ready, ready.rows[3].id, now + 5_000))
        val session = WebSession(engine, ready, now)
        val result = Json.parseToJsonElement(session.swipe(ready.rows[3].id, now + 5_000)).jsonObject
        val rewarded = session.state
        val received = rules.levelCeil(92, 0) - ordinary.state.runEarned
        assertTrue(received > ZERO)
        assertEquals(received.toString(), result.getValue("lateChainPaidP").jsonPrimitive.content)
        assertEquals((ordinary.walletPaid + received).toString(), result.getValue("walletPaid").jsonPrimitive.content)
        assertEquals(ordinary.state.wallet + received, rewarded.wallet)
        assertEquals(ordinary.state.runEarned + received, rewarded.runEarned)
        assertEquals(92, rewarded.level)
        assertEquals(ordinary.state.earnRate, rewarded.earnRate)
        assertEquals(ordinary.state.lastEarned, rewarded.lastEarned)
        assertEquals(ordinary.state.lastBurstP, rewarded.lastBurstP)
        assertEquals(ordinary.state.bestSwipe, rewarded.bestSwipe)
        assertEquals(ordinary.state.prestigeRhythm.activeP, rewarded.prestigeRhythm.activeP)
        assertNull(rewarded.lateChainGoal)
        assertEquals(listOf("92"), result.getValue("beats").jsonArray.map { it.jsonObject }
            .filter { it["t"]?.jsonPrimitive?.content == "levelUp" }.map { it.getValue("level").jsonPrimitive.content })
        val staleInput = Json.parseToJsonElement(session.swipe(ready.rows[3].id, now + 5_001)).jsonObject
        assertEquals("false", staleInput.getValue("ok").jsonPrimitive.content)
        assertNull(staleInput["lateChainPaidP"])
    }

    @Test fun onlyNewMainBoardTerritoryAndPhysicalChainsQualify() {
        val s = chain(record())
        assertNotNull(LateChainGoals.current(engine, s))
        assertNull(LateChainGoals.current(control, s))
        assertNull(LateChainGoals.current(engine, s.copy(challengeBoard = true)))
        assertNull(LateChainGoals.current(engine, s.copy(backup = s.backup.copy(bestLevel = 92))))
        assertNull(LateChainGoals.current(engine, s.copy(backup = s.backup.copy(cloud = Cloud()))))
        assertNull(LateChainGoals.current(engine, record(124)))
        val weak = assertNotNull(engine.swipe(s, s.rows.first().id, now))
        assertNull(weak.state.lateChainGoal)

        val event = s.copy(rows = s.rows.mapIndexed { i, row ->
            if (i == 3) Row(row.id, RowKind.Event, event = EventCard.Otp) else row
        })
        val card = assertNotNull(engine.swipe(event, event.rows[3].id, now))
        assertEquals(3, card.beats.count { it is Beat.Burst })
        assertNull(card.state.lateChainGoal)
        val challenge = assertNotNull(engine.swipe(s.copy(challengeBoard = true), s.rows[3].id, now))
        assertNull(challenge.state.lateChainGoal)
    }

    @Test fun naturalLevelUpWinsAndResetDropsIncompleteProgress() {
        val start = chain(record())
        val first = assertNotNull(engine.swipe(start, start.rows[3].id, now))
        val almost = chain(first.state.copy(runEarned = rules.levelCeil(92, 0) - ONE))
        val natural = assertNotNull(engine.swipe(almost, almost.rows[3].id, now + 5_000))
        assertTrue(natural.state.level >= 92)
        assertEquals(ZERO, natural.lateChainPaid)
        assertNull(natural.state.lateChainGoal)

        val reset = assertNotNull(engine.factoryReset(first.state, now + 10_000))
        assertNull(reset.lateChainGoal)
        assertTrue(reset.backup.bestLevel >= 91)
    }

    @Test fun insufficientPayoutRoomHoldsTheCompletedStepUntilItCanSettle() {
        val first = record()
        val goal = assertNotNull(LateChainGoals.current(engine, first))
        val oneLeft = first.copy(lateChainGoal = goal.copy(qualifyingMoves = 1))
        val wait = LateChainGoals.settle(engine, oneLeft, oneLeft, ZERO)
        assertEquals(ZERO, wait.paid)
        assertEquals(2, wait.state.lateChainGoal?.qualifyingMoves)
        val settled = LateChainGoals.settle(engine, wait.state, wait.state, goal.quotedP)
        assertEquals(goal.quotedP, settled.paid)
        assertEquals(92, settled.state.level)
        assertNull(settled.state.lateChainGoal)
    }

    @Test fun oneGateRetainsProgressAcrossIntermediateLevelUpsAndClearsAtUnlock() {
        val pilot = Engine(rules.copy(lateProgressionPilot = true, lateChainGoalMoves = 6))
        var state = record(102)
        val initial = assertNotNull(LateChainGoals.current(pilot, state))
        assertEquals("photo", initial.app)
        assertEquals(108, initial.targetLevel)
        val levels = mutableListOf<Int>()
        repeat(6) { n ->
            val board = chain(state)
            val result = assertNotNull(pilot.swipe(board, board.rows[3].id, now + (n + 1) * 5_000L))
            assertTrue(result.earned + result.lateChainPaid <= pilot.swipePayoutRoom(board))
            levels += result.state.level
            state = if (n == 2) SaveCodec.decode(SaveCodec.encode(result.state, checked = true)) else result.state
            if (n < 5) assertEquals(n + 1, state.lateChainGoal?.qualifyingMoves)
        }
        assertEquals(listOf(102, 104, 104, 106, 106, 108), levels)
        assertNull(state.lateChainGoal)
        assertTrue(pilot.unlocked(state, initial.app))
    }

    @Test fun frontierPaysForARealRankStepWithoutInflatingOrdinaryRewardHistory() {
        val pilot = Engine(rules.copy(lateProgressionPilot = true))
        val finish = record(124).withAccount { it.copy(collectedApps = setOf("ai")) }
        fun swipe(e: Engine, state: GameState, rank: Int): SwipeOutcome {
            val board = chain(state.copy(appLevels = state.appLevels + ("memo" to rank)))
            return assertNotNull(e.swipe(board, board.rows[3].id, now))
        }
        val rank9 = swipe(pilot, finish, 9)
        val rank10 = swipe(pilot, finish, 10)
        val plain = swipe(control, finish, 10)
        assertTrue(rank9.frontierChainPaid > ZERO)
        assertTrue(rank10.frontierChainPaid > rank9.frontierChainPaid)
        assertEquals(plain.earned, rank10.earned)
        assertEquals(plain.state.earnRate, rank10.state.earnRate)
        assertEquals(plain.state.lastEarned, rank10.state.lastEarned)
        assertEquals(plain.state.wallet + rank10.frontierChainPaid, rank10.state.wallet)
        assertEquals(ZERO, swipe(pilot, record(124), 10).frontierChainPaid)
        assertEquals(ZERO, swipe(pilot, finish.copy(challengeBoard = true), 10).frontierChainPaid)
    }

    @Test fun carryIsFundedByClosedRunFrontierAndOnlyAdvancesPlayedReplays() {
        val pilot = Engine(rules.copy(prestigeCarryPilot = true))
        val budget = BigInteger.TEN.pow(40)
        val closed = record(126).copy(prestigeRhythm = PrestigeRhythm(activeMs = 1_200_000,
            frontierEarnedP = budget * BigInteger.valueOf(4)))
        val reset = assertNotNull(pilot.factoryReset(closed, now))
        assertEquals(budget, reset.prestigeRhythm.replayCarryP)
        assertEquals(ZERO, reset.prestigeRhythm.frontierEarnedP)
        val loaded = SaveCodec.decode(SaveCodec.encode(reset, checked = true))
        val playing = chain(loaded.copy(level = 58, runEarned = rules.levelCeil(58, 0), lastActiveSwipeAt = now,
            prestigeRhythm = loaded.prestigeRhythm.copy(activeMs = 240_000)))
        val sameMove = playing.rows[3].id
        val base = assertNotNull(control.swipe(playing, sameMove, now + 1_000))
        val carried = assertNotNull(pilot.swipe(playing, sameMove, now + 1_000))
        assertTrue(carried.prestigeCarryPaid > ZERO)
        assertTrue(carried.state.level in (base.state.level + 1)..(base.state.level + 3))
        assertTrue(carried.state.level < reset.prestigeRhythm.wallLevel)
        assertEquals(budget - carried.prestigeCarryPaid, carried.state.prestigeRhythm.replayCarryP)
        assertEquals(base.state.wallet + carried.prestigeCarryPaid, carried.state.wallet)
        assertEquals(base.state.earnRate, carried.state.earnRate)
        assertEquals(base.state.lastEarned, carried.state.lastEarned)
        assertEquals(ZERO, carried.state.prestigeRhythm.frontierEarnedP)
        assertEquals(ZERO, assertNotNull(pilot.swipe(playing, playing.rows.first().id, now + 1_000)).prestigeCarryPaid)
        assertEquals(ZERO, assertNotNull(pilot.swipe(playing.copy(challengeBoard = true), sameMove, now + 1_000)).prestigeCarryPaid)
    }

    @Test fun aSyncBeforeTheOldWallKeepsOnlyUnspentCarry() {
        val pilot = Engine(rules.copy(prestigeCarryPilot = true))
        val run = PrestigeRun(91, BigInteger.TEN, 1_200_000)
        val state = record(75).let { s -> s.copy(backup = s.backup.copy(resets = rules.syncMinResets),
            prestigeRhythm = PrestigeRhythm(previousRun = run, latestRun = run, activeMs = 120_000,
                wallLevel = 126, wallActiveMs = 1_200_000, cycleStartedAt = now - 7 * DAY_MS,
                replayCarryP = BigInteger.TEN)) }
        val synced = assertNotNull(pilot.sync(state, now))
        assertEquals(126, synced.prestigeRhythm.wallLevel)
        assertEquals(BigInteger.TEN, synced.prestigeRhythm.replayCarryP)
        assertEquals(ZERO, synced.prestigeRhythm.frontierEarnedP)
    }

    @Test fun purchaseGoalFundsTheActualPriceAndKeepsMilestonesAcrossRestore() {
        val pilot = Engine(rules.copy(lateChainGoalMoves = 0, latePurchaseGoalMoves = 6))
        val finalApp = Catalog.app("ai")
        val owned = Catalog.apps.filter { it.id != finalApp.id }.associate { it.id to 1 }
        val s = record(124).copy(appLevels = owned, wallet = ZERO)
        val goal = assertNotNull(LatePurchaseGoals.current(pilot, s))
        assertEquals(finalApp.id, goal.app)
        assertEquals(pilot.appPrice(s, finalApp.id), goal.quotedP)
        assertTrue(pilot.unlocked(s, finalApp.id))
        assertTrue(!pilot.canBuy(s, finalApp.id))

        val room = goal.quotedP
        val first = LatePurchaseGoals.settle(pilot, s, s, room)
        assertEquals(ZERO, first.paid)
        val restored = SaveCodec.decode(SaveCodec.encode(first.state, checked = true))
        assertEquals(first.state, restored)
        val partial = LatePurchaseGoals.settle(pilot, restored, restored, room)
        assertEquals(room / BigInteger.valueOf(3), partial.paid)
        var state = partial.state
        repeat(4) { state = LatePurchaseGoals.settle(pilot, state, state, room).state }
        assertEquals(room, state.wallet)
        assertEquals(room, state.latePurchaseGoal?.paidP)
        assertTrue(pilot.canBuy(state, finalApp.id))

        val spentElsewhere = state.copy(wallet = ZERO)
        assertEquals(ZERO, LatePurchaseGoals.settle(pilot, spentElsewhere, spentElsewhere, room).paid)
        val bought = pilot.buy(state, finalApp.id, equip = true)
        assertTrue(finalApp.id in bought.appLevels)
        assertNotNull(LatePurchaseGoals.current(pilot, bought)?.targetRank)
        assertNull(assertNotNull(pilot.factoryReset(state, now)).latePurchaseGoal)
    }

    @Test fun rankGoalPaysOnlyTheRemainingRealPurchaseAndNeverCompounds() {
        val pilot = Engine(rules.copy(lateChainGoalMoves = 0, latePurchaseGoalMoves = 3))
        val plain = Engine(rules.copy(lateChainGoalMoves = 0))
        val s = chain(record(124).copy(active = apps + "ai", appLevels = record().appLevels + ("ai" to 9), wallet = ZERO))
        val goal = assertNotNull(LatePurchaseGoals.current(pilot, s))
        assertEquals(10, goal.targetRank)
        assertEquals(pilot.upgradeCost(s, "ai", 1), goal.quotedP)
        val ready = s.copy(latePurchaseGoal = goal.copy(qualifyingMoves = 2))
        val normal = assertNotNull(plain.swipe(ready, ready.rows[3].id, now))
        val result = assertNotNull(pilot.swipe(ready, ready.rows[3].id, now))
        assertTrue(result.frontierChainPaid > ZERO)
        assertEquals(goal.quotedP, result.state.wallet)
        assertEquals(normal.state.earnRate, result.state.earnRate)
        assertEquals(normal.state.lastEarned, result.state.lastEarned)
        assertEquals(normal.state.lastBurstP, result.state.lastBurstP)
        assertEquals(normal.state.bestSwipe, result.state.bestSwipe)
        assertEquals(normal.state.prestigeRhythm.frontierEarnedP, result.state.prestigeRhythm.frontierEarnedP)
        assertEquals(normal.walletPaid + result.frontierChainPaid, result.walletPaid)
        assertEquals(10, pilot.upgrade(result.state, "ai").appLevels["ai"])
        assertNull(LatePurchaseGoals.current(pilot, ready.copy(challengeBoard = true)))
        assertNull(LatePurchaseGoals.current(plain, ready))
    }

    @Test fun latePurchaseGoalWaitsForRoomAndARealPhysicalChain() {
        val pilot = Engine(rules.copy(lateChainGoalMoves = 0, latePurchaseGoalMoves = 3))
        val s = chain(record()).copy(wallet = ZERO)
        val goal = assertNotNull(LatePurchaseGoals.current(pilot, s))
        val ready = s.copy(latePurchaseGoal = goal.copy(qualifyingMoves = 2))
        val snapshot = Json.parseToJsonElement(WebSession(pilot, ready, now).snapshot(now)).jsonObject
        val wire = snapshot.getValue("latePurchaseGoal").jsonObject
        assertEquals(goal.app, wire.getValue("app").jsonPrimitive.content)
        assertEquals(goal.quotedP.toString(), wire.getValue("quotedP").jsonPrimitive.content)
        assertEquals("2", wire.getValue("qualifyingMoves").jsonPrimitive.content)
        assertNotNull(wire["remainingPShort"])
        assertNull(wire["targetRank"])
        assertNull(Json.parseToJsonElement(WebSession(control, ready, now).snapshot(now)).jsonObject["latePurchaseGoal"])
        val wait = LatePurchaseGoals.settle(pilot, ready, ready, ZERO)
        assertEquals(ZERO, wait.paid)
        assertEquals(3, wait.state.latePurchaseGoal?.qualifyingMoves)
        assertEquals(goal.quotedP, LatePurchaseGoals.settle(pilot, wait.state, wait.state, goal.quotedP).paid)
        val weak = assertNotNull(pilot.swipe(ready, ready.rows.first().id, now))
        assertEquals(2, weak.state.latePurchaseGoal?.qualifyingMoves)
        assertEquals(ZERO, weak.lateChainPaid)
    }

    private val growth = Engine(RuleSet.growthV1())
    private val goalMoves = growth.rules.lateChainGoalMoves
    private val manySyncs = growth.rules.lateChainGoalSyncs

    private fun grown(done: Int = 0): GameState {
        val level = LateChainGoals.minLevel
        val s = growth.newGame(now, 6, Backup(bestLevel = level, resets = 12, cloud = Cloud(syncs = manySyncs))).copy(
            level = level, runEarned = growth.rules.levelCeil(level, 0), appLevels = apps.associateWith { 1 }, active = apps)
        val goal = assertNotNull(LateChainGoals.current(growth, s))
        return chain(s.copy(lateChainGoal = if (done > 0) goal.copy(qualifyingMoves = done) else null))
    }

    /** The first row of [s] whose swipe really clears three groups. */
    private fun qualifying(e: Engine, s: GameState): SwipeOutcome = s.rows.firstNotNullOf { row ->
        e.swipe(s, row.id, now)?.takeIf { o -> o.beats.count { it is Beat.Burst } >= LateChainGoals.requiredPhysicalBursts }
    }

    @Test fun growthRulesShipTheGoalAndTheCapWhileOldRulesStayAsTheyWere() {
        assertTrue(goalMoves > 0)
        assertTrue(growth.rules.megaBurstBonusPilot)
        for (old in listOf(RuleSet(), RuleSet.live(), RuleSet.play())) {
            assertEquals(0, old.lateChainGoalMoves)
            assertEquals(false, old.megaBurstBonusPilot)
        }
        val s = grown()
        assertNull(LateChainGoals.current(growth, s.copy(level = s.level - 1)))
        assertEquals(s.level, LateChainGoals.opensAt(growth, s.copy(level = s.level - 1)))
        assertNull(LateChainGoals.opensAt(growth, s))
        assertNull(LateChainGoals.opensAt(growth, s.copy(level = 1, backup = s.backup.copy(bestLevel = 124))))
    }

    @Test fun aGoalTakesFewerChainsWithEverySyncUntilTheBaseCount() {
        fun at(syncs: Int) = grown().let { it.copy(backup = it.backup.copy(cloud = it.backup.cloud.copy(syncs = syncs))) }
        val counts = (1..manySyncs + 1).map { LateChainGoals.required(growth.rules, at(it)) }
        assertEquals(counts.sortedDescending(), counts)
        assertEquals(goalMoves * 4, counts.first())
        assertEquals(goalMoves, counts.last())
        assertEquals(goalMoves, LateChainGoals.afterSync(growth.rules, at(manySyncs - 1)))
        assertNull(LateChainGoals.afterSync(growth.rules, at(1)))
        assertNull(LateChainGoals.afterSync(growth.rules, at(manySyncs)))
        val early = at(manySyncs - 1)
        val goal = assertNotNull(LateChainGoals.current(growth, early))
        val waits = qualifying(growth, early.copy(lateChainGoal = goal.copy(qualifyingMoves = goalMoves - 1)))
        assertEquals(ZERO, waits.lateChainPaid)
        assertTrue(qualifying(growth, early.copy(lateChainGoal = goal.copy(qualifyingMoves = goalMoves * 2 - 1))).lateChainPaid > ZERO)
    }

    @Test fun anAppBoughtInTheFirstRunsStartsNoHigherThanTheOpeningRank() {
        fun bought(resets: Int, rank: Int, syncs: Int = 0): Int {
            val s = grown().let { it.copy(appLevels = it.appLevels.mapValues { rank },
                backup = it.backup.copy(resets = resets, cloud = it.backup.cloud.copy(syncs = syncs))) }
            val id = growth.openShopApps(s).first().id
            return assertNotNull(growth.asBought(s, id)).appLevels.getValue(id)
        }
        assertEquals(40, bought(3, 40))
        assertEquals(55, bought(3, 90))
        assertEquals(90, bought(4, 90))
        assertEquals(90, bought(0, 90, syncs = 1))
    }

    @Test fun growthGoalPaysTheNextLevelOnceAndStartsOver() {
        val s = grown(goalMoves - 1)
        val paid = qualifying(growth, s)
        val plain = assertNotNull(Engine(growth.rules.copy(lateChainGoalMoves = 0)).let { qualifying(it, s) })
        assertTrue(paid.lateChainPaid > ZERO)
        assertEquals(plain.earned, paid.earned)
        assertEquals(plain.state.earnRate, paid.state.earnRate)
        assertEquals(plain.state.wallet + paid.lateChainPaid, paid.state.wallet)
        assertEquals(growth.rules.levelCeil(s.level + 1, 0), paid.state.runEarned)
        assertEquals(s.level + 1, paid.state.level)
        assertNull(paid.state.lateChainGoal)
        val again = qualifying(growth, chain(paid.state))
        assertEquals(ZERO, again.lateChainPaid)
        assertTrue((again.state.lateChainGoal?.qualifyingMoves ?: 0) <= 1)
    }

    @Test fun growthResetClearsTheCountAndTheNextRunWaitsForTheOldBest() {
        val s = grown(goalMoves - 1).copy(prestigeRhythm = PrestigeRhythm(resetReady = true, resetSuggested = true))
        val reset = assertNotNull(growth.factoryReset(s, now))
        assertNull(reset.lateChainGoal)
        assertNull(LateChainGoals.current(growth, reset))
        assertEquals(s.level, LateChainGoals.opensAt(growth, reset))
    }

    @Test fun challengeAndRankedBoardsNeverCountOrPayAGoal() {
        val s = grown(goalMoves - 1)
        val challenge = s.copy(challengeBoard = true)
        for (row in challenge.rows) growth.swipe(challenge, row.id, now)?.let {
            assertEquals(ZERO, it.lateChainPaid)
            assertEquals(goalMoves - 1, it.state.lateChainGoal?.qualifyingMoves)
        }
        val build = RankedBuild.of(s)
        assertNull(build.lateChainGoal)
        for (edition in 0..1) {
            val e = RankedBuild.engine(edition)
            assertEquals(0, e.rules.lateChainGoalMoves)
            val board = chain(RankedBuild.board(e, build, now, 7))
            assertNull(LateChainGoals.current(e, board))
            for (row in board.rows) e.swipe(board, row.id, now + 1)?.let {
                assertEquals(ZERO, it.lateChainPaid)
                assertNull(it.state.lateChainGoal)
            }
        }
    }

    @Test fun pageSeesTheGoalTheCountedSwipeAndWhereItOpensAgain() {
        fun json(text: String) = Json.parseToJsonElement(text).jsonObject
        val s = grown(goalMoves - 1)
        val row = s.rows.first { r -> growth.swipe(s, r.id, now)?.let { it.lateChainPaid > ZERO } == true }
        val session = WebSession(growth, s, now)
        val goal = json(session.snapshot(now)).getValue("lateChainGoal").jsonObject
        assertEquals((goalMoves - 1).toString(), goal.getValue("qualifyingMoves").jsonPrimitive.content)
        assertEquals(goalMoves.toString(), goal.getValue("requiredMoves").jsonPrimitive.content)
        assertEquals("3", goal.getValue("requiredPhysicalBursts").jsonPrimitive.content)
        assertEquals((s.level + 1).toString(), goal.getValue("nextLevel").jsonPrimitive.content)
        val step = json(session.swipe(row.id, now)).getValue("lateChainStep").jsonObject
        assertEquals(goalMoves.toString(), step.getValue("qualifyingMoves").jsonPrimitive.content)
        assertEquals("true", step.getValue("done").jsonPrimitive.content)
        assertEquals(goal.getValue("app"), step.getValue("app"))
        val below = json(WebSession(growth, s.copy(level = s.level - 1, lateChainGoal = null), now).snapshot(now))
        assertNull(below["lateChainGoal"])
        assertEquals(s.level.toString(), below.getValue("lateChainGoalOpensAt").jsonPrimitive.content)
    }
}
