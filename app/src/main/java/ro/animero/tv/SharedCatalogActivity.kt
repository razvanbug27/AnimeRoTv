package ro.animero.tv

import android.app.UiModeManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.runtime.mutableStateOf
import org.json.JSONTokener
import android.app.ActivityManager
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.speech.RecognizerIntent
import android.util.Rational
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.InputDevice
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * The published site is the single source of truth for the catalog and player UI.
 * The original native catalog remains available when the site cannot be reached.
 */
class SharedCatalogActivity : ComponentActivity() {
    private val site = "https://razvanbug27.github.io/AnimeRoTv/"
    private lateinit var root: FrameLayout
    private lateinit var browser: WebView
    private lateinit var errorPanel: LinearLayout
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var previousSystemUi = 0
    private var cursorLayer: TvCursorView? = null
    private var cursorActive = false
    private var cursorX = 0f
    private var cursorY = 0f
    private val cursorCommand = "animerotv://cursor"
    private val cursorHandler = Handler(Looper.getMainLooper())
    private var cursorWatchRunning = false
    private var cursorWatchGeneration = 0
    private var externalPlayerOpen = false
    private var nativeHome: ComposeView? = null
    private var nativeVisible = false
    private var bootPanel: LinearLayout? = null
    private val bootTimeout = Runnable { showBootRecovery() }
    private var nativeScanRunning = false
    private var nativeScanBusy = false
    private var nativeGeneration = 0
    private var nativeLastJson = ""
    private val nativeData = mutableStateOf(NativeCatalogSnapshot())
    private val nativeProfiles = mutableStateOf<NativeProfilesSnapshot?>(null)
    private var nativeProfileBusy = false
    private val nativeProfileMessage = mutableStateOf("")
    private var nativeProfileClassic = false
    private val nativeDetail = mutableStateOf<NativeTitle?>(null)
    private val detailData = mutableStateOf<TvDetailData?>(null)
    private val detailMessage = mutableStateOf("")
    private val detailWorking = mutableStateOf(false)
    private var detailToken = 0
    private var detailHandoff = false
    private val nativeQuery = mutableStateOf("")
    private val nativePage = mutableStateOf("Acasă")
    private val nativeScan = Runnable { scanNativeHome() }
    // The classic WebView catalog is the only supported TV home.
    private val nativeEnabled: Boolean get() = false
    private val nativeProfilesEnabled: Boolean get() = isTv
    private var browserDead = false
    private var introPreloaded = false
    private var nativePort: WebMessagePort? = null
    private var bridgeReady = false
    private var directMediaOpen = false
    private val handledMediaKeys = mutableSetOf<Pair<Int, Int>>()
    private val handledColorKeys = mutableSetOf<Pair<Int, Int>>()
    private val colorActions = listOf("Dezactivat", "Catalog", "Lista mea", "Caută", "Setări rapide", "Setări complete")
    private var lastMediaSeek = 0L
    private var pipRequested = false
    private var exitDialog: android.app.Dialog? = null
    private var settingsPanel: ComposeView? = null
    private var firstLaunchPanel: ComposeView? = null
    private var quickSettings = false
    private var updateChecking = false
    private var updateDownloading = false
    @Volatile private var cancelUpdateDownload = false
    private var downloadedUpdate: java.io.File? = null
    private var checkedUpdateAvailable = false
    private var updateCenter: android.app.AlertDialog? = null
    private var lastOfficialRelease: OfficialTvRelease? = null
    private var updateStatus = "Nicio verificare în această sesiune."
    private var updateInfoView: TextView? = null
    private var ambientGeneration = 0
    private var updateLastAttempt = 0L
    private val remoteActions = listOf("Catalog", "Lista mea", "Anime Ambient", "Setări rapide", "Setări complete", "Caută", "Dezactivat")
    private var heldOk: KeyEvent? = null
    private var lastRemoteActivity = 0L
    private var lastRemoteKey = "Nicio comandă în această sesiune"
    private val fluidModes = listOf("Adaptiv", "Performanță", "Ultra Smooth")
    private var ambientPanel: ComposeView? = null
    private var ambientWakeKey = -1
    private val settingRevision = mutableStateOf(0)
    private val focusRevision = mutableStateOf(0)
    private val focusBookmarks = mutableMapOf<String, TvFocusBookmark>()
    private val ambientTimer = Runnable { showAmbient(false) }
    private val nativePrefs by lazy { getSharedPreferences("atv_native_settings", MODE_PRIVATE) }
    private val versionName: String get() = packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
    private val cursorIdle = Runnable { cursorLayer?.alpha = 0f }
    private val cursorWatch = Runnable { checkExternalPlayer() }
    private var introPlayer: ExoPlayer? = null
    private var introView: PlayerView? = null
    private var introDone = false
    private val introHandler = Handler(Looper.getMainLooper())
    private val introTimeout = Runnable { finishTvIntro() }
    private val tvPage get() = site + "index.html?mode=tv&nativeIntro=1"

    private val isTv: Boolean
        get() = (getSystemService(UI_MODE_SERVICE) as UiModeManager).currentModeType ==
            Configuration.UI_MODE_TYPE_TELEVISION

