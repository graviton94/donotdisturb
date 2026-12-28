package com.graviton94.notificationcleaner.core

import kotlinx.serialization.json.*
import kotlin.test.*

class FirstResetTest {
    private val now = 100 * DAY_MS
    private val live = RuleSet.growthV1()
    private fun engine(at: Int) = Engine(live.copy(setPlay = live.setPlay!!.copy(firstResetLevel = at)))
    private val e = engine(22)
    private fun at(level: Int) = e.newGame(now, 1).copy(level = level, runEarned = live.levelP(level))
    private fun checkGate(s: GameState, level: Int) {
        val w = WebSession(e, s, now)
        val open = s.level >= level
        assertEquals(level, Json.parseToJsonElement(w.snapshot(now)).jsonObject.getValue("resetLevel").jsonPrimitive.int)
        assertEquals(open, Json.parseToJsonElement(w.panel(now)).jsonObject.getValue("canReset").jsonPrimitive.boolean)
        assertEquals(open, e.factoryReset(s, now) != null)
    }
    @Test fun newAccount() { checkGate(at(21),22); checkGate(at(22),22) }
    @Test fun liveGate() { assertEquals(22, Engine(live).resetLevelFor(at(19))) }
    @Test fun eligibilityCannotChangeSetEffects() { assertEquals(StarEvolution.setsFor(live), StarEvolution.setsFor(engine(19).rules)); assertEquals("guardNeed", StarEvolution.set(live,"firewall").unit) }
    @Test fun returning() {
        val s = at(19)
        checkGate(s.copy(backup = s.backup.copy(resets = 1)),19)
        checkGate(s.copy(backup = s.backup.copy(cloud = s.backup.cloud.copy(syncs = 1))),19)
    }
    @Test fun formula() {
        val old = engine(19)
        for (l in listOf(19,21,22,60,124)) assertEquals(old.backupFilesExact(at(l)), e.backupFilesExact(at(l)))
        assertEquals(19, live.resetLevel)
    }
    @Test fun unlockOnce() {
        val hits = (19..23).filter { l ->
            ProgressPresentation.levelUp(e, at(l-1), at(l), now, "swipe")!!["unlocks"]!!.jsonArray.any {
                it.jsonObject["id"]?.jsonPrimitive?.content == "reset"
            }
        }
        assertEquals(listOf(22), hits)
    }
    @Test fun oldAndNewSaves() {
        val s = at(19)
        checkGate(SaveCodec.decode(SaveCodec.encode(s.copy(backup = s.backup.copy(resets = 1)))),19)
        checkGate(SaveCodec.decode(SaveCodec.encode(at(21), checked = true)),22)
    }
    @Test fun originalGate() {
        val old = engine(19)
        val plain = Engine(live.copy(setPlay = live.setPlay!!.copy(firstResetLevel = null)))
        for (l in 18..23) assertEquals(plain.factoryReset(at(l), now), old.factoryReset(at(l), now))
    }
}
