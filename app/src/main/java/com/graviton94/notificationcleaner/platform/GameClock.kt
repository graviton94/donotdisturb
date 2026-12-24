package com.graviton94.notificationcleaner.platform

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.graviton94.notificationcleaner.LocalGameSave
import com.graviton94.notificationcleaner.core.ClockStep
import com.graviton94.notificationcleaner.core.ClockTrust
import com.graviton94.notificationcleaner.core.PhoneTime
import com.graviton94.notificationcleaner.core.TrustedClock
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The phone side of [TrustedClock]: everything in the app that needs a date reads [now], never System.currentTimeMillis().
 * One per process, because the reminder alarm runs without the game. Its file stays out of phone backups
 * (res/xml/backup_rules.xml): another phone's clock says nothing here.
 */
internal class GameClock private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences(FILE, 0)
    private val boot = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
    private var clock = prefs.getString("clock", null)?.let(TrustedClock::decode)
        ?: TrustedClock.start(phone(), known = LocalGameSave.file(context).exists())
    private var writtenAt = 0L
    private var askedAt = 0L
    private var asking = false

    val confirmed: Boolean @Synchronized get() = clock.trust == ClockTrust.Server

    @Synchronized
    fun now(): Long {
        clock = clock.at(phone())
        // what is written here is where the next restart counts from
        if (writtenAt == 0L || clock.elapsed - writtenAt >= WRITE_EVERY_MS) write()
        return clock.now
    }

    /** Time away that may still be paid at [at], from the moment the player left. */
    @Synchronized
    fun away(left: Long, at: Long): Long = clock.copy(now = at).awaySince(left)

    /** A server said it was [server] at [elapsed]. The caller moves the save by the step, if there is one. */
    @Synchronized
    fun confirm(server: Long, elapsed: Long): ClockStep? {
        val phone = phone()
        val (next, step) = clock.confirm(server + (phone.elapsed - elapsed), phone)
        clock = next
        write()
        return step
    }

    /** The save in use came from another phone, with dates of a confirmed clock: a first correction must not move them. */
    @Synchronized
    fun savedElsewhere() {
        if (clock.trust == ClockTrust.Phone) { clock = clock.copy(trust = ClockTrust.Carried); write() }
    }

    /**
     * Gets the time from outside the phone, off the main thread: the Date header of one empty HTTPS answer. A phone date far
     * off fails the certificate check, so Android 13+ falls back to the network time the system keeps; that one is easier to
     * fake (insecure protocol), hence second. Nothing about the player is sent.
     */
    fun ask(onTime: (server: Long, elapsed: Long) -> Unit) {
        synchronized(this) {
            val fresh = confirmed && askedAt > 0 && SystemClock.elapsedRealtime() - askedAt < ASK_EVERY_MS
            if (asking || fresh) return
            asking = true
        }
        Thread {
            val answer = runCatching(::dateHeader).getOrNull() ?: networkClock()
            synchronized(this) { asking = false; if (answer != null) askedAt = answer.second }
            if (answer != null) onTime(answer.first, answer.second)
        }.start()
    }

    private fun networkClock(): Pair<Long, Long>? = if (Build.VERSION.SDK_INT < 33) null else
        runCatching { SystemClock.currentNetworkTimeClock().millis() to SystemClock.elapsedRealtime() }.getOrNull()

    private fun dateHeader(): Pair<Long, Long>? {
        val request = URL(TIME_URL).openConnection() as HttpsURLConnection
        return try {
            request.requestMethod = "HEAD"
            request.useCaches = false
            request.connectTimeout = 5_000
            request.readTimeout = 5_000
            val sent = SystemClock.elapsedRealtime()
            request.responseCode
            val got = SystemClock.elapsedRealtime()
            // the header is cut to the second; the answer was written somewhere between sending and receiving
            request.date.takeIf { it > 0 && got - sent < TrustedClock.SLACK_MS }?.let { it + 500 + (got - sent) / 2 to got }
        } finally { request.disconnect() }
    }

    private fun phone() = PhoneTime(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot)

    private fun write() {
        writtenAt = clock.elapsed
        prefs.edit().putString("clock", clock.encode()).apply()
    }

    companion object {
        const val FILE = "trusted-clock"
        /** Firestore's front door, a host the app talks to anyway. Any answer carries the date; no project is asked for. */
        private const val TIME_URL = "https://firestore.googleapis.com/"
        private const val WRITE_EVERY_MS = 60_000L
        private const val ASK_EVERY_MS = 12 * 3_600_000L
        @Volatile private var one: GameClock? = null

        fun of(context: Context): GameClock = one ?: synchronized(this) { one ?: GameClock(context.applicationContext).also { one = it } }
    }
}
