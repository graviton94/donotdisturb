package com.graviton94.notificationcleaner

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import android.os.VibrationEffect
import android.os.Vibrator
import android.webkit.JavascriptInterface
import com.graviton94.notificationcleaner.core.CloudItem
import com.graviton94.notificationcleaner.core.CloudUpgradeSelection
import com.graviton94.notificationcleaner.core.GameState
import com.graviton94.notificationcleaner.core.MiruReminderKind
import com.graviton94.notificationcleaner.core.PrestigeExchangeSelection
import com.graviton94.notificationcleaner.core.SaveCodec
import com.graviton94.notificationcleaner.core.WebSession
import com.graviton94.notificationcleaner.core.WeeklyTier
import com.graviton94.notificationcleaner.core.account
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.graviton94.notificationcleaner.platform.Account
import com.graviton94.notificationcleaner.platform.Ads
import com.graviton94.notificationcleaner.platform.Billing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import com.graviton94.notificationcleaner.platform.GameClock
import com.graviton94.notificationcleaner.platform.Telemetry
import com.graviton94.notificationcleaner.platform.MiruReminders
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

internal object LocalGameSave {
    // AtomicFile readers can clean an unfinished replacement, so they share the writer's lock.
    val lock = Any()
    fun file(context: Context) = File(context.filesDir, "save.json")
    private fun previous(disk: AtomicFile) = AtomicFile(File(disk.baseFile.path + ".previous"))
    private fun unreadable(disk: AtomicFile) = File(disk.baseFile.path + ".unreadable")
    private fun text(disk: AtomicFile) = runCatching { disk.openRead().bufferedReader().use { it.readText() } }.getOrNull()
    private fun load(disk: AtomicFile) = synchronized(lock) { SaveCodec.recover(text(disk), text(previous(disk))) }
    fun read(disk: AtomicFile): GameState? = load(disk).state

    /** For a new session. A readable save is copied as the older generation; an unreadable one is set aside, never written over. */
    fun open(disk: AtomicFile): SaveCodec.Recovery = synchronized(lock) {
        val found = load(disk)
        if (found.source == SaveCodec.RecoverySource.PRIMARY) text(disk)?.let { write(previous(disk), it) }
        else runCatching { if (disk.baseFile.exists()) disk.baseFile.copyTo(unreadable(disk), overwrite = true) }
        found
    }

    /**
     * The older generation of a long session: the save on disk, read back and checked, so a break costs minutes and not
     * everything since the app was opened. Decoding takes a while on slow phones: call it off the bridge thread.
     */
    fun keep(disk: AtomicFile, open: () -> Boolean) {
        val copy = synchronized(lock) { text(disk) } ?: return
        if (runCatching { SaveCodec.decode(copy) }.isFailure) return
        synchronized(lock) { if (open()) write(previous(disk), copy) }
    }

    private fun write(to: AtomicFile, text: String) {
        val stream = runCatching { to.startWrite() }.getOrNull() ?: return
        try { stream.write(text.toByteArray(Charsets.UTF_8)); to.finishWrite(stream) } catch (e: java.io.IOException) { to.failWrite(stream) }
    }

    /** Every copy goes: this is the player's "delete my data". */
    fun wipe(disk: AtomicFile) = synchronized(lock) {
        disk.delete()
        File(disk.baseFile.path + ".tmp").delete()
        previous(disk).delete()
        unreadable(disk).delete()
    }
}

/**
 * window.Game for the game page (assets/game): every call runs the core engine through [WebSession] and answers JSON.
 * Calls arrive on the WebView's bridge thread; the lock also covers saves from the UI thread.
 */
class GameBridge(private val context: Context) {
    private val debugTransactions = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val reminders = MiruReminders(context)
    @Volatile private var reminderDestination: String? = null

    @JavascriptInterface
    fun takeMiruReminderDestination(): String {
        val destination = synchronized(lock) { reminderDestination.also { reminderDestination = null } }
        MiruReminderKind.entries.firstOrNull { it.id == destination }?.let {
            MiruReminders.log(context, "opened", it)
        }
        return destination.orEmpty()
    }

    fun reminderOpened(kind: String?) {
        if (MiruReminderKind.entries.any { it.id == kind }) reminderDestination = kind
    }

    fun beginReminderForeground() = reminders.foreground()

    fun beginReminderBackground() {
        val at = now()
        val fullAt = synchronized(lock) { session.mainBatteryStatus(at).fullAtMs }
        reminders.background(at, fullAt)
    }

    @JavascriptInterface
    fun miruReminderOptions(): String = reminders.options().toString()

    @JavascriptInterface
    fun miruReminderLanguage(code: String) = reminders.language(code)

    @JavascriptInterface
    fun setMiruReminderOff(id: String) {
        MiruReminderKind.entries.firstOrNull { it.id == id }?.let { reminders.setEnabled(it, false) }
    }

    @JavascriptInterface
    fun requestMiruReminder(id: String, kindId: String) {
        val kind = MiruReminderKind.entries.firstOrNull { it.id == kindId }
        val host = activity as? MainActivity
        if (kind == null) return cb("onMiruReminder", id, "unavailable")
        if (host == null) return completeMiruPermission(id, kind, "unavailable")
        host.runOnUiThread { host.requestMiruPermission(id, kind) }
    }

    internal fun completeMiruPermission(id: String, kind: MiruReminderKind, result: String) {
        if (result == "granted") reminders.setEnabled(kind, true)
        MiruReminders.log(context, "permission", kind, result)
        cb("onMiruReminder", id, result)
    }

