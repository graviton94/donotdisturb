@file:Suppress("UNUSED_PARAMETER")
// Only the names platform/Ads.kt uses.
package com.google.android.gms.ads.rewarded

import com.google.android.gms.ads.*

abstract class RewardedAdLoadCallback { open fun onAdLoaded(a: RewardedAd) {}; open fun onAdFailedToLoad(e: LoadAdError) {} }
abstract class RewardedAd {
    var fullScreenContentCallback: FullScreenContentCallback? = null
    fun show(a: android.app.Activity, earned: (Any) -> Unit) { TODO() }
    companion object { @JvmStatic fun load(c: android.content.Context, id: String, r: AdRequest, cb: RewardedAdLoadCallback) { TODO() } }
}
