package com.carv.app.car

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.carv.app.CarvApp
import com.carv.app.data.UrlUtils

/**
 * Native browsing on the car screen: a WebView is hosted on a private VirtualDisplay whose output
 * is the surface Android Auto gives us. Car touch events (tap / pan / fling) are forwarded to it.
 */
object CarBrowser {
    private var vd: VirtualDisplay? = null
    private var pres: Presentation? = null
    private var web: WebView? = null
    private var saved: Bundle? = null
    private var pendingUrl: String? = null

    fun open(url: String) { pendingUrl = url; web?.loadUrl(url) }

    fun attach(surface: Surface, w: Int, h: Int, dpi: Int) {
        detach()
        val app = CarvApp.instance
        val dm = app.getSystemService(DisplayManager::class.java)
        vd = dm.createVirtualDisplay(
            "CARV-web", w, h, dpi, surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        ) ?: return
        pres = BrowserPresentation(app, vd!!.display).also { it.show() }
    }

    fun detach() {
        web?.let { w -> saved = Bundle().also { w.saveState(it) }; w.destroy() }
        web = null
        runCatching { pres?.dismiss() }; pres = null
        vd?.release(); vd = null
    }

    fun back() { web?.takeIf { it.canGoBack() }?.goBack() }
    fun forward() { web?.takeIf { it.canGoForward() }?.goForward() }
    fun reload() { web?.reload() }

    fun clearData() {
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.WebStorage.getInstance().deleteAllData()
        web?.clearCache(true)
    }

    fun tap(x: Float, y: Float) {
        val w = web ?: return
        val t = SystemClock.uptimeMillis()
        for ((i, a) in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).withIndex()) {
            val e = MotionEvent.obtain(t, t + i * 40L, a, x, y, 0)
            w.dispatchTouchEvent(e); e.recycle()
        }
    }
    fun scroll(dx: Float, dy: Float) { web?.scrollBy(dx.toInt(), dy.toInt()) }
    fun fling(vx: Float, vy: Float) { web?.flingScroll(-vx.toInt(), -vy.toInt()) }

    private class BrowserPresentation(ctx: Context, display: Display) : Presentation(ctx, display) {
        private var custom: WebChromeClient.CustomViewCallback? = null

        @SuppressLint("SetJavaScriptEnabled")
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            val w = WebView(context)
            w.settings.apply {
                javaScriptEnabled = true; domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                if (CarvApp.instance.store.settings.value.desktopByDefault) {
                    userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
                    useWideViewPort = true; loadWithOverviewMode = true
                }
                allowFileAccess = false; allowContentAccess = false
            }
            w.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                    com.carv.app.data.AdBlock.intercept(CarvApp.instance.store.settings.value.adBlock, r)

                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val u = r.url.toString()
                    if (u.startsWith("http://", true)) { v.loadUrl("https://" + u.substring(7)); return true }
                    return !UrlUtils.isWebScheme(u)
                }
            }
            w.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    custom = callback; setContentView(view)
                }
                override fun onHideCustomView() {
                    custom?.onCustomViewHidden(); custom = null; setContentView(w)
                }
            }
            setContentView(w)
            web = w
            val s = saved
            val u = pendingUrl
            when {
                u != null -> w.loadUrl(u)
                s != null -> w.restoreState(s)
            }
            pendingUrl = null
        }
    }
}