    private fun isSite(uri: Uri): Boolean {
        val path = uri.path.orEmpty()
        return uri.scheme == "https" && uri.host == "razvanbug27.github.io" &&
            uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            (path == "/AnimeRoTv" || path.startsWith("/AnimeRoTv/"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isTv) nativePrefs.edit().remove("nativeUi").apply()
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        browser = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isFocusableInTouchMode = true
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(true)
                // Allow the site's startup intro to play on mobile and TV WebViews.
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                cacheMode = WebSettings.LOAD_DEFAULT
                if (isTv) userAgentString = userAgentString + " AnimeRoTvCursor/1 AnimeRoTvNative/2"
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.toString() == cursorCommand) {
                        if (request.isForMainFrame && isTv && browser.url?.let { isSite(Uri.parse(it)) } == true) {
                            setCursorActive(true)
                        }
                        return true
                    }
                    return if (request.isForMainFrame) !isSite(request.url)
                    else request.url.scheme !in listOf("https", "about", "blob", "data")
                }

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    // Legacy callback cannot establish the requesting frame. Use the
                    // native MENU key on old WebView versions instead of accepting it.
                    return !isSite(Uri.parse(url))
                }

                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    hideNativeHome()
                    nativeLastJson = ""
                    nativeProfiles.value = null
                    clearNativeDetail()
                    nativeProfileClassic = false
                    nativeGeneration++
                    nativeScanBusy = false
                    externalPlayerOpen = false
                    directMediaOpen = false
                    handledMediaKeys.clear()
                    handledColorKeys.clear()
                    closeNativePort()
                    setCursorActive(false)
                    if (isSite(Uri.parse(url))) {
                        errorPanel.visibility = View.GONE
                        if (nativeProfilesEnabled && introDone && introPlayer == null) showNativeBoot()
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (isTv && isSite(Uri.parse(url)) && errorPanel.visibility != View.VISIBLE) {
                        view.evaluateJavascript(TV_NAV, null)
                        applyFluidMode()
                        if (nativeProfilesEnabled) view.evaluateJavascript(PROFILE_PRESENTATION) {
                            if (nativeScanRunning) root.post { scanNativeHome() }
                        }
                        installNativeBridge(view)
                        if (introDone) checkTvUpdate(false)
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (view !== browser) return false
                    browserDead = true
                    hideNativeHome()
                    stopNativeScan()
                    stopCursorWatch()
                    closeNativePort()
                    setCursorActive(false)
                    fullscreenView?.let { root.removeView(it) }
                    fullscreenView = null
                    fullscreenCallback = null
                    root.removeView(view)
                    view.destroy()
                    releaseTvIntro()
                    val now = SystemClock.elapsedRealtime()
                    if (lastRendererRecovery == 0L || now - lastRendererRecovery > 60000L) {
                        lastRendererRecovery = now
                        recreate()
                    } else showError()
                    return true
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showError()
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (request.isForMainFrame && errorResponse.statusCode >= 400) showError()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean = false

                override fun onPermissionRequest(request: PermissionRequest) {
                    request.deny()
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (fullscreenView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    fullscreenView = view
                    fullscreenCallback = callback
                    previousSystemUi = window.decorView.systemUiVisibility
                    browser.visibility = View.GONE
                    root.addView(view, FrameLayout.LayoutParams(-1, -1))
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    view.requestFocus()
                    if (isTv && canUseCursor()) setCursorActive(true)
                    if (cursorActive) cursorLayer?.bringToFront()
                }

                override fun onHideCustomView() {
                    leaveFullscreen()
                }
            }
        }
        root.addView(browser, FrameLayout.LayoutParams(-1, -1))
        errorPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(17, 10, 14))
            visibility = View.GONE
            addView(TextView(context).apply {
                text = "AnimeRoTv nu este disponibil momentan."
                textSize = 18f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            addView(Button(context).apply {
                text = "Încearcă din nou"
                setOnClickListener {
                    if (browserDead) { recreate(); return@setOnClickListener }
                    errorPanel.visibility = View.GONE
                    if (nativeProfilesEnabled) showNativeBoot()
                    browser.loadUrl(if (isTv) tvPage else site)
                    if (bootPanel == null) browser.requestFocus()
                }
            })
            addView(Button(context).apply {
                text = "Catalog local"
                setOnClickListener { openLocalCatalog() }
            })
        }
        root.addView(errorPanel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        if (nativeProfilesEnabled) showNativeBoot()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (firstLaunchPanel != null) { finishFirstLaunch(null); return }
                if (ambientPanel != null) { hideAmbient(); return }
                if (settingsPanel != null) { closeNativeSettings(); return }
                if (nativeVisible) {
                    if (nativeProfiles.value != null) { closeNativeProfiles(); return }
                    if (nativeDetail.value != null) { closeNativeDetail(); return }
                    if (nativePage.value != "Acasă") { nativePage.value = "Acasă"; nativeQuery.value = ""; return }
                    confirmExit()
                    return
                }
                if (cursorActive) { setCursorActive(false); return }
                if (introPlayer != null) { finishTvIntro(); return }
                if (fullscreenView != null) {
                    leaveFullscreen()
                    return
                }
                if (browserDead || errorPanel.visibility == View.VISIBLE) {
                    confirmExit()
                    return
                }
                if (nativeDetail.value != null && canUsePage()) {
                    browser.evaluateJavascript("(function(){if(document.querySelector('#modal.open')&&typeof closeModal==='function'){closeModal();return true}return false})()") { scanNativeHome() }
                    return
                }
                browser.evaluateJavascript(
                    "(function(){if(window.atvDismissScreensaver?.())return true;if(window.atvHandleRemoteBack?.())return true;var opts=document.querySelector('#cinemaTvSettings:not([hidden])');if(opts){document.getElementById('cinemaSettings')?.click();return true}var p=document.querySelector('#atvStage.expanded');if(p){document.getElementById('atvExpand')?.click();return true}var m=document.getElementById('modal');if(m&&m.classList.contains('open')&&typeof closeModal==='function'){closeModal();return true}if(window.atvSyncClose?.())return true;if(window.atvCloseSmartSearch?.())return true;return false})()"
                ) { handled ->
                    if (handled != "true" && !isFinishing) {
                        if (browser.canGoBack()) browser.goBack() else confirmExit()
                    }
                }
            }
        })
        introDone = savedInstanceState?.getBoolean("tvIntroDone", false) == true
        if (isTv) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        if (isTv && !introDone) {
            startTvIntro()
        } else {
            if (savedInstanceState == null || browser.restoreState(savedInstanceState) == null) {
                browser.loadUrl(if (isTv) tvPage else site)
            }
            introDone = true
            if (!maybeShowFirstLaunch() && bootPanel == null) browser.requestFocus()
        }
    }

    private fun canUseCursor(): Boolean =
        isTv && !nativeVisible && !browserDead && ::browser.isInitialized && ::root.isInitialized &&
            ::errorPanel.isInitialized && errorPanel.visibility != View.VISIBLE &&
            introPlayer == null && browser.url?.let { isSite(Uri.parse(it)) } == true

    // Inspect only the first-party document. No access to third-party frame internals.
    private fun startCursorWatch() {
        if (!isTv || cursorWatchRunning) return
        cursorWatchRunning = true
        cursorWatchGeneration++
        cursorHandler.post(cursorWatch)
    }

    private fun stopCursorWatch() {
        cursorWatchRunning = false
        cursorWatchGeneration++
        cursorHandler.removeCallbacks(cursorWatch)
        externalPlayerOpen = false
    }

    private fun checkExternalPlayer() {
        if (!cursorWatchRunning || isDestroyed || isFinishing || browserDead) return
        val generation = cursorWatchGeneration
        if (!canUseCursor() || fullscreenView != null || browser.visibility != View.VISIBLE) {
            cursorHandler.postDelayed(cursorWatch, 1000L)
            return
        }
        browser.evaluateJavascript(
            "(function(){return !!document.querySelector('#modal.open #atvStage.expanded #atvScreen iframe')})()"
        ) { result ->
            if (!cursorWatchRunning || generation != cursorWatchGeneration || isDestroyed || isFinishing) return@evaluateJavascript
            val opened = result == "true" && canUseCursor()
            if (opened != externalPlayerOpen) {
                externalPlayerOpen = opened
                if (opened) setCursorActive(true) else setCursorActive(false)
            }
            cursorHandler.postDelayed(cursorWatch, if (bridgeReady) 4000L else if (externalPlayerOpen) 700L else 1000L)
        }
    }

    private fun showCursorTemporarily() {
        cursorLayer?.alpha = 1f
        cursorHandler.removeCallbacks(cursorIdle)
        cursorHandler.postDelayed(cursorIdle, nativePrefs.getInt("cursorIdle", 5) * 1000L)
    }

    private fun setCursorActive(enabled: Boolean) {
        if (enabled && !canUseCursor()) return
        if (!::root.isInitialized) return
        if (enabled == cursorActive) {
            if (enabled) showCursorTemporarily()
            return
        }
        cursorActive = enabled
        if (!enabled) {
            cursorHandler.removeCallbacks(cursorIdle)
            cursorLayer?.let { root.removeView(it) }
            cursorLayer = null
            return
        }
        cursorX = root.width / 2f
        cursorY = root.height / 2f
        cursorLayer = TvCursorView().also {
            root.addView(it, FrameLayout.LayoutParams(-1, -1))
            it.bringToFront()
        }
        showCursorTemporarily()
    }

    private inner class TvCursorView : View(this@SharedCatalogActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val leftHorn = Path().apply {
            moveTo(-0.88f, -0.37f)
            cubicTo(-1.30f, -0.88f, -1.11f, -1.54f, -0.50f, -1.86f)
            cubicTo(-0.82f, -1.35f, -0.78f, -1.08f, -0.36f, -0.92f)
            close()
        }
        init {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val radius = (width * .0095f).coerceIn(11f * d, 19f * d)
            canvas.save()
            // The centre dot is the exact click hotspot, not the horns.
            canvas.translate(cursorX, cursorY)
            canvas.scale(radius, radius)
            paint.style = Paint.Style.FILL
            paint.color = 0x16ff203c
            canvas.drawCircle(0f, 0f, 1.45f, paint)
            paint.color = 0x30ff203c
            canvas.drawCircle(0f, 0f, 1.22f, paint)
            fun horn() {
                paint.style = Paint.Style.FILL
                paint.color = 0xffe91c38.toInt()
                canvas.drawPath(leftHorn, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = .10f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = 0xff320c18.toInt()
                canvas.drawPath(leftHorn, paint)
            }
            horn()
            canvas.save()
            canvas.scale(-1f, 1f)
            horn()
            canvas.restore()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = .25f
            paint.color = 0xbaff203c.toInt()
            canvas.drawCircle(0f, 0f, 1.04f, paint)
            paint.strokeWidth = .12f
            paint.color = Color.WHITE
            canvas.drawCircle(0f, 0f, 1f, paint)
            paint.style = Paint.Style.FILL
            paint.color = 0xbbf51e3d.toInt()
            canvas.drawCircle(0f, 0f, .34f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(0f, 0f, .23f, paint)
            canvas.restore()

            val hint = "ONIKO CURSOR  •  Săgeți: mișcare  •  OK: click  •  Back: ieșire"
            paint.textSize = 14f * d
            val pad = 12f * d
            val baseline = 33f * d
            paint.color = 0xdd101014.toInt()
            canvas.drawRoundRect(RectF(pad, pad, (paint.measureText(hint) + pad * 3).coerceAtMost(width - pad), baseline + 9f * d), 8f*d, 8f*d, paint)
            paint.color = Color.WHITE
            canvas.drawText(hint, pad * 2, baseline, paint)
        }
    }

    private fun moveCursor(dx: Int, dy: Int, repeat: Int) {
        val sensitivity = nativePrefs.getInt("cursorSpeed", 2) / 2f
        val step = (root.width * .011f).coerceAtLeast(10f) * sensitivity * (1f + repeat.coerceAtMost(10) * .10f)
        cursorX = (cursorX + dx * step).coerceIn(0f, (root.width - 1).coerceAtLeast(0).toFloat())
        cursorY = (cursorY + dy * step).coerceIn(0f, (root.height - 1).coerceAtLeast(0).toFloat())
        showCursorTemporarily()
        cursorLayer?.invalidate()
    }

    private fun clickCursor() {
        // If the pointer has faded out, the first OK shows it without an accidental click.
        if (cursorLayer?.alpha == 0f) {
            showCursorTemporarily()
            return
        }
        showCursorTemporarily()
        val target = fullscreenView ?: browser
        val rootLocation = IntArray(2)
        val targetLocation = IntArray(2)
        root.getLocationOnScreen(rootLocation)
        target.getLocationOnScreen(targetLocation)
        val x = cursorX + rootLocation[0] - targetLocation[0]
        val y = cursorY + rootLocation[1] - targetLocation[1]
        if (x < 0 || y < 0 || x >= target.width || y >= target.height) return
        val now = SystemClock.uptimeMillis()
        // Deliver an ordinary local touch to the visible view, including embedded frames.
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, x, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { target.dispatchTouchEvent(event) } finally { event.recycle() }
        }
        cursorLayer?.bringToFront()
        cursorLayer?.invalidate()
    }

    private fun fluidMode(): String = nativePrefs.getString("fluidMode", "Adaptiv")?.takeIf { it in fluidModes } ?: "Adaptiv"

    private fun applyFluidMode() {
        val mode = fluidMode()
        val lowRam = (getSystemService(ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        val effective = when (mode) {
            "Performanță" -> "performance"
            "Ultra Smooth" -> "smooth"
            else -> if (lowRam) "performance" else "adaptive"
        }
        webAction("window.atvSetFluidMode?.(" + JSONObject.quote(effective) + ")")
    }

    private fun normalizeRemote(event: KeyEvent): KeyEvent {
        if (!isTv || event.action == KeyEvent.ACTION_MULTIPLE || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return event
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BACK
            else -> return event
        }
        return KeyEvent(event.downTime, event.eventTime, event.action, key, event.repeatCount,
            event.metaState, event.deviceId, event.scanCode, event.flags, event.source)
    }

    private fun mediaRemoteAction(key: Int): String? = when (key) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle"
        KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
        KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
        KeyEvent.KEYCODE_MEDIA_STOP -> "stop"
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD -> "forward"
        KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> "rewind"
        KeyEvent.KEYCODE_MEDIA_NEXT -> "next"
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "previous"
        else -> null
    }

    private fun remoteCommand(key: Int): String = mediaRemoteAction(key) ?: when (key) {
        KeyEvent.KEYCODE_DPAD_UP -> "Sus"
        KeyEvent.KEYCODE_DPAD_DOWN -> "Jos"
        KeyEvent.KEYCODE_DPAD_LEFT -> "Stânga"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "Dreapta"
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "OK"
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> "Înapoi"
        KeyEvent.KEYCODE_MENU -> "Meniu / cursor"
        KeyEvent.KEYCODE_SEARCH -> "Căutare"
        KeyEvent.KEYCODE_PROG_RED -> "Roșu: " + colorShortcut("red")
        KeyEvent.KEYCODE_PROG_GREEN -> "Verde: " + colorShortcut("green")
        KeyEvent.KEYCODE_PROG_YELLOW -> "Galben: " + colorShortcut("yellow")
        KeyEvent.KEYCODE_PROG_BLUE -> "Albastru: " + colorShortcut("blue")
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> "Cifră " + (key - KeyEvent.KEYCODE_0)
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> "Cifră " + (key - KeyEvent.KEYCODE_NUMPAD_0)
        else -> "Sistem / fără asociere"
    }

    private fun colorKey(key: Int): String? = when (key) {
        KeyEvent.KEYCODE_PROG_RED -> "red"
        KeyEvent.KEYCODE_PROG_GREEN -> "green"
        KeyEvent.KEYCODE_PROG_YELLOW -> "yellow"
        KeyEvent.KEYCODE_PROG_BLUE -> "blue"
        else -> null
    }

    private fun colorShortcut(color: String): String =
        nativePrefs.getString("remoteColor_" + color, "Dezactivat")?.takeIf { it in colorActions } ?: "Dezactivat"

    private fun colorContext(): Boolean = canUseCursor() && !nativeVisible && settingsPanel == null &&
        ambientPanel == null && firstLaunchPanel == null && bootPanel == null && nativeProfiles.value == null &&
        nativeDetail.value == null && !directMediaOpen && !externalPlayerOpen && fullscreenView == null &&
        exitDialog?.isShowing != true && updateCenter?.isShowing != true

    private fun dispatchColorShortcut(event: KeyEvent): Boolean {
        val color = colorKey(event.keyCode) ?: return false
        val identity = event.deviceId to event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (identity in handledColorKeys) return true
            if (event.repeatCount != 0 || !colorContext() || colorShortcut(color) == "Dezactivat") return false
            handledColorKeys.add(identity)
            return true
        }
        if (event.action != KeyEvent.ACTION_UP || !handledColorKeys.remove(identity)) return false
        if (event.isCanceled || !colorContext()) return true
        val action = colorShortcut(color)
        // Do not navigate away from profiles, details, search, or an active dialog.
        browser.evaluateJavascript("(function(){return !document.querySelector('#modal.open,#profiles:not([hidden]),dialog[open],#atvRemoteTest:not([hidden])')&&!(document.activeElement&&document.activeElement.matches('input,textarea,select,[contenteditable=true]'))})()") { allowed ->
            if (allowed == "true" && colorContext()) {
                when (action) {
                    "Setări rapide" -> showNativeSettings(true)
                    "Setări complete" -> showNativeSettings(false)
                    "Caută" -> webAction("window.atvOpenSmartSearch?.()")
                    "Catalog", "Lista mea" -> {
                        val selector = if (action == "Catalog") "#tvAll" else ".top nav a[href='#favorites']"
                        webAction("(function(){var a=document.querySelector(" + JSONObject.quote(selector) + ");if(a){a.click();a.focus({preventScroll:true})}})()")
                    }
                }
            }
        }
        return true
    }

    private fun remoteDiagnostic(raw: KeyEvent): String {
        val mapped = normalizeRemote(raw)
        val state = when {
            settingsPanel != null -> "Setări"
            fullscreenView != null || externalPlayerOpen -> "Player extern / cursor: " + cursorActive
            directMediaOpen -> "Player video direct"
            nativeVisible -> "Interfață nativă"
            else -> "Catalog WebView"
        }
        return "Platformă: Android TV / Google TV • API " + Build.VERSION.SDK_INT +
            "\nDispozitiv: " + (raw.device?.name ?: "necunoscut") +
            "\nKey: " + KeyEvent.keyCodeToString(raw.keyCode) +
            " (" + raw.keyCode + ") • Scan: " + raw.scanCode +
            "\nAcțiune: " + (if (raw.action == KeyEvent.ACTION_DOWN) "DOWN" else if (raw.action == KeyEvent.ACTION_UP) "UP" else "MULTIPLE") +
            " • Repetări: " + raw.repeatCount +
            "\nComandă asociată: " + remoteCommand(mapped.keyCode) +
            "\nCod normalizat: " + KeyEvent.keyCodeToString(mapped.keyCode) +
            "\nSursă: 0x" + raw.source.toString(16) +
            "\nStare: " + state
    }

    // Only the first-party expanded HTML5 player receives native media commands.
    // The web handler checks its live DOM again; third-party frames are never inspected.
    private fun dispatchDirectMedia(event: KeyEvent): Boolean {
        val action = mediaRemoteAction(event.keyCode) ?: return false
        val identity = event.deviceId to event.keyCode
        if (event.action == KeyEvent.ACTION_UP && handledMediaKeys.remove(identity)) return true
        if (event.action != KeyEvent.ACTION_DOWN || event.isCanceled || !isTv ||
            !directMediaOpen || externalPlayerOpen || fullscreenView != null ||
            settingsPanel != null || ambientPanel != null || firstLaunchPanel != null ||
            bootPanel != null || introPlayer != null || nativeVisible || !canUseCursor()) return false
        handledMediaKeys.add(identity)
        val seek = action == "forward" || action == "rewind"
        val now = SystemClock.uptimeMillis()
        if (event.repeatCount > 0 && (!seek || now - lastMediaSeek < 250L)) return true
        if (seek) lastMediaSeek = now
        webAction("(function(){var action=" + JSONObject.quote(action) +
            ";if(typeof window.atvHandleRemoteMedia==='function'){window.atvHandleRemoteMedia(action);return}" +
            "var s=document.querySelector('#modal.open #atvStage.expanded'),v=s&&s.querySelector('#atvScreen video');if(!v||s.querySelector('iframe'))return;" +
            "var click=function(id){var b=document.getElementById(id);if(b&&!b.disabled)b.click()};s.atvShowControls?.();" +
            "switch(action){case 'play':v.play().catch(function(){});break;case 'pause':v.pause();break;case 'toggle':if(v.paused)v.play().catch(function(){});else v.pause();break;" +
            "case 'forward':click('atvForward10');break;case 'rewind':click('atvBack10');break;case 'stop':click('atvExpand');break;" +
            "case 'next':case 'previous':var b=document.getElementById(action==='next'?'atvNext':'atvPrev');if(b&&!b.disabled){b.click();click('atvPlay')}break}})()")
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isTv && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) lastRemoteKey = remoteDiagnostic(event)
        val normalized = normalizeRemote(event)
        return dispatchRemoteEvent(normalized)
    }

    private fun dispatchRemoteEvent(event: KeyEvent): Boolean {
        if (firstLaunchPanel != null) {
            if (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_SEARCH) return true
            return super.dispatchKeyEvent(event)
        }
        if (ambientWakeKey == event.keyCode) {
            if (event.action == KeyEvent.ACTION_UP) ambientWakeKey = -1
            return true
        }
        if (ambientPanel != null && event.action == KeyEvent.ACTION_DOWN) {
            ambientWakeKey = event.keyCode
            hideAmbient()
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val now = SystemClock.uptimeMillis()
            if (event.repeatCount == 0 || now - lastRemoteActivity >= 500L) {
                lastRemoteActivity = now
                resetAmbientTimer()
            }
        }
        if (dispatchDirectMedia(event) || dispatchColorShortcut(event)) return true
        if (isTv && settingsPanel != null && event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) closeNativeSettings()
            return true
        }
        if (settingsPanel == null && nativeVisible && (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_SEARCH)) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (event.keyCode == KeyEvent.KEYCODE_MENU) {
                    if (event.eventTime - event.downTime >= 650L) showNativeSettings() else showNativeSettings(true)
                } else if (nativeProfiles.value == null && nativeDetail.value == null) startVoiceSearch()
            }
            return true
        }
        // Delay ordinary OK until release so a long press cannot also open the selected title.
        // Leave text input, profiles, details and all player controls entirely untouched.
        val okKey = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (!okKey && event.action == KeyEvent.ACTION_DOWN) heldOk = null
        if (okKey) {
            val pending = heldOk
            if (pending != null && pending.keyCode == event.keyCode) {
                if (event.action == KeyEvent.ACTION_UP) {
                    heldOk = null
                    if (!event.isCanceled && shortcutContext()) {
                        if (event.eventTime - pending.downTime >= 650L) runRemoteShortcut()
                        else {
                            super.dispatchKeyEvent(pending)
                            super.dispatchKeyEvent(event)
                        }
                    }
                }
                return true
            }
            if (shortcutContext() && remoteShortcut() != "Dezactivat" && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                heldOk = KeyEvent(event)
                return true
            }
        }
        if (settingsPanel != null || nativeVisible) return super.dispatchKeyEvent(event)
        if (isTv && canUseCursor() && event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (externalPlayerOpen || fullscreenView != null || cursorActive) {
                    setCursorActive(!cursorActive)
                    if (!cursorActive && externalPlayerOpen && fullscreenView == null) webAction("(function(){var s=document.querySelector('#atvStage.expanded');if(s){s.atvShowControls?.();(s.querySelector('#atvExternalNext:not([hidden])')||s.querySelector('#atvTvEnter:not(:disabled)')||s.querySelector('#atvExpand'))?.focus({preventScroll:true})}})()")
                }
                else if (event.eventTime - event.downTime >= 650L) showNativeSettings() else showNativeSettings(true)
            }
            return true
        }
        if (isTv && canUseCursor() && event.keyCode == KeyEvent.KEYCODE_SEARCH && !externalPlayerOpen) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) startVoiceSearch()
            return true
        }
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP
        val direction = event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        // MENU switches between the cursor and the D-pad toolbar in the web player.
        if (!cursorActive && direction && canUseCursor() && fullscreenView != null) {
            if (down) setCursorActive(true)
            if (!cursorActive) return true
        }
        if (!cursorActive) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) moveCursor(-1, 0, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) moveCursor(1, 0, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) moveCursor(0, -1, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) moveCursor(0, 1, event.repeatCount)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (up && !event.isCanceled) clickCursor()
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (up) setCursorActive(false)
            else -> return super.dispatchKeyEvent(event) // Physical volume and media keys stay native.
        }
        return true
    }

    private fun startTvIntro() {
        browser.visibility = View.INVISIBLE
        introPreloaded = true
        browser.loadUrl(tvPage)
        try {
            val p = ExoPlayer.Builder(this).build()
            introPlayer = p
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            p.volume = 1f
            val v = PlayerView(this).apply {
                player = p
                useController = false
                setBackgroundColor(Color.BLACK)
                isFocusable = true
                isFocusableInTouchMode = true
            }
            introView = v
            root.addView(v, FrameLayout.LayoutParams(-1, -1))
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            v.requestFocus()
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) finishTvIntro()
                }
                override fun onPlayerError(error: PlaybackException) { finishTvIntro() }
            })
            p.setMediaItem(MediaItem.fromUri("asset:///AnimeRoTv-Intro-Craciun-fara-watermark.mov"))
            p.prepare()
            p.playWhenReady = true
            introHandler.postDelayed(introTimeout, 60000L)
        } catch (_: Exception) { finishTvIntro() }
    }

    private fun releaseTvIntro() {
        introHandler.removeCallbacks(introTimeout)
        introView?.let { it.player = null; root.removeView(it) }
        introView = null
        introPlayer?.release()
        introPlayer = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun finishTvIntro() {
        if (introDone || isFinishing || isDestroyed) return
        introDone = true
        releaseTvIntro()
        if (browserDead) return
        if (!introPreloaded) browser.loadUrl(tvPage)
        if (maybeShowFirstLaunch()) return
        if (errorPanel.visibility == View.VISIBLE) { dismissNativeBoot(); errorPanel.getChildAt(1).requestFocus() }
        else if (nativeProfilesEnabled) showNativeBoot()
        else { browser.visibility = View.VISIBLE; browser.requestFocus() }
        if (nativeScanRunning) root.post { scanNativeHome() }
        if (canUsePage()) checkTvUpdate(false)
    }

    private fun maybeShowFirstLaunch(): Boolean {
        if (!isTv || nativePrefs.getBoolean("firstLaunchExperienceV1", false)) return false
        return showFirstLaunch()
    }

    private fun showFirstLaunch(): Boolean {
        if (!isTv || isFinishing || isDestroyed || firstLaunchPanel != null || introPlayer != null ||
            directMediaOpen || externalPlayerOpen || fullscreenView != null || browserDead || errorPanel.visibility == View.VISIBLE) return false
        hideAmbient(false)
        root.removeCallbacks(ambientTimer)
        dismissNativeBoot()
        setCursorActive(false)
        browser.visibility = View.INVISIBLE
        nativeHome?.visibility = View.INVISIBLE
        val panel = ComposeView(this)
        firstLaunchPanel = panel
        panel.setContent { NativeFirstLaunchScreen(initialMode = fluidMode(), onFinish = { finishFirstLaunch(it) }) }
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        panel.bringToFront()
        panel.requestFocus()
        return true
    }

    private fun finishFirstLaunch(mode: String?) {
        val panel = firstLaunchPanel ?: return
        firstLaunchPanel = null
        val edit = nativePrefs.edit().putBoolean("firstLaunchExperienceV1", true)
        if (mode != null && mode in fluidModes) edit.putString("fluidMode", mode)
        edit.apply()
        root.removeView(panel)
        panel.disposeComposition()
        applyFluidMode()
        if (browserDead || errorPanel.visibility == View.VISIBLE) {
            if (errorPanel.visibility == View.VISIBLE) errorPanel.getChildAt(1).requestFocus()
        } else if (nativeVisible) {
            nativeHome?.visibility = View.VISIBLE
            nativeHome?.requestFocus()
            focusRevision.value++
        } else {
            // Profile scan restores the correct surface; never create or change profiles here.
            browser.visibility = View.VISIBLE
            browser.requestFocus()
            if (nativeScanRunning) root.post { scanNativeHome() }
        }
        resetAmbientTimer()
        if (canUsePage()) checkTvUpdate(false)
    }

    private fun showNativeBoot() {
        if (!nativeProfilesEnabled || firstLaunchPanel != null || nativeVisible || browserDead || errorPanel.visibility == View.VISIBLE) return
        browser.visibility = View.INVISIBLE
        val panel = bootPanel ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(10, 10, 13))
            addView(TextView(context).apply {
                text = "AnimeRoTV"
                textSize = 34f
                setTextColor(Color.rgb(229, 30, 48))
                gravity = Gravity.CENTER
            })
            addView(TextView(context).apply {
                text = "Se pregătesc profilurile…"
                textSize = 16f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            root.addView(this, FrameLayout.LayoutParams(-1, -1))
            bootPanel = this
        }
        if (introView == null) {
            panel.bringToFront()
            root.removeCallbacks(bootTimeout)
            root.postDelayed(bootTimeout, 20000L)
        }
    }

    private fun showBootRecovery() {
        val panel = bootPanel ?: return
        if (nativeVisible || introPlayer != null || browserDead || panel.childCount > 2) return
        (panel.getChildAt(1) as TextView).text = "Profilurile se încarcă mai greu decât de obicei."
        val retry = Button(this).apply {
            text = "Reîncearcă"
            setOnClickListener {
                dismissNativeBoot()
                nativeLastJson = ""
                showNativeBoot()
                browser.reload()
            }
        }
        panel.addView(retry)
        panel.addView(Button(this).apply {
            text = "Închide aplicația"
            setOnClickListener { finish() }
        })
        retry.requestFocus()
    }

    private fun dismissNativeBoot() {
        root.removeCallbacks(bootTimeout)
        bootPanel?.let { root.removeView(it) }
        bootPanel = null
    }

    private fun openLocalCatalog() {
        startActivity(Intent(this, MainActivity::class.java))
    }

    private fun confirmExit() {
        if (isFinishing || isDestroyed) return
        if (isTv) {
            if (exitDialog?.isShowing == true) return
            heldOk = null
            root.removeCallbacks(ambientTimer)
            val previousFocus = currentFocus
            val dialog = createNativeExitDialog(this, onExit = { finish() })
            exitDialog = dialog
            dialog.setOnDismissListener {
                if (exitDialog === dialog) exitDialog = null
                if (!isFinishing && !isDestroyed) {
                    if (previousFocus?.isShown == true) previousFocus.requestFocus()
                    else if (nativeVisible) { nativeHome?.requestFocus(); focusRevision.value++ }
                    else if (!browserDead && browser.isShown) browser.requestFocus()
                    root.post { resetAmbientTimer() }
                }
            }
            dialog.show()
            configureNativeExitWindow(dialog)
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("AnimeRoTv")
            .setMessage("Închizi aplicația sau deschizi catalogul local?")
            .setPositiveButton("Închide") { _, _ -> finish() }
            .setNeutralButton("Catalog local") { _, _ -> openLocalCatalog() }
            .setNegativeButton("Continuă", null)
            .show()
    }

    private fun showError() {
        dismissNativeBoot()
        hideNativeHome()
        setCursorActive(false)
        errorPanel.visibility = View.VISIBLE
        if (firstLaunchPanel != null) firstLaunchPanel?.bringToFront()
        else errorPanel.getChildAt(1).requestFocus()
    }

    @Suppress("DEPRECATION")
    private fun leaveFullscreen() {
        val view = fullscreenView ?: return
        setCursorActive(false)
        root.removeView(view)
        fullscreenView = null
        browser.visibility = View.VISIBLE
        window.decorView.systemUiVisibility = previousSystemUi
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val callback = fullscreenCallback
        fullscreenCallback = null
        callback?.onCustomViewHidden()
        browser.requestFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("tvIntroDone", introDone)
        if (!browserDead && introPlayer == null) browser.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        heldOk = null
        super.onPause()
        if (detailWorking.value) { detailToken++; detailWorking.value = false; detailHandoff = false; detailMessage.value = "Reîncearcă operațiunea." }
        ambientGeneration++
        root.removeCallbacks(ambientTimer)
        hideAmbient(false)
        stopNativeScan()
        stopCursorWatch()
        setCursorActive(false)
        introPlayer?.pause()
        introHandler.removeCallbacks(introTimeout)
        if (!browserDead && !pipRequested && !(Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode)) browser.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (browserDead) return
        pipRequested = false
        browser.onResume()
        startCursorWatch()
        startNativeScan()
        resetAmbientTimer()
        if (isTv && introDone && canUsePage()) checkTvUpdate(false)
        introPlayer?.let { it.play(); introHandler.removeCallbacks(introTimeout); introHandler.postDelayed(introTimeout, 60000L) }
    }

    override fun onDestroy() {
        exitDialog?.setOnDismissListener(null)
        exitDialog?.dismiss()
        exitDialog = null
        cancelUpdateDownload = true
        updateCenter?.setOnDismissListener(null)
        updateCenter?.dismiss()
        updateCenter = null
        updateInfoView = null
        stopNativeScan()
        firstLaunchPanel?.let { root.removeView(it); it.disposeComposition() }
        firstLaunchPanel = null
        dismissNativeBoot()
        nativeHome?.disposeComposition()
        nativeHome?.let { root.removeView(it) }
        nativeHome = null
        stopCursorWatch()
        setCursorActive(false)
        if (introPlayer != null || introView != null) releaseTvIntro()
        leaveFullscreen()
        closeNativeSettings()
        hideAmbient(false)
        root.removeCallbacks(ambientTimer)
        closeNativePort()
        if (!browserDead) {
            browser.stopLoading()
            root.removeView(browser)
            browser.destroy()
        }
        super.onDestroy()
    }

    // A message port is delivered only to the allowlisted top-level origin, not to embedded players.
    private fun closeNativePort() {
        bridgeReady = false
        directMediaOpen = false
        nativePort?.let { runCatching { it.close() } }
        nativePort = null
    }

    private fun installNativeBridge(view: WebView) {
        if (browserDead || view !== browser || !canUsePage()) return
        closeNativePort()
        view.evaluateJavascript(NATIVE_BRIDGE) {
            if (!canUsePage() || view !== browser) return@evaluateJavascript
            runCatching {
                val ports = view.createWebMessageChannel()
                val port = ports[0]
                nativePort = port
                port.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(sender: WebMessagePort, message: WebMessage) {
                        if (nativePort !== sender || !canUsePage()) return
                        when (message.data) {
                            "external" -> {
                                bridgeReady = true
                                if (!externalPlayerOpen) { externalPlayerOpen = true; if (canUseCursor()) setCursorActive(true) }
                                directMediaOpen = false
                            }
                            "playing", "paused", "idle" -> {
                                bridgeReady = true
                                if (externalPlayerOpen) { externalPlayerOpen = false; setCursorActive(false) }
                                directMediaOpen = message.data != "idle"
                            }
                            "settings" -> if (canUseCursor() && !externalPlayerOpen && !directMediaOpen && fullscreenView == null) showNativeSettings(true)
                            "settings-full" -> if (canUseCursor() && !externalPlayerOpen && !directMediaOpen && fullscreenView == null) showNativeSettings(false)
                            "surface" -> { if (ambientPanel != null) hideAmbient(false); resetAmbientTimer(); if (nativeScanRunning) root.post { scanNativeHome() } }
                        }
                        if (introPlayer == null && fullscreenView == null) {
                            if (directMediaOpen || externalPlayerOpen || ambientPanel != null) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                        if (directMediaOpen || externalPlayerOpen) { hideAmbient(false); root.removeCallbacks(ambientTimer) }
                        else if (message.data == "idle") resetAmbientTimer()
                    }
                })
                view.postWebMessage(WebMessage("atv-native-port-v2", arrayOf(ports[1])), Uri.parse("https://razvanbug27.github.io"))
            }
        }
    }

    private fun canUsePage(): Boolean =
        !browserDead && !isDestroyed && !isFinishing && ::browser.isInitialized &&
            browser.url?.let { isSite(Uri.parse(it)) } == true

    private fun webAction(script: String) {
        if (canUsePage()) browser.evaluateJavascript(script, null)
    }

    private fun notifyNative(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun bookmarkFor(profile: String, page: String): TvFocusBookmark? {
        val key = profile + "|" + page
        return focusBookmarks[key] ?: runCatching {
            val value = nativePrefs.getString("focus|" + key, null) ?: return null
            val obj = JSONObject(value)
            TvFocusBookmark(obj.getInt("id"), obj.getString("shelf")).also { focusBookmarks[key] = it }
        }.getOrNull()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!::root.isInitialized || !::errorPanel.isInitialized) return
        if (hasFocus) resetAmbientTimer()
        else { heldOk = null; handledMediaKeys.clear(); handledColorKeys.clear(); ambientWakeKey = -1; ambientGeneration++; root.removeCallbacks(ambientTimer) }
    }

    private fun resetAmbientTimer() {
        if (!::root.isInitialized) return
        root.removeCallbacks(ambientTimer)
        ambientGeneration++
        if (firstLaunchPanel == null && isTv && introDone && canUsePage() && exitDialog?.isShowing != true && updateCenter?.isShowing != true &&
            nativeProfiles.value == null && nativeDetail.value == null && settingsPanel == null && ambientPanel == null && bootPanel == null &&
            nativePrefs.getBoolean("ambient", true) && !directMediaOpen && !externalPlayerOpen && fullscreenView == null &&
            introPlayer == null && hasWindowFocus() && errorPanel.visibility != View.VISIBLE) {
            root.postDelayed(ambientTimer, nativePrefs.getInt("ambientMinutes", 3).coerceIn(1, 30) * 60000L)
        }
    }

    private fun showAmbient(manual: Boolean) {
        if (firstLaunchPanel != null || !isTv || !introDone || exitDialog?.isShowing == true || updateCenter?.isShowing == true || !canUsePage() || nativeProfiles.value != null || nativeDetail.value != null || settingsPanel != null || ambientPanel != null ||
            directMediaOpen || externalPlayerOpen || fullscreenView != null || introPlayer != null || isFinishing || isDestroyed ||
            !hasWindowFocus() || (!manual && !nativePrefs.getBoolean("ambient", true))) return
        if (!nativeVisible) {
            val generation = ambientGeneration
            browser.evaluateJavascript("(function(){return !document.hidden&&!!document.querySelector('#profiles[hidden]')&&!!document.querySelector('#atvStartup[hidden]')&&!document.querySelector('#modal.open,#atvConnectMenu[open],#musicToggle.playing')&&!Array.from(document.querySelectorAll('audio,video')).some(function(x){return !x.paused&&!x.ended})})()") { allowed ->
                if (generation != ambientGeneration) return@evaluateJavascript
                if (allowed == "true" && canUsePage() && settingsPanel == null && ambientPanel == null && exitDialog?.isShowing != true && updateCenter?.isShowing != true && !directMediaOpen && !externalPlayerOpen && fullscreenView == null && introPlayer == null && hasWindowFocus() && (manual || nativePrefs.getBoolean("ambient", true))) {
                    webAction("window.atvDismissScreensaver?.()")
                    mountAmbient()
                } else if (manual) notifyNative("Deschide meniul principal pentru Anime Ambient.")
                else resetAmbientTimer()
            }
            return
        }
        mountAmbient()
    }

    private fun mountAmbient() {
        root.removeCallbacks(ambientTimer)
        val panel = ComposeView(this)
        ambientPanel = panel
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        panel.setContent { NativeAmbientScreen(
            nativePrefs.getString("ambientTheme", "Automat") ?: "Automat",
            nativePrefs.getBoolean("ambientSound", false),
            nativePrefs.getBoolean("ambientClock", true),
            nativePrefs.getBoolean("ambientMotion", true),
            onExit = { hideAmbient() }
        ) }
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        panel.requestFocus()
    }

    private fun hideAmbient(restore: Boolean = true) {
        val panel = ambientPanel ?: return
        ambientPanel = null
        if (!directMediaOpen && !externalPlayerOpen && fullscreenView == null && introPlayer == null) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root.removeView(panel)
        panel.disposeComposition()
        if (restore) {
            if (nativeVisible) { nativeHome?.requestFocus(); focusRevision.value++ }
            else if (!browserDead && ::browser.isInitialized) { browser.requestFocus(); webAction("window.atvDismissScreensaver?.()") }
            resetAmbientTimer()
        }
    }

    private fun closeNativeSettings(restoreFocus: Boolean = true) {
        val panel = settingsPanel ?: return
        settingsPanel = null
        quickSettings = false
        root.removeView(panel)
        panel.disposeComposition()
        if (restoreFocus) {
            if (nativeVisible) { nativeHome?.requestFocus(); focusRevision.value++ }
            else if (!browserDead && ::browser.isInitialized) browser.requestFocus()
            resetAmbientTimer()
        }
    }

    private fun shortcutContext(): Boolean = isTv && nativeVisible && settingsPanel == null && ambientPanel == null && nativeProfiles.value == null && nativeDetail.value == null && nativePage.value != "Caută" && !directMediaOpen && !externalPlayerOpen && fullscreenView == null && introPlayer == null

    private fun remoteShortcut(): String = nativePrefs.getString("remoteLongOk", "Setări rapide") ?: "Setări rapide"

    private fun runRemoteShortcut() {
        when (val action = remoteShortcut()) {
            "Catalog", "Lista mea", "Caută" -> { nativePage.value = action; nativeQuery.value = ""; focusRevision.value++ }
            "Anime Ambient" -> showAmbient(true)
            "Setări rapide" -> showNativeSettings(true)
            "Setări complete" -> showNativeSettings()
        }
    }

    private fun showNativeSettings(quick: Boolean = false) {
        if (!isTv || isFinishing || isDestroyed || firstLaunchPanel != null || settingsPanel != null || introPlayer != null) return
        hideAmbient(false)
        root.removeCallbacks(ambientTimer)
        val panel = ComposeView(this)
        settingsPanel = panel
        quickSettings = quick
        panel.setContent {
            val revision = settingRevision.value
            val speed = nativePrefs.getInt("cursorSpeed", 2)
            val idle = nativePrefs.getInt("cursorIdle", 5)
            val ambient = nativePrefs.getBoolean("ambient", true)
            val minutes = nativePrefs.getInt("ambientMinutes", 3)
            val fast = nativePrefs.getBoolean("fastScroll", true)
            val memory = nativePrefs.getBoolean("focusMemory", true)
            val theme = nativePrefs.getString("ambientTheme", "Automat") ?: "Automat"
            val sound = nativePrefs.getBoolean("ambientSound", false)
            val preview = nativePrefs.getBoolean("cinematicPreview", true)
            val autoUpdate = nativePrefs.getBoolean("autoUpdate", true)
            val rows = listOf(
                TvSetting("Project Fluid", "Mod de performanță", fluidMode(), "Adaptiv, Performanță sau Ultra Smooth", "fluidMode"),
                TvSetting("Project Fluid", "Ghid de bun venit", "Deschide", "Revezi configurarea inițială", "firstLaunch"),
                TvSetting("Redare", "Viteză cursor", listOf("Lent", "Normal", "Rapid")[(speed - 1).coerceIn(0, 2)], "Pentru playerul extern", "speed"),
                TvSetting("Redare", "Ascundere cursor", idle.toString() + " sec", "Timp de inactivitate", "idle"),
                TvSetting("Redare", "Mini-player PiP", "Deschide", "Doar pentru video direct compatibil", "pip"),
                TvSetting("Subtitrări", "Subtitrări video", "Română dacă există", "Disponibilitatea și sincronizarea depind de sursa video", "subtitleHelp"),
                TvSetting("Interfață", "Personalizează catalogul", "Deschide", "Alege ordinea secțiunilor pentru profilul curent", "customize"),
                TvSetting("Interfață", "Pornire automată Anime Ambient", if (ambient) "Activată" else "Dezactivată", "Numai în meniu, nu în player", "ambient"),
                TvSetting("Interfață", "După inactivitate", minutes.toString() + " min", "Alege 1, 3, 5, 10, 15 sau 30 de minute", "minutes"),
                TvSetting("Interfață", "Temă", theme, "Anotimpuri, Fuji și peisaje japoneze", "ambientTheme"),
                TvSetting("Interfață", "Ceas și dată", if (nativePrefs.getBoolean("ambientClock", true)) "Afișate" else "Ascunse", "Poziție schimbată periodic", "ambientClock"),
                TvSetting("Interfață", "Animații", if (nativePrefs.getBoolean("ambientMotion", true)) "Activate" else "Dezactivate", "Mișcare discretă sau imagine statică", "ambientMotion"),
                TvSetting("Interfață", "Sunet ambiental", if (sound) "Activat" else "Dezactivat", "Ambianță discretă, opțională", "ambientSound"),
                TvSetting("Interfață", "Previzualizare", "Deschide", "Ceas și peisaj animat", "preview"),
                TvSetting("Profiluri", "Schimbă profilul", "Deschide", "Selectează sau gestionează profilurile locale", "profiles"),
                TvSetting("Sync", "AnimeRoTV Sync", "Deschide", "Asociază dispozitive prin cod QR sau cod numeric", "sync"),
                TvSetting("Actualizări", "Verificare automată", if (autoUpdate) "Activată" else "Dezactivată", "O dată pe zi, din GitHub Releases", "autoUpdate"),
                TvSetting("Actualizări", "Update Center", "Deschide", "Versiune instalată, ultima versiune oficială și noutăți", "updateNow"),
                TvSetting("Telecomandă", "Test telecomandă", "Deschide", "Verifică butoanele primite de Android", "remoteTest"),
                TvSetting("Telecomandă", "Scurtături", "Ajutor", "Funcționează și fără taste colorate", "remoteHelp"),
                TvSetting("Telecomandă", "Tasta roșie", colorShortcut("red"), "OK schimbă asocierea pentru catalog", "color_red"),
                TvSetting("Telecomandă", "Tasta verde", colorShortcut("green"), "OK schimbă asocierea pentru catalog", "color_green"),
                TvSetting("Telecomandă", "Tasta galbenă", colorShortcut("yellow"), "OK schimbă asocierea pentru catalog", "color_yellow"),
                TvSetting("Telecomandă", "Tasta albastră", colorShortcut("blue"), "OK schimbă asocierea pentru catalog", "color_blue"),
                TvSetting("Sistem", "Diagnosticare", "Deschide", "Rețea, RAM și WebView", "diagnostics"),
                TvSetting("Sistem", "Curăță cache-ul", "Deschide", "Păstrează profilurile și istoricul", "cache"),
                TvSetting("Despre", "AnimeRoTV", versionName, "Android TV · Native Experience", "about")
            )
            val quickActions = setOf("fluidMode", "speed", "idle", "ambient", "minutes", "ambientTheme", "ambientSound", "preview", "updateNow")
            val navigationRows = if (canUsePage() && !externalPlayerOpen && !directMediaOpen && fullscreenView == null) listOf(
                TvSetting("Navigare rapidă", "Catalog", "›", "Toate animeurile", "goCatalog"),
                TvSetting("Navigare rapidă", "Lista mea", "›", "Favoritele profilului", "goFavorites"),
                TvSetting("Navigare rapidă", "Caută", "›", "Căutare după titlu", "goSearch"),
                TvSetting("Navigare rapidă", "Continuă vizionarea", "›", "Istoricul profilului", "goHistory")
            ) else emptyList()
            val quickRows = navigationRows + rows.filter { it.action in quickActions } + listOf(TvSetting("General", "Toate setările", "›", "Configurare completă", "full"), TvSetting("General", "Închide", "×", "Revino la ecranul curent", "close"))
            val onAction: (String) -> Unit = { action ->
                when (action) {
                    "fluidMode" -> {
                        val next = fluidModes[(fluidModes.indexOf(fluidMode()) + 1) % fluidModes.size]
                        nativePrefs.edit().putString("fluidMode", next).apply()
                        applyFluidMode()
                    }
                    "remoteTest" -> {
                        val previous = lastRemoteKey
                        closeNativeSettings()
                        val test = android.app.AlertDialog.Builder(this).setTitle("AnimeRoTV • Diagnostic telecomandă")
                            .setMessage("Apasă săgețile, OK sau tastele multimedia. BACK închide testul.\n\nUltima comandă: " + previous)
                            .setNegativeButton("Închide", null).create()
                        test.setOnKeyListener { _, key, event ->
                            if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_ESCAPE ||
                                key == KeyEvent.KEYCODE_HOME || key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN ||
                                key == KeyEvent.KEYCODE_VOLUME_MUTE || key == KeyEvent.KEYCODE_POWER) false
                            else {
                                if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) test.setMessage(remoteDiagnostic(event) + "\nBACK pentru închidere.")
                                true
                            }
                        }
                        test.show()
                    }
                    "subtitleHelp" -> { closeNativeSettings(); android.app.AlertDialog.Builder(this).setTitle("Subtitrări").setMessage("Alege subtitrările disponibile din playerul video. Limba și sincronizarea diferă în funcție de sursă.").setPositiveButton("OK", null).show() }
                    "profiles" -> { closeNativeSettings(); webAction("document.getElementById('profileSwitch')?.click()") }
                    "sync" -> { closeNativeSettings(); webAction("window.atvOpenSync?.()") }
                    "customize" -> { closeNativeSettings(); webAction("window.atvOpenCatalogCustomization?.()") }
                    "firstLaunch" -> { closeNativeSettings(); if (!showFirstLaunch()) notifyNative("Închide playerul pentru a deschide ghidul.") }
                    "full" -> { closeNativeSettings(false); showNativeSettings() }
                    "close" -> closeNativeSettings()
                    "cinematicPreview" -> nativePrefs.edit().putBoolean("cinematicPreview", !preview).apply()
                    "ambientTheme" -> nativePrefs.edit().putString("ambientTheme", ambientThemes[(ambientThemes.indexOf(theme) + 1) % ambientThemes.size]).apply()
                    "ambientSound" -> nativePrefs.edit().putBoolean("ambientSound", !sound).apply()
                    "autoUpdate" -> { nativePrefs.edit().putBoolean("autoUpdate", !autoUpdate).apply(); if (!autoUpdate) { updateLastAttempt = 0L; checkTvUpdate(false) } }
                    "updateNow" -> { closeNativeSettings(); showUpdateCenter() }
                    "remoteHelp" -> { closeNativeSettings(); android.app.AlertDialog.Builder(this).setTitle("Scurtături telecomandă").setMessage("OK: deschide selecția. MENU scurt (dacă există): setări rapide; MENU lung: setări complete. Setările rapide sunt accesibile și din secțiunea Setări a interfeței clasice. SEARCH: căutare vocală. În player, MENU păstrează controlul cursorului.").setPositiveButton("OK", null).show() }
                    "remoteLongOk" -> { val next = (remoteActions.indexOf(remoteShortcut()) + 1) % remoteActions.size; nativePrefs.edit().putString("remoteLongOk", remoteActions[next]).apply() }
                    "color_red", "color_green", "color_yellow", "color_blue" -> {
                        val color = action.removePrefix("color_")
                        val next = colorActions[(colorActions.indexOf(colorShortcut(color)) + 1) % colorActions.size]
                        nativePrefs.edit().putString("remoteColor_" + color, next).apply()
                    }
                    "goCatalog", "goFavorites", "goSearch", "goHistory" -> {
                        val selector = when (action) { "goCatalog" -> "#tvAll"; "goFavorites" -> ".top nav a[href='#favorites']"; "goSearch" -> "#tvSearch"; else -> "#tvHistory" }
                        closeNativeSettings()
                        webAction("(function(){if(document.querySelector('#modal.open')||document.querySelector('#profiles:not([hidden])'))return;var a=document.querySelector("+JSONObject.quote(selector)+");if(a){a.click();if(a.id!=='tvSearch')a.focus({preventScroll:true})}})()")
                    }
                    "memory" -> nativePrefs.edit().putBoolean("focusMemory", !memory).apply()
                    "fast" -> nativePrefs.edit().putBoolean("fastScroll", !fast).apply()
                    "cinematic" -> nativePrefs.edit().putBoolean("cinematicTransitions", !nativePrefs.getBoolean("cinematicTransitions", true)).apply()
                    "speed" -> nativePrefs.edit().putInt("cursorSpeed", speed % 3 + 1).apply()
                    "idle" -> nativePrefs.edit().putInt("cursorIdle", if (idle == 3) 5 else if (idle == 5) 10 else 3).apply()
                    "ambient" -> nativePrefs.edit().putBoolean("ambient", !ambient).apply()
                    "ambientClock" -> nativePrefs.edit().putBoolean("ambientClock", !nativePrefs.getBoolean("ambientClock", true)).apply()
                    "ambientMotion" -> nativePrefs.edit().putBoolean("ambientMotion", !nativePrefs.getBoolean("ambientMotion", true)).apply()
                    "minutes" -> { val values = listOf(1, 3, 5, 10, 15, 30); nativePrefs.edit().putInt("ambientMinutes", values[(values.indexOf(minutes) + 1) % values.size]).apply() }
                    "preview" -> { closeNativeSettings(); root.post { showAmbient(true) } }
                    "diagnostics" -> { closeNativeSettings(); showDiagnostics() }
                    "cache" -> { closeNativeSettings(); confirmCacheClear() }
                    "pip" -> { closeNativeSettings(); enterVideoPip() }
                    "about" -> { closeNativeSettings(); android.app.AlertDialog.Builder(this).setTitle("AnimeRoTV " + versionName).setMessage("Android TV Edition • Cinematic Experience").setPositiveButton("OK", null).show() }
                }
                settingRevision.value++
                if (settingsPanel == null) focusRevision.value++
            }
            if (quickSettings) NativeQuickSettingsScreen(quickRows, onClose = { closeNativeSettings() }, onAction = onAction)
            else NativeSettingsScreen(rows, revision, onClose = { closeNativeSettings() }, onAction = onAction)
        }
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        panel.requestFocus()
    }

    private fun showUpdateCenter() {
        if (!isTv || isFinishing || isDestroyed || updateCenter?.isShowing == true) return
        root.removeCallbacks(ambientTimer)
        val info = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(32, 18, 32, 24)
        }
        val scroll = android.widget.ScrollView(this).apply { addView(info); isFocusable = true }
        val dialog = android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("AnimeRoTV • Update Center")
            .setView(scroll)
            .setPositiveButton("Verifică", null)
            .setNeutralButton("Descarcă", null)
            .setNegativeButton("Închide", null)
            .create()
        updateCenter = dialog
        updateInfoView = info
        dialog.setOnDismissListener {
            cancelUpdateDownload = true
            if (updateCenter === dialog) { updateCenter = null; updateInfoView = null }
            resetAmbientTimer()
        }
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { checkTvUpdate(true) }
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if (downloadedUpdate?.isFile == true) installDownloadedTvUpdate() else startTvUpdateDownload()
            }
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).requestFocus()
        }
        dialog.show()
        refreshUpdateCenter()
        checkTvUpdate(true)
    }

    private fun refreshUpdateCenter() {
        val dialog = updateCenter ?: return
        val release = lastOfficialRelease
        val last = nativePrefs.getLong("updateLastChecked", 0L)
        val formatted = if (last > 0) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last)) else "Niciodată"
        updateInfoView?.text = buildString {
            append("Versiune instalată: ").append(versionName)
            append("\nUltima versiune stabilă publicată: ").append(release?.version ?: "Necunoscută")
            append("\nUltima verificare reușită: ").append(formatted)
            append("\nVerificare automată: ").append(if (nativePrefs.getBoolean("autoUpdate", true)) "Activată" else "Dezactivată")
            append("\n\n").append(updateStatus)
            if (release != null) {
                if (release.published.isNotBlank()) append("\nPublicată: ").append(release.published.take(10))
                if (release.notes.isNotBlank()) append("\n\nNoutăți:\n").append(release.notes)
            }
            if (checkedUpdateAvailable) append("\n\nAPK-ul se descarcă direct în aplicație. Android solicită confirmarea instalării.")
        }
        if (dialog.isShowing) {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.isEnabled = !updateChecking && !updateDownloading
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL)?.apply {
                visibility = if (checkedUpdateAvailable) View.VISIBLE else View.GONE
                isEnabled = !updateChecking && !updateDownloading
                text = if (downloadedUpdate?.isFile == true) "Instalează" else "Descarcă"
            }
        }
    }

    private fun checkTvUpdate(manual: Boolean) {
        if (!isTv || isFinishing || isDestroyed) return
        if (updateChecking || updateDownloading) { refreshUpdateCenter(); return }
        val now = System.currentTimeMillis()
        if (!manual && (!nativePrefs.getBoolean("autoUpdate", true) ||
            (now - updateLastAttempt in 0L..599999L) ||
            (now - nativePrefs.getLong("updateLastChecked", 0L) in 0L..86399999L))) return
        updateLastAttempt = now
        updateChecking = true
        checkedUpdateAvailable = false
        updateStatus = "Se verifică actualizările…"
        refreshUpdateCenter()
        Thread {
            val result = runCatching { fetchOfficialTvRelease() }
            runOnUiThread {
                updateChecking = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                val release = result.getOrNull()
                if (release == null) {
                    updateStatus = "Verificarea a eșuat. Verifică internetul și încearcă din nou."
                    refreshUpdateCenter()
                    return@runOnUiThread
                }
                if (lastOfficialRelease?.version != release.version) { downloadedUpdate?.delete(); downloadedUpdate = null }
                lastOfficialRelease = release
                nativePrefs.edit().putLong("updateLastChecked", System.currentTimeMillis()).apply()
                val newer = isNewerTvVersion(release.version, versionName)
                checkedUpdateAvailable = newer
                updateStatus = if (newer) "Actualizare disponibilă: " + release.version
                    else "Nu există actualizări oficiale mai noi."
                refreshUpdateCenter()
                if (!manual && newer && updateCenter?.isShowing != true) notifyNative("AnimeRoTV " + release.version + " este disponibil. Deschide Update Center.")
            }
        }.start()
    }

    private fun startTvUpdateDownload() {
        val release = lastOfficialRelease ?: return
        if (!checkedUpdateAvailable || !isNewerTvVersion(release.version, versionName) || updateChecking || updateDownloading) return
        if (updateCenter?.isShowing != true) return
        updateDownloading = true
        cancelUpdateDownload = false
        updateStatus = "Descărcare: 0%"
        refreshUpdateCenter()
        Thread {
            val result = runCatching { downloadOfficialTvApk(applicationContext, release, { cancelUpdateDownload }) { percent ->
                runOnUiThread {
                    if (updateDownloading && !cancelUpdateDownload && !isDestroyed) {
                        updateStatus = "Descărcare: " + percent + "%"
                        refreshUpdateCenter()
                    }
                }
            } }
            runOnUiThread {
                updateDownloading = false
                if (isFinishing || isDestroyed || cancelUpdateDownload) {
                    result.getOrNull()?.delete()
                    updateStatus = "Descărcare anulată."
                    refreshUpdateCenter()
                    return@runOnUiThread
                }
                downloadedUpdate = result.getOrNull()
                updateStatus = if (downloadedUpdate != null) "APK descărcat și verificat. Alege Instalează."
                    else "Descărcarea nu a reușit: " + (result.exceptionOrNull()?.message ?: "Eroare necunoscută.").take(220)
                refreshUpdateCenter()
            }
        }.start()
    }

    private fun installDownloadedTvUpdate() {
        val file = downloadedUpdate ?: return
        val release = lastOfficialRelease ?: return
        if (!checkedUpdateAvailable || !isNewerTvVersion(release.version, versionName)) return
        try {
            validateTvUpdateApk(this, file, release.version)
            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                updateStatus = "Instalarea nu este autorizată de Android pe acest dispozitiv. APK-ul rămâne descărcat."
                refreshUpdateCenter()
                return
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(this, packageName + ".updates", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = android.content.ClipData.newRawUri("AnimeRoTV update", uri)
            }
            startActivity(intent)
            updateStatus = "APK verificat. Instalarea este gestionată de Android."
        } catch (_: Exception) {
            updateStatus = "Instalarea nu este disponibilă sau APK-ul nu mai este valid."
        }
        refreshUpdateCenter()
    }

    private fun showNativeNavigation() {
        if (nativeVisible) {
            val pages = arrayOf("Acasă", "Catalog", "Seriale", "Filme", "Continuă", "Lista mea")
            android.app.AlertDialog.Builder(this).setTitle("Navigare rapidă").setItems(pages) { _, i ->
                nativePage.value = pages[i]; nativeQuery.value = ""
            }.setNegativeButton("Înapoi", null).show()
            return
        }
        val labels = arrayOf("Acasă", "Catalog", "Seriale", "Filme", "Continuă vizionarea", "Lista mea")
        val selectors = arrayOf(".top nav a[href='#home']", "#tvAll", "#navSeries", "#navMovies", "#tvHistory", ".top nav a[href='#favorites']")
        android.app.AlertDialog.Builder(this).setTitle("AnimeRoTV • Navigare rapidă")
            .setItems(labels) { _, i ->
                val selector = JSONObject.quote(selectors[i])
                webAction("(function(){if(document.querySelector('#modal.open'))return;var a=document.querySelector("+selector+");if(a){a.click();a.focus({preventScroll:true})}})()")
            }.setNegativeButton("Înapoi", null).show()
    }

    private fun startVoiceSearch() {
        if (!canUsePage() || externalPlayerOpen || directMediaOpen) { notifyNative("Închide playerul pentru a căuta."); return }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ro-RO")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Spune numele anime-ului")
        }
        try { startActivityForResult(intent, 204) }
        catch (_: Exception) { notifyNative("Căutarea vocală nu este disponibilă pe acest TV."); if (nativeVisible) nativePage.value = "Caută" else webAction("document.getElementById('search')?.focus()") }
    }

    @Deprecated("Compatibility with installed Android speech recognizers")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 204 || resultCode != RESULT_OK) return
        val query = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.take(160) ?: return
        if (query.isBlank()) return
        if (nativeVisible) { nativePage.value = "Caută"; nativeQuery.value = query; return }
        webAction("(function(){if(document.querySelector('#modal.open'))return;var s=document.getElementById('search');if(!s)return;s.value="+JSONObject.quote(query)+";s.dispatchEvent(new Event('input',{bubbles:true}));document.getElementById('tvSearchSubmit')?.click()})()")
    }

    private fun showDiagnostics() {
        val memory = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
        val network = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = network.getNetworkCapabilities(network.activeNetwork)
        val connection = when {
            caps == null -> "Deconectat"
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "Internet disponibil"
            else -> "Conectat, internet neconfirmat"
        }
        val engine = if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage()?.versionName ?: "Necunoscut" else "Sistem"
        val report = listOf("Android: " + Build.VERSION.RELEASE, "WebView: " + engine, "Rețea: " + connection,
            "RAM liberă: " + memory.availMem / (1024*1024) + " MB", "Memorie redusă: " + if (memory.lowMemory) "Da" else "Nu",
            "Comunicare: " + if (bridgeReady) "Evenimente native" else "Verificare de rezervă").joinToString("\n")
        android.app.AlertDialog.Builder(this).setTitle("Diagnosticare AnimeRoTV").setMessage(report).setPositiveButton("OK", null).show()
    }

    private fun confirmCacheClear() {
        android.app.AlertDialog.Builder(this).setTitle("Curăță cache-ul")
            .setMessage("Șterge fișierele temporare WebView, fără a șterge profilurile, favoritele sau istoricul.")
            .setPositiveButton("Curăță") { _, _ -> if (!browserDead) { browser.clearCache(true); notifyNative("Cache curățat.") } }
            .setNegativeButton("Anulează", null).show()
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT < 26 || !packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            notifyNative("Picture-in-Picture nu este disponibil pe acest televizor."); return
        }
        if (!canUsePage() || externalPlayerOpen || fullscreenView != null) { notifyNative("PiP necesită un videoclip direct."); return }
        browser.evaluateJavascript("(function(){var s=document.querySelector('#modal.open #atvStage.expanded'),v=s?.querySelector('video');return !!(v&&!v.paused&&!v.ended)})()") { result ->
            if (result != "true" || !canUsePage()) { notifyNative("Pornește întâi un videoclip direct în ecran mare."); return@evaluateJavascript }
            webAction("document.querySelector('#atvStage.expanded')?.classList.add('tv-controls-hidden')")
            pipRequested = true
            val entered = runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }.getOrDefault(false)
            if (!entered) { pipRequested = false; notifyNative("Sistemul nu a permis PiP.") }
        }
    }

    override fun onPictureInPictureModeChanged(inPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig)
        pipRequested = inPictureInPictureMode
        if (!inPictureInPictureMode && !browserDead) browser.onResume()
    }

    override fun onStop() {
        if (!browserDead && !(Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode)) browser.onPause()
        super.onStop()
    }

    private fun startNativeScan() {
        if (!nativeProfilesEnabled || nativeScanRunning) return
        nativeScanRunning = true
        root.post(nativeScan)
    }

    private fun stopNativeScan() {
        nativeScanRunning = false
        nativeScanBusy = false
        nativeGeneration++
        root.removeCallbacks(nativeScan)
    }

    private fun scanNativeHome() {
        root.removeCallbacks(nativeScan)
        if (!nativeScanRunning || isDestroyed || isFinishing) return
        root.postDelayed(nativeScan, if (nativeProfiles.value != null || bootPanel != null) 800L else if (bridgeReady) 4000L else 800L)
        if (firstLaunchPanel != null || !nativeProfilesEnabled || !introDone || introPlayer != null || fullscreenView != null ||
            pipRequested || browserDead || errorPanel.visibility == View.VISIBLE || !canUsePage() || nativeScanBusy || nativeProfileBusy || detailHandoff) return
        nativeScanBusy = true
        val generation = nativeGeneration
        browser.evaluateJavascript(PROFILE_ONLY_SNAPSHOT) { raw ->
            if (generation != nativeGeneration || !nativeScanRunning) return@evaluateJavascript
            nativeScanBusy = false
            if (firstLaunchPanel != null || !nativeProfilesEnabled || !canUsePage() || fullscreenView != null || errorPanel.visibility == View.VISIBLE) return@evaluateJavascript
            val json = runCatching { JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull()
            if (detailHandoff) return@evaluateJavascript
            if (json == null) return@evaluateJavascript
            val objectValue = runCatching { JSONObject(json) }.getOrNull() ?: return@evaluateJavascript
            if (objectValue.optString("screen") == "profiles") {
                if (nativeDetail.value != null) clearNativeDetail()
                 if (json != nativeLastJson || nativeProfiles.value == null) {
                    nativeProfiles.value = runCatching { NativeProfilesSnapshot.parse(objectValue) }.getOrNull()
                    nativeLastJson = json
                }
                if (nativeProfiles.value != null) { hideAmbient(false); root.removeCallbacks(ambientTimer); showNativeHome() }
                return@evaluateJavascript
            }
            if (objectValue.optString("screen") != "home") return@evaluateJavascript
            val wasProfiles = nativeProfiles.value != null
            hideNativeHome()
            nativeProfiles.value = null
            nativeLastJson = ""
            val wasLoading = bootPanel != null
            if (wasLoading) dismissNativeBoot()
            if (wasProfiles || wasLoading) {
                browser.visibility = View.VISIBLE
                browser.requestFocus()
                resetAmbientTimer()
            }
        }
    }

    private fun showNativeHome() {
        if (nativeVisible || !nativeProfilesEnabled || nativeProfiles.value == null || !canUsePage()) return
        setCursorActive(false)
        externalPlayerOpen = false
        nativeVisible = true
        dismissNativeBoot()
        val panel = nativeHome ?: ComposeView(this).also { compose ->
            compose.setContent {
                val profiles = nativeProfiles.value
                val revision = settingRevision.value
                if (profiles != null) NativeProfilesScreen(
                    data = profiles, message = nativeProfileMessage.value,
                    onSelect = { selectNativeProfile(it) },
                    onSave = { id, name, avatar, kids -> saveNativeProfile(id, name, avatar, kids) },
                    onDelete = { deleteNativeProfile(it) },
                    onClose = { closeNativeProfiles() }
                ) else androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)

            }
            root.addView(compose, FrameLayout.LayoutParams(-1, -1))
            nativeHome = compose
        }
        browser.visibility = View.INVISIBLE
        panel.animate().cancel()
        panel.alpha = 1f
        panel.visibility = View.VISIBLE
        if (fluidMode() != "Performanță" && nativePrefs.getBoolean("cinematicTransitions", true) && !(fluidMode() == "Adaptiv" && (getSystemService(ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice)) {
            panel.alpha = .84f
            panel.animate().alpha(1f).setDuration(150L).start()
        }
        panel.bringToFront()
        settingsPanel?.bringToFront()
        if (settingsPanel == null) panel.requestFocus()
        focusRevision.value++
        resetAmbientTimer()
        checkTvUpdate(false)
    }

    private fun hideNativeHome() {
        if (!nativeVisible) return
        nativeVisible = false
        root.removeCallbacks(ambientTimer)
        hideAmbient(false)
        nativeHome?.let { it.animate().cancel(); it.alpha = 1f; it.visibility = View.GONE }
        if (!browserDead && ::browser.isInitialized && fullscreenView == null && introPlayer == null && bootPanel == null) {
            browser.visibility = View.VISIBLE
            browser.requestFocus()
        }
    }

    private fun switchToClassic() {
        nativePrefs.edit().putBoolean("nativeUi", false).apply()
        nativeProfiles.value = null
        clearNativeDetail()
        nativeLastJson = ""
        nativeGeneration++
        nativeScanBusy = false
        hideNativeHome()
        dismissNativeBoot()
        if (!browserDead && introPlayer == null && fullscreenView == null) { browser.visibility = View.VISIBLE; browser.requestFocus() }
        notifyNative("Interfață clasică Android TV.")
    }

    private fun openNativeProfiles() {
        clearNativeDetail()
        nativeProfileClassic = false
        profileAction("(function(){if(typeof showProfiles!=='function')return false;showProfiles(false);return !document.getElementById('profiles').hidden})()")
    }

    private fun profileAction(script: String) {
        if (!canUsePage() || nativeProfileBusy) return
        nativeGeneration++
        nativeScanBusy = false
        nativeProfileBusy = true
        nativeProfileMessage.value = ""
        browser.evaluateJavascript(script) { result ->
            nativeProfileBusy = false
            if (!canUsePage()) return@evaluateJavascript
            if (result != "true") nativeProfileMessage.value = "Operațiunea nu a putut fi finalizată."
            nativeLastJson = ""
            scanNativeHome()
        }
    }

    private fun selectNativeProfile(id: String) {
        val value = JSONObject.quote(id)
        profileAction("(function(){if(!profiles.some(p=>p.id==="+value+")||document.getElementById('profiles').hidden)return false;selectProfile("+value+");return document.getElementById('profiles').hidden})()")
    }

    private fun saveNativeProfile(id: String?, name: String, avatar: Int, kids: Boolean) {
        if (name.isBlank() || avatar < 0) return
        val pid = id?.let { JSONObject.quote(it) } ?: "null"
        val nm = JSONObject.quote(name.trim().take(24))
        profileAction("(function(){if(document.getElementById('profiles').hidden)return false;var id="+pid+";if(id!==null&&!profiles.some(p=>p.id===id)||id===null&&profiles.length>=5||"+avatar+">=PROFILE_AVATARS.length)return false;editProfile(id);document.getElementById('profileInput').value="+nm+";chosenAvatar="+avatar+";document.getElementById('profileKids').checked="+kids+";document.getElementById('profileForm').dispatchEvent(new Event('submit',{cancelable:true,bubbles:true}));return !document.getElementById('profileNote').textContent})()")
    }

    private fun deleteNativeProfile(id: String) {
        val value = JSONObject.quote(id)
        profileAction("(function(){if(document.getElementById('profiles').hidden||profiles.length<=1||!profiles.some(p=>p.id==="+value+"))return false;editProfile("+value+");document.getElementById('profileDeleteYes').click();return !profiles.some(p=>p.id==="+value+")})()")
    }

    private fun closeNativeProfiles() {
        if (nativeProfiles.value?.required == true) { confirmExit(); return }
        profileAction("(function(){hideProfiles();return document.getElementById('profiles').hidden})()")
    }

    private fun openClassicProfiles() {
        nativeProfileClassic = true
        nativeProfiles.value = null
        nativeLastJson = ""
        hideNativeHome()
    }

    private fun clearNativeDetail() {
        detailToken++
        detailHandoff = false
        detailWorking.value = false
        nativeDetail.value = null
        detailData.value = null
        detailMessage.value = ""
    }

    private fun closeNativeDetail() {
        if (detailHandoff && canUsePage()) webAction("(function(){window.__atvNativeRequest=0;if(document.querySelector('#modal.open'))closeModal()})()")
        clearNativeDetail()
        nativeGeneration++
        nativeScanBusy = false
        focusRevision.value++
        resetAmbientTimer()
        scanNativeHome()
    }

    private fun openNativeDetail(item: NativeTitle, resume: Boolean) {
        if (!nativeVisible || !canUsePage()) return
        clearNativeDetail()
        nativeDetail.value = item
        root.removeCallbacks(ambientTimer)
        loadNativeDetail(resume)
    }

    private fun loadNativeDetail(resume: Boolean = true) {
        val title = nativeDetail.value ?: return
        if (!canUsePage() || detailWorking.value) return
        val token = ++detailToken
        detailWorking.value = true
        detailMessage.value = ""
        val profile = JSONObject.quote(nativeData.value.profile)
        val script = DETAIL_LOAD.replace("__ID__", title.id.toString()).replace("__TOKEN__", token.toString())
            .replace("__PROFILE__", profile).replace("__RESUME__", resume.toString())
        browser.evaluateJavascript(script) { result ->
            if (token != detailToken) return@evaluateJavascript
            if (result != "true") { detailWorking.value = false; detailMessage.value = "Detaliile nu sunt disponibile."; return@evaluateJavascript }
            pollDetailResult(token, 0, false)
        }
    }

    private fun pollDetailResult(token: Int, attempt: Int, playback: Boolean) {
        if (token != detailToken || !canUsePage()) return
        browser.evaluateJavascript("(function(){var r=window.__atvNativeResult;return r&&r.token==="+token+"?JSON.stringify(r):null})()") { raw ->
            if (token != detailToken || !canUsePage()) return@evaluateJavascript
            val result = runCatching { JSONObject(JSONTokener(raw ?: "null").nextValue() as String) }.getOrNull()
            if (result == null && attempt < 75) { root.postDelayed({ pollDetailResult(token, attempt + 1, playback) }, 200L); return@evaluateJavascript }
            detailWorking.value = false
            detailHandoff = false
            if (result?.optBoolean("ok") != true) {
                detailMessage.value = "Nu s-a putut finaliza. Reîncearcă sau folosește playerul clasic."
                if (playback) webAction("(function(){window.__atvNativeRequest=0;if(document.querySelector('#modal.open'))closeModal()})()")
                return@evaluateJavascript
            }
            if (playback) {
                nativeGeneration++
                nativeScanBusy = false
                hideNativeHome()
                resetAmbientTimer()
            } else {
                detailData.value = runCatching { TvDetailData.parse(result) }.getOrNull()
                if (detailData.value == null) detailMessage.value = "Catalogul nu a putut fi citit."
            }
        }
    }

    // Reuse the web application's existing per-profile persistence, without deleting episode marks.
    private fun removeNativeHomeItem(item: NativeTitle, resume: Boolean) {
        if (!nativeVisible || !canUsePage() || nativeProfileBusy) return
        val snapshot = nativeData.value
        val profile = JSONObject.quote(snapshot.profile)
        val id = item.id
        val action = if (resume)
            "watchHistory=watchHistory.filter(x=>x.id!=="+id+");saveWatchHistory();renderWatchHistory();return !watchHistory.some(x=>x.id==="+id+")"
        else
            "if(favorites.includes("+id+"))toggleFavorite("+id+");return !favorites.includes("+id+")"
        nativeGeneration++
        nativeScanBusy = false
        nativeProfileBusy = true
        browser.evaluateJavascript("(function(){try{if(activeProfileId!=="+profile+"||!ageAllowed("+id+"))return false;"+action+"}catch(e){return false}})()") { result ->
            nativeProfileBusy = false
            if (result == "true" && nativeData.value.profile == snapshot.profile) {
                val current = nativeData.value
                nativeData.value = if (resume) current.copy(history = current.history.filterNot { it == id })
                    else current.copy(items = current.items.map { if (it.id == id) it.copy(favorite = false) else it })
                val key = current.profile + "|" + nativePage.value
                if (bookmarkFor(current.profile, nativePage.value)?.id == id) {
                    focusBookmarks.remove(key)
                    nativePrefs.edit().remove("focus|" + key).apply()
                }
                focusRevision.value++
            } else notifyNative("Titlul nu a putut fi eliminat. Reîncearcă.")
            nativeLastJson = ""
            scanNativeHome()
        }
    }

    private fun toggleNativeDetailFavorite() {
        val title = nativeDetail.value ?: return
        if (detailWorking.value || !canUsePage()) return
        val profile = JSONObject.quote(nativeData.value.profile)
        browser.evaluateJavascript("(function(){if(activeProfileId!=="+profile+"||!ageAllowed("+title.id+"))return null;toggleFavorite("+title.id+");return favorites.includes("+title.id+")})()") { result ->
            if (nativeDetail.value?.id != title.id || (result != "true" && result != "false")) return@evaluateJavascript
            nativeDetail.value = title.copy(favorite = result == "true")
            nativeLastJson = ""
            scanNativeHome()
        }
    }

    private fun playNativeSelection(season: Int, episode: Int, server: Int) {
        val title = nativeDetail.value ?: return
        if (!canUsePage() || detailWorking.value || season <= 0 || episode <= 0 || server < 0) return
        if (detailData.value?.episodes?.find { it.season == season && it.number == episode }?.servers?.getOrNull(server) == null) return
        val token = ++detailToken
        detailHandoff = true
        detailWorking.value = true
        detailMessage.value = ""
        nativeGeneration++
        nativeScanBusy = false
        val script = DETAIL_PLAY.replace("__ID__", title.id.toString()).replace("__TOKEN__", token.toString())
            .replace("__PROFILE__", JSONObject.quote(nativeData.value.profile)).replace("__SEASON__", season.toString())
            .replace("__EPISODE__", episode.toString()).replace("__SERVER__", server.toString())
        browser.evaluateJavascript(script) { result ->
            if (token != detailToken) return@evaluateJavascript
            if (result != "true") { detailHandoff = false; detailWorking.value = false; detailMessage.value = "Redarea nu a putut fi pornită."; return@evaluateJavascript }
            pollDetailResult(token, 0, true)
        }
    }

    private fun openNativeTitle(id: Int, resume: Boolean) {
        if (id <= 0 || !nativeVisible || !canUsePage()) return
        closeNativeSettings()
        nativeGeneration++
        nativeScanBusy = false
        hideNativeHome()
        val want = if (resume) "true" else "false"
        val js = "(function(){if(typeof openDetails!=='function'||typeof ageAllowed!=='function'||!ageAllowed("+id+")||!document.getElementById('profiles')?.hidden)return false;var r="+want+"?watchHistory.find(x=>x.id==="+id+"):null;openDetails("+id+",r||null);return !!document.querySelector('#modal.open')})()"
        browser.evaluateJavascript(js) { result ->
            if (result != "true" && !isDestroyed && !isFinishing) notifyNative("Titlul nu este disponibil pentru profilul curent.")
        }
    }

    companion object {
        // Read only the existing validated first-party catalog. No inspection of external frames.
        private val DETAIL_LOAD = """
            (function(){
              try {
                var id=__ID__,token=__TOKEN__,profile=__PROFILE__,wantResume=__RESUME__;
                if(activeProfileId!==profile||!ageAllowed(id)||!CURATED_IDS.has(id)||!document.getElementById('profiles')?.hidden)return false;
                var a=allKnownAnime().find(x=>x.id===id);if(!a)return false;
                window.__atvNativeRequest=token;window.__atvNativeResult=null;
                Promise.all([atvCatalog(),atvEmbedCatalog()]).then(function(values){
                  if(window.__atvNativeRequest!==token||activeProfileId!==profile||!ageAllowed(id))return;
                  var em=atvEmbedData(a,values[1]),entries=atvEntries(a,values[0]).concat(em.entries),map=new Map();
                  function add(s,n,t,thumb){var key=s+':'+n;if(!map.has(key))map.set(key,{season:s,number:n,title:t||'',thumb:thumb||'',watched:!!episodeWatched(id,s,n),servers:[]});}
                  for(var n of em.numbers)add(n.season,n.number,n.title,n.thumb);
                  for(var e of entries)add(e.season,e.number,'',e.thumb);
                  if(a.id!==20)for(var i=1;i<=atvCount(a);i++)add(1,i,'','');
                  for(var item of map.values()){
                    item.servers=atvSortSources(entries.filter(e=>e.season===item.season&&e.number===item.number)).map(e=>({label:atvSourceLabel(e),kind:e.kind}));
                  }
                  var list=Array.from(map.values()).sort((x,y)=>x.season-y.season||x.number-y.number).slice(0,5000);
                  var hist=wantResume?watchHistory.find(x=>x.id===id):null;
                  window.__atvNativeResult={token:token,ok:true,episodes:list,season:hist?.season||0,episode:hist?.episode||0};
                }).catch(function(){if(window.__atvNativeRequest===token)window.__atvNativeResult={token:token,ok:false}});
                return true;
              }catch(e){return false}
            })();
        """.trimIndent()
        private val DETAIL_PLAY = """
            (function(){
              try{
                var id=__ID__,token=__TOKEN__,profile=__PROFILE__,s=__SEASON__,n=__EPISODE__,server=__SERVER__;
                if(activeProfileId!==profile||!ageAllowed(id)||!CURATED_IDS.has(id)||!document.getElementById('profiles')?.hidden)return false;
                var a=allKnownAnime().find(x=>x.id===id);if(!a)return false;
                window.__atvNativeRequest=token;window.__atvNativeResult=null;
                function finish(ok){if(window.__atvNativeRequest===token)window.__atvNativeResult={token:token,ok:ok}}
                Promise.all([atvCatalog(),atvEmbedCatalog()]).then(function(values){
                  if(window.__atvNativeRequest!==token||activeProfileId!==profile||!ageAllowed(id))return;
                  var entries=atvEntries(a,values[0]).concat(atvEmbedData(a,values[1]).entries);
                  var selected=atvSortSources(entries.filter(e=>e.season===s&&e.number===n))[server];
                  if(!selected){finish(false);return}
                  openDetails(id,{season:s,episode:n,source:selected.url});
                  var screen=document.getElementById('atvScreen'),label=atvSourceLabel(selected);
                  function ready(attempt){
                    if(window.__atvNativeRequest!==token||activeProfileId!==profile||!ageAllowed(id)||document.getElementById('atvScreen')!==screen||!document.querySelector('#modal.open')){finish(false);return}
                    var season=document.getElementById('atvSeason'),episode=document.getElementById('atvEpisode'),source=document.getElementById('atvSource'),play=document.getElementById('atvPlay');
                    if(season?.value===String(s)&&episode?.value===String(n)&&source?.options[server]?.textContent===label&&play&&!play.disabled){
                      source.value=String(server);play.click();finish(!!screen?.querySelector('video,iframe'));return
                    }
                    if(attempt<48)setTimeout(function(){ready(attempt+1)},150);else finish(false)
                  }
                  setTimeout(function(){ready(0)},100);
                }).catch(function(){finish(false)});
                return true;
              }catch(e){return false}
            })();
        """.trimIndent()
        private val PROFILE_PRESENTATION = """
            (function(){
              if(window.__atvProfilePresentation)return;
              window.__atvProfilePresentation=true;
              var style=document.createElement('style');
              style.textContent='#profiles:not([hidden]){background:#160e24!important}#profiles:not([hidden])>*{visibility:hidden!important}';
              document.head.appendChild(style);
              Promise.resolve(window.atvStartupDone).then(function(){window.__atvProfileReady=true});
            })();
        """.trimIndent()
        private val PROFILE_ONLY_SNAPSHOT = """
            (function(){
              try{
                if(!window.__atvProfileReady||typeof profiles==='undefined'||typeof PROFILE_AVATARS==='undefined')return null;
                var panel=document.getElementById('profiles');if(!panel)return null;
                if(panel.hidden){
                  if(profiles.length&&sessionStorage.getItem('animetvro-profile-entered')==='1')return JSON.stringify({screen:'home'});
                  return null;
                }
                if(typeof renderAvatarPicker==='function'&&!document.querySelector('#profileAvatars [data-avatar-index]'))renderAvatarPicker();
                if(typeof atvAvatarSchedule==='function')atvAvatarSchedule();
                var avatars=PROFILE_AVATARS.map(function(a,i){var spec=typeof atvAvatarSpec==='function'?atvAvatarSpec(i):null;return {index:i,emoji:a[0]||'',color:a[1]||'#401521',label:a[2]||'',url:spec?atvFemaleSafeImage(spec.cache[spec.key]?.url)||'':'',row:Number.isInteger(a[3])?a[3]:-1,col:Number.isInteger(a[4])?a[4]:-1}});
                return JSON.stringify({screen:'profiles',required:!!profileRequired||!profiles.length,active:String(activeProfileId||''),profiles:profiles.map(p=>({id:p.id,name:p.name,avatar:p.avatar,kids:!!p.kids})),avatars:avatars});
              }catch(e){return null}
            })();
        """.trimIndent()
        private val NATIVE_SNAPSHOT = """
            (function(){
              try{
                if(typeof allKnownAnime!=='function'||typeof ageAllowed!=='function'||typeof activeProfileId==='undefined'||typeof PROFILE_AVATARS==='undefined')return null;
                var panel=document.getElementById('profiles');if(!panel)return null;
                if(!panel.hidden){
                  if(typeof renderAvatarPicker==='function'&&!document.querySelector('#profileAvatars [data-avatar-index]'))renderAvatarPicker();
                  if(typeof atvAvatarSchedule==='function')atvAvatarSchedule();
                  var avatars=PROFILE_AVATARS.map(function(a,i){var spec=typeof atvAvatarSpec==='function'?atvAvatarSpec(i):null;return {index:i,emoji:a[0]||'',color:a[1]||'#401521',label:a[2]||'',url:spec?atvFemaleSafeImage(spec.cache[spec.key]?.url)||'':'',row:Number.isInteger(a[3])?a[3]:-1,col:Number.isInteger(a[4])?a[4]:-1}});
                  return JSON.stringify({screen:'profiles',required:!!profileRequired||!profiles.length,active:String(activeProfileId||''),profiles:profiles.map(p=>({id:p.id,name:p.name,avatar:p.avatar,kids:!!p.kids})),avatars:avatars});
                }
                if(!activeProfileId||document.querySelector('#modal.open')||sessionStorage.getItem('animetvro-profile-entered')!=='1')return null;
                if(document.documentElement.classList.contains('atv-tv-playing'))return null;
                var profile=profiles.find(p=>p.id===activeProfileId);if(!profile)return null;
                var seen=new Set(),items=[];
                var source=homeAnime.length?homeAnime:fallback;
                for(var a of source.concat(allKnownAnime())){
                  if(!a||seen.has(a.id)||!CURATED_IDS.has(a.id)||!ageAllowed(a.id))continue;
                  seen.add(a.id);
                  var hist=watchHistory.find(r=>r.id===a.id),available=sourceCounts instanceof Map?sourceCounts.get(a.id)||0:null;
                  items.push({id:a.id,title:titleOf(a),year:a.seasonYear||0,movie:a.format==='MOVIE',episodes:a.episodes||0,
                    description:String(atvDescriptionRO(a)||'').slice(0,420),genres:genresRO(a.genres||[]),
                    poster:atvSafeURL(a.coverImage?.extraLarge||a.coverImage?.large)||'',
                    banner:atvSafeURL(a.bannerImage)||atvSafeURL(a.coverImage?.extraLarge||a.coverImage?.large)||'',
                    favorite:favorites.includes(a.id),available:available,age:ATV_AGE[a.id]||0,
                    season:hist?.season||0,episode:hist?.episode||0,progress:hist&&hist.kind!=='embed'&&hist.duration>0?Math.max(0,Math.min(1,(hist.position||0)/hist.duration)):0});
                }
                var history=watchHistory.filter(r=>seen.has(r.id)).map(r=>r.id);
                return JSON.stringify({profile:String(activeProfileId),name:String(profile.name||'Profil'),kids:!!profile.kids,items:items.slice(0,180),history:history});
              }catch(e){return null}
            })();
        """.trimIndent()
        private var lastRendererRecovery = 0L
        private val NATIVE_BRIDGE = """
            (function(){
              if(window.__atvNativeBridgeV2)return;window.__atvNativeBridgeV2=true;
              var port=null,last='',queued=false;
              function send(){queued=false;if(!port)return;var s=document.querySelector('#modal.open #atvStage.expanded'),v=s&&s.querySelector('video');var state=s&&s.querySelector('iframe')?'external':v?(!v.paused&&!v.ended?'playing':'paused'):'idle';if(state!==last){last=state;port.postMessage(state)}}
              function queue(){if(!queued){queued=true;requestAnimationFrame(send)}}
              window.addEventListener('message',function(e){if(e.data!=='atv-native-port-v2'||!e.ports||!e.ports[0])return;if(e.origin&&e.origin!=='null'&&e.origin!==location.origin)return;port=e.ports[0];window.atvSetNativeAmbient?.(true);last='';send();surface='';surfaceChanged()});
              var modal=document.getElementById('modal'),profilePanel=document.getElementById('profiles'),surface='';
              function surfaceChanged(){var next=(modal&&modal.classList.contains('open')?'player':'home')+(profilePanel&&!profilePanel.hidden?':profiles':'');if(next!==surface){surface=next;if(port)port.postMessage('surface')}}
              if(modal){new MutationObserver(queue).observe(modal,{subtree:true,childList:true,attributes:true,attributeFilter:['class']});new MutationObserver(surfaceChanged).observe(modal,{attributes:true,attributeFilter:['class']})}
              if(profilePanel)new MutationObserver(surfaceChanged).observe(profilePanel,{attributes:true,attributeFilter:['hidden']});
              ['playing','pause','ended','emptied'].forEach(function(n){document.addEventListener(n,queue,true)});
              window.atvOpenNativeSettings=function(){if(!port)return false;port.postMessage("settings-full");return true};
              var settings=document.querySelector('#homeCustomize details');
              if(settings&&!document.getElementById('atvNativeSettings')){var button=document.createElement('button');button.id='atvNativeSettings';button.type='button';button.className='btn ghost';button.textContent='⚙ Setări Android TV';button.onclick=function(){if(port)port.postMessage('settings-full');else alert('Apasă MENU pe telecomandă pentru setările Android TV.')};settings.appendChild(button)}
            })();
        """.trimIndent()
        // TV-only enhancement. The site itself is not modified and video iframe controls retain their own focus.
        private val TV_NAV = """
            (function(){
              if(window.__atvTvNav||typeof directionalCandidate==='function')return;window.__atvTvNav=true;
              var style=document.createElement('style');
              style.textContent=':focus-visible{outline:3px solid #ff4058!important;outline-offset:3px!important}';
              document.head.appendChild(style);
              function prepare(){document.querySelectorAll('article.card[onclick]:not([tabindex])').forEach(function(e){e.tabIndex=0;e.setAttribute('role','button')})}
              prepare();new MutationObserver(prepare).observe(document.body,{childList:true,subtree:true});
              document.addEventListener('keydown',function(e){
                var current=document.activeElement;
                if(e.key==='Enter'&&current&&current.matches('article.card[onclick]')){e.preventDefault();current.click();return}
                if(!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key))return;
                if(current&&current.matches('input,textarea,select,iframe,[contenteditable=true]'))return;
                var modal=document.querySelector('#modal.open');
                var scope=modal||document;
                var items=Array.from(scope.querySelectorAll('button:not(:disabled),a[href],input,select,textarea,iframe,[tabindex="0"]')).filter(function(x){var r=x.getBoundingClientRect();return r.width>0&&r.height>0&&getComputedStyle(x).visibility!=='hidden'&&!x.closest('[hidden]')});
                if(!items.length)return;
                if(!current||!items.includes(current)){e.preventDefault();items[0].focus();return}
                var r=current.getBoundingClientRect(),cx=r.left+r.width/2,cy=r.top+r.height/2;
                var dx=e.key==='ArrowRight'?1:e.key==='ArrowLeft'?-1:0,dy=e.key==='ArrowDown'?1:e.key==='ArrowUp'?-1:0;
                var best=null,score=Infinity;
                items.forEach(function(el){if(el===current)return;var q=el.getBoundingClientRect(),x=q.left+q.width/2-cx,y=q.top+q.height/2-cy;var forward=x*dx+y*dy;if(forward<=3)return;var cross=Math.abs(x*dy-y*dx),cost=forward+cross*3;if(cost<score){score=cost;best=el}});
                if(best){e.preventDefault();best.focus({preventScroll:true});best.scrollIntoView({block:'nearest',inline:'nearest'})}
              },true);
            })();
        """.trimIndent()
    }
}
