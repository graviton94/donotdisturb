package com.graviton94.notificationcleaner.core

import java.time.LocalDate
import java.util.TimeZone
import kotlin.test.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.*

class TrustedClockTest {
    private val hour = 3_600_000L
    private val noon = LocalDate.of(2026, 12, 23).toEpochDay() * DAY_MS + 12 * hour   // a Wednesday
    private val engine = Engine(RuleSet.growthV1())
    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private fun ok(raw: String) = json(raw).getValue("ok").jsonPrimitive.boolean

    /** A phone and its game. Real time passes by itself; the player can only change the date ([skew]) and restart. */
    private inner class Phone(var skew: Long = 0, var real: Long = noon) {
        private var boot = 3
        private var started = real - 5 * hour
        private fun read() = PhoneTime(real + skew, real - started, boot)
        var clock = TrustedClock.start(read())
        var session = WebSession(engine, null, clock.now)
        var left = clock.now
        val account get() = session.state.account
        fun now(): Long { clock = clock.at(read()); return clock.now }
        fun pass(ms: Long) { real += ms }
        fun restart(off: Long = 0) { real += off; boot++; started = real }
        fun online() {
            val (confirmed, step) = clock.confirm(real, read())
            clock = confirmed
            step?.let { session.retime(it); if (it.whole) left += it.to - it.from }
        }
        fun attend() = ok(session.attend(now()))
        fun leave() { left = now() }
        fun back(): Long { val away = clock.at(read()).awaySince(left); session.offline(away, now()); return away }
        fun load(s: GameState) { session = WebSession(engine, s, now()) }
        fun bm(key: String) = json(session.bm(now())).getValue(key).jsonPrimitive.content
    }

    @Test fun changingTheDateChangesNothing() {
        val p = Phone(); p.online()
        assertTrue(p.attend())
        p.session.state.let { s -> p.load(s.copy(energy = 3, nextChargeAt = p.now() + 60_000)) }
        for (days in listOf(1, 30, 400, -1, -30, 0)) {   // forwards, back, and forwards then back
            p.skew = days * DAY_MS
            assertEquals(p.real, p.now())
            assertFalse(p.attend(), "$days days")
            assertEquals(3, json(p.session.snapshot(p.now())).getValue("energy").jsonPrimitive.int)
            assertEquals(2, json(p.session.meta(p.now())).getValue("l1Keys").jsonPrimitive.int)
        }
        p.pass(DAY_MS)
        assertTrue(p.attend()); assertFalse(p.attend())
    }

    @Test fun aRestartWithALaterDateBorrowsOneDayAndPaysItBack() {
        val p = Phone(); p.online()
        assertTrue(p.attend())
        p.skew += 30 * DAY_MS; p.restart()
        assertEquals(p.real + TrustedClock.UNPROVEN_MS, p.now())
        assertEquals(ClockTrust.Carried, p.clock.trust)
        assertTrue(p.attend(), "tomorrow's check-in, a day early")
        p.skew += 30 * DAY_MS; p.restart()
        assertEquals(p.real + TrustedClock.UNPROVEN_MS, p.now(), "no second day")
        assertFalse(p.attend())
        p.online()
        assertEquals(p.real, p.now())
        assertFalse(p.attend(), "today was paid before")
        p.skew += 30 * DAY_MS; p.restart()
        assertEquals(p.real, p.now(), "nothing more on the date's word until the borrowed day is over")
        p.pass(DAY_MS); p.online()
        assertFalse(p.attend(), "the borrowed day is not paid twice")
        assertEquals(TrustedClock.UNPROVEN_MS, p.clock.unproven)
        p.pass(DAY_MS); p.online()
        assertTrue(p.attend())
        assertEquals(3, p.account.streak)
    }

    /** The trick repeated for two weeks, with every daily reward taken each time: one day ahead, never one day more. */
    @Test fun repeatingTheTrickNeverPaysMoreThanOneDayAhead() {
        val p = Phone(); p.online()
        var paid = 0; var keys = 0
        fun play() {
            if (p.attend()) paid++
            while (ok(p.session.challengeStartV2(p.now()))) { keys++; p.pass(61_000); p.session.challengeEnd(p.now()) }
        }
        val days = 14
        repeat(days) {
            p.online(); play()
            p.skew += 3 * DAY_MS; p.restart(); play()
            p.online(); play()
            p.skew = 0; p.pass(DAY_MS - p.real % DAY_MS + 12 * hour)
        }
        assertTrue(paid <= days + 1, "$paid check-ins in $days days")
        assertTrue(keys <= 2 * (days + 1), "$keys keys in $days days")
    }

    @Test fun aNightSwitchedOffIsPaidLikeAnyOther() {
        val p = Phone(); p.online(); p.leave()
        p.restart(off = 8 * hour); p.pass(60_000)
        assertEquals(p.real, p.now())
        assertEquals(8 * hour + 60_000, p.back())
        // three days off without a network: one day now, the rest when a server confirms it
        p.leave(); p.restart(off = 3 * DAY_MS)
        assertEquals(TrustedClock.UNPROVEN_MS - 8 * hour, p.back())
        p.online()
        assertEquals(p.real, p.now())
        assertTrue(p.attend())
    }