    private val saveFile = LocalGameSave.file(context)
    private val prefs = context.getSharedPreferences("clock", 0)
    private val clock = GameClock.of(context)
    private val lock = Any()
    private val disk = AtomicFile(saveFile)
    private data class SaveRequest(val state: GameState, val revision: Long, val queuedAt: Long)
    private val saveWorker = Executors.newSingleThreadExecutor()
    private var pendingSave: SaveRequest? = null
    private var saveWorkerQueued = false
    private var saveRevision = 0L
    private var lastWrittenRevision = 0L
    @Volatile private var closed = false
    private var lastRequestedState: GameState? = null
    /** Where this session's game came from. The page tells the player when it was not the last save. */
    private var opened = SaveCodec.RecoverySource.MISSING
    private var keptAt = SystemClock.elapsedRealtime()
    @Volatile private var wipes = 0
    // var: 설정의 "게임 데이터 초기화" replaces the whole session (privacy policy §데이터 삭제)
    private var session: WebSession = synchronized(lock) {
        val found = LocalGameSave.open(disk)
        opened = found.source
        // the emulator tests read this line; no player data in it
        android.util.Log.i("SaveRecovery", "source=${found.source} level=${found.state?.level ?: 0}")
        WebSession(state = found.state, now = now())
    }
    // Remote Config knobs (platform/Tuning): applied to every session this bridge creates, never saved.
    private var tuning = "{}"
    private var deferPlayDaily = false
    private data class PlayPassProof(val kind: String?, val receipt: String?, val expiry: Long, val renews: Boolean)
    private var playPassProof: PlayPassProof? = null
    /** Remote Config knobs into the core (docs/balance/remote-tuning.md): out-of-range values fall back to defaults there. */
    private fun tune(s: WebSession) {
        if (tuning != "{}") s.applyTuning(tuning)
        s.deferPlayPassDaily(deferPlayDaily)
        val t = now()
        playPassProof?.takeIf { it.kind == null || t < it.expiry }?.let {
            s.reconcilePlayPass(it.kind, it.receipt, it.expiry, t, manageLegacy = !debugTransactions, renews = it.renews)
        }
    }
    fun applyTuning(json: String) = synchronized(lock) { tuning = json; tune(session) }

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    fun now() = clock.now()

    /** The page's own timers run on the same time. */
    @JavascriptInterface
    fun clock(): String = now().toString()

    /** Asks the network for the time when it is due; the save and the departure stamp follow a correction. */
    fun checkTime() = clock.ask { server, elapsed ->
        synchronized(lock) {
            clock.confirm(server, elapsed)?.let { step ->
                session.retime(step)
                val left = prefs.getLong("wall", 0L)
                if (step.whole && left > 0) prefs.edit().putLong("wall", left + step.to - step.from).apply()
                save()
                cb("onClock", step.to - step.from)
            }
        }
    }

    // An empty receipt is rejected by the reward ledgers.
    private fun debugReceipt(kind: String): String = if (debugTransactions) "$kind-${System.nanoTime()}" else ""

    private fun requiresPlayPurchase(now: Long): String = JSONObject()
        .put("ok", false)
        .put("reason", "billing_required")
        .put("state", JSONObject(session.snapshot(now)))
        .toString()

    /** Page → core. Slow answers (waiting for the lock or a long action) are logged under BridgeSlow for the touch tests. */
    @JavascriptInterface
    fun call(method: String, argsJson: String): String {
        val asked = SystemClock.elapsedRealtime()
        val out = callLocked(method, argsJson, asked)
        val total = SystemClock.elapsedRealtime() - asked
        if (total >= 400) android.util.Log.d("BridgeSlow", "$method ${total}ms")
        return out
    }

