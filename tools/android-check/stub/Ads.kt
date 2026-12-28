@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Ads.kt uses.
package com.google.android.gms.ads

open class AdError { val code: Int = TODO(); val message: String = TODO() }
class LoadAdError : AdError()
class AdRequest { companion object { const val ERROR_CODE_NETWORK_ERROR = 2; const val ERROR_CODE_NO_FILL = 3 }
    class Builder { fun build(): AdRequest = TODO() } }
abstract class FullScreenContentCallback {
    open fun onAdDismissedFullScreenContent() {}
    open fun onAdFailedToShowFullScreenContent(e: AdError) {}
    open fun onAdImpression() {}
}
object MobileAds { @JvmStatic fun initialize(c: android.content.Context, done: (Any) -> Unit) { TODO() } }