    @Test fun aDateSetBackBeforeARestartOnlyLosesTheTimeSwitchedOff() {
        val p = Phone(); p.online(); p.leave()
        p.skew = -10 * DAY_MS; p.restart(off = 2 * hour); p.pass(hour)
        assertEquals(p.real - 2 * hour, p.now())
        assertEquals(hour, p.back())
        p.online()
        assertEquals(p.real, p.now())
    }

    @Test fun daysInAirplaneModeAreRealDays() {
        val p = Phone(); p.online()
        repeat(9) {
            assertTrue(p.attend()); p.leave()
            p.pass(DAY_MS)
            assertEquals(DAY_MS, p.back())
        }
        assertEquals(ClockTrust.Server, p.clock.trust)
        assertEquals(p.real, p.now())
        assertEquals(9, p.account.streak)
    }

    @Test fun travelAcrossTimeZonesChangesNothing() {
        val home = TimeZone.getDefault()
        try {
            val p = Phone(); p.online()
            assertTrue(p.attend())
            for (zone in listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "Asia/Seoul")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                p.pass(3 * hour)
                assertEquals(p.real, p.now())
                assertFalse(p.attend(), zone)
            }
            p.pass(DAY_MS)
            assertTrue(p.attend())
        } finally { TimeZone.setDefault(home) }
    }

    @Test fun aWrongDateFromTheStartIsPutRightWithoutLosingAnything() {
        for (wrong in listOf(400 * DAY_MS + 5 * hour, -2_000 * DAY_MS - 7 * hour, 11 * hour, -11 * hour)) {
            val p = Phone(skew = wrong)
            assertTrue(p.attend())
            p.load(p.session.state.copy(energy = 4, nextChargeAt = p.now() + 40_000).withAccount {
                it.copy(boostUntil = p.now() + 10 * 60_000, tickets = mapOf(CreditItem.Boost to 1)) })
            p.pass(10_000); p.leave()
            val starter = p.bm("starterLeftMs").toLong()
            p.online()
            assertEquals(p.real, p.now())
            assertEquals(ClockTrust.Server, p.clock.trust)
            assertEquals(p.now(), p.left)
            assertFalse(p.attend(), "today stays claimed")
            assertEquals(starter, p.bm("starterLeftMs").toLong())
            assertEquals(30_000, p.session.state.nextChargeAt - p.now())
            assertEquals(10 * 60_000 - 10_000, p.account.boostUntil - p.now())
            assertEquals(dayOf(p.real), p.account.installDay)
            p.pass(DAY_MS)
            assertTrue(p.attend(), "and tomorrow is a new day")
            assertEquals(2, p.account.streak)
        }
    }

    @Test fun theContestWeekComesFromTheTrustedClock() {
        val p = Phone(); p.online()
        val week = Contest.week(p.now())
        p.skew = 7 * DAY_MS
        assertEquals(week, Contest.week(p.now()))
        p.skew += 7 * DAY_MS; p.restart()
        assertEquals(week, Contest.week(p.now()), "one borrowed day from a Wednesday stays inside the week")
        // the date was a week off from the start, and the server's answer arrives in the middle of a run
        val q = Phone(skew = -7 * DAY_MS)
        assertTrue(ok(q.session.contestStart(q.now())))
        fun left() = json(q.session.snapshot(q.now())).getValue("contest").jsonObject.getValue("remainingMs").jsonPrimitive.long
        q.pass(20_000)
        val before = left()
        q.online()
        assertEquals(before, left(), "the run keeps its seconds")
        q.pass(1_000)
        assertEquals(before - 1_000, left())
        val end = json(q.session.contestEnd(q.now()))
        assertEquals(week - 1, end.getValue("week").jsonPrimitive.long, "the host drops it: the server's run was for this week")
        assertEquals(week, json(q.session.meta(q.now())).getValue("contest").jsonObject.getValue("week").jsonPrimitive.long)
    }

    @Test fun twoPhonesShareOneCalendar() {
        val a = Phone(); a.online()
        val b = Phone(); b.online()
        assertTrue(a.attend())
        b.load(SaveCodec.decode(a.session.save()))
        assertFalse(b.attend())
        // the second phone borrows tomorrow and starts a boost there
        b.skew = 2 * DAY_MS; b.restart()
        assertTrue(b.attend())
        b.load(b.session.state.withAccount { it.copy(boostUntil = b.now() + 15 * 60_000) })
        b.online()   // a save goes to the cloud only from a confirmed clock (GameBridge.backup)
        a.load(SaveCodec.decode(b.session.save()))
        assertEquals(15 * 60_000, a.account.boostUntil - a.now())
        assertFalse(a.attend())
        a.pass(DAY_MS)
        assertFalse(a.attend(), "taken on the other phone")
        a.pass(DAY_MS)
        assertTrue(a.attend())
    }

    @Test fun theSameHoursAreNeverPaidTwice() {
        val p = Phone(); p.online(); p.leave()
        p.skew = DAY_MS; p.restart()
        assertEquals(TrustedClock.UNPROVEN_MS, p.back())
        p.online(); p.leave()
        p.pass(20 * hour)
        assertEquals(0, p.back())
        p.leave(); p.pass(10 * hour)
        assertEquals(6 * hour, p.back(), "only what lies past the borrowed day")
    }

    @Test fun aCorrectionLeavesFinishedTimersFinished() {
        val from = noon + DAY_MS
        val s = engine.newGame(noon, 1).copy(feverUntil = from - 1, dndUntil = from + 5_000, nextChargeAt = 0, energy = 30)
            .withAccount { it.copy(boostUntil = from - hour, overclockUntil = from + hour, passUntil = from + 20 * DAY_MS, attendDay = dayOf(from) + 40) }
        val back = s.follow(ClockStep(from, noon, whole = false))
        assertTrue(back.feverUntil <= noon && back.account.boostUntil <= noon)
        assertEquals(noon + 5_000, back.dndUntil)
        assertEquals(noon + hour, back.account.overclockUntil)
        assertEquals(0, back.nextChargeAt)
        assertEquals(s.account.passUntil, back.account.passUntil, "a pass ends on Play's date")
        assertEquals(dayOf(noon) + 1, back.account.attendDay, "a day far ahead is damage, not a claim")
        assertSame(s, s.follow(ClockStep(noon, noon + DAY_MS, whole = false)), "forwards, the time simply passed")
    }

    @Test fun theClockSurvivesItsOwnFile() {
        val p = Phone(skew = 5 * DAY_MS); p.online(); p.restart(off = hour); p.now()
        assertEquals(p.clock, TrustedClock.decode(p.clock.encode()))
        for (broken in listOf("", "1,2,3", "a,b,c,d,e,f,g", p.clock.encode().replace("Carried", "Nobody"))) assertNull(TrustedClock.decode(broken))
        assertEquals(TrustedClock.UNPROVEN_MS, TrustedClock.decode("1,1,1,1,Phone,${Long.MAX_VALUE},0")!!.unproven)
        // a save restored without its clock keeps its dates: they came from a clock that was right
        assertEquals(ClockTrust.Carried, TrustedClock.start(PhoneTime(1, 1, 1), known = true).trust)
    }

    /** Fails when the save gains a date that [follow] does not move: add it there, or here if it is not a date. */
    @OptIn(ExperimentalSerializationApi::class)
    @Test fun everyDateInTheSaveMoves() {
        val notDates = setOf("prestigeRhythm.windowAtMs", "backup.cloud.account.profile.giftDay")   // giftDay is the server's own day
        val dates = mutableListOf<Pair<String, Boolean>>()
        fun walk(d: SerialDescriptor, path: String) {
            for (i in 0 until d.elementsCount) {
                val name = path + d.getElementName(i); val e = d.getElementDescriptor(i)
                if (e.kind == StructureKind.CLASS) walk(e, "$name.")
                else if (Regex("(At|AtMs|Until|Day|End)$").containsMatchIn(name) && name !in notDates &&
                    (e.kind == PrimitiveKind.LONG || e.kind == StructureKind.MAP)) dates += name to (e.kind == StructureKind.MAP)
            }
        }
        walk(GameState.serializer().descriptor, "")
        assertTrue(dates.size >= 34, "$dates")
        val job = RecoveryJobProgress(RecoveryJobKind.entries.first(), 0, "alarm")
        val base = json(SaveCodec.encode(engine.newGame(noon, 1).copy(recoveryJob = job, energy = 1)
            .withAccount { it.copy(settledReturn = SettledReturn(noon - 1, noon, java.math.BigInteger.ONE)) }))
        val from = noon + 100 * DAY_MS; val to = noon
        fun set(o: JsonObject, path: List<String>, v: JsonElement): JsonObject =
            JsonObject(o + (path[0] to if (path.size == 1) v else set(o[path[0]] as? JsonObject ?: JsonObject(emptyMap()), path.drop(1), v)))
        fun get(o: JsonObject, path: List<String>): JsonElement? = if (path.size == 1) o[path[0]] else (o[path[0]] as? JsonObject)?.let { get(it, path.drop(1)) }
        for ((name, map) in dates) {
            val isDay = name.endsWith("Day"); val was = if (isDay) dayOf(from) else from + if (name.endsWith("Until") || name.endsWith("End")) 5_000 else -5_000
            val path = listOf("state") + name.split(".")
            val state = SaveCodec.decode(set(base, path, if (map) buildJsonObject { put("momo", was) } else JsonPrimitive(was)).toString())
            val after = get(json(SaveCodec.encode(state.follow(ClockStep(from, to, whole = true)))), path)
            val value = (if (map) (after as JsonObject).getValue("momo") else after)?.jsonPrimitive?.long
            assertEquals(if (name == "lastActiveSwipeAt") null else was - if (isDay) 100 else 100 * DAY_MS, value, name)
        }
    }
}
