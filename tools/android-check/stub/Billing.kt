@file:Suppress("UNUSED_PARAMETER")
package com.android.billingclient.api

// Only the names Billing.kt uses, with the shapes of billing-ktx 8.0.0.
import android.app.Activity
import android.content.Context

class BillingResult { val responseCode: Int get() = 0 }
fun interface PurchasesUpdatedListener { fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) }
interface BillingClientStateListener { fun onBillingSetupFinished(result: BillingResult); fun onBillingServiceDisconnected() }
class PendingPurchasesParams { class Builder { fun enableOneTimeProducts() = this; fun build() = PendingPurchasesParams() }
    companion object { fun newBuilder() = Builder() } }
class QueryProductDetailsResult { val productDetailsList: List<ProductDetails> get() = TODO() }
class ProductDetails {
    val productId: String get() = TODO(); val productType: String get() = TODO()
    val oneTimePurchaseOfferDetails: OneTime? get() = TODO(); val subscriptionOfferDetails: List<Offer>? get() = TODO()
    class OneTime { val formattedPrice: String get() = TODO() }
    class Offer { val offerToken: String get() = TODO(); val pricingPhases: Phases get() = TODO() }
    class Phases { val pricingPhaseList: List<Phase> get() = TODO() }
    class Phase { val formattedPrice: String get() = TODO() }
}
class Purchase {
    val purchaseState: Int get() = 0; val products: List<String> get() = TODO(); val purchaseToken: String get() = TODO()
    val orderId: String? get() = TODO(); val purchaseTime: Long get() = 0; val isAutoRenewing: Boolean get() = false; val isAcknowledged: Boolean get() = false
    object PurchaseState { const val PURCHASED = 1; const val PENDING = 2 }
}
class ConsumeParams { class Builder { fun setPurchaseToken(t: String) = this; fun build() = ConsumeParams() }
    companion object { fun newBuilder() = Builder() } }
class AcknowledgePurchaseParams { class Builder { fun setPurchaseToken(t: String) = this; fun build() = AcknowledgePurchaseParams() }
    companion object { fun newBuilder() = Builder() } }
class QueryPurchasesParams { class Builder { fun setProductType(t: String) = this; fun build() = QueryPurchasesParams() }
    companion object { fun newBuilder() = Builder() } }
class QueryProductDetailsParams {
    class Builder { fun setProductList(l: List<Product>) = this; fun build() = QueryProductDetailsParams() }
    class Product { class Builder { fun setProductId(s: String) = this; fun setProductType(s: String) = this; fun build() = Product() }
        companion object { fun newBuilder() = Builder() } }
    companion object { fun newBuilder() = Builder() }
}
class BillingFlowParams {
    class Builder { fun setProductDetailsParamsList(l: List<ProductDetailsParams>) = this; fun setSubscriptionUpdateParams(p: SubscriptionUpdateParams) = this
        fun setObfuscatedAccountId(id: String) = this; fun build() = BillingFlowParams() }
    class ProductDetailsParams { class Builder { fun setProductDetails(d: ProductDetails) = this; fun setOfferToken(t: String) = this; fun build() = ProductDetailsParams() }
        companion object { fun newBuilder() = Builder() } }
    class SubscriptionUpdateParams { class Builder { fun setOldPurchaseToken(t: String) = this; fun setSubscriptionReplacementMode(m: Int) = this; fun build() = SubscriptionUpdateParams() }
        object ReplacementMode { const val CHARGE_PRORATED_PRICE = 2 }
        companion object { fun newBuilder() = Builder() } }
    companion object { fun newBuilder() = Builder() }
}
class BillingClient {
    class Builder { fun setListener(l: PurchasesUpdatedListener) = this; fun enablePendingPurchases(p: PendingPurchasesParams) = this
        fun enableAutoServiceReconnection() = this; fun build() = BillingClient() }
    object BillingResponseCode { const val OK = 0; const val USER_CANCELED = 1; const val ITEM_ALREADY_OWNED = 7 }
    object ProductType { const val INAPP = "inapp"; const val SUBS = "subs" }
    val isReady: Boolean get() = false
    fun startConnection(l: BillingClientStateListener) {}
    fun endConnection() {}
    fun launchBillingFlow(a: Activity, p: BillingFlowParams) = BillingResult()
    fun queryProductDetailsAsync(p: QueryProductDetailsParams, done: (BillingResult, QueryProductDetailsResult) -> Unit) {}
    fun queryPurchasesAsync(p: QueryPurchasesParams, done: (BillingResult, MutableList<Purchase>) -> Unit) {}
    fun consumeAsync(p: ConsumeParams, done: (BillingResult, String) -> Unit) {}
    fun acknowledgePurchase(p: AcknowledgePurchaseParams, done: (BillingResult) -> Unit) {}
    companion object { fun newBuilder(c: Context) = Builder() }
}
