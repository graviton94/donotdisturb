package com.graviton94.notificationcleaner

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import com.graviton94.notificationcleaner.core.MiruReminderKind
import com.graviton94.notificationcleaner.platform.Account
import com.graviton94.notificationcleaner.platform.MiruReminders
import com.graviton94.notificationcleaner.platform.Ads
import com.graviton94.notificationcleaner.platform.Billing
import com.graviton94.notificationcleaner.platform.Telemetry
import com.graviton94.notificationcleaner.platform.Tuning

/**
 * The game screen is the approved FX demo page (assets/game) running the real core engine through [GameBridge] (22 §0).
 * Served from https://appassets.androidplatform.net so fonts, icons and fetch() behave like on the web.
 */
class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var bridge: GameBridge
    private var firstFrameReady = false
    private var removeSplashView: (() -> Unit)? = null
    private var currentInsets: WindowInsetsCompat? = null
    private var lastInsetsScript: String? = null
    private var pendingResume: Runnable? = null
    private var reminderRequest: Pair<String, MiruReminderKind>? = null
    private val reminderPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val (id, kind) = reminderRequest ?: return@registerForActivityResult
        reminderRequest = null
        bridge.completeMiruPermission(id, kind, if (granted) "granted" else "denied")
    }

    internal fun requestMiruPermission(id: String, kind: MiruReminderKind) {
        val notifications = requireNotNull(getSystemService(NotificationManager::class.java))
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            bridge.completeMiruPermission(id, kind, if (notifications.areNotificationsEnabled()) "granted" else "unavailable")
            return
        }
        if (reminderRequest != null || isFinishing) {
            bridge.completeMiruPermission(id, kind, "unavailable")
            return
        }
        reminderRequest = id to kind
        runCatching { reminderPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }.onFailure {
            reminderRequest = null
            bridge.completeMiruPermission(id, kind, "unavailable")
        }
    }


    private val splashTimeout = Runnable {
        Log.w("GameLaunch", "WebView did not signal ready before the splash timeout")
        finishSplash()
    }

    private fun finishSplash() {
        firstFrameReady = true
        web.removeCallbacks(splashTimeout)
        removeSplashView?.invoke()
        removeSplashView = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { view ->
                if (firstFrameReady) view.remove() else removeSplashView = view::remove
            }
        }
        val transparentLightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentLightBar, navigationBarStyle = transparentLightBar)
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        Telemetry.init(applicationContext)
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        WebView.setWebContentsDebuggingEnabled(debuggable)
        val testQuery = if (debuggable && intent.getBooleanExtra("balance_smoke", false)) "?auto=0" else ""
        bridge = GameBridge(applicationContext)
        bridge.reminderOpened(intent?.getStringExtra(MiruReminders.DESTINATION))
        val oldRequest = savedInstanceState?.getString("miruPermissionRequest")
        val oldKind = savedInstanceState?.getString("miruPermissionKind")
        MiruReminderKind.entries.firstOrNull { it.id == oldKind }?.let { kind ->
            if (oldRequest != null) reminderRequest = oldRequest to kind
        }
        bridge.deferPlayPassDaily(true)
        Tuning.init(applicationContext)
        bridge.applyTuning(Tuning.launchJson())
        Tuning.refresh()
        val ads = Ads(this)
        bridge.ads = ads
        bridge.activity = this
        bridge.account = Account(applicationContext).also { it.warmUp() }
        val billing = Billing(applicationContext, bridge::now, bridge::grant, bridge::reconcilePlayPass,
            bridge.account?.takeIf { it.enabled && BuildConfig.SERVER_BILLING })
        bridge.billing = billing
        billing.onReady = { web.post { web.evaluateJavascript("window.onStore && window.onStore()", null) } }
        billing.onLateGrant = { web.post { web.evaluateJavascript("window.onPurchase && window.onPurchase('late', true, 'restored')", null) } }
        billing.onOtherAccount = { web.post { web.evaluateJavascript("window.onPurchase && window.onPurchase('late', false, 'other')", null) } }
        val assets = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this).apply {
            val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            setBackgroundColor(if (night) Color.rgb(13, 9, 7) else Color.rgb(238, 241, 247))
            settings.javaScriptEnabled = true
            settings.textZoom = 100   // the layout is drawn for one text size: the phone's large-text setting would push words out of their boxes
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // The page themes itself from prefers-color-scheme (system day/night); never let WebView auto-darken it.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
            isHapticFeedbackEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            addJavascriptInterface(bridge, "Game")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    lastInsetsScript = null
                    sendInsets()
                }
                // Everything the page needs ships with the app. Nothing from outside may load next to the Game bridge.
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    if (request.url.host == PAGE_HOST || request.url.scheme !in setOf("http", "https")) assets.shouldInterceptRequest(request.url)
                    else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
                // privacy policy / terms links open in the browser, the game page stays in the app
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.scheme == "https" && request.url.host == PAGE_HOST) return false
                    if (request.url.scheme == "https") runCatching { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)) }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.e("GamePage", "${m.message()} @${m.sourceId()}:${m.lineNumber()}")
                    return true
                }
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(web) { _, insets ->
            currentInsets = insets
            sendInsets()
            insets
        }
        setContentView(web)
        ViewCompat.requestApplyInsets(web)
        bridge.webReady = {
            web.post {
                lastInsetsScript = null
                sendInsets()
                if (!firstFrameReady) {
                    if (debuggable) Log.d("GameLaunch", "WebView loading screen ready")
                    finishSplash()
                }
            }
        }
        // Fallback only: phones signal in about a second; a cold software-GL emulator can take over 10 s.
        web.postDelayed(splashTimeout, 20_000)
        web.loadUrl("https://$PAGE_HOST/assets/game/index.html" + testQuery)
        bridge.js = { script -> web.post { web.evaluateJavascript(script, null) } }
        // Back closes the page's top layer (dialog, sheet, shade); on the bare board the page asks for a second press.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("window.onBack ? String(window.onBack()) : 'false'") { r ->
                    if (r?.trim('"') == "true") return@evaluateJavascript
                    isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true
                }
            }
        })

        bridge.reload = { web.post { web.reload() } }
        ads.start(testEea = debuggable && intent.getBooleanExtra("consent_eea", false))
        billing.start()
    }

    private fun sendInsets() {
        val insets = currentInsets ?: return
        val visible = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val status = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
        val pixels = listOf(visible.top, visible.bottom, visible.left, visible.right, status).joinToString(",")
        val code = "(function(){if(window.setInsets){var d=window.devicePixelRatio||1;" +
            "window.setInsets.apply(null,[$pixels].map(function(px){return px/d;}));}})()"
        if (lastInsetsScript == code) return
        lastInsetsScript = code
        web.evaluateJavascript(code, null)
    }

    override fun onResume() {
        super.onResume()
        val wall = bridge.now()
        val elapsed = SystemClock.elapsedRealtime()
        val settle = !bridge.isSigningIn
        bridge.beginResume(settle, wall)
        web.onResume()
        val complete = object : Runnable {
            override fun run() {
                if (pendingResume !== this) return
                pendingResume = null
                web.removeCallbacks(this)
                // the moment of the return, read again: the network may have corrected the clock meanwhile
                if (bridge.resume(settle, bridge.now() - (SystemClock.elapsedRealtime() - elapsed))) notifyOfflineReady()
            }
        }
        pendingResume = complete
        // Reconcile ownership before settling away bonuses when Play responds promptly.
        web.postDelayed(complete, 2_500)
        bridge.billing?.restore(complete::run) ?: complete.run()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::web.isInitialized) notifyOfflineReady()
    }

    private fun notifyOfflineReady() {
        web.post { web.evaluateJavascript("window.onOfflineReady && window.onOfflineReady()", null) }
    }

    private val backupTick = object : Runnable {
        override fun run() { bridge.backup(); web.postDelayed(this, BACKUP_EVERY_MS) }
    }

    override fun onStart() {
        super.onStart()
        bridge.beginReminderForeground()
        bridge.checkTime()
        bridge.checkPurchases()
        web.postDelayed(backupTick, BACKUP_EVERY_MS)
    }

    override fun onStop() {
        web.removeCallbacks(backupTick)
        bridge.beginReminderBackground()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        bridge.reminderOpened(intent.getStringExtra(MiruReminders.DESTINATION))
        web.post { web.evaluateJavascript("window.onMiruReminderOpened && window.onMiruReminderOpened()", null) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        reminderRequest?.let { (id, kind) ->
            outState.putString("miruPermissionRequest", id)
            outState.putString("miruPermissionKind", kind.id)
        }
    }

    override fun onPause() {
        pendingResume?.run()
        bridge.pause()
        bridge.backup()
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        bridge.webReady = null
        bridge.close()
        finishSplash()
        bridge.billing?.close()
        web.destroy()
        super.onDestroy()
    }

    private companion object {
        const val PAGE_HOST = "appassets.androidplatform.net"
        /** Every write is a whole save and is paid for; the phone itself keeps every change at once. */
        const val BACKUP_EVERY_MS = 15 * 60_000L
    }
}
