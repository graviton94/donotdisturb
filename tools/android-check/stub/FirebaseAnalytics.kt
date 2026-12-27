@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Telemetry.kt uses.
package com.google.firebase.analytics

class FirebaseAnalytics {
    fun setAnalyticsCollectionEnabled(enabled: Boolean) { TODO() }
    fun resetAnalyticsData() { TODO() }
    fun logEvent(name: String, params: android.os.Bundle?) { TODO() }
    companion object { @JvmStatic fun getInstance(c: android.content.Context): FirebaseAnalytics = TODO() }
}
