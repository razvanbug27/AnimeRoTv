package ro.animero.tv

import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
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
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return if (request.isForMainFrame) !isSite(request.url)
                    else request.url.scheme !in listOf("https", "about", "blob", "data")
                }

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    !isSite(Uri.parse(url))

                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    if (isSite(Uri.parse(url))) errorPanel.visibility = View.GONE
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (isTv && isSite(Uri.parse(url)) && errorPanel.visibility != View.VISIBLE) {
                        view.evaluateJavascript(TV_NAV, null)
                    }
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
                if (introPlayer != null) { finishTvIntro(); return }
                if (fullscreenView != null) {
                    leaveFullscreen()
                    return
                }
                if (errorPanel.visibility == View.VISIBLE) {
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
        if (isTv && !introDone) {
            startTvIntro()
        } else {
            if (savedInstanceState == null || browser.restoreState(savedInstanceState) == null) {
                browser.loadUrl(if (isTv) tvPage else site)
            }
            browser.requestFocus()
        }
    }

    private fun startTvIntro() {
        browser.visibility = View.INVISIBLE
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
        browser.visibility = View.VISIBLE
        browser.loadUrl(tvPage)
        browser.requestFocus()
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
        errorPanel.visibility = View.VISIBLE
        errorPanel.getChildAt(1).requestFocus()
    }

    @Suppress("DEPRECATION")
    private fun leaveFullscreen() {
        val view = fullscreenView ?: return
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
        if (introPlayer == null) browser.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        super.onPause()
        introPlayer?.pause()
        introHandler.removeCallbacks(introTimeout)
        browser.onPause()
    }

    override fun onResume() {
        super.onResume()
        browser.onResume()
        introPlayer?.let { it.play(); introHandler.removeCallbacks(introTimeout); introHandler.postDelayed(introTimeout, 60000L) }
    }

    override fun onDestroy() {
        if (introPlayer != null || introView != null) releaseTvIntro()
        leaveFullscreen()
        browser.stopLoading()
        root.removeView(browser)
        browser.destroy()
        super.onDestroy()
    }

    companion object {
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
