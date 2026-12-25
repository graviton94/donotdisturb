package com.graviton94.notificationcleaner.platform

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.graviton94.notificationcleaner.core.WebSession
import org.json.JSONObject
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Google Play Billing (17 monetization §8, 21 platform §5). Play only says "paid"; what the purchase grants is decided by
 * the core, once per claim id: purchase token for one-time products and the order id Play reports for subscriptions.
 * Grant first, then consume/acknowledge, so a crash in between is
 * healed on the next start by [restore] (the core ignores a claim it has already paid).
 *
 * Product ids are the Play Console ids (tools/play/products.json); the core ids they map to are in [PRODUCTS].
 */
class Billing(
    context: Context,
    private val now: () -> Long,
    private val grant: (Product, String) -> WebSession.PurchaseUpdate,
    private val reconcilePass: (Product?, String?, Long, Boolean) -> Boolean,
) : PurchasesUpdatedListener {
    /** kind: "data" (pack id) · "starter" · "rookie" · "pass" (month/Turbo/Ultra). */
    data class Product(val playId: String, val type: String, val kind: String, val coreId: String)

    private val client = BillingClient.newBuilder(context).setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection().build()
    private val details = HashMap<String, ProductDetails>()
    private var pending: ((Boolean, String) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private var connecting = false
    private var restoring = false
    private var closed = false
    private var subscriptionRevision = 0
    private var restoreEpoch = 0
    private val afterSubscriptionQuery = mutableListOf<() -> Unit>()
    var onReady: (() -> Unit)? = null
    /** Purchases that finish later (pending payment methods, restores): page gets a fresh state. */
    var onLateGrant: ((Product) -> Unit)? = null

    val ready get() = client.isReady && details.isNotEmpty()

    fun start() {
        if (closed || connecting || client.isReady) return
        connecting = true
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                main.post {
                    if (closed) return@post
                    connecting = false
                    if (r.responseCode != BillingClient.BillingResponseCode.OK) {
                        Log.w(TAG, "billing setup ${r.responseCode}")
                        finishSubscriptionQuery()
                        return@post
                    }
                    query(ProductType.INAPP); query(ProductType.SUBS); restore()
                }
            }
            override fun onBillingServiceDisconnected() {
                main.post {
                    connecting = false
                    restoring = false
                    restoreEpoch++
                    finishSubscriptionQuery()
                }
            }
        })
    }

    fun close() {
        closed = true
        afterSubscriptionQuery.clear()
        onReady = null
        onLateGrant = null
        client.endConnection()
    }

    private fun query(type: String) {
        val list = PRODUCTS.filter { it.type == type }.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it.playId).setProductType(type).build() }
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build()) { r, res ->
            if (r.responseCode == BillingClient.BillingResponseCode.OK) synchronized(details) { res.productDetailsList.forEach { details[it.productId] = it } }
            if (details.isNotEmpty()) onReady?.invoke()
        }
    }

    /** Store prices for the page: Play id → formatted local price (₩5,500, $4.99 …). */
    fun prices(): JSONObject = JSONObject().also { o ->
        synchronized(details) {
            details.values.forEach { d ->
                val p = d.oneTimePurchaseOfferDetails?.formattedPrice
                    ?: d.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
                if (p != null) o.put(d.productId, p)
            }
        }
    }

    /** Page tap → Play purchase sheet. done(ok, reason) comes back once Play answers. */
    fun buy(activity: Activity, playId: String, done: (Boolean, String) -> Unit) {
        val d = synchronized(details) { details[playId] } ?: return done(false, "unavailable")
        if (pending != null) return done(false, "busy")
        val pp = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        d.subscriptionOfferDetails?.firstOrNull()?.let { pp.setOfferToken(it.offerToken) }
        val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pp.build()))
        // a higher pass replaces the current one; Play charges only the prorated difference (17 §8)
        if (d.productType == ProductType.SUBS) currentSub?.let { old ->
            if (old.products.firstOrNull() != playId) flow.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(old.purchaseToken)
                    .setSubscriptionReplacementMode(BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE).build())
        }
        pending = done
        val r = client.launchBillingFlow(activity, flow.build())
        if (r.responseCode != BillingClient.BillingResponseCode.OK) { pending = null; done(false, "launch_${r.responseCode}") }
    }

    private var currentSub: Purchase? = null

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        main.post { if (!closed) handlePurchasesUpdate(r, purchases) }
    }

    private fun handlePurchasesUpdate(r: BillingResult, purchases: List<Purchase>?) {
        val cb = pending; pending = null
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                var any = false; var waiting = false
                purchases?.forEach { p ->
                    if (p.purchaseState == Purchase.PurchaseState.PENDING) waiting = true
                    if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return@forEach
                    val product = product(p) ?: return@forEach
                    val granted = if (product.type == ProductType.SUBS) {
                        subscriptionRevision++
                        syncSubscription(p)
                    } else handleOneTime(p, product)
                    if (granted && cb == null) onLateGrant?.invoke(product)
                    any = granted || any
                }
                cb?.invoke(any, if (any) "ok" else if (waiting) "pending" else "none")
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> cb?.invoke(false, "cancel")
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { restore(); cb?.invoke(false, "owned") }
            else -> cb?.invoke(false, "error_${r.responseCode}")
        }
    }

    private fun product(purchase: Purchase) = PRODUCTS.firstOrNull { it.playId in purchase.products }

    private fun handleOneTime(p: Purchase, product: Product): Boolean {
        val (granted, settled) = grant(product, "play:" + p.purchaseToken)
        // consuming ends Play's record of it: without the goods in the save it has to stay open and come back with [restore]
        if (!settled) { Log.e(TAG, "not granted: ${product.playId}"); return false }
        client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { cr, _ ->
            if (cr.responseCode != 0) Log.w(TAG, "consume ${cr.responseCode}")
        }
        return granted
    }

    private fun syncSubscription(p: Purchase?): Boolean {
        currentSub = p
        if (p == null) return reconcilePass(null, null, 0, false)
        val product = product(p) ?: return false
        val ok = reconcilePass(product, "play:" + (p.orderId ?: p.purchaseToken),
            estimatedPeriodEnd(p.purchaseTime, now()), p.isAutoRenewing)
        if (!p.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { ar ->
                if (ar.responseCode != 0) Log.w(TAG, "ack ${ar.responseCode}")
            }
        }
        return ok
    }

    private fun finishSubscriptionQuery() {
        val callbacks = afterSubscriptionQuery.toList()
        afterSubscriptionQuery.clear()
        callbacks.forEach { it() }
    }

    /** On launch/return, a successful empty list revokes benefits. An error is not evidence of a refund. */
    fun restore(onSubscriptionsChecked: (() -> Unit)? = null) {
        if (closed) return
        onSubscriptionsChecked?.let(afterSubscriptionQuery::add)
        if (!client.isReady) { start(); return }
        if (restoring) return
        restoring = true
        val revision = subscriptionRevision
        val epoch = ++restoreEpoch
        fun params(type: String) = QueryPurchasesParams.newBuilder().setProductType(type).build()
        client.queryPurchasesAsync(params(ProductType.INAPP)) { r, list ->
            main.post {
                if (closed || r.responseCode != BillingClient.BillingResponseCode.OK) return@post
                for (p in list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
                    val product = product(p)?.takeIf { it.type == ProductType.INAPP } ?: continue
                    if (handleOneTime(p, product)) onLateGrant?.invoke(product)
                }
            }
        }
        client.queryPurchasesAsync(params(ProductType.SUBS)) { r, list ->
            main.post {
                if (closed || epoch != restoreEpoch) return@post
                restoring = false
                if (r.responseCode == BillingClient.BillingResponseCode.OK && revision == subscriptionRevision) {
                    val active = list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && product(it)?.type == ProductType.SUBS }
                        .maxWithOrNull(compareBy<Purchase>({ it.purchaseTime }, { product(it)?.let(PRODUCTS::indexOf) ?: -1 }))
                    if (syncSubscription(active) && active != null) product(active)?.let { onLateGrant?.invoke(it) }
                }
                finishSubscriptionQuery()
            }
        }
    }

    companion object {
        private const val TAG = "Billing"
        val PRODUCTS = listOf(
            Product("data_100", ProductType.INAPP, "data", "data_100"),
            Product("data_540", ProductType.INAPP, "data", "data_540"),
            Product("data_1200", ProductType.INAPP, "data", "data_1200"),
            Product("data_3700", ProductType.INAPP, "data", "data_3700"),
            Product("data_8600", ProductType.INAPP, "data", "data_8600"),
            Product("data_16800", ProductType.INAPP, "data", "data_16800"),
            Product("starter_pack", ProductType.INAPP, "starter", "starter"),
            Product("rookie_pass", ProductType.INAPP, "rookie", "rookie"),
            Product("pass_monthly", ProductType.SUBS, "pass", "month"),
            Product("pass_turbo", ProductType.SUBS, "pass", "Turbo"),
            Product("pass_ultra", ProductType.SUBS, "pass", "Ultra"),
        )
    }
}

// Billing's client response confirms ownership but has no expiryTime. The UI uses the next monthly anniversary
// as an estimate; the ownership query, never this estimate, decides immediate revocation online.
internal fun estimatedPeriodEnd(purchasedAt: Long, now: Long): Long {
    val first = Instant.ofEpochMilli(purchasedAt.takeIf { it in 1..now } ?: now).atZone(ZoneOffset.UTC)
    val today = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC)
    val elapsedMonths = ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(today))
    val boundary = first.plusMonths(elapsedMonths)
    return (if (boundary > today) boundary else first.plusMonths(elapsedMonths + 1)).toInstant().toEpochMilli()
}
