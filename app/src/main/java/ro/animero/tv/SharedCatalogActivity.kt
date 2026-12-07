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
    private var nativeScanRunning = false
    private var nativeScanBusy = false
    private var nativeGeneration = 0
    private var nativeLastJson = ""
    private val nativeData = mutableStateOf(NativeCatalogSnapshot())
    private val nativeProfiles = mutableStateOf<NativeProfilesSnapshot?>(null)
    private var nativeProfileBusy = false
    private val nativeProfileMessage = mutableStateOf("")
    private var nativeProfileClassic = false
    private val nativeQuery = mutableStateOf("")
    private val nativePage = mutableStateOf("Acasă")
    private val nativeScan = Runnable { scanNativeHome() }
    private val nativeEnabled get() = isTv && nativePrefs.getBoolean("nativeUi", true)
    private var browserDead = false
    private var introPreloaded = false
    private var nativePort: WebMessagePort? = null
    private var bridgeReady = false
    private var directPlaying = false
    private var pipRequested = false
    private var settingsDialog: android.app.AlertDialog? = null
    private var updateRunning = false
    private var latestVersion: String? = null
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
                    nativeProfileClassic = false
                    nativeGeneration++
                    nativeScanBusy = false
                    externalPlayerOpen = false
                    directPlaying = false
                    closeNativePort()
                    setCursorActive(false)
                    if (isSite(Uri.parse(url))) errorPanel.visibility = View.GONE
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (isTv && isSite(Uri.parse(url)) && errorPanel.visibility != View.VISIBLE) {
                        view.evaluateJavascript(TV_NAV, null)
                        installNativeBridge(view)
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
                    browser.loadUrl(if (isTv) tvPage else site)
                    browser.requestFocus()
                }
            })
            addView(Button(context).apply {
                text = "Catalog local"
                setOnClickListener { openLocalCatalog() }
            })
        }
        root.addView(errorPanel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (nativeVisible) {
                    if (nativeProfiles.value != null) { closeNativeProfiles(); return }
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
                browser.evaluateJavascript(
                    "(function(){if(window.atvDismissScreensaver?.())return true;var p=document.querySelector('#atvStage.expanded');if(p){document.getElementById('atvExpand')?.click();return true}var m=document.getElementById('modal');if(m&&m.classList.contains('open')&&typeof closeModal==='function'){closeModal();return true}return false})()"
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
        if (isTv && !introDone && nativePrefs.getBoolean("intro", true)) {
            startTvIntro()
        } else {
            if (savedInstanceState == null || browser.restoreState(savedInstanceState) == null) {
                browser.loadUrl(if (isTv) tvPage else site)
            }
            introDone = true
            browser.requestFocus()
        }
        if (isTv && nativePrefs.getBoolean("updates", true)) checkUpdates(false)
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
        private val arrow = Path()
        init {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // Keep the pointer on the default hardware-accelerated view layer.
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val size = (width * .023f).coerceIn(24f * d, 42f * d)
            canvas.save()
            canvas.translate(cursorX, cursorY)
            arrow.reset()
            arrow.moveTo(0f, 0f)
            arrow.lineTo(size * .20f, size)
            arrow.lineTo(size * .44f, size * .72f)
            arrow.lineTo(size * .69f, size * 1.08f)
            arrow.lineTo(size * .87f, size * .96f)
            arrow.lineTo(size * .61f, size * .60f)
            arrow.lineTo(size, size * .53f)
            arrow.close()
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            canvas.drawPath(arrow, paint)
            paint.color = Color.BLACK
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * d
            canvas.drawPath(arrow, paint)
            paint.style = Paint.Style.FILL
            canvas.restore()

            val hint = "CURSOR  •  Săgeți: mișcare  •  OK: click  •  Back: ieșire"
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (nativeVisible && (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_SEARCH)) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (event.keyCode == KeyEvent.KEYCODE_MENU) showNativeSettings() else if (nativeProfiles.value == null) startVoiceSearch()
            }
            return true
        }
        if (nativeVisible) return super.dispatchKeyEvent(event)
        if (isTv && canUseCursor() && event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (externalPlayerOpen || fullscreenView != null || cursorActive) setCursorActive(!cursorActive)
                else showNativeSettings()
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
        // Never forward D-pad navigation to an external fullscreen player, even
        // after Back has hidden the pointer. A new direction reactivates it.
        if (!cursorActive && direction && canUseCursor() &&
            (externalPlayerOpen || fullscreenView != null)) {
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
            p.setMediaItem(MediaItem.fromUri("asset:///AnimeRoTv_Christmas_Final_No_Voice.mp4"))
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
        browser.visibility = View.VISIBLE
        if (!introPreloaded) browser.loadUrl(tvPage)
        if (errorPanel.visibility == View.VISIBLE) errorPanel.getChildAt(1).requestFocus()
        else browser.requestFocus()
        if (nativeScanRunning) root.post { scanNativeHome() }
    }

    private fun openLocalCatalog() {
        startActivity(Intent(this, MainActivity::class.java))
    }

    private fun confirmExit() {
        if (isFinishing || isDestroyed) return
        android.app.AlertDialog.Builder(this)
            .setTitle("AnimeRoTv")
            .setMessage("Închizi aplicația sau deschizi catalogul local?")
            .setPositiveButton("Închide") { _, _ -> finish() }
            .setNeutralButton("Catalog local") { _, _ -> openLocalCatalog() }
            .setNegativeButton("Continuă", null)
            .show()
    }

    private fun showError() {
        hideNativeHome()
        setCursorActive(false)
        errorPanel.visibility = View.VISIBLE
        errorPanel.getChildAt(1).requestFocus()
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
        super.onPause()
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
        introPlayer?.let { it.play(); introHandler.removeCallbacks(introTimeout); introHandler.postDelayed(introTimeout, 60000L) }
    }

    override fun onDestroy() {
        stopNativeScan()
        nativeHome?.disposeComposition()
        nativeHome?.let { root.removeView(it) }
        nativeHome = null
        stopCursorWatch()
        setCursorActive(false)
        if (introPlayer != null || introView != null) releaseTvIntro()
        leaveFullscreen()
        settingsDialog?.dismiss()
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
                                directPlaying = false
                            }
                            "playing", "idle" -> {
                                bridgeReady = true
                                if (externalPlayerOpen) { externalPlayerOpen = false; setCursorActive(false) }
                                directPlaying = message.data == "playing"
                            }
                            "settings" -> if (canUseCursor()) showNativeSettings()
                            "surface" -> if (nativeScanRunning) root.post { scanNativeHome() }
                        }
                        if (introPlayer == null && fullscreenView == null) {
                            if (directPlaying || externalPlayerOpen) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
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

    private fun showNativeSettings() {
        if (!isTv || isFinishing || isDestroyed || settingsDialog?.isShowing == true) return
        val speed = nativePrefs.getInt("cursorSpeed", 2)
        val idle = nativePrefs.getInt("cursorIdle", 5)
        val intro = nativePrefs.getBoolean("intro", true)
        val updates = nativePrefs.getBoolean("updates", true)
        val rows = arrayOf(
            "Navigare rapidă", "Caută vocal", "Cursor: " + listOf("Lent", "Normal", "Rapid")[(speed - 1).coerceIn(0, 2)],
            "Ascundere cursor: " + idle + " sec", "Intro de Crăciun: " + if (intro) "Activat" else "Dezactivat",
            "Diagnosticare conexiune și memorie", "Curăță cache-ul", "Mini-player în afara aplicației (PiP)",
            "Verifică actualizările" + (latestVersion?.let { " • " + it } ?: ""),
            "Verificare automată: " + if (updates) "Activată" else "Dezactivată",
            "Despre AnimeRoTV " + versionName,
            "Interfață TV: " + if (nativeEnabled) "Nativă (beta)" else "Clasică"
        )
        settingsDialog = android.app.AlertDialog.Builder(this).setTitle("AnimeRoTV • Setări Android TV")
            .setItems(rows) { _, i ->
                when (i) {
                    0 -> showNativeNavigation()
                    1 -> startVoiceSearch()
                    2 -> { nativePrefs.edit().putInt("cursorSpeed", speed % 3 + 1).apply(); root.post { showNativeSettings() } }
                    3 -> { nativePrefs.edit().putInt("cursorIdle", if (idle == 3) 5 else if (idle == 5) 10 else 3).apply(); root.post { showNativeSettings() } }
                    4 -> { nativePrefs.edit().putBoolean("intro", !intro).apply(); root.post { showNativeSettings() } }
                    5 -> showDiagnostics()
                    6 -> confirmCacheClear()
                    7 -> root.post { enterVideoPip() }
                    8 -> checkUpdates(true)
                    9 -> { nativePrefs.edit().putBoolean("updates", !updates).apply(); root.post { showNativeSettings() } }
                    11 -> {
                        if (nativeEnabled) switchToClassic()
                        else { nativePrefs.edit().putBoolean("nativeUi", true).apply(); nativePage.value = "Acasă"; root.post { scanNativeHome() } }
                    }
                    10 -> android.app.AlertDialog.Builder(this).setTitle("AnimeRoTV " + versionName)
                        .setMessage("Android TV Edition • Playerul și catalogul online rămân sincronizate. MENU deschide setările; în playerul extern MENU controlează cursorul.")
                        .setPositiveButton("OK", null).show()
                }
            }.setNegativeButton("Închide", null).create()
        settingsDialog?.show()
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
        if (!canUsePage() || externalPlayerOpen || directPlaying) { notifyNative("Închide playerul pentru a căuta."); return }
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

    private fun checkUpdates(manual: Boolean) {
        if (updateRunning) { if (manual) notifyNative("Verificarea este în desfășurare."); return }
        val now = System.currentTimeMillis()
        if (!manual && now - nativePrefs.getLong("lastUpdateCheck", 0L) < 86400000L) return
        updateRunning = true
        Thread {
            var found: String? = null
            var failure = false
            try {
                val connection = URL("https://api.github.com/repos/razvanbug27/AnimeRoTv/releases/latest").openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 5000; connection.readTimeout = 5000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    if (connection.responseCode == 200) {
                        val tag = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optString("tag_name")
                        if (Regex("v?[0-9]+[.][0-9]+[.][0-9]+").matches(tag)) found = tag.removePrefix("v") else failure = true
                    } else failure = true
                } finally { connection.disconnect() }
            } catch (_: Exception) { failure = true }
            runOnUiThread {
                updateRunning = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!failure && found != null) {
                    nativePrefs.edit().putLong("lastUpdateCheck", now).apply()
                    val remote = found!!
                    fun numbers(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
                    val a = numbers(remote); val b = numbers(versionName)
                    val newer = (0..2).map { (a.getOrNull(it) ?: 0).compareTo(b.getOrNull(it) ?: 0) }.firstOrNull { it != 0 } == 1
                    latestVersion = if (newer) remote else null
                    if (newer && manual) android.app.AlertDialog.Builder(this).setTitle("Actualizare disponibilă: " + remote)
                        .setMessage("Descarcă versiunea oficială din pagina Releases. Instalarea rămâne manuală.")
                        .setPositiveButton("Deschide Releases") { _, _ ->
                            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/razvanbug27/AnimeRoTv/releases/latest"))) }
                            catch (_: Exception) { notifyNative("Deschide pagina Releases GitHub de pe telefon.") }
                        }.setNegativeButton("Mai târziu", null).show()
                    else if (newer && !directPlaying && !externalPlayerOpen) notifyNative("AnimeRoTV " + remote + " este disponibil.")
                    else if (manual) notifyNative("Ai ultima versiune disponibilă.")
                } else if (manual) notifyNative("Nu am putut verifica actualizările. Încearcă din nou.")
            }
        }.start()
    }

    private fun startNativeScan() {
        if (!isTv || nativeScanRunning) return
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
        root.postDelayed(nativeScan, if (nativeProfiles.value != null) 2500L else if (nativeVisible) 12000L else 800L)
        if (!nativeEnabled || !introDone || introPlayer != null || fullscreenView != null ||
            pipRequested || browserDead || errorPanel.visibility == View.VISIBLE || !canUsePage() || nativeScanBusy || nativeProfileBusy) return
        nativeScanBusy = true
        val generation = nativeGeneration
        browser.evaluateJavascript(NATIVE_SNAPSHOT) { raw ->
            if (generation != nativeGeneration || !nativeScanRunning) return@evaluateJavascript
            nativeScanBusy = false
            if (!nativeEnabled || !canUsePage() || fullscreenView != null || errorPanel.visibility == View.VISIBLE) return@evaluateJavascript
            val json = runCatching { JSONTokener(raw ?: "null").nextValue() as? String }.getOrNull()
            if (json == null) { nativeProfiles.value = null; nativeLastJson = ""; hideNativeHome(); return@evaluateJavascript }
            val objectValue = runCatching { JSONObject(json) }.getOrNull() ?: return@evaluateJavascript
            if (objectValue.optString("screen") == "profiles") {
                if (nativeProfileClassic) { hideNativeHome(); return@evaluateJavascript }
                if (json != nativeLastJson || nativeProfiles.value == null) {
                    nativeProfiles.value = runCatching { NativeProfilesSnapshot.parse(objectValue) }.getOrNull()
                    nativeLastJson = json
                }
                if (nativeProfiles.value != null) showNativeHome()
                return@evaluateJavascript
            }
            nativeProfileClassic = false
            nativeProfiles.value = null
            if (json != nativeLastJson) {
                val data = runCatching { NativeCatalogSnapshot.parse(objectValue) }.getOrNull()
                if (data == null || data.items.isEmpty()) { hideNativeHome(); return@evaluateJavascript }
                if (nativeData.value.profile != data.profile) { nativePage.value = "Acasă"; nativeQuery.value = "" }
                nativeData.value = data
                nativeLastJson = json
            }
            if (!nativeVisible && nativeData.value.items.isNotEmpty()) showNativeHome()
        }
    }

    private fun showNativeHome() {
        if (nativeVisible || !nativeEnabled || !canUsePage()) return
        setCursorActive(false)
        externalPlayerOpen = false
        nativeVisible = true
        val panel = nativeHome ?: ComposeView(this).also { compose ->
            compose.setContent {
                val profiles = nativeProfiles.value
                if (profiles != null) NativeProfilesScreen(
                    data = profiles, message = nativeProfileMessage.value,
                    onSelect = { selectNativeProfile(it) },
                    onSave = { id, name, avatar, kids -> saveNativeProfile(id, name, avatar, kids) },
                    onDelete = { deleteNativeProfile(it) },
                    onClose = { closeNativeProfiles() }, onClassic = { openClassicProfiles() }
                ) else NativeTvHome(
                    data = nativeData.value, page = nativePage.value, query = nativeQuery.value,
                    onPage = { nativePage.value = it; if (it != "Caută") nativeQuery.value = "" },
                    onQuery = { nativeQuery.value = it },
                    onOpen = { item, resume -> openNativeTitle(item.id, resume) },
                    onProfile = { openNativeProfiles() }, onSettings = { showNativeSettings() },
                    onClassic = { switchToClassic() }, onVoice = { startVoiceSearch() }
                )
            }
            root.addView(compose, FrameLayout.LayoutParams(-1, -1))
            nativeHome = compose
        }
        browser.visibility = View.INVISIBLE
        panel.visibility = View.VISIBLE
        panel.bringToFront()
        panel.requestFocus()
    }

    private fun hideNativeHome() {
        if (!nativeVisible) return
        nativeVisible = false
        nativeHome?.visibility = View.GONE
        if (!browserDead && ::browser.isInitialized && fullscreenView == null && introPlayer == null) {
            browser.visibility = View.VISIBLE
            browser.requestFocus()
        }
    }

    private fun switchToClassic() {
        nativePrefs.edit().putBoolean("nativeUi", false).apply()
        nativeProfiles.value = null
        nativeLastJson = ""
        nativeGeneration++
        nativeScanBusy = false
        hideNativeHome()
        notifyNative("Interfață clasică. Revii la Native UI din MENU → Interfață TV.")
    }

    private fun openNativeProfiles() {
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

    private fun openNativeTitle(id: Int, resume: Boolean) {
        if (id <= 0 || !nativeVisible || !canUsePage()) return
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
        private val NATIVE_SNAPSHOT = """
            (function(){
              try{
                if(typeof allKnownAnime!=='function'||typeof ageAllowed!=='function'||typeof activeProfileId==='undefined'||typeof PROFILE_AVATARS==='undefined')return null;
                var panel=document.getElementById('profiles');if(!panel)return null;
                if(!panel.hidden){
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
              function send(){queued=false;if(!port)return;var s=document.querySelector('#modal.open #atvStage.expanded'),v=s&&s.querySelector('video');var state=s&&s.querySelector('iframe')?'external':v&&!v.paused&&!v.ended?'playing':'idle';if(state!==last){last=state;port.postMessage(state)}}
              function queue(){if(!queued){queued=true;requestAnimationFrame(send)}}
              window.addEventListener('message',function(e){if(e.data!=='atv-native-port-v2'||!e.ports||!e.ports[0])return;if(e.origin&&e.origin!=='null'&&e.origin!==location.origin)return;port=e.ports[0];last='';send();surface='';surfaceChanged()});
              var modal=document.getElementById('modal'),profilePanel=document.getElementById('profiles'),surface='';
              function surfaceChanged(){var next=(modal&&modal.classList.contains('open')?'player':'home')+(profilePanel&&!profilePanel.hidden?':profiles':'');if(next!==surface){surface=next;if(port)port.postMessage('surface')}}
              if(modal){new MutationObserver(queue).observe(modal,{subtree:true,childList:true,attributes:true,attributeFilter:['class']});new MutationObserver(surfaceChanged).observe(modal,{attributes:true,attributeFilter:['class']})}
              if(profilePanel)new MutationObserver(surfaceChanged).observe(profilePanel,{attributes:true,attributeFilter:['hidden']});
              ['playing','pause','ended','emptied'].forEach(function(n){document.addEventListener(n,queue,true)});
              var settings=document.querySelector('#homeCustomize details');
              if(settings&&!document.getElementById('atvNativeSettings')){var button=document.createElement('button');button.id='atvNativeSettings';button.type='button';button.className='btn ghost';button.textContent='⚙ Setări native Android TV';button.onclick=function(){if(port)port.postMessage('settings');else alert('Apasă MENU pe telecomandă pentru setările Android TV.')};settings.appendChild(button)}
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
