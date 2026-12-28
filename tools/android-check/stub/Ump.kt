@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Ads.kt and platform/Telemetry.kt use.
package com.google.android.ump

import android.app.Activity
import android.content.Context

class FormError { val errorCode: Int = TODO(); val message: String = TODO() }

interface ConsentInformation {
    annotation class ConsentStatus { companion object { const val UNKNOWN = 0; const val NOT_REQUIRED = 1; const val REQUIRED = 2; const val OBTAINED = 3 } }
    enum class PrivacyOptionsRequirementStatus { UNKNOWN, NOT_REQUIRED, REQUIRED }
    fun interface OnConsentInfoUpdateSuccessListener { fun onConsentInfoUpdateSuccess() }
    fun interface OnConsentInfoUpdateFailureListener { fun onConsentInfoUpdateFailure(e: FormError) }
    val consentStatus: Int
    val privacyOptionsRequirementStatus: PrivacyOptionsRequirementStatus
    fun canRequestAds(): Boolean
    fun requestConsentInfoUpdate(a: Activity, p: ConsentRequestParameters, ok: OnConsentInfoUpdateSuccessListener, failed: OnConsentInfoUpdateFailureListener)
}

class ConsentDebugSettings {
    annotation class DebugGeography { companion object { const val DEBUG_GEOGRAPHY_EEA = 1 } }
    class Builder(c: Context) { fun setDebugGeography(g: Int): Builder = TODO(); fun build(): ConsentDebugSettings = TODO() }
}

class ConsentRequestParameters {
    class Builder {
        fun setTagForUnderAgeOfConsent(b: Boolean): Builder = TODO()
        fun setConsentDebugSettings(d: ConsentDebugSettings?): Builder = TODO()
        fun build(): ConsentRequestParameters = TODO()
    }
}

object UserMessagingPlatform {
    @JvmStatic fun getConsentInformation(c: Context): ConsentInformation = TODO()
    @JvmStatic fun loadAndShowConsentFormIfRequired(a: Activity, done: (FormError?) -> Unit) { TODO() }
    @JvmStatic fun showPrivacyOptionsForm(a: Activity, done: (FormError?) -> Unit) { TODO() }
}