    private fun callLocked(method: String, argsJson: String, asked: Long): String = synchronized(lock) {
        val waited = SystemClock.elapsedRealtime() - asked
        if (waited >= 400) android.util.Log.d("BridgeSlow", "$method waited ${waited}ms for the lock")
        val a = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
        fun deckApps(): List<String> = a.optJSONArray("apps")?.let { array ->
            List(array.length()) { array.optString(it) }
        } ?: a.optString("apps").split(",").filter { it.isNotBlank() }
        val t = now()
        // optional fields go through only when the page sent them, parsed like DevServer
        fun quote(): String? = a.optString("quoteId").takeIf(String::isNotBlank)
        fun generation(): Long = if (a.has("generation")) a.optString("generation").toLongOrNull() ?: -1 else -1
        fun exchange(): PrestigeExchangeSelection? = if (listOf("generation", "stars", "mutation").any(a::has))
            PrestigeExchangeSelection(generation(), a.optString("stars").split(",").filter(String::isNotBlank).toSet(), a.optString("mutation") == "1")
        else null
        val previousPassDay = session.state.account.passDay
        val previousFever = session.state.feverUntil
        val firstDepletedBefore = session.saveState().account.firstBatteryDepletedAtMs
        val replyStarted = SystemClock.elapsedRealtime()
        var paidAd: String? = null
        val out = when (method) {
            "snapshot" -> session.snapshot(t)
            "resumeBatteryGoal" -> {
                if (offlineSettlementPending || offlineForPage.isNotEmpty()) """{"ok":false}"""
                else session.resumeBatteryGoal(t)
            }
            "setBatteryGoal" -> session.setBatteryGoal(
                if (a.isNull("app")) null else a.optString("app").takeIf(String::isNotBlank), t,
            )
            "sync" -> session.sync(t, exchange())
            "syncPlan" -> session.syncPlan(t)
            "syncConfirmed" -> session.sync(t, exchange(), quoteId = a.optString("quoteId"))
            "syncWithUpgrade" -> cloudUpgradeSelection(a)?.let {
                session.sync(t, exchange(), upgrade = it, quoteId = a.optString("quoteId"))
            } ?: """{"ok":false,"reason":"sync_selection"}"""
            "meta" -> session.meta(t)
            "dungeon" -> session.dungeon(a.optString("op"), mapOf("dungeonId" to a.optString("dungeonId"), "revision" to a.optString("revision"),
                "sessionId" to a.optString("sessionId"), "floor" to a.optString("floor"), "ids" to a.optString("ids"), "id" to a.optString("id")), t)
            "challengeStartV2" -> session.challengeStartV2(t)
            "challengeEnd" -> session.challengeEnd(t).also { rememberRun("daily", it) }
            "contestStart" -> session.contestStart(t, practice = a.optString("practice") == "1" || rankedRun?.let { it.kind == "contest" && it.uid == account?.uid } != true)
            "contestEnd" -> session.contestEnd(t, counted = rankedRun?.let { it.kind == "contest" && it.uid == account?.uid } == true)
                .also { rememberRun("contest", it) }
            "claimGrowthMission" -> session.claimGrowthMission(a.optString("period"), t)
            "claimAchievementRank" -> session.claimAchievementRank(a.optString("id"), t)
            "buyCloud" -> session.buyCloud(a.optString("item"), t)
            "info" -> JSONObject().put("billing", billing?.ready == true).put("version", runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "").put("package", context.packageName).put("adPrivacy", ads?.privacyRequired == true)
                .put("saveSource", opened.name)
                .apply { BuildConfig.CLOSED_TEST_COHORT.takeIf(String::isNotBlank)?.let { put("cohort", it) } }
                .toString()
            "wipe" -> { reminders.clearSave(); wipeSave(); prefs.edit().clear().apply(); rankPrefs.edit().clear().apply(); session = WebSession(now = t); tune(session); session.snapshot(t) }
            "swipe" -> session.swipe(a.optString("id").toLong(), t)
            "answerCall" -> session.answerCall(a.optLong("id", -1), t)
            "fever" -> session.fever(t)
            "hint" -> session.hint(t)
            "buy" -> session.buy(a.optString("app"), t, equip = a.optInt("equip") == 1)
            "upgrade" -> session.upgrade(a.optString("app"), t)
            "reset" -> session.reset(t, exchange())
            "panel" -> session.panel(t)
            "bm" -> session.bm(t)
            // Play purchases go through Game.purchase. The fallback is restricted to debug builds.
            "buyData" -> if (billing?.ready == true) requiresPlayPurchase(t) else session.buyData(a.optString("pack"), debugReceipt("fake"), t)
            "buyStarter" -> if (billing?.ready == true) requiresPlayPurchase(t) else session.buyStarter(debugReceipt("fake"), t)
            "buyRookie" -> if (billing?.ready == true) requiresPlayPurchase(t) else session.buyRookie(debugReceipt("fake"), t)
            "claimRookie" -> session.claimRookie(t)
            "buyItem" -> session.buyItem(a.optString("item"), t, quote())
            "watchAd" -> {
                val slot = a.optString("slot")
                val receipt = if (session.shop.passActive(session.state, t)) "pass-" + java.util.UUID.randomUUID()
                    else earnedAds().firstOrNull { it.second == slot }?.first ?: debugReceipt("fakead")
                session.watchAd(slot, receipt, t).also { paidAd = receipt }
            }
            "buyPass" -> if (billing?.ready == true) requiresPlayPurchase(t) else session.buyPass(a.optString("kind"), debugReceipt("fake"), t)
            // what pays must be said outright: 1 = star tickets, 0 = data
            "premium" -> if (a.optString("voucher") !in setOf("0", "1")) """{"ok":false,"reason":"star_requote"}"""
                else session.premium(a.optString("app"), a.optString("voucher") == "1", t,
                    a.optString("targetStar").toIntOrNull(), quote())
            "rankForStar" -> session.rankForStar(a.optString("app"), a.optString("quoteId"), t)
            "buyDeckUpgrade" -> session.buyDeckUpgrade(a.optString("id"), a.optString("rank").toIntOrNull() ?: -1,
                a.optString("n").toIntOrNull() ?: 0, a.optString("run"), t)
            "startMutationTrial" -> session.startMutationTrial(a.optString("app"), t)
            "researchMutation" -> session.researchMutation(a.optString("app"), t)
            "assignPrestigeStar" -> session.assignPrestigeStar(generation(), a.optString("id"), a.optString("app"), t)
            "assignPrestigeMutation" -> session.assignPrestigeMutation(generation(), a.optString("grade").toIntOrNull() ?: 0, a.optString("app"), t)
            "claimMissions" -> session.claimMissions(t)
            "claimAll" -> session.claimAll(t)
            "claimOpening" -> session.claimOpening(t)
            "attend" -> session.attend(t)
            "drill" -> session.tapDrill(t)
            "upgradeN" -> session.upgradeN(a.optString("app"), a.optString("n", "1"), t)
            "deckPreview" -> session.deckPreview(deckApps())
            "setDeck" -> session.setDeck(deckApps(), t)
            "buyBackup" -> session.buyBackup(a.optString("item"), t)
            "buyPro" -> session.buyPro(a.optString("app"), t)
            "claimBook" -> session.claimBook(a.optInt("at"), t)
            "buyCosmetic" -> session.buyCosmetic(a.optString("id"), t)
            "equipCosmetic" -> session.equipCosmetic(a.optString("id"), t)
            "buyEvent" -> session.buyEvent(a.optString("card"), t)
            "buyAssist" -> session.buyAssist(a.optString("item"), t)
            "dnd" -> session.dnd(t)
            "setCards" -> session.setCards(a.optString("cards").split(",").filter { it.isNotBlank() }, t)
            // 12/18: Miru bond in the saved account (core caps hearts / dare rewards); saved by changesState below
            "claimMiruDare" -> session.claimMiruDare(t)
            "profile" -> session.profile(t)
            "wearProfile" -> session.wearProfile(a.optString("picture").takeIf { a.has("picture") }, a.optString("frame").takeIf { a.has("frame") }, t)
            "buyPicture" -> session.buyPicture(a.optString("id"), t)
            "recordMiruBond" -> session.recordMiruBond(a.optString("event"), t)
            else -> "{}"
        }
        val changesState = when (method) {
            "snapshot", "hint", "panel", "drill", "bm", "meta", "profile", "info", "deckPreview", "resumeBatteryGoal", "syncPlan" -> false
            else -> true
        }
        val replied = SystemClock.elapsedRealtime()
        val firstDepleted = method == "swipe" && firstDepletedBefore == null &&
            session.saveState().account.firstBatteryDepletedAtMs != null
        when {
            // miru-scene-triggers §1: a reply that carries miruScenes is written to disk before the page sees it,
            // so killing the app right after the scene cannot replay it. Snapshots count too (season, event, thanks).
            out.contains("\"miruScenes\"") -> save()
            firstDepleted -> save()
            previousPassDay != session.state.account.passDay -> save()
            method == "swipe" || method == "fever" -> queueProgressSave()
            method == "dungeon" && a.optString("op") == "move" && !out.contains("\"result\"") -> queueProgressSave()   // a move that ends the run pays: that one is written at once
            changesState -> save()   // before the fever check: a purchase that ends a fever is still a purchase
            previousFever != session.state.feverUntil -> queueProgressSave()
        }
        paidAd?.let(::forgetAd)   // only now that the save holds what it paid
        if (heldAway > 0 && (method == "challengeEnd" || method == "contestEnd")) payHeldReturn(t)
        if (firstDepleted) MiruReminders.log(context, "first_depleted", MiruReminderKind.Energy)
        if (debugTransactions && method in PROFILED_CALLS) {
            val duration = SystemClock.elapsedRealtime() - replied
            android.util.Log.d("BridgeSlow", "phase call=$method wait=$waited reply=${replied - replyStarted} save=$duration main=${onMainThread()}")
        }
        out
    }

