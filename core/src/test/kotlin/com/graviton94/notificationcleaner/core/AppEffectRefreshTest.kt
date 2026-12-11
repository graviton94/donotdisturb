package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppEffectRefreshTest {
    private val now = 1_800_000_000_000L
    private val engine = engine(AppEffectPilot.All)

    private fun engine(pilot: AppEffectPilot) = Engine(RuleSet.live().copy(
        appEffectRefresh = pilot, firstRunFreeSwipes = 0, fallingChains = false))

    private fun board(vararg ids: String, extra: List<String> = emptyList()): GameState {
        val deck = (ids.toList() + extra).distinct()
        return engine.newGame(now, 5).copy(level = 80, runEarned = engine.rules.levelP(80), energy = 15,
            appLevels = deck.associateWith { 1 }, active = deck,
            rows = ids.mapIndexed { i, app -> Row(i + 1L, RowKind.App, app, count = 1) },
            nextId = ids.size + 1L)
    }

    @Test fun jellySetsUpAnActualNextMoveWithoutReplacingSpecialRowsOrAnExistingMove() {
        val start = board("game_match", "memo", "weather", "ott", "alarm", "ott", extra = listOf("game_jelly"))
        val beforeTargets = engine.mergeTargets(start).map { it.id }
        val (after, setup) = assertNotNull(engine.gameJellySetup(start, 1))
        assertEquals(listOf(1L, 3L), setup.matchIds)
        assertEquals(2L, setup.nextId)
        assertEquals(start.rows[2].copy(app = "game_match"), setup.row)
        assertEquals(start.wallet, after.wallet)
        assertEquals(start.energy, after.energy)
        assertEquals(start.rng, after.rng)
        assertTrue(engine.mergeTargets(after).map { it.id }.containsAll(beforeTargets))
        val swipe = assertNotNull(engine.swipe(after, setup.nextId, now))
        assertTrue(swipe.beats.any { it is Beat.Burst && it.valueApp == "game_match" })
        val special = start.copy(rows = start.rows.map { if (it.id == 3L) Row(3, RowKind.Event, event = EventCard.Otp) else it })
        assertNull(engine.gameJellySetup(special, 1))
        val guarded = board("game_match", "memo", "ott", "maps")
        assertNull(engine.gameJellySetup(guarded, 1))
    }

    @Test fun firstJellyBurstChangesTheSettledBoardOnlyWhenASetupIsPossible() {
        val ending = (1L..32L).firstNotNullOfOrNull { seed ->
            val start = board("game_jelly", "alarm", "game_jelly", "game_match", "memo", "weather").copy(rng = seed)
            val outcome = assertNotNull(engine(AppEffectPilot.Jelly).swipe(start, 2, now, visuals = true))
            val cue = outcome.beats.filterIsInstance<Beat.AppSetup>().singleOrNull()
            if (cue?.app == "game_jelly") outcome to cue else null
        }
        val (outcome, cue) = assertNotNull(ending)
        val first = outcome.beats.filterIsInstance<Beat.Burst>().first()
        assertTrue("game_jelly" in first.effects)
        assertEquals(cue.row, outcome.state.rows.single { it.id == cue.row?.id })
        val next = assertNotNull(engine.swipe(outcome.state, cue.nextId, now + 3_000))
        assertEquals(cue.matchIds, next.beats.filterIsInstance<Beat.Merged>().first().let { listOf(it.into.id, it.fromId) })
    }

    @Test fun jellyRescuesAnEmptyMoveWithoutPayingOrDrawingExtraRows() {
        val rescue = engine(AppEffectPilot.JellyRescue)
        val live = engine(AppEffectPilot.Off)
        val board = board("game_jelly", "alarm", "memo", "weather", "ott", "sms")
        assertNull(live.immediateBurst(board))
        val start = assertNotNull((1L..32L).asSequence().map { board.copy(rng = it) }.firstOrNull {
            assertNotNull(rescue.swipe(it, 6, now)).beats.any { beat -> beat is Beat.AppSetup }
        })
        val normal = assertNotNull(live.swipe(start, 6, now))
        assertNull(live.immediateBurst(normal.state))
        val fixed = assertNotNull(rescue.swipe(start, 6, now))
        val cue = fixed.beats.filterIsInstance<Beat.AppSetup>().single()
        assertEquals(fixed.state.copy(rows = normal.state.rows), normal.state)
        assertEquals(normal.beats, fixed.beats.dropLast(1))
        assertEquals(normal.walletPaid, fixed.walletPaid)
        val row = assertNotNull(cue.row)
        assertEquals(normal.state.rows.single { it.id == row.id }.copy(app = row.app), row)
        val guided = assertNotNull(rescue.swipe(fixed.state, cue.nextId, now + 3_000))
        val merge = guided.beats.filterIsInstance<Beat.Merged>().first()
        assertEquals(cue.matchIds, listOf(merge.into.id, merge.fromId))
        assertTrue(guided.beats.any { it is Beat.Burst && it.row.id == merge.into.id })

        for (ineligible in listOf(start.copy(energy = 1), start.copy(active = start.active - "game_jelly"),
            start.copy(feverUntil = now + 10_000))) {
            assertFalse(assertNotNull(rescue.swipe(ineligible, 6, now)).beats.any { it is Beat.AppSetup })
        }
    }

    @Test fun jellyRescueLeavesExistingMovesAndProtectedRowsAlone() {
        val rescue = engine(AppEffectPilot.JellyRescue)
        val playable = board("game_jelly", "memo", "weather", "memo", "alarm", "sms")
        assertNotNull(rescue.immediateBurst(playable))
        assertFalse(assertNotNull(rescue.swipe(playable, 6, now)).beats.any { it is Beat.AppSetup })
        for (protected in listOf(Row(3, RowKind.App, "maps"), Row(3, RowKind.App, "game_match"),
            Row(3, RowKind.Event, event = EventCard.Otp), Row(3, RowKind.Spam))) {
            val original = board("game_jelly", "memo", "weather", extra = listOf("maps", "game_match"))
            val state = original.copy(rows = original.rows.take(2) + protected)
            assertNull(rescue.gameJellySetup(state, 1, rescue = true))
        }
    }

    @Test fun jellyGuideFindsAnExistingGameMoveWithoutChangingTheBoardOrReward() {
        val guide = engine(AppEffectPilot.JellyGuide)
        val live = engine(AppEffectPilot.Off)
        val state = board("game_jelly", "memo", "game_jelly", "alarm", "weather", "sms").copy(echoSwipes = 2)
        val normal = assertNotNull(live.swipe(state, 6, now))
        val guided = assertNotNull(guide.swipe(state, 6, now))
        assertEquals(normal, guided.copy(beats = guided.beats.dropLast(1)))
        val hint = guided.beats.filterIsInstance<Beat.AppSetup>().single()
        assertNull(hint.row)
        assertEquals(2L, hint.nextId)
        assertEquals(listOf(1L, 3L), hint.matchIds)
        assertTrue(assertNotNull(guide.swipe(guided.state, hint.nextId, now + 3_000)).beats.any { it is Beat.Burst })
        for (echo in listOf(0, 1, 3)) {
            val other = assertNotNull(guide.swipe(state.copy(echoSwipes = echo), 6, now))
            assertFalse(other.beats.any { it is Beat.AppSetup })
        }
    }

    @Test fun searchPaysForTwoPhysicalBurstsWhereAiPaysForFindingASetup() {
        val plain = engine(AppEffectPilot.Off)
        val engine = engine(AppEffectPilot.Other)
        val chain = board("memo", "weather", "alarm", "weather", "memo", extra = listOf("search", "ai"))
        val physical = assertNotNull(engine.swipe(chain, 3, now, visuals = true))
        assertEquals(2, physical.beats.filterIsInstance<Beat.Burst>().size)
        assertEquals(assertNotNull(plain.swipe(chain, 3, now)).state.feverGaugeBp + 15, physical.state.feverGaugeBp)
        assertTrue(physical.beats.filterIsInstance<Beat.Burst>().any { "search" in it.effects })
        assertFalse(physical.beats.filterIsInstance<Beat.AppSetup>().any { it.app == "ai" })

        val prep = board("memo", "alarm", "weather", "memo", extra = listOf("search", "ai"))
        val prepared = assertNotNull(engine.swipe(prep, 2, now, visuals = true))
        val hint = prepared.beats.filterIsInstance<Beat.AppSetup>().single()
        assertEquals("ai", hint.app)
        assertEquals(assertNotNull(plain.swipe(prep, 2, now)).state.feverGaugeBp + 20, prepared.state.feverGaugeBp)
        assertEquals(3L, hint.nextId)
        assertTrue(assertNotNull(engine.swipe(prepared.state, hint.nextId, now + 3_000)).beats.any { it is Beat.Burst })
    }

    @Test fun dailyFirstBurstAndAirbnbTwoBurstBonusDoNotMultiplyEachOther() {
        val airbnbOnly = engine(AppEffectPilot.Airbnb)
        val start = board("memo", "airbnb", "alarm", "airbnb", "memo", extra = listOf("momo"))
        val control = start.copy(dailyBonusDay = mapOf("momo" to dayOf(now), "airbnb" to dayOf(now)))
        val normal = assertNotNull(airbnbOnly.swipe(control, 3, now, visuals = true))
        val withDaily = assertNotNull(airbnbOnly.swipe(start, 3, now, visuals = true))
        val airbnb = normal.beats.filterIsInstance<Beat.Burst>().first { it.valueApp == "airbnb" }
        assertEquals(normal.earned * BigInteger.valueOf(3) + airbnb.earned, withDaily.earned)
        val jellyOnly = assertNotNull(engine(AppEffectPilot.Jelly).swipe(start, 3, now, visuals = true))
        assertEquals(normal.earned * BigInteger.valueOf(15), jellyOnly.earned)
        val single = assertNotNull(airbnbOnly.swipe(board("airbnb", "memo", "airbnb"), 2, now, visuals = true))
        assertNull(single.state.dailyBonusDay["airbnb"])
    }

    @Test fun danceCopiesAfterTheThirdPhysicalBurstAndNotAfterScoringOnly() {
        val engine = engine(AppEffectPilot.Dance)
        val triple = board("dance", "memo", "weather", "alarm", "weather", "memo", "dance")
        val outcome = assertNotNull(engine.swipe(triple, 4, now, visuals = true))
        assertEquals(outcome, engine(AppEffectPilot.Other).swipe(triple, 4, now, visuals = true))
        val bursts = outcome.beats.filterIsInstance<Beat.Burst>()
        assertEquals(3, bursts.size)
        assertEquals(1, bursts.count { "dance" in it.effects })
        assertTrue(outcome.beats.filterIsInstance<Beat.Spawned>().any { it.row.app == "dance" })

        val first = assertNotNull(engine.swipe(board("dance", "alarm", "dance"), 2, now, visuals = true))
        assertFalse(first.beats.filterIsInstance<Beat.Burst>().any { "dance" in it.effects })
    }

    @Test fun additiveDailyPreservesSoloAmountsAndOnlyChangesOverlappingClaims() {
        val live = engine(AppEffectPilot.Off)
        val additive = engine(AppEffectPilot.AdditiveDaily)
        val start = board("memo", "airbnb", "alarm", "airbnb", "memo", extra = listOf("momo"))
        val today = dayOf(now)
        val used = mapOf("momo" to today, "airbnb" to today)
        for (claimed in listOf(used, used - "momo", used - "airbnb")) {
            val state = start.copy(dailyBonusDay = claimed)
            assertEquals(assertNotNull(live.swipe(state, 3, now)), additive.swipe(state, 3, now))
        }
        val normal = assertNotNull(live.swipe(start.copy(dailyBonusDay = used), 3, now))
        val oldStack = assertNotNull(live.swipe(start, 3, now))
        val newStack = assertNotNull(additive.swipe(start, 3, now))
        assertEquals(normal.earned * BigInteger.valueOf(15), oldStack.earned)
        assertEquals(normal.earned * BigInteger.valueOf(7), newStack.earned)
        assertEquals(used, newStack.state.dailyBonusDay)
        val unequipped = start.copy(active = start.active - "momo")
        assertEquals(live.swipe(unequipped, 3, now), additive.swipe(unequipped, 3, now))
        val onNextDay = assertNotNull(additive.swipe(start.copy(dailyBonusDay = used), 3, now + DAY_MS))
        assertEquals(used.mapValues { today + 1 }, onNextDay.state.dailyBonusDay)
    }

    @Test fun dailyCarryRetainsTheTwoClaimsAcrossBothPrestigesAndSaveRestore() {
        val live = engine(AppEffectPilot.Off)
        val carry = engine(AppEffectPilot.DailyCarry)
        val today = dayOf(now)
        val used = mapOf("momo" to today, "airbnb" to today)
        val start = board("memo", "airbnb", "alarm", "airbnb", "memo", extra = listOf("momo"))
        val first = assertNotNull(carry.swipe(start, 3, now))
        val ready = first.state.copy(level = 126, runEarned = carry.rules.levelP(126),
            dailyBonusDay = first.state.dailyBonusDay + ("weather" to today),
            backup = Backup(resets = carry.rules.syncMinResets, lifetime = 500, cloud = Cloud(syncs = 4)),
            prestigeRhythm = PrestigeRhythm(previousRun = PrestigeRun(125, BigInteger.TEN),
                latestRun = PrestigeRun(126, BigInteger.TEN), cycleStartedAt = now - 7 * DAY_MS))
        val reset = assertNotNull(carry.factoryReset(ready, now))
        val sync = assertNotNull(carry.sync(ready, now))
        assertTrue(assertNotNull(live.factoryReset(ready, now)).dailyBonusDay.isEmpty())
        for (result in listOf(reset, sync)) {
            val restored = SaveCodec.decode(SaveCodec.encode(result))
            assertEquals(used, restored.dailyBonusDay)
            assertEquals(live.swipe(start.copy(dailyBonusDay = used), 3, now),
                carry.swipe(start.copy(dailyBonusDay = restored.dailyBonusDay), 3, now))
            assertEquals(used.mapValues { today + 1 }, assertNotNull(
                carry.swipe(start.copy(dailyBonusDay = restored.dailyBonusDay), 3, now + DAY_MS)).state.dailyBonusDay)
        }
    }

    @Test fun greenOnlyAddsFeverForADeckWithThreeSocialApps() {
        val engine = engine(AppEffectPilot.Other)
        val start = board("green", "alarm", "green", extra = listOf("phone", "sms"))
        val without = start.copy(active = listOf("green", "alarm"))
        val ready = assertNotNull(engine.swipe(start, 2, now, visuals = true))
        val missing = assertNotNull(engine.swipe(without, 2, now, visuals = true))
        assertEquals(15, ready.state.feverGaugeBp - missing.state.feverGaugeBp)
        assertTrue("green" in ready.beats.filterIsInstance<Beat.Burst>().single().effects)
        assertFalse("green" in missing.beats.filterIsInstance<Beat.Burst>().single().effects)
    }

    @Test fun bundledEffectsAreOptInAndLeaveV2AndChallengeResultsIdentical() {
        assertEquals(AppEffectPilot.Off, RuleSet.live().appEffectRefresh)
        val start = board("memo", "weather", "alarm", "weather", "memo", extra = listOf("search", "ai"))
        val v2 = engine.rules.copy(progressionV3 = false)
        for ((rules, state) in listOf(v2 to start, engine.rules to start.copy(challengeBoard = true))) {
            val disabled = assertNotNull(Engine(rules.copy(appEffectRefresh = AppEffectPilot.Off)).swipe(state, 3, now, visuals = true))
            for (pilot in AppEffectPilot.entries) {
                val enabled = Engine(rules.copy(appEffectRefresh = pilot)).swipe(state, 3, now, visuals = true)
                assertEquals(disabled, enabled, "Unexpected effect in $pilot")
            }
        }
    }
}
