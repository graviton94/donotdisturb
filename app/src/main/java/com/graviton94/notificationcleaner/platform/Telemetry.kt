package com.graviton94.notificationcleaner.platform

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import com.google.android.ump.ConsentInformation.ConsentStatus
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.graviton94.notificationcleaner.BuildConfig
import org.json.JSONObject

/**
 * Firebase Analytics (21 platform §6). Every call is a no-op when the build has no google-services.json,
 * so local and CI builds without a Firebase project behave exactly as before.
 *
 * Nothing is collected before the player's region and answer are known: the manifest switches collection off and only
 * [decide] switches it on. Until then events wait in memory only; a refusal drops them.
 */
object Telemetry {
    private const val PREFS = "telemetry"
    private const val ALLOWED = "allowed"
    private const val WAITING_MAX = 200

    private var analytics: FirebaseAnalytics? = null
    private var prefs: SharedPreferences? = null
    /** null = not known yet. The last answer holds from the start of the next launch, as Firebase's own switch does. */
    private var allowed: Boolean? = null
    private val waiting = ArrayDeque<Pair<String, Bundle>>()

    @Synchronized
    fun init(context: Context) {
        if (analytics != null || !BuildConfig.FIREBASE || FirebaseApp.getApps(context).isEmpty()) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        if (p.contains(ALLOWED)) allowed = p.getBoolean(ALLOWED, false)
        analytics = FirebaseAnalytics.getInstance(context)
    }

    /** Called on every launch and after the privacy form, with what the consent SDK knows now. */
    @Synchronized
    fun decide(context: Context, status: Int) {
        val a = analytics ?: return
        if (status == ConsentStatus.UNKNOWN) return
        val now = AnalyticsConsent.allowed(status, context)
        if (BuildConfig.DEBUG) Log.d("Consent", "status=$status analytics=${when (now) { true -> "on"; false -> "off"; null -> "waiting for the answer" }} held=${waiting.size}")
        val before = allowed
        allowed = now
        prefs?.edit()?.run { if (now == null) remove(ALLOWED) else putBoolean(ALLOWED, now) }?.apply()
        a.setAnalyticsCollectionEnabled(now == true)
        when (now) {
            true -> while (waiting.isNotEmpty()) waiting.removeFirst().let { (name, b) -> a.logEvent(name, b) }
            false -> {
                waiting.clear()
                if (before == true) a.resetAnalyticsData()   // consent taken back: forget this installation too
            }
            null -> Unit   // asked again: nothing leaves until the player answers
        }
    }

    /** Event names and params follow bible 18/21 (snake_case, ≤40 chars). Params arrive as flat JSON from the page. */
    @Synchronized
    fun event(name: String, paramsJson: String) {
        val a = analytics ?: return
        if (allowed == false) return
        val p = runCatching { JSONObject(paramsJson) }.getOrNull()
        val b = Bundle()
        p?.keys()?.forEach { k ->
            when (val v = p.get(k)) {
                is Int -> b.putLong(k, v.toLong()); is Long -> b.putLong(k, v)
                is Double -> b.putDouble(k, v); is Boolean -> b.putLong(k, if (v) 1 else 0)
                else -> b.putString(k, v.toString().take(100))
            }
        }
        if (allowed == true) a.logEvent(name.take(40), b)
        else if (waiting.size < WAITING_MAX) waiting += name.take(40) to b   // the first ones are the first minutes of the game: keep those
    }
}

/** Reads the player's answer as the consent SDK stored it (IAB TCF keys in the app's default preferences). */
object AnalyticsConsent {
    private const val STORE_ON_DEVICE = 1
    private const val IMPROVE_SERVICES = 10

    /** true / false, or null while there is no answer: the region is unknown (no network yet) or the form is still open. */
    fun allowed(status: Int, context: Context): Boolean? = when (status) {
        ConsentStatus.NOT_REQUIRED -> true
        ConsentStatus.OBTAINED -> {   // "answered", which may be a no
            val tcf = context.getSharedPreferences(context.packageName + "_preferences", Context.MODE_PRIVATE)
            when (tcf.getInt("IABTCF_gdprApplies", -1)) {
                0 -> true
                1 -> tcf.getString("IABTCF_PurposeConsents", "").orEmpty().let { given ->
                    given.getOrNull(STORE_ON_DEVICE - 1) == '1' && given.getOrNull(IMPROVE_SERVICES - 1) == '1'
                }
                else -> false
            }
        }
        else -> null
    }
}