    private fun cloudUpgradeSelection(args: JSONObject): CloudUpgradeSelection? {
        val item = CloudItem.entries.firstOrNull { it.name == args.optString("id") } ?: return null
        val rank = args.optString("rankAfter").toIntOrNull() ?: return null
        val paid = args.optString("paidGb").toBigIntegerOrNull() ?: return null
        val wallet = args.optString("gbAfterSync").toBigIntegerOrNull() ?: return null
        val cost = args.optString("costGb").toBigIntegerOrNull() ?: return null
        return CloudUpgradeSelection(args.optString("run"), item, rank, paid, wallet, cost)
    }

    /** Set by MainActivity: the rewarded-ad host, billing, sign-in and a way to call back into the page. */
    var ads: Ads? = null
    var js: ((String) -> Unit)? = null
    @Volatile var webReady: (() -> Unit)? = null

    @JavascriptInterface
    fun ready() { webReady?.invoke() }
    var activity: ComponentActivity? = null
    var billing: Billing? = null
    var account: Account? = null
        set(value) {
            field = value
            // a new game because the save was unreadable: the next backup must ask before it replaces the one in the cloud
            if (opened == SaveCodec.RecoverySource.UNREADABLE) value?.forgetCloud()
        }
    private val signingIn = java.util.concurrent.atomic.AtomicBoolean(false)
    /** While a sign-in is out to KakaoTalk / the Google sheet, coming back is not "returning to the game". */
    val isSigningIn get() = signingIn.get()
    /** Reload the page after the save was replaced by the cloud copy. */
    var reload: (() -> Unit)? = null
    private var cloudPending: Account.Cloud? = null
    private val offlineForPage = ArrayDeque<String>()

    @JavascriptInterface
    fun takeOffline(): String = synchronized(lock) {
        val payout = offlineForPage.removeFirstOrNull()
        if (payout != null && debugTransactions) android.util.Log.d("OfflineReturn", "WebView read settlement")
        payout.orEmpty()
    }

    private fun cb(fn: String, vararg args: Any?) {
        val a = args.joinToString(",") { v -> when (v) { null -> "null"; is String -> JSONObject.quote(v); is Boolean, is Number -> v.toString(); is JSONObject -> v.toString(); else -> JSONObject.quote(v.toString()) } }
        js?.invoke("window.$fn && window.$fn($a)")
    }

    // ---- Play Billing: the page asks, Play charges, the core grants once per claim id
    /** Called by [Billing] for every paid one-time purchase. The save is on disk before Billing may consume it. */
    fun grant(p: Billing.Product, claim: String): WebSession.PurchaseUpdate = synchronized(lock) {
        if (closed) return WebSession.PurchaseUpdate(granted = false, settled = false)   // no longer saving: the next activity finds it with [Billing.restore]
        session.grantPurchase(p.playId, claim, now()).also {
            if (it.settled) save()
            trackGrant(p.coreId, it.granted)
        }
    }

