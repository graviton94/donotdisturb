package com.graviton94.notificationcleaner.platform

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.graviton94.notificationcleaner.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rewarded ads only (21 platform §2): UMP consent first, then one ad kept loaded. The same answer decides analytics ([Telemetry]).
 * The SDK only shows and confirms; the reward itself is paid by core (Shop.watchAd) after [show] reports earned.
 */
class Ads(private val activity: Activity) {
    private var ad: RewardedAd? = null
    private var loading = false
    private var fails = 0
    private val started = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private var testEea = false
    /** The consent question is on its way or on screen: a second one would open a second form. */
    private var asking = false
    /** Why there is no ad to show, for the page's words: loading, offline, nofill. */
    private var why = "loading"
    /** Counts consent changes: an ad asked for before one must not be shown after it. */
    private var choice = 0

    /**
     * Consent form if the user's region needs it, then the SDK and the first load. Safe to call more than once.
     * [testEea] plays a phone in Europe (debug builds on an emulator, or a phone registered as a test device).
     */
    fun start(testEea: Boolean = false) {
        this.testEea = testEea
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        ask()
        Telemetry.decide(activity, consent.consentStatus)   // the answer of an earlier session, until the update is here
        if (consent.canRequestAds()) initOnce()  // consent from an earlier session: don't wait for the update
    }

    /** Also from an ad button when the first try had no network or its form was left open: [done] says whether ads may load now. */
    private fun ask(done: (reason: String?) -> Unit = {}) {
        if (asking) return done("loading")
        asking = true
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        val request = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false)
        if (testEea) request.setConsentDebugSettings(ConsentDebugSettings.Builder(activity)
            .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA).build())
        fun settled(without: String) {
            asking = false
            val may = consent.canRequestAds()
            if (may) initOnce()
            done(if (may) null else without)
        }
        consent.requestConsentInfoUpdate(activity, request.build(), {
            Telemetry.decide(activity, consent.consentStatus)
            // A form that did not come up (a slow first load, for one) is tried once more: the second load finds its files on the phone.
            fun form(again: Boolean) {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { err ->
                    if (err != null) Log.w(TAG, "consent form: ${err.errorCode} ${err.message}")
                    if (err != null && again && !activity.isFinishing && !activity.isDestroyed) main.postDelayed({ form(false) }, 2_000)
                    else {
                        Telemetry.decide(activity, consent.consentStatus)
                        settled("consent")
                    }
                }
            }
            form(true)
        }, { err -> Log.w(TAG, "consent info: ${err.message}"); settled("offline") })
    }

    private fun initOnce() {
        if (!started.compareAndSet(false, true)) return
        Thread { MobileAds.initialize(activity) { main.post { load() } } }.start()
    }

    val ready get() = ad != null

    /** GDPR / US-state messages need a way back to the consent choices: true when this user must be offered one. */
    val privacyRequired get() = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /** Re-opens the consent form (settings › 광고 개인정보 설정). */
    fun showPrivacy() = main.post {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { err ->
            if (err != null) Log.w(TAG, "privacy form: ${err.message}")
            val consent = UserMessagingPlatform.getConsentInformation(activity)
            Telemetry.decide(activity, consent.consentStatus)
            // the ad waiting here was asked for under the old answer
            choice++
            ad = null
            if (!consent.canRequestAds()) return@showPrivacyOptionsForm
            if (started.get()) load() else initOnce()
        }
    }

    private fun load() {
        if (loading || ad != null || !started.get()) return
        loading = true
        val asked = choice
        RewardedAd.load(activity, BuildConfig.ADMOB_REWARDED, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(a: RewardedAd) {
                loading = false; fails = 0; why = "loading"
                if (asked == choice) ad = a else load()
            }
            override fun onAdFailedToLoad(e: LoadAdError) {
                ad = null; loading = false; fails++
                why = when (e.code) { AdRequest.ERROR_CODE_NETWORK_ERROR -> "offline"; AdRequest.ERROR_CODE_NO_FILL, NO_FILL_MEDIATED -> "nofill"; else -> "loading" }
                Log.w(TAG, "load failed ${e.code}: ${e.message}")
                // 21 §2: back off after repeated failures (30 s, growing), keep trying in the background
                main.postDelayed({ load() }, 30_000L * minOf(fails, 4))
            }
        })
    }

    /** Shows the loaded ad. [onEarned] comes while it is still on screen; [done] once it is gone, true only when the reward was earned. */
    fun show(onImpression: () -> Unit = {}, onEarned: () -> Unit = {}, done: (earned: Boolean, reason: String) -> Unit) = main.post {
        val a = ad
        if (a == null) {
            if (started.get()) { val reason = why; load(); done(false, reason) } else ask { done(false, it ?: "loading") }
            return@post
        }
        ad = null
        var earned = false
        a.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { done(earned, if (earned) "ok" else "closed"); load() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { done(false, "show"); load() }
            override fun onAdImpression() = onImpression()
        }
        a.show(activity) { if (!earned) { earned = true; onEarned() } }
    }

    private companion object {
        const val TAG = "Ads"
        /** AdRequest.ERROR_CODE_MEDIATION_NO_FILL */
        const val NO_FILL_MEDIATED = 9
    }
}
