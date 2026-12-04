package com.graviton94.notificationcleaner.core

import java.math.BigInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClosedTestContractTest {
    private val now = 1_800_000_000_000L
    private val engine = Engine(RuleSet.live())
    private fun parse(json: String) = Json.parseToJsonElement(json).jsonObject
    private fun JsonObject.keys() = get("alliScenes")?.jsonArray.orEmpty().map { it.jsonObject.getValue("key").jsonPrimitive.content }

    @Test fun progressReceiptAggregatesSeveralLevelsAndDoesNotMintAReward() {
        val before = engine.newGame(now, 5).copy(level = 3, runEarned = engine.rules.levelP(3),
            earnRate = engine.rules.levelP(18), energy = engine.rules.energyCap)
        val session = WebSession(engine, before, now)
        val result = parse(session.offline(3_600_000, now + 3_600_000))
        val levelUp = result.getValue("levelUp").jsonObject
        assertEquals(3, levelUp.getValue("from").jsonPrimitive.int)
        assertEquals(session.state.level, levelUp.getValue("to").jsonPrimitive.int)
        assertTrue(session.state.level > 4)
        assertEquals("offline", levelUp.getValue("source").jsonPrimitive.content)
        val unlocks = levelUp.getValue("unlocks").jsonArray.map { it.jsonObject }
        assertTrue(unlocks.any { it.getValue("id").jsonPrimitive.content == "Update" })
        assertEquals(unlocks.toSet().size, unlocks.size)
        assertEquals(unlocks.map { it.getValue("atLevel").jsonPrimitive.int }.sorted(), unlocks.map { it.getValue("atLevel").jsonPrimitive.int })
        assertTrue(unlocks.all { "icon" in it && "nameKey" in it && "descKey" in it })
        assertTrue(levelUp.getValue("rewards").jsonArray.isEmpty())
    }

    @Test fun gameplayTelemetryAndOnceOnlySignalsFollowTheCommittedSwipe() {
        val session = WebSession(engine, now = now)
        val target = assertNotNull(engine.tutorialTarget(session.state, now))
        val result = parse(session.swipe(target, now + 1))
        val facts = result.getValue("telemetryEvent").jsonObject
        assertTrue(facts.getValue("firstSwipe").jsonPrimitive.boolean)
        assertTrue(facts.getValue("physical").jsonPrimitive.int > 0)
        assertTrue("alli_tutorial_swipe" in result.keys())
        assertTrue("alli_tutorial_chain" in result.keys())
        val restore = WebSession(engine, SaveCodec.decode(session.save()), now + 2)
        val next = parse(restore.swipe(restore.state.rows.first().id, now + 3))
        assertFalse(next.getValue("telemetryEvent").jsonObject.getValue("firstSwipe").jsonPrimitive.boolean)
        assertFalse("alli_tutorial_swipe" in next.keys())
        assertFalse("alli_tutorial_chain" in next.keys())
        assertNull(parse(restore.swipe(-1, now + 4))["telemetryEvent"])
    }

    @Test fun freshSeedFiveOnlyIntroducesFeaturesAtTheirMeaningfulOpportunities() {
        val beforeSeason = java.time.LocalDate.of(2026, 12, 4).toEpochDay() * DAY_MS
        val session = WebSession(engine, engine.newGame(beforeSeason, 5), beforeSeason)
        assertTrue(parse(session.snapshot(beforeSeason)).keys().isEmpty())
        assertEquals(0L, session.state.account.credits)
        assertTrue(engine.activeSets(session.state) > 0) // Clock and Memo already form a starter pair.

        val hint = assertNotNull(engine.tutorialTarget(session.state, beforeSeason))
        val first = parse(session.swipe(hint, beforeSeason + 4_500))
        assertFalse("alli_unlock_synergy" in first.keys())
        assertFalse("alli_unlock_data_shop" in first.keys())
        assertFalse("alli_unlock_missions" in first.keys())
        assertEquals(Catalog.forRules(engine.rules).any { engine.canBuy(session.state, it.id) }, "alli_unlock_shop" in first.keys())
        assertEquals(session.state.active.any { session.state.wallet >= engine.upgradePrice(session.state, it) }, "alli_unlock_upgrade" in first.keys())

        val nextHint = assertNotNull(engine.tutorialTarget(session.state, beforeSeason + 9_000))
        val second = parse(session.swipe(nextHint, beforeSeason + 9_000))
        assertTrue("alli_unlock_shop" in second.keys())
        val paid = parse(session.attend(beforeSeason + 9_001))
        assertTrue(session.state.account.credits > 0)
        assertTrue("alli_unlock_data_shop" in paid.keys())
        assertTrue(parse(session.snapshot(beforeSeason + 9_002)).keys().isEmpty())
        val app = Catalog.forRules(engine.rules).first { engine.canBuy(session.state, it.id) }
        val buy = parse(session.buy(app.id, beforeSeason + 9_003, equip = true))
        assertTrue("alli_unlock_synergy" in buy.keys())
    }

    @Test fun timedRewardVersusRegularRewardIsVisibleBeforeAndAfterClaim() {
        val session = WebSession(engine, now = now)
        repeat(3) { i -> session.swipe(session.state.rows.first().id, now + i * 1_000L) }
        fun tags(values: List<kotlinx.serialization.json.JsonElement>) = values.associate {
            val item = it.jsonObject
            item.getValue("kind").jsonPrimitive.content to item.getValue("progressClass").jsonPrimitive.content
        }
        val at = now + 51_000
        val offers = tags(parse(session.snapshot(at)).getValue("claimables").jsonArray)
        assertEquals("timed", offers["opening"])
        assertEquals("action", offers["action"])
        assertEquals("reward", offers["attendance"])
        val claimed = tags(parse(session.claimAll(at)).getValue("claimed").jsonArray)
        assertEquals("timed", claimed["opening"])
        assertEquals("reward", claimed["attendance"])
        assertFalse("action" in claimed)
    }

    @Test fun sceneDeliverySeparatesFullScenesSdLinesAndExistingGuideSteps() {
        val season = java.time.LocalDate.of(2026, 12, 7).toEpochDay() * DAY_MS
        val session = WebSession(engine, engine.newGame(season, 5), season)
        fun signal(reply: JsonObject, key: String) = reply.getValue("alliScenes").jsonArray.map { it.jsonObject }
            .single { it.getValue("key").jsonPrimitive.content == key }
        val full = signal(parse(session.snapshot(season)), "alli_season_start")
        assertEquals("full", full.getValue("tier").jsonPrimitive.content)
        assertNull(full["mergeInto"])
        val hint = assertNotNull(engine.tutorialTarget(session.state, season))
        val first = parse(session.swipe(hint, season + 1))
        val merged = signal(first, "alli_tutorial_swipe")
        assertEquals("merged", merged.getValue("tier").jsonPrimitive.content)
        assertEquals("ftue:swipe", merged.getValue("mergeInto").jsonPrimitive.content)
        val paid = parse(session.buyData("data_100", "test-receipt", season + 2))
        assertTrue(paid.getValue("ok").jsonPrimitive.boolean)
        val sd = signal(parse(session.snapshot(season + 3)), "alli_purchase_thanks")
        assertEquals("sd", sd.getValue("tier").jsonPrimitive.content)
        assertEquals("d12", sd.getValue("art").jsonPrimitive.content)
        assertEquals("alli_purchase_thanks", sd.getValue("id").jsonPrimitive.content)
        val restored = WebSession(engine, SaveCodec.decode(session.save()), season + 4)
        assertTrue(parse(restored.snapshot(season + 4)).keys().isEmpty())
        assertEquals(47, AlliSceneDelivery.keys.size)
    }

    @Test fun guidedFirstSwipeBurstsOnTheSameStarterRowAcrossSeeds() {
        for (seed in 0L..63L) {
            val session = WebSession(engine, engine.newGame(now, seed), now)
            val hint = parse(session.hint(now)).getValue("id").jsonPrimitive.content.toLong()
            assertEquals(4L, hint)
            val result = parse(session.swipe(hint, now))
            val facts = result.getValue("telemetryEvent").jsonObject
            assertTrue(result.getValue("ok").jsonPrimitive.boolean, "seed $seed")
            assertTrue(facts.getValue("firstSwipe").jsonPrimitive.boolean, "seed $seed")
            assertTrue(facts.getValue("physical").jsonPrimitive.int > 0, "seed $seed")
            assertTrue(result.getValue("earned").jsonPrimitive.content.toBigInteger().signum() > 0, "seed $seed")
            assertTrue(result.getValue("beats").jsonArray.any {
                it.jsonObject.getValue("t").jsonPrimitive.content == "burst"
            }, "seed $seed")
        }
    }

    @Test fun revisedSceneArtAndGuideHandoffKeepTheSameKeys() {
        val stickers = mapOf(
            "alli_unlock_reset" to "g05", "alli_unlock_cloud" to "g06",
            "alli_unlock_book" to "g09", "alli_unlock_deck" to "g07",
            "alli_purchase_thanks" to "d12",
        )
        for ((key, art) in stickers) {
            val signal = kotlinx.serialization.json.buildJsonObject { AlliSceneDelivery.putIn(this, key) }
            assertEquals("sd", signal.getValue("tier").jsonPrimitive.content)
            assertEquals(art, signal.getValue("art").jsonPrimitive.content)
        }
        val handoff = kotlinx.serialization.json.buildJsonObject {
            AlliSceneDelivery.putIn(this, "alli_tutorial_done")
        }
        assertEquals("merged", handoff.getValue("tier").jsonPrimitive.content)
        assertEquals("ftue:handoff", handoff.getValue("mergeInto").jsonPrimitive.content)
    }

    @Test fun openingOfferCountsUnclaimedCheckpointsAcrossSaveAndBothClaimPaths() {
        val session = WebSession(engine, now = now)
        repeat(9) { session.swipe(session.state.rows.first().id, now + it * 1_000) }
        val opened = now + 151_000
        val restored = WebSession(engine, SaveCodec.decode(session.save()), opened)
        val offers = parse(restored.snapshot(opened)).getValue("claimables").jsonArray.map { it.jsonObject }
        val opening = offers.single { it.getValue("kind").jsonPrimitive.content == "opening" }
        assertEquals(3, opening.getValue("offerN").jsonPrimitive.int)
        assertNull(opening["remaining"])
        assertTrue(offers.filter { it !== opening }.none { "offerN" in it })
        val direct = parse(restored.claimOpening(opened)).getValue("telemetryEvent").jsonObject
        assertEquals(3, direct.getValue("pieces").jsonPrimitive.int)
        assertTrue(parse(restored.snapshot(opened)).getValue("claimables").jsonArray.none { "offerN" in it.jsonObject })
        val bulk = parse(session.claimAll(opened)).getValue("claimed").jsonArray.map { it.jsonObject }
            .single { it.getValue("kind").jsonPrimitive.content == "opening" }
        assertEquals(3, bulk.getValue("offerN").jsonPrimitive.int)
    }

    @Test fun milestonesHandleALeapAndDoNotReplayFromAnOldSave() {
        val history = AlliSceneHistory()
        val state = engine.newGame(now, 8).copy(level = 79, wallet = BigInteger.valueOf(100_000))
            .withAccount { it.copy(alliSceneHistory = history) }
        val session = WebSession(engine, state, now)
        val levelKeys = listOf("alli_milestone_25", "alli_milestone_50", "alli_milestone_75")
        val result = parse(session.upgrade("memo", now + 1))
        assertEquals(levelKeys, result.keys().filter { it.startsWith("alli_milestone") })
        val restored = WebSession(engine, SaveCodec.decode(session.save()), now + 2)
        assertTrue(parse(restored.upgrade("memo", now + 3)).keys().none { it in levelKeys })
        val oldSave = state.withAccount { it.copy(alliSceneHistory = null, stats = mapOf(Stat.Swipes.name to 100L)) }
        val old = WebSession(engine, SaveCodec.decode(SaveCodec.encode(oldSave)), now)
        assertTrue(parse(old.upgrade("memo", now + 1)).keys().none { it in levelKeys })
    }

    @Test fun calendarSignalsAndConfirmedPurchaseSurviveSaveRestore() {
        val event = LiveEventWindow(LiveEvent.ChainWeek, now, now + DAY_MS)
        val tuned = Engine(engine.rules, LiveTuning(event = event))
        val session = WebSession(tuned, now = now)
        val granted = parse(session.buyData("data_100", "receipt", now))
        assertTrue(granted.getValue("ok").jsonPrimitive.boolean)
        assertTrue(granted.keys().none { it == "alli_purchase_thanks" })
        val waiting = WebSession(tuned, SaveCodec.decode(session.save()), now)
        val first = parse(waiting.snapshot(now))
        assertEquals(listOf("alli_season_start", "alli_event_start", "alli_purchase_thanks"), first.keys())
        val restore = WebSession(tuned, SaveCodec.decode(waiting.save()), now)
        assertTrue(parse(restore.snapshot(now)).keys().isEmpty())
        assertFalse(parse(restore.buyData("data_100", "receipt", now)).getValue("ok").jsonPrimitive.boolean)
        val later = now + 2 * DAY_MS
        val next = Engine(engine.rules, LiveTuning(event = LiveEventWindow(LiveEvent.ChainWeek, later, later + DAY_MS)))
        val returned = WebSession(next, SaveCodec.decode(restore.save()), later)
        assertEquals(listOf("alli_event_start"), parse(returned.snapshot(later)).keys())
    }

    @Test fun challengeCannotSpendMainSceneSignalsOrEmitProgressTelemetry() {
        val seasonBefore = java.time.LocalDate.of(2026, 12, 6).toEpochDay() * DAY_MS
        val session = WebSession(engine, now = seasonBefore)
        session.challengeStartV2(seasonBefore)
        val changed = parse(session.swipe(session.state.rows.first().id, seasonBefore + 1_000))
        assertNull(changed["levelUp"])
        assertNull(changed["telemetryEvent"])
        assertTrue(changed.keys().isEmpty())
        assertEquals("challenge", changed.getValue("state").jsonObject.getValue("telemetry").jsonObject.getValue("mode").jsonPrimitive.content)
        session.challengeEnd(seasonBefore + 60_000)
        assertTrue("alli_season_start" in parse(session.snapshot(seasonBefore + DAY_MS)).keys())
    }

    @Test fun theFirstPaidResetAndSyncSendSeparateOpeningAndCompletionSignals() {
        val fresh = engine.newGame(now, 7).withAccount { it.copy(alliSceneHistory = AlliSceneHistory()) }
        val ready = fresh.copy(level = 19, runEarned = engine.rules.levelP(19), wallet = engine.rules.levelP(19))
        val session = WebSession(engine, ready, now)
        assertTrue("alli_unlock_reset" in parse(session.upgrade("memo", now)).keys())
        val reset = parse(session.reset(now + 1))
        assertTrue("alli_first_reset" in reset.keys())
        assertFalse("alli_unlock_reset" in reset.keys())
        val restored = SaveCodec.decode(session.save())
        val syncReady = restored.copy(level = 59, backup = restored.backup.copy(resets = 3, lifetime = 50),
            prestigeRhythm = PrestigeRhythm(paidResets = 3, cycleStartedAt = now - 22 * DAY_MS,
                previousRun = PrestigeRun(58, BigInteger.TEN), latestRun = PrestigeRun(59, BigInteger.TEN)))
        val waiting = WebSession(engine, syncReady, now)
        assertTrue("alli_unlock_cloud" in parse(waiting.snapshot(now)).keys())
        val sync = parse(waiting.sync(now + 1))
        assertTrue("alli_first_sync" in sync.keys())
        assertFalse("alli_unlock_cloud" in sync.keys())
        assertFalse(sync.getValue("prestigeReceipt").jsonObject.containsKey("intervalMs"))
        assertFalse("alli_first_sync" in parse(WebSession(engine, SaveCodec.decode(waiting.save()), now).snapshot(now)).keys())
    }

    @Test fun aCrashThatIsClearedInTheSameResponseStillGetsOnlyOneScene() {
        val state = engine.newGame(now, 4)
        val crash = Row(state.nextId, RowKind.Alert, "memo", alert = Alert.Crash)
        val session = WebSession(engine, state.copy(rows = listOf(crash) + state.rows.dropLast(1), nextId = crash.id + 1), now)
        val result = parse(session.swipe(crash.id, now + 1))
        val scene = result.getValue("alliScenes").jsonArray.map { it.jsonObject }
            .single { it.getValue("key").jsonPrimitive.content == "alli_first_down" }
        assertEquals("memo", scene.getValue("detail").jsonPrimitive.content)
        val restored = WebSession(engine, SaveCodec.decode(session.save()), now + 2)
        assertFalse("alli_first_down" in parse(restored.swipe(restored.state.rows.first().id, now + 3)).keys())
    }

    @Test fun repeatSyncGraceOnlyAcceptsOneNearBoundaryAtTheMinimumResetCount() {
        fun atBoundary(resets: Int, syncs: Int, levelDelta: Int, paid: Long, elapsedDays: Long): GameState {
            val fresh = engine.newGame(now, 7)
            return fresh.copy(level = 65, backup = fresh.backup.copy(resets = resets, cloud = fresh.backup.cloud.copy(syncs = syncs)),
                prestigeRhythm = PrestigeRhythm(previousRun = PrestigeRun(60, BigInteger.valueOf(100)),
                    latestRun = PrestigeRun(60 + levelDelta, BigInteger.valueOf(paid)), cycleStartedAt = now - elapsedDays * DAY_MS))
        }
        val fileEdge = atBoundary(3, 1, 1, 176, 7)
        assertTrue(engine.canSync(fileEdge, now))
        assertTrue(engine.canSync(atBoundary(3, 1, 4, 100, 7), now))
        assertFalse(engine.canSync(atBoundary(3, 1, 4, 176, 7), now))
        assertFalse(engine.canSync(atBoundary(3, 1, 1, 181, 7), now))
        assertFalse(engine.canSync(atBoundary(4, 1, 1, 176, 7), now))
        assertFalse(engine.canSync(atBoundary(3, 0, 1, 176, 30), now))
        assertFalse(engine.canSync(atBoundary(3, 1, 1, 176, 2), now))
        val control = Engine(engine.rules.copy(v3RepeatSyncBoundaryGrace = false))
        assertFalse(control.canSync(fileEdge, now))
        val session = WebSession(engine, fileEdge, now)
        val status = assertNotNull(parse(session.snapshot(now))["telemetry"]).jsonObject.getValue("syncGate").jsonObject
        assertTrue(status.getValue("canSync").jsonPrimitive.boolean)
        assertTrue(status.getValue("blocked").jsonArray.isEmpty())
    }
}