    /** Once a day, and only for a save with something in it: purchases of the guest days move to the account, refunds are taken back. */
    fun checkPurchases() {
        val act = activity ?: return
        val acc = account?.takeIf { it.enabled && BuildConfig.SERVER_BILLING } ?: return
        act.lifecycleScope.launch {
            runCatching { acc.adoptGuests() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            val today = now() / 86_400_000L
            if (prefs.getLong("refundDay", -1L) == today || !synchronized(lock) { session.refundable }) return@launch
            val claims = runCatching { acc.refunds() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() ?: return@launch
            prefs.edit().putLong("refundDay", today).apply()
            val undone = synchronized(lock) { session.refundPurchases(claims).also { if (it > 0) save() } }
            if (undone > 0) cb("onRefund", undone)
        }
    }

    private fun trackGrant(product: String, ok: Boolean) {
        // purchase_granted: verified and saved by the core; first = this install's first successful grant
        val first = ok && !prefs.getBoolean("paidOnce", false)
        if (first) prefs.edit().putBoolean("paidOnce", true).apply()
        Telemetry.event("purchase_granted", JSONObject().put("product", product).put("outcome", if (ok) "granted" else "refused").put("first", first).put("renewal", false).toString())
    }

    fun deferPlayPassDaily(defer: Boolean) = synchronized(lock) {
        deferPlayDaily = defer
        session.deferPlayPassDaily(defer)
    }

    fun reconcilePlayPass(product: Billing.Product?, receipt: String?, expiry: Long, renews: Boolean): Boolean {
        val result = synchronized(lock) {
            playPassProof = PlayPassProof(product?.coreId, receipt, expiry, renews)
            session.reconcilePlayPass(product?.coreId, receipt, expiry, now(), manageLegacy = !debugTransactions, renews = renews).also {
                if (it.changed) save()
                if (it.granted && product != null) trackGrant(product.coreId, true)
            }
        }
        if (debugTransactions && result.changed) {
            android.util.Log.d("PlayPass", "Verified Play pass: ${product?.coreId ?: "none"}")
        }
        if (result.changed && !result.granted) cb("onPassChanged")
        return result.granted
    }

    /** {ready, prices: {playId: "₩5,500"}} — the page shows store prices when billing is up. */
    @JavascriptInterface
    fun store(): String = JSONObject().put("ready", billing?.ready == true).put("prices", billing?.prices() ?: JSONObject()).toString()

    /** Buy a Play product; answer: window.onPurchase(id, ok, reason). */
    @JavascriptInterface
    fun purchase(id: String, playId: String) {
        val act = activity; val b = billing
        if (act == null || b == null) return cb("onPurchase", id, false, "unavailable")
        act.runOnUiThread { b.buy(act, playId) { ok, reason -> cb("onPurchase", id, ok, reason) } }
    }

    // ---- account: Google / Kakao sign-in, cloud save, deletion
    @JavascriptInterface
    fun account(): String = (account?.status() ?: JSONObject().put("enabled", false)).toString()

    /** provider google|kakao; answer: window.onAccount(id, ok, reason, info). reason "conflict" carries both saves. */
    @JavascriptInterface
    fun signIn(id: String, provider: String) {
        val act = activity ?: return cb("onAccount", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled } ?: return cb("onAccount", id, false, "unavailable", null)
        // one flow at a time: a second Kakao/Google flow on top of a running one cancels it (the "bounce" testers saw)
        if (!signingIn.compareAndSet(false, true)) return cb("onAccount", id, false, "busy", null)
        act.lifecycleScope.launch {
            try {
                // the provider sheet itself has no limit (the player may be typing a password); the server part does
                if (provider == "kakao") acc.signInKakao(act) else acc.signInGoogle(act)
                kotlinx.coroutines.withTimeout(30_000) { afterSignIn(id, acc) }
            } catch (e: CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) cb("onAccount", id, false, "error", JSONObject().put("type", "Timeout")) else throw e
            } catch (e: Exception) {
                val cancel = e.javaClass.simpleName.contains("Cancel") || (e.message ?: "").contains("cancel", true)
                android.util.Log.w("Account", "sign-in $provider failed: ${e.javaClass.simpleName} ${e.message}")
                cb("onAccount", id, false, if (cancel) "cancel" else "error", JSONObject().put("type", e.javaClass.simpleName))
            } finally { signingIn.set(false) }
        }
    }

    private suspend fun afterSignIn(id: String, acc: Account) {
        val cloud = runCatching { acc.download() }.getOrNull()
        val (local, level, fresh) = synchronized(lock) { Triple(uploadCopy(acc), session.state.level,
            session.state.level <= 2 && session.state.swipes < 30 && session.saveState().account.creditsBought == 0L) }   // something was paid for here: ask first
        when {
            cloud == null -> { acc.goOnFrom(null); send(acc, local, level); cb("onAccount", id, true, "uploaded", JSONObject(acc.status().toString())) }
            fresh -> { useCloud(cloud); cb("onAccount", id, true, "restored", JSONObject(acc.status().toString())) }
            else -> {
                cloudPending = cloud
                cb("onAccount", id, true, "conflict", twoSaves(acc, level, cloud))
            }
        }
    }

    /** Call inside the lock. What was bought so far belongs to the account this copy goes to. */
    private fun uploadCopy(acc: Account): String {
        acc.uid?.let(session::ownPurchases)
        return SaveCodec.encode(session.saveState(), legacyMiruCloud = true)
    }

    private fun twoSaves(acc: Account, level: Int, cloud: Account.Cloud) = JSONObject(acc.status().toString())
        .put("local", JSONObject().put("level", level)).put("cloud", JSONObject().put("level", cloud.level).put("savedAt", cloud.savedAt))

    /** Uploads the save. When another phone was there first, the page asks which game to keep and nothing is lost until then. */
    private suspend fun send(acc: Account, save: String, level: Int): Boolean = try { acc.upload(save, level) } catch (e: Account.Elsewhere) {
        cloudPending = e.cloud
        cb("onCloudConflict", twoSaves(acc, level, e.cloud))
        false
    }

    /** After a "conflict": keep this phone's game (upload it) or take the cloud one (replace and reload). */
    @JavascriptInterface
    fun resolveSave(choice: String) {
        val acc = account ?: return
        val act = activity ?: return
        val cloud = cloudPending; cloudPending = null
        act.lifecycleScope.launch {
            if (choice == "cloud" && cloud != null) useCloud(cloud)
            else {
                if (cloud != null) acc.goOnFrom(cloud)
                val (save, lv) = synchronized(lock) {
                    val dropped = cloud?.let { runCatching { SaveCodec.decode(it.save) }.getOrNull() }; val uid = acc.uid
                    if (dropped != null && uid != null && session.carryPurchases(dropped, uid, now()) > 0) save()
                    uploadCopy(acc) to session.state.level
                }
                send(acc, save, lv)
            }
        }
    }

    private fun useCloud(cloud: Account.Cloud) {
        val st = runCatching { SaveCodec.decode(cloud.save) }.getOrNull() ?: return
        reminders.foreground()
        clock.savedElsewhere()
        account?.goOnFrom(cloud)
        val uid = account?.uid
        synchronized(lock) {
            val dropped = session.saveState()
            session = WebSession(state = st, now = now()); tune(session)
            if (uid != null) session.carryPurchases(dropped, uid, now())
            save()
        }
        billing?.restore()   // Play says again which pass is running
        reload?.invoke()
    }

    @JavascriptInterface
    fun signOut(): String { reminders.foreground(); account?.signOut(); synchronized(lock) { session.bindWeeklyAccount(null) }; return account() }  // weekly rewards stop binding to the old account

    /** Two taps in the page, then here: server data and the Firebase user go; this phone keeps playing as a guest. */
    @JavascriptInterface
    fun deleteAccount(id: String) {
        val act = activity ?: return
        val acc = account ?: return cb("onAccount", id, false, "unavailable", null)
        act.lifecycleScope.launch {
            val uid = acc.uid
            try { acc.deleteAccount(); reminders.clearSave(); if (uid != null) { synchronized(lock) { session.releaseWeeklyAccount(uid) }; save() }; cb("onAccount", id, true, "deleted", JSONObject(acc.status().toString())) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onAccount", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /** A ranked run opened on the server: the daily challenge ("daily") or the weekly contest ("contest"). */
    private class RankedRun(val kind: String, val uid: String, val runId: String, val period: Long)
    private var rankedRun: RankedRun? = null
    private val rankPrefs get() = context.getSharedPreferences("rank-pending", 0)

    /** The page calls this just before a ranked start. Without an answer the run still plays, only unranked. */
    @JavascriptInterface
    fun rankBegin(id: String, kind: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled } ?: return cb("onRank", id, false, "guest", null)
        val uid = acc.uid ?: return cb("onRank", id, false, "guest", null)
        val contest = kind == "contest"
        synchronized(lock) { rankedRun = null }
        act.lifecycleScope.launch {
            try {
                val r = acc.beginRun(if (contest) "beginContest" else "beginWeeklyL1")
                val ok = r.optBoolean("ok") && acc.uid == uid
                if (ok) synchronized(lock) {
                    rankedRun = RankedRun(if (contest) "contest" else "daily", uid, r.getString("runId"), r.getLong(if (contest) "week" else "utcDay"))
                }
                cb("onRank", id, ok, if (ok) "ok" else r.optString("reason", "refused"), JSONObject().put("left", r.optInt("left", 0)))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { cb("onRank", id, false, "error", null) }
        }
    }

    /** Keeps the finished run until the server takes it. */
    private fun rememberRun(kind: String, output: String) {
        val run = rankedRun ?: return
        rankedRun = null
        val r = JSONObject(output)
        val period = if (kind == "contest") r.optLong("week", -1) else r.optLong("utcDay", -1)
        val moves = r.optJSONArray(if (kind == "contest") "moves" else "rankMoves")
        if (run.kind != kind || account?.uid != run.uid || !r.optBoolean("ok") || period != run.period || moves == null) return
        val next = JSONObject().put("uid", run.uid).put("runId", run.runId).put("moves", moves)
            .put("points", r.optInt(if (kind == "contest") "points" else "weeklyPoints")).put("titleId", r.optString("titleId"))
            .put("build", r.optString("build"))
        rankPrefs.edit().putString(kind, next.toString()).apply()
    }

    @JavascriptInterface
    fun rankSubmitL1(id: String) = rankSubmitRun(id, "daily")

    @JavascriptInterface
    fun rankSubmitRun(id: String, kind: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled } ?: return cb("onRank", id, false, "guest", null)
        val uid = acc.uid ?: return cb("onRank", id, false, "guest", null)
        val raw = rankPrefs.getString(kind, null) ?: return cb("onRank", id, false, "none", null)
        val claim = runCatching { JSONObject(raw) }.getOrNull()?.takeIf { it.optString("uid") == uid } ?: return cb("onRank", id, false, "none", null)
        act.lifecycleScope.launch {
            try {
                val reason = acc.submitRun(if (kind == "contest") "submitContest" else "submitWeeklyL1",
                    claim.getString("runId"), claim.getInt("points"), claim.optString("titleId"), claim.getJSONArray("moves"),
                    claim.optString("build"))
                // settled either way, except while another send of the same run is still being checked
                if (reason != "processing") synchronized(lock) {
                    if (rankPrefs.getString(kind, null) == raw) rankPrefs.edit().remove(kind).apply()
                }
                if (reason == null && kind == "contest") reminders.contestPlayed(now())
                cb("onRank", id, reason == null, reason ?: "ok", null)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { cb("onRank", id, false, "error", null) }
        }
    }

    /**
     * Weekly ranking reward: reads the server-written settlement for this account (weekly/{board}/results/{uid},
     * owner-read-only, written by Functions settleWeekly) and grants it through the core once per account and week.
     * The page never names the tier itself; it only asks to claim a board.
     */
    @JavascriptInterface
    fun rankClaim(id: String, board: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled && it.uid != null } ?: return cb("onRank", id, false, "guest", null)
        act.lifecycleScope.launch {
            try {
                // capture the uid before the lookup: a sign-out or account switch while it is in flight must not pay the old account
                val uid = acc.uid ?: return@launch cb("onRank", id, false, "guest", null)
                val r = acc.weeklyResult(board) ?: return@launch cb("onRank", id, false, "none", null)
                val tier = r.optString("tier")
                val pieces = WeeklyTier.entries.firstOrNull { it.id == tier }?.pieces ?: 0
                // core contract (api-changes v1.7): bind the save to this account (refused if it belongs to another), then grant with the captured uid
                val out = synchronized(lock) {
                    if (!session.bindWeeklyAccount(uid)) null else session.grantWeekly(board, tier, now(), uid)
                } ?: return@launch cb("onRank", id, false, "other_account", null)
                val res = JSONObject(out)
                val ok = res.optBoolean("ok")
                if (ok) save()
                cb("onRank", id, ok, if (ok) "ok" else "claimed", JSONObject().put("tier", tier).put("pieces", pieces).put("state", res.optJSONObject("state")))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onRank", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    @JavascriptInterface
    fun rankResult(id: String, board: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled && it.uid != null } ?: return cb("onRank", id, false, "guest", null)
        act.lifecycleScope.launch {
            try { cb("onRank", id, true, "ok", acc.weeklyResult(board)) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onRank", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /** Weekly rankings: answers come back as window.onRank(id, ok, reason, json). board = "<ISO week>-L1" (daily) or "-C1" (contest). */
    @JavascriptInterface
    fun rankTop(id: String, board: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled } ?: return cb("onRank", id, false, "unavailable", null)
        act.lifecycleScope.launch {
            try { cb("onRank", id, true, "ok", acc.topWeekly(board, synchronized(lock) { session.rankLeague() })) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onRank", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /** The contest's record board: points won by swiping in one run, everyone in one list. [before] = last week's board, for its first three. */
    @JavascriptInterface
    fun rankGained(id: String, board: String, before: String) {
        val act = activity ?: return cb("onRank", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled } ?: return cb("onRank", id, false, "unavailable", null)
        act.lifecycleScope.launch {
            try { cb("onRank", id, true, "ok", acc.topGained(board, before)) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onRank", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /**
     * Profile and friends: window.onSocial(id, ok, reason, json). [argsJson] = {do, code?, name?, picture?, frame?, board?, id?}.
     * Batteries are paid from the server's totals in its own answer, saved before the page hears of them.
     */
    @JavascriptInterface
    fun social(id: String, argsJson: String) {
        val act = activity ?: return cb("onSocial", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled && it.uid != null } ?: return cb("onSocial", id, false, "guest", null)
        val a = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
        val args = SOCIAL_FIELDS.filter(a::has).associateWith { a.optString(it) }
        act.lifecycleScope.launch {
            try {
                val uid = acc.uid
                val r = acc.social(args)
                if (r.has("day") && uid != null && acc.uid == uid) {
                    val paid = synchronized(lock) {
                        // one save, one account: another person signing in on this phone is not paid into this save
                        if (!session.bindWeeklyAccount(uid)) null else session.settleSocial(r.optJSONObject("taken")?.optLong("day") ?: 0, r.optJSONObject("taken")?.optInt("n") ?: 0,
                            r.optInt("invited"), r.optBoolean("inviter"), now()).also { if (JSONObject(it).optBoolean("ok")) save() }
                    }
                    paid?.let { r.put("paid", JSONObject(it)) }
                }
                cb("onSocial", id, r.optBoolean("ok"), r.optString("reason", "ok"), r)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onSocial", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /** A short note to the developer; the server takes three a day. Answer: window.onSocial(id, ok, reason, json). */
    @JavascriptInterface
    fun sendFeedback(id: String, kind: String, text: String) {
        val act = activity ?: return cb("onSocial", id, false, "unavailable", null)
        val acc = account?.takeIf { it.enabled && it.uid != null } ?: return cb("onSocial", id, false, "guest", null)
        act.lifecycleScope.launch {
            try {
                val r = acc.sendFeedback(kind, text.take(300), synchronized(lock) { session.state.level }, com.graviton94.notificationcleaner.BuildConfig.VERSION_NAME.take(40))
                cb("onSocial", id, r.optBoolean("ok"), r.optString("reason", "ok"), r)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { cb("onSocial", id, false, "error", JSONObject().put("type", e.javaClass.simpleName)) }
        }
    }

    /** The phone's own share sheet, for a friend code. Text only, no link of the page's choosing. */
    @JavascriptInterface
    fun shareText(text: String) {
        val act = activity ?: return
        act.runOnUiThread {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text.take(300))
            runCatching { act.startActivity(android.content.Intent.createChooser(send, null)) }
        }
    }

    @Volatile private var backingUp = false
    private var backedUp: GameState? = null
    private var backedUpAt = 0L

    /** Cloud backup of the save while signed in (MainActivity: on pause and every quarter of an hour), only when it changed. */
    fun backup() {
        if (!clock.confirmed) return checkTime()   // another phone must never get dates from a wrong clock
        val acc = account ?: return
        val uid = acc.uid ?: return
        val snapshot = synchronized(lock) { session.ownPurchases(uid); session.saveState() }
        val at = SystemClock.elapsedRealtime()
        if (backingUp || snapshot == backedUp || backedUpAt > 0 && at - backedUpAt < BACKUP_GAP_MS) return
        activity?.lifecycleScope?.launch {
            backingUp = true
            try {
                val save = withContext(Dispatchers.IO) { SaveCodec.encode(snapshot, legacyMiruCloud = true) }
                if (acc.uid == uid && send(acc, save, snapshot.level)) { backedUp = snapshot; backedUpAt = at }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { android.util.Log.w("Account", "backup failed: ${e.javaClass.simpleName}") }
            finally { backingUp = false }
        }
    }

    /** The page of a game whose save could not be read: looks at the cloud now, and onCloudConflict asks which game to keep. */
    @JavascriptInterface
    fun findCloudSave() { if (opened == SaveCodec.RecoverySource.UNREADABLE) backup() }

    /** Page asks for a rewarded ad; the answer comes back as window.onAdResult(id, earned, reason). */
    @JavascriptInterface
    fun showAd(id: String) {
        val q = JSONObject.quote(id)
        val a = ads ?: return run { js?.invoke("window.onAdResult && window.onAdResult($q, false, 'none')") }
        // ad_impression comes from the SDK's own callback; the attempt id is 'ad-<slot>-<time>' from the page
        val slot = id.split('-').getOrNull(1) ?: ""
        a.show({ Telemetry.event("ad_impression", JSONObject().put("slot", slot).put("attempt_id", id).toString()) }, { rememberAd(slot) }) { earned, reason ->
            js?.invoke("window.onAdResult && window.onAdResult($q, $earned, ${JSONObject.quote(reason)})")
        }
    }

    /** Rewards AdMob confirmed and the game has not paid yet: receipt → slot. On disk, because the ad covers the game and Android may close the game under it. */
    private val adPrefs = context.getSharedPreferences("ad-pending", 0)
    private var leftoverAds = earnedAds()
    private fun earnedAds(): List<Pair<String, String>> = adPrefs.all.mapNotNull { (receipt, slot) -> (slot as? String)?.let { receipt to it } }
    private fun rememberAd(slot: String) { adPrefs.edit().putString("ad-" + java.util.UUID.randomUUID(), slot).commit() }
    private fun forgetAd(receipt: String) { if (!closed && adPrefs.contains(receipt)) adPrefs.edit().remove(receipt).commit() }

    /** Pays ads watched in a run of the app that ended before the page could ask. Before a new return replaces the offer they were for. */
    private fun payLeftoverAds(t: Long) {
        val ads = leftoverAds
        leftoverAds = emptyList()
        for ((receipt, slot) in ads) { session.watchAd(slot, receipt, t); save(); forgetAd(receipt) }
    }

    /** The phone's language for the page's first start. */
    @JavascriptInterface
    fun lang(): String = java.util.Locale.getDefault().toLanguageTag()

    /** Settings › 광고 개인정보 설정: the UMP privacy options form. */
    @JavascriptInterface
    fun adPrivacy() { ads?.showPrivacy() }

    /** Analytics event from the page (no-op without Firebase). */
    @JavascriptInterface
    fun log(name: String, paramsJson: String) = Telemetry.event(name, paramsJson)

    @JavascriptInterface
    fun buzz(ms: Int) {
        runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(ms.toLong().coerceIn(5, 80), VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    /** One pulse with a strength (1..255) where the motor supports it: bursts hit harder as a chain climbs. */
    @JavascriptInterface
    fun buzzAmp(ms: Int, amp: Int) {
        val v = vibrator ?: return
        val a = if (v.hasAmplitudeControl()) amp.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        runCatching { v.vibrate(VibrationEffect.createOneShot(ms.toLong().coerceIn(5, 120), a)) }
    }

    /** A rhythm from the page, [on, off, on, ...] in ms (heartbeat, jackpot, wave), instead of one flat pulse. */
    @JavascriptInterface
    fun buzzPattern(json: String) {
        val v = vibrator ?: return
        val ms = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return
        val on = (0 until minOf(ms.length(), 12)).map { ms.optLong(it).coerceIn(0, 400) }
        if (on.isEmpty()) return
        val timings = longArrayOf(0) + on.toLongArray()  // waveform starts with an off segment
        val amps = IntArray(timings.size) { i -> if (i % 2 == 1) VibrationEffect.DEFAULT_AMPLITUDE else 0 }
        runCatching { v.vibrate(if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amps, -1) else VibrationEffect.createWaveform(timings, -1)) }
    }

    private var inForeground = false
    private var offlineSettlementPending = false

    fun beginResume(settle: Boolean, wall: Long) = synchronized(lock) {
        deferPlayPassDaily(true)
        offlineSettlementPending = session.canSettleOffline(awaySinceDeparture(settle, wall))
    }

    private fun awaySinceDeparture(settle: Boolean, wall: Long): Long {
        val lastWall = prefs.getLong("wall", 0L)
        return if (lastWall <= 0 || inForeground || !settle) 0L else clock.away(lastWall, wall)
    }

    /** Settle the return and queue the complete payout before the page can ask for a short-return quote. */
    fun resume(settle: Boolean, wall: Long): Boolean = synchronized(lock) {
        deferPlayPassDaily(false)
        offlineSettlementPending = false
        val away = awaySinceDeparture(settle, wall)
        inForeground = true
        payLeftoverAds(wall)
        val left = prefs.getLong("wall", 0L)
        val unpaid = session.unpaidAway(away, left, wall)
        if (unpaid >= session.offlineMinimumMs && !session.canSettleOffline(unpaid)) {
            heldAway = unpaid
            inForeground = false   // the departure clock stays where it is until this return is paid
            return@synchronized false
        }
        if (session.canSettleOffline(unpaid)) {
            val result = session.offline(unpaid, wall, left)
            if (debugTransactions) android.util.Log.d("OfflineReturn", "Settled ${away}ms, paid ${JSONObject(result).optString("paidShort")}")
            save()
            offlineForPage.addLast(result)
            true
        } else {
            recordDepartureClock(wall)
            false
        }
    }

    /** Away time of a return that found a daily or contest run open. It is paid when that run ends. */
    private var heldAway = 0L

    private fun payHeldReturn(t: Long) {
        val result = session.offline(heldAway, t, prefs.getLong("wall", 0L))
        heldAway = 0L
        inForeground = true
        save()
        offlineForPage.addLast(result)
        cb("onOfflineReady")
    }

    fun pause() = synchronized(lock) {
        if (heldAway > 0) heldAway = 0L else recordDepartureClock()
        inForeground = false
        queueProgressSave()
    }

    /** Purchases, grants and other durable operations flush the latest state before returning. */
    fun save(): Unit = synchronized(lock) {
        val request = SaveRequest(session.saveState(), ++saveRevision, SystemClock.elapsedRealtime())
        persist(request)
        lastRequestedState = request.state
        if (inForeground) recordDepartureClock()
    }

    /** Swipes queue immutable state. A newer durable write can overtake a queued ordinary save. */
    private fun queueProgressSave() {
        val state = session.saveState()
        if (lastRequestedState === state || saveWorker.isShutdown) return
        lastRequestedState = state
        pendingSave = SaveRequest(state, ++saveRevision, SystemClock.elapsedRealtime())
        if (inForeground) recordDepartureClock()
        if (!saveWorkerQueued) {
            saveWorkerQueued = true
            saveWorker.execute {
                while (true) {
                    val request = synchronized(lock) {
                        val latest = pendingSave
                        pendingSave = null
                        if (latest == null) saveWorkerQueued = false
                        latest
                    } ?: break
                    runCatching { persist(request) }.onFailure {
                        synchronized(lock) { if (lastRequestedState === request.state) lastRequestedState = null }
                        android.util.Log.w("BridgeSlow", "Could not save progress: ${it.javaClass.simpleName}")
                    }
                }
            }
        }
    }

    private fun persist(request: SaveRequest) {
        val started = SystemClock.elapsedRealtime()
        val encoded = SaveCodec.encode(request.state, checked = true).toByteArray(Charsets.UTF_8)
        val ready = SystemClock.elapsedRealtime()
        synchronized(LocalGameSave.lock) {
            if (closed || request.revision <= lastWrittenRevision) return
            val stream = disk.startWrite()
            try {
                stream.write(encoded)
                disk.finishWrite(stream)
                lastWrittenRevision = request.revision
            } catch (error: Exception) {
                disk.failWrite(stream)
                throw error
            }
            if (SystemClock.elapsedRealtime() - keptAt >= KEEP_EVERY_MS) {
                keptAt = SystemClock.elapsedRealtime()
                val wipe = wipes
                runCatching { saveWorker.execute { LocalGameSave.keep(disk) { !closed && wipe == wipes } } }   // refused while closing
            }
        }
        if (debugTransactions) android.util.Log.d("BridgeSlow",
            "phase persist queue=${started - request.queuedAt} encode=${ready - started} disk=${SystemClock.elapsedRealtime() - ready} main=${onMainThread()}")
    }

    private fun wipeSave() {
        pendingSave = null
        lastRequestedState = null
        synchronized(LocalGameSave.lock) {
            lastWrittenRevision = ++saveRevision
            wipes++
            LocalGameSave.wipe(disk)
        }
        adPrefs.edit().clear().apply()
        offlineForPage.clear()
        rankedRun = null
        heldAway = 0L
    }

    /** Waits for the last queued save, so a new activity reads it, and then keeps late calls of this one off the file. */
    fun close() {
        synchronized(lock) { saveWorker.shutdown() }
        runCatching { saveWorker.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS) }
        synchronized(lock) { synchronized(LocalGameSave.lock) { closed = true } }
    }

    private fun onMainThread() = Looper.myLooper() == Looper.getMainLooper()

    private companion object {
        val PROFILED_CALLS = setOf("swipe", "snapshot", "panel", "bm", "meta")
        private val SOCIAL_FIELDS = listOf("do", "code", "name", "picture", "frame", "board", "id")
        /** The rules refuse a second write within 30 seconds. */
        const val BACKUP_GAP_MS = 60_000L
        /** The most a broken save can cost, while the game stays open. */
        const val KEEP_EVERY_MS = 5 * 60_000L
    }

    private fun recordDepartureClock(wall: Long = now()) {
        prefs.edit().putLong("wall", wall).apply()
    }
}
