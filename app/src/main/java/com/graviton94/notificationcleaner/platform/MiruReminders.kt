package com.graviton94.notificationcleaner.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import com.graviton94.notificationcleaner.BuildConfig
import com.graviton94.notificationcleaner.LocalGameSave
import com.graviton94.notificationcleaner.MainActivity
import com.graviton94.notificationcleaner.R
import com.graviton94.notificationcleaner.core.MiruReminderKind
import com.graviton94.notificationcleaner.core.MiruReminderPolicy
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone

internal class MiruReminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("miru-reminders", Context.MODE_PRIVATE)
    private val clock = GameClock.of(context)
    private val alarms = requireNotNull(context.getSystemService(AlarmManager::class.java))
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val alarm: PendingIntent
        get() = PendingIntent.getBroadcast(context, 0, Intent(context, MiruReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun permissionGranted(): Boolean = notifications.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun options() = JSONObject().apply {
        val allowed = permissionGranted()
        put("permitted", allowed)
        for (kind in MiruReminderKind.entries) put(kind.id, prefs.getBoolean(kind.id, false) && allowed)
    }

    fun setEnabled(kind: MiruReminderKind, enabled: Boolean) = synchronized(deliveryLock) {
        prefs.edit().putBoolean(kind.id, enabled).apply()
        if (!enabled) {
            notifications.cancel(notificationId(kind))
            if (enabledKinds().isEmpty()) alarms.cancel(alarm)
        }
    }

    fun language(code: String) {
        if (code == "ko" || code == "en") prefs.edit().putString("language", code).apply()
    }

    fun foreground() = synchronized(deliveryLock) {
        val hadDeparture = prefs.contains("departure")
        prefs.edit().remove("departure").remove("fullAt").remove("contestAt").remove("sent").apply()
        alarms.cancel(alarm)
        MiruReminderKind.entries.forEach { notifications.cancel(notificationId(it)) }
        if (hadDeparture) diagnostic("cancelled", "foreground")
    }

    fun clearSave() = synchronized(deliveryLock) {
        foreground()
        // This opt-in belongs to the previous local game.
        val edit = prefs.edit()
        MiruReminderKind.entries.forEach { edit.remove(it.id) }
        edit.remove("contestWeek")
        edit.apply()
    }

    /** A contest run reached the server: this player has a place to defend until the week closes. */
    fun contestPlayed(at: Long) = prefs.edit().putLong("contestWeek", MiruReminderPolicy.contestEnd(at)).apply()

    fun background(at: Long, fullAt: Long?) = synchronized(deliveryLock) {
        val enabled = enabledKinds()
        if (!permissionGranted() || enabled.isEmpty()) return
        val contestAt = if (MiruReminderKind.Contest in enabled && prefs.getLong("contestWeek", 0) == MiruReminderPolicy.contestEnd(at))
            MiruReminderPolicy.contestCallAt(at, TimeZone.getDefault().getOffset(at).toLong()) else null
        val first = buildList {
            if (contestAt != null) add(contestAt)
            if (MiruReminderKind.Energy in enabled && fullAt != null) add(fullAt)
            if (MiruReminderKind.Gift in enabled) add((Math.floorDiv(at, DAY) + 1) * DAY)
            if (MiruReminderKind.Return in enabled) add(at + 2 * DAY)
        }.minOrNull() ?: return
        prefs.edit().putLong("departure", at).putLong("fullAt", fullAt ?: 0).putLong("contestAt", contestAt ?: 0).remove("sent").apply()
        // The bridge queues its immutable save before this lifecycle point.
        schedule(maxOf(first, clock.now() + 5_000))
    }

    private fun enabledKinds() = MiruReminderKind.entries.filter { prefs.getBoolean(it.id, false) }.toSet()

    private fun schedule(at: Long) {
        // Doze may delay the reminder. Exact alarm permission is unnecessary for this copy.
        // Counted from the restart like the game's clock, so a changed phone date neither fires nor holds it back.
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + (at - clock.now()), alarm)
        diagnostic("scheduled")
    }

    fun evaluate() {
        val leftAt = prefs.getLong("departure", 0)
        if (leftAt <= 0) return
        val state = LocalGameSave.read(AtomicFile(LocalGameSave.file(context)))
        if (state == null) {
            diagnostic("suppressed", "unreadable_save")
            return
        }
        synchronized(deliveryLock) {
            // An alarm may enter on another thread or race an activity returning to the foreground.
            // Choose the candidate using the latest rate limit, departure and opt-ins while holding the lock.
            if (prefs.getLong("departure", 0) != leftAt) return
            if (!permissionGranted()) {
                diagnostic("suppressed", "permission")
                return
            }
            val now = clock.now()
            val sent = prefs.getStringSet("sent", emptySet()).orEmpty()
            val departure = MiruReminderPolicy.Departure(
                leftAt, prefs.getLong("fullAt", 0).takeIf { it > 0 }, enabledKinds(),
                minOf(prefs.getLong("lastSent", 0), now),
                MiruReminderKind.entries.filter { it.id in sent }.toSet(),
                prefs.getLong("contestAt", 0).takeIf { it > 0 },
            )
            val plan = MiruReminderPolicy.plan(state, departure, now)
            val due = plan.due?.kind
            if (due == null) {
                plan.nextAt?.let { schedule(it) }
                return
            }
            val posted = post(due)
            prefs.edit().putStringSet("sent", sent + due.id).apply {
                if (posted) putLong("lastSent", now)
            }.apply()
            if (posted) log(context, "posted", due)
            else diagnostic("suppressed", "channel_or_post", due)
            plan.nextAt?.let { schedule(maxOf(it, now + if (posted) 3 * 3_600_000L else 5_000L)) }
        }
    }

    private fun diagnostic(stage: String, result: String? = null, kind: MiruReminderKind? = null) {
        if (BuildConfig.DEBUG) Log.d("MiruReminder", "stage=$stage kind=${kind?.id ?: "-"} result=${result ?: "-"}")
    }

    @SuppressLint("MissingPermission")
    private fun post(kind: MiruReminderKind): Boolean {
        val lang = prefs.getString("language", null)
        val localized = if (lang == null) context else context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
        )
        val (title, body) = when (kind) {
            MiruReminderKind.Energy -> R.string.push_energy_full_title to R.string.push_energy_full_body
            MiruReminderKind.Gift -> R.string.push_gift_ready_title to R.string.push_gift_ready_body
            MiruReminderKind.Return -> R.string.push_return_reminder_title to R.string.push_return_reminder_body
            MiruReminderKind.Contest -> R.string.push_contest_last_title to R.string.push_contest_last_body
        }
        val channel = "miru_" + kind.id
        val channelName = when (kind) {
            MiruReminderKind.Energy -> R.string.miru_channel_energy
            MiruReminderKind.Gift -> R.string.miru_channel_gift
            MiruReminderKind.Return -> R.string.miru_channel_return
            MiruReminderKind.Contest -> R.string.miru_channel_contest
        }
        notifications.createNotificationChannel(NotificationChannel(channel, localized.getString(channelName),
            NotificationManager.IMPORTANCE_DEFAULT))
        if (notifications.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(DESTINATION, kind.id)
        val launch = PendingIntent.getActivity(context, notificationId(kind), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_miru).setColor(0xFFFFB000.toInt())
            .setLargeIcon(android.graphics.drawable.Icon.createWithResource(context, R.drawable.miru_notify_large))
            .setContentTitle(localized.getString(title)).setContentText(localized.getString(body))
            .setStyle(Notification.BigTextStyle().bigText(localized.getString(body)))
            .setContentIntent(launch).setAutoCancel(true).build()
        return runCatching { notifications.notify(notificationId(kind), notification) }.isSuccess
    }

    private fun notificationId(kind: MiruReminderKind) = 3100 + kind.ordinal

    companion object {
        const val DESTINATION = "miru_reminder_destination"

        fun log(context: Context, stage: String, kind: MiruReminderKind, result: String? = null) {
            if (BuildConfig.DEBUG) Log.d("MiruReminder", "stage=$stage kind=${kind.id} result=${result ?: "-"}")
            Telemetry.init(context.applicationContext)
            Telemetry.event("ct_miru_reminder", JSONObject()
                .put("ct_cohort", BuildConfig.CLOSED_TEST_COHORT.ifBlank { "v" + BuildConfig.VERSION_NAME })
                .put("stage", stage).put("kind", kind.id).putOpt("result", result).toString())
        }
        private val deliveryLock = Any()
        private const val DAY = 86_400_000L
    }
}

class MiruReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try { MiruReminders(context.applicationContext).evaluate() } finally { pending.finish() }
        }.start()
    }
}
