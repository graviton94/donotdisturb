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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Google Play Billing (17 monetization §8, 21 platform §5). With a [Desk] (our server) nothing is handed over before it has
 * asked Play and named the claim id and, for a pass, the day it ends; without one the phone believes Play's answer itself.
 * What a purchase grants is decided by the core, once per claim id. Verify, save, then consume/acknowledge: whatever breaks
 * in between, Play lists the purchase again and [restore] finishes it (the core ignores a claim it has already paid).
 *
 * Product ids are the Play Console ids (tools/play/products.json); the core ids they map to are in [PRODUCTS].
 */
class Billing(
    context: Context,
    private val now: () -> Long,
    private val grant: (Product, String) -> WebSession.PurchaseUpdate,
    private val reconcilePass: (Product?, String?, Long, Boolean) -> Boolean,
    private val desk: Desk? = null,
) : PurchasesUpdatedListener {
    /** Our server's side of a purchase (platform/Account.kt). Both throw when it cannot be reached: that is never a refusal. */
    interface Desk {
        /** The account the purchase is made for, a hidden one when nobody signed in. */
        suspend fun payer(): String
        /** functions verifyPlayPurchase: {ok, reason} or {ok, state, grant: {claimId}, subscription: {productId, expiresAtMs, autoRenewing, claimId}}. */
        suspend fun verify(productId: String, token: String): JSONObject
    }
    private enum class Got { New, Had, Checking, Other, No }
    private val scope = MainScope()
    /** One purchase at a time, in the order Play told us. */
    private val counter = Mutex()
    /** The last answer about the running pass, so that coming back to the game does not ask the server every time. */
    private class PassAnswer(val token: String, val renews: Boolean, val payer: String, val pass: JSONObject?, val at: Long)
    private var passAnswer: PassAnswer? = null
    /** Play lists an unconfirmed purchase on every return: what the server refused is not asked again for a while. */
    private val refusals = HashMap<String, Pair<Long, Got>>()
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
    /** Play lists a running pass that another of our accounts bought. */
    var onOtherAccount: (() -> Unit)? = null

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
        scope.cancel()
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
        pending = done
        if (desk == null) return launch(activity, d, playId, null)
        scope.launch {
            val payer = asked { desk.payer() }
            if (payer == null) { pending = null; done(false, "offline") } else launch(activity, d, playId, payer)
        }
    }

    private fun launch(activity: Activity, d: ProductDetails, playId: String, payer: String?) {
        val pp = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        d.subscriptionOfferDetails?.firstOrNull()?.let { pp.setOfferToken(it.offerToken) }
        val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pp.build()))
        // a higher pass replaces the current one; Play charges only the prorated difference (17 §8)
        if (d.productType == ProductType.SUBS) currentSub?.let { old ->
            if (old.products.firstOrNull() != playId) flow.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(old.purchaseToken)
                    .setSubscriptionReplacementMode(BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE).build())
        }
        // a fingerprint, so that Play can tie the purchase to one of our accounts without knowing which (play_billing.py account_key)
        payer?.let { flow.setObfuscatedAccountId(accountKey(it)) }
        val r = client.launchBillingFlow(activity, flow.build())
        if (r.responseCode != BillingClient.BillingResponseCode.OK) { val done = pending; pending = null; done?.invoke(false, "launch_${r.responseCode}") }
    }

    private var currentSub: Purchase? = null

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        main.post { if (!closed) handlePurchasesUpdate(r, purchases) }
    }

    private fun handlePurchasesUpdate(r: BillingResult, purchases: List<Purchase>?) {
        val cb = pending; pending = null
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val paid = purchases.orEmpty().filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                val waiting = purchases.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING }
                if (paid.any { product(it)?.type == ProductType.SUBS }) subscriptionRevision++
                scope.launch {
                    val got = paid.mapNotNull { p -> product(p)?.let { product -> if (product.type == ProductType.SUBS) currentSub = p; counter.withLock { settle(p, product) }.also { if (it == Got.New && cb == null) onLateGrant?.invoke(product) } } }
                    cb?.invoke(Got.New in got, when {
                        Got.New in got -> "ok"
                        Got.Checking in got -> "checking"
                        Got.Other in got -> "other"
                        waiting -> "pending"
                        else -> "none"
                    })
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> cb?.invoke(false, "cancel")
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { restore(); cb?.invoke(false, "owned") }
            else -> cb?.invoke(false, "error_${r.responseCode}")
        }
    }

    private fun product(purchase: Purchase) = PRODUCTS.firstOrNull { it.playId in purchase.products }

    /** Null when the server could not be asked. */
    private suspend fun <T : Any> asked(question: suspend () -> T): T? = try { withTimeoutOrNull(ASK_MS) { question() } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w(TAG, "server not reached: ${e.javaClass.simpleName}"); null }

    private suspend fun settle(p: Purchase, product: Product): Got {
        if (desk == null) return if (product.type == ProductType.SUBS)
            holdPass(p, product, "play:" + (p.orderId ?: p.purchaseToken), estimatedPeriodEnd(p.purchaseTime, now()), p.isAutoRenewing)
        else hand(p, product, "play:" + p.purchaseToken)
        val payer = asked { desk.payer() } ?: return Got.Checking
        refusals[p.purchaseToken + payer]?.let { (at, got) -> if (now() - at in 0 until ASK_AGAIN_MS) return got }
        val got = if (product.type == ProductType.SUBS) settlePass(desk, p, product, payer) else settleOne(desk, p, product)
        if (got == Got.No || got == Got.Other) refusals[p.purchaseToken + payer] = now() to got
        return got
    }

    private suspend fun settleOne(desk: Desk, p: Purchase, product: Product): Got {
        val answer = asked { desk.verify(product.playId, p.purchaseToken) } ?: return Got.Checking
        val claim = answer.optJSONObject("grant")?.optString("claimId").orEmpty()
        if (claim.isEmpty()) return refused(answer)
        return hand(p, product, claim)
    }

    private fun refused(answer: JSONObject): Got {
        Log.w(TAG, "not confirmed: ${answer.optString("reason", answer.optString("state"))}")
        return if (answer.optString("reason") == "account_mismatch") Got.Other else Got.No
    }

    private fun hand(p: Purchase, product: Product, claim: String): Got {
        val (granted, settled) = grant(product, claim)
        // consuming ends Play's record of it: without the goods in the save it has to stay open and come back with [restore]
        if (!settled) { Log.e(TAG, "not granted: ${product.playId}"); return Got.No }
        client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { cr, _ ->
            if (cr.responseCode != 0) Log.w(TAG, "consume ${cr.responseCode}")
        }
        return if (granted) Got.New else Got.Had
    }

    /** The pass Play lists on this phone. Its owner is our account that bought it: on another account it does not count. */
    private suspend fun settlePass(desk: Desk, p: Purchase, product: Product, payer: String): Got {
        val known = passAnswer?.takeIf { it.token == p.purchaseToken && it.renews == p.isAutoRenewing && it.payer == payer &&
            now() - it.at in 0 until ASK_AGAIN_MS && (it.pass == null || now() < it.pass.optLong("expiresAtMs")) }
        val pass: JSONObject? = if (known != null) known.pass else {
            val answer = asked { desk.verify(product.playId, p.purchaseToken) } ?: return Got.Checking
            if (!answer.optBoolean("ok")) { val got = refused(answer); if (got == Got.Other) reconcilePass(null, null, 0, false); return got }
            answer.optJSONObject("subscription").also { passAnswer = PassAnswer(p.purchaseToken, p.isAutoRenewing, payer, it, now()) }
        }
        val held = pass?.let { PRODUCTS.firstOrNull { q -> q.playId == it.optString("productId") } }
        if (held == null) { reconcilePass(null, null, 0, false); return Got.No }
        val claim = if (pass.isNull("claimId")) "play:" + p.purchaseToken else pass.getString("claimId")
        return holdPass(p, held, claim, pass.getLong("expiresAtMs"), pass.optBoolean("autoRenewing"))
    }

    private fun holdPass(p: Purchase, product: Product, claim: String, until: Long, renews: Boolean): Got {
        val new = reconcilePass(product, claim, until, renews)
        if (!p.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { ar ->
                if (ar.responseCode != 0) Log.w(TAG, "ack ${ar.responseCode}")
            }
        }
        return if (new) Got.New else Got.Had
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
                scope.launch {
                    for (p in list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
                        val product = product(p)?.takeIf { it.type == ProductType.INAPP } ?: continue
                        if (counter.withLock { settle(p, product) } == Got.New) onLateGrant?.invoke(product)
                    }
                }
            }
        }
        client.queryPurchasesAsync(params(ProductType.SUBS)) { r, list ->
            main.post {
                if (closed || epoch != restoreEpoch) return@post
                if (r.responseCode != BillingClient.BillingResponseCode.OK) { restoring = false; finishSubscriptionQuery(); return@post }
                scope.launch {
                    val active = list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && product(it)?.type == ProductType.SUBS }
                        .maxWithOrNull(compareBy<Purchase>({ it.purchaseTime }, { product(it)?.let(PRODUCTS::indexOf) ?: -1 }))
                    val got = counter.withLock {
                        when {
                            revision != subscriptionRevision -> null   // bought or changed meanwhile: that answer is newer
                            active == null -> { currentSub = null; reconcilePass(null, null, 0, false); null }
                            else -> { currentSub = active; product(active)?.let { it to settle(active, it) } }
                        }
                    }
                    if (epoch == restoreEpoch) restoring = false
                    if (got?.second == Got.New) onLateGrant?.invoke(got.first)
                    if (got?.second == Got.Other) { onOtherAccount?.invoke(); onOtherAccount = null }   // said once per start
                    finishSubscriptionQuery()
                }
            }
        }
    }

    companion object {
        private const val TAG = "Billing"
        private const val ASK_MS = 30_000L
        private const val ASK_AGAIN_MS = 6 * 3_600_000L
        internal fun accountKey(uid: String): String = java.security.MessageDigest.getInstance("SHA-256")
            .digest("play-account-v1:$uid".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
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
