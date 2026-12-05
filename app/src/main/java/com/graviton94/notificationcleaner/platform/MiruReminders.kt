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
import android.util.AtomicFile
import com.graviton94.notificationcleaner.MainActivity
import com.graviton94.notificationcleaner.R
import com.graviton94.notificationcleaner.core.MiruReminderKind
import com.graviton94.notificationcleaner.core.MiruReminderPolicy
import com.graviton94.notificationcleaner.core.SaveCodec
import org.json.JSONObject
import java.io.File
import java.util.Locale

internal class MiruReminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("miru-reminders", Context.MODE_PRIVATE)
    private val alarms = requireNotNull(context.getSystemService(AlarmManager::class.java))
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val alarm: PendingIntent
        get() = PendingIntent.getBroadcast(context, 0, Intent(context, MiruReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun permissionGranted(): Boolean = notifications.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun options() = JSONObject().apply {
        put("permitted", permissionGranted())
        for (kind in MiruReminderKind.entries) put(kind.id, prefs.getBoolean(kind.id, false) && permissionGranted())
    }

    fun setEnabled(kind: MiruReminderKind, enabled: Boolean) {
        prefs.edit().putBoolean(kind.id, enabled).apply()
        if (!enabled) notifications.cancel(notificationId(kind))
    }

    fun language(code: String) {
        if (code == "ko" || code == "en") prefs.edit().putString("language", code).apply()
    }

    fun foreground() = synchronized(deliveryLock) {
        prefs.edit().remove("departure").remove("fullAt").remove("sent").apply()
        alarms.cancel(alarm)
        MiruReminderKind.entries.forEach { notifications.cancel(notificationId(it)) }
    }

    fun clearSave() {
        foreground()
        // This opt-in belongs to the previous local game.
        val edit = prefs.edit()
        MiruReminderKind.entries.forEach { edit.remove(it.id) }
        edit.apply()
    }

    fun background(at: Long, fullAt: Long?) {
        if (!permissionGranted() || enabledKinds().isEmpty()) return
        prefs.edit().putLong("departure", at).putLong("fullAt", fullAt ?: 0).remove("sent").apply()
        val now = System.currentTimeMillis()
        // Give the bridge's pending save time to finish before evaluating immediately eligible work.
        val first = buildList {
            val enabled = enabledKinds()
            if (MiruReminderKind.Energy in enabled && fullAt != null) add(fullAt)
            if (MiruReminderKind.Gift in enabled) add((Math.floorDiv(at, DAY) + 1) * DAY)
            if (MiruReminderKind.Return in enabled) add(at + 2 * DAY)
        }.minOrNull() ?: return
        schedule(maxOf(first, now + 5_000))
    }

    private fun enabledKinds() = MiruReminderKind.entries.filter { prefs.getBoolean(it.id, false) }.toSet()

    private fun schedule(at: Long) {
        // The game tolerates delayed delivery in Doze without exact alarm permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
    }

    fun evaluate() {
        val now = System.currentTimeMillis()
        val leftAt = prefs.getLong("departure", 0)
        if (leftAt <= 0 || !permissionGranted()) return
        val save = AtomicFile(File(context.filesDir, "save.json"))
        val state = runCatching {
            save.openRead().bufferedReader().use { SaveCodec.decode(it.readText()) }
        }.getOrNull() ?: return
        val sent = prefs.getStringSet("sent", emptySet()).orEmpty()
        val departure = MiruReminderPolicy.Departure(
            leftAt, prefs.getLong("fullAt", 0).takeIf { it > 0 }, enabledKinds(),
            prefs.getLong("lastSent", 0),
            MiruReminderKind.entries.filter { it.id in sent }.toSet(),
        )
        val candidates = MiruReminderPolicy.candidates(state, departure, now)
        val due = candidates.filter { it.at <= now }.minByOrNull { it.kind.ordinal }
        if (due == null) {
            candidates.firstOrNull()?.let { schedule(it.at) }
            return
        }
        synchronized(deliveryLock) {
            if (prefs.getLong("departure", 0) != leftAt || !permissionGranted() ||
                !prefs.getBoolean(due.kind.id, false) || due.kind.id in prefs.getStringSet("sent", emptySet()).orEmpty()) return
            val posted = post(due.kind)
            prefs.edit().putStringSet("sent", sent + due.kind.id).apply {
                if (posted) putLong("lastSent", now)
            }.apply()
            val next = candidates.filter { it.kind != due.kind }.minOfOrNull { it.at }
            next?.let { schedule(maxOf(it, if (posted) now + DAY else now + 5_000)) }
        }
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
        }
        val channel = "miru_" + kind.id
        val channelName = when (kind) {
            MiruReminderKind.Energy -> R.string.miru_channel_energy
            MiruReminderKind.Gift -> R.string.miru_channel_gift
            MiruReminderKind.Return -> R.string.miru_channel_return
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
