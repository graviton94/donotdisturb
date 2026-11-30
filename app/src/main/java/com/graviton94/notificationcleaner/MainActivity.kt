package com.graviton94.notificationcleaner

import android.annotation.SuppressLint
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
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import com.graviton94.notificationcleaner.platform.Account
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

    private val splashTimeout = Runnable { finishSplash() }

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
        enableEdgeToEdge()
        Telemetry.init(applicationContext)
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        WebView.setWebContentsDebuggingEnabled(debuggable)
        val testQuery = if (debuggable && intent.getBooleanExtra("balance_smoke", false)) "?auto=0" else ""
        bridge = GameBridge(applicationContext)
        bridge.deferPlayPassDaily(true)
        Tuning.init(applicationContext)
        bridge.applyTuning(Tuning.launchJson())
        Tuning.refresh()
        val ads = Ads(this)
        bridge.ads = ads
        bridge.activity = this
        bridge.account = Account(applicationContext).also { it.warmUp() }
        val billing = Billing(applicationContext, bridge::grant, bridge::reconcilePlayPass)
        bridge.billing = billing
        billing.onReady = { web.post { web.evaluateJavascript("window.onStore && window.onStore()", null) } }
        billing.onLateGrant = { web.post { web.evaluateJavascript("window.onPurchase && window.onPurchase('late', true, 'restored')", null) } }
        val assets = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this).apply {
            val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            setBackgroundColor(if (night) Color.rgb(13, 9, 7) else Color.rgb(238, 241, 247))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            // The page themes itself from prefers-color-scheme (system day/night); never let WebView auto-darken it.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
            isHapticFeedbackEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            addJavascriptInterface(bridge, "Game")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    lastInsetsScript = null
                    sendInsets()
                    if (!firstFrameReady) {
                        view.evaluateJavascript("Boolean(document.getElementById('boot') && window.setInsets)") { ready ->
                            if (ready == "true") view.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    if (firstFrameReady) return
                                    if (debuggable) Log.d("GameLaunch", "First WebView frame ready")
                                    finishSplash()
                                }
                            })
                        }
                    }
                }
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = assets.shouldInterceptRequest(request.url)
                // privacy policy / terms links open in the browser, the game page stays in the app
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.host == "appassets.androidplatform.net") return false
                    runCatching { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)) }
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
        web.postDelayed(splashTimeout, 6_000)
        web.loadUrl("https://appassets.androidplatform.net/assets/game/index.html" + testQuery)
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
        ads.start()
        billing.start()
        // The board draws its own phone chrome (clock, battery = game battery), so the real bars stay out of the way.
        updateSystemBars()
    }

    private fun updateSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isInMultiWindowMode) show(WindowInsetsCompat.Type.systemBars())
            else hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun sendInsets() {
        val insets = currentInsets ?: return
        val type = WindowInsetsCompat.Type.displayCutout() or
            (if (isInMultiWindowMode) WindowInsetsCompat.Type.systemBars() else 0)
        // Transient bars overlay immersive content. Only persistent bars change the board layout.
        val visible = insets.getInsets(type)
        val status = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
        val pixels = listOf(visible.top, visible.bottom, visible.left, visible.right, status).joinToString(",")
        val code = "(function(){if(window.setInsets){var d=window.devicePixelRatio||1;" +
            "window.setInsets.apply(null,[$pixels].map(function(px){return px/d;}));}})()"
        if (lastInsetsScript == code) return
        lastInsetsScript = code
        web.evaluateJavascript(code, null)
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (::web.isInitialized) {
            updateSystemBars()
            ViewCompat.requestApplyInsets(web)
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        val wall = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val settle = !bridge.isSigningIn
        bridge.deferPlayPassDaily(true)
        val complete = object : Runnable {
            override fun run() {
                if (pendingResume !== this) return
                pendingResume = null
                web.removeCallbacks(this)
                bridge.deferPlayPassDaily(false)
                bridge.resume(settle, wall, elapsed)?.let { result ->
                    bridge.enqueueOffline(result)
                    notifyOfflineReady()
                }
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
        override fun run() { bridge.backup(); web.postDelayed(this, 3 * 60_000L) }
    }

    override fun onStart() { super.onStart(); web.postDelayed(backupTick, 3 * 60_000L) }
    override fun onStop() { web.removeCallbacks(backupTick); super.onStop() }

    override fun onPause() {
        pendingResume?.run()
        bridge.pause()
        bridge.backup()
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        finishSplash()
        bridge.billing?.close()
        web.destroy()
        super.onDestroy()
    }
}
