package com.carv.app.ui.browser

import android.annotation.SuppressLint
import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.carv.app.CarvApp
import com.carv.app.data.Site
import com.carv.app.data.UrlUtils

class TabState(val id: Long, val isPrivate: Boolean, startUrl: String, desktop: Boolean) {
    var url by mutableStateOf(startUrl)
    var title by mutableStateOf("")
    var progress by mutableStateOf(0f)
    var loading by mutableStateOf(false)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var desktop by mutableStateOf(desktop)
    var zoom by mutableStateOf(100)
    var error by mutableStateOf<String?>(null)
    var findCount by mutableStateOf(0)
    var findIndex by mutableStateOf(0)
    var webView: WebView? = null
    val isHome get() = url.isBlank()
    val displayTitle get() = title.ifBlank { if (url.isBlank()) "New Tab" else UrlUtils.host(url) }
}

class BrowserViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CarvApp.instance.store
    private var nextId = 1L

    val tabs = mutableStateListOf<TabState>()
    var currentId by mutableStateOf(0L)
    var showTabSwitcher by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var customView by mutableStateOf<View?>(null)
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    val current get() = tabs.firstOrNull { it.id == currentId }

    private val desktopUa =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"

    init { newTab() }

    fun newTab(url: String = "", private: Boolean = false) {
        val t = TabState(nextId++, private, url, store.settings.value.desktopByDefault)
        tabs.add(t)
        currentId = t.id
        showTabSwitcher = false
    }

    fun select(id: Long) { currentId = id; showTabSwitcher = false }

    fun close(id: Long) {
        val i = tabs.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = tabs.removeAt(i)
        destroy(t)
        if (tabs.isEmpty()) newTab() else if (currentId == id) currentId = tabs[(i - 1).coerceAtLeast(0)].id
        if (tabs.none { it.isPrivate }) deletePrivateProfile()
    }

    fun closeAllPrivate() { tabs.filter { it.isPrivate }.map { it.id }.forEach(::close) }

    /** Open [input] (URL or search terms) in the current tab, or a new one. */
    fun open(input: String, inNewTab: Boolean = false) {
        val url = UrlUtils.resolve(input)
        if (inNewTab || current == null) newTab(url) else navigate(current!!, url)
    }

    fun navigate(tab: TabState, url: String) {
        tab.error = null
        tab.url = url
        tab.webView?.loadUrl(url)
    }

    fun goHome(tab: TabState) {
        tab.url = ""; tab.title = ""; tab.error = null; tab.progress = 0f; tab.loading = false
    }

    fun reloadOrStop(tab: TabState) {
        val w = tab.webView ?: return
        if (tab.loading) w.stopLoading() else w.reload()
    }

    fun back(tab: TabState) { if (tab.canBack) tab.webView?.goBack() else if (!tab.isHome) goHome(tab) }
    fun forward(tab: TabState) { tab.webView?.goForward() }

    fun toggleDesktop(tab: TabState) {
        tab.desktop = !tab.desktop
        tab.webView?.let { applyUa(it, tab); it.reload() }
    }

    fun setZoom(tab: TabState, pct: Int) {
        tab.zoom = pct.coerceIn(50, 250)
        tab.webView?.settings?.textZoom = tab.zoom
    }

    fun find(tab: TabState, q: String) {
        val w = tab.webView ?: return
        if (q.isBlank()) { w.clearMatches(); tab.findCount = 0; tab.findIndex = 0 } else w.findAllAsync(q)
    }
    fun findNext(tab: TabState, forward: Boolean) { tab.webView?.findNext(forward) }
    fun endFind(tab: TabState) { tab.webView?.clearMatches(); tab.findCount = 0 }

    fun readerMode(tab: TabState) { tab.webView?.evaluateJavascript(READER_JS, null) }

    fun toggleBookmark(tab: TabState) {
        if (tab.url.isNotBlank()) store.toggleBookmark(Site(tab.url, tab.displayTitle))
    }

    fun clearWebData(includeCache: Boolean = true) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        tabs.forEach { t ->
            t.webView?.clearFormData()
            if (includeCache) t.webView?.clearCache(true)
        }
    }

    fun exitCustomView() {
        customCallback?.onCustomViewHidden(); customCallback = null; customView = null
    }

    // ---------- WebView ----------

    @SuppressLint("SetJavaScriptEnabled")
    fun webViewFor(ctx: Context, tab: TabState): WebView {
        tab.webView?.let { return it }
        val w = WebView(ctx)
        if (tab.isPrivate && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE)
                WebViewCompat.setProfile(w, PRIVATE_PROFILE)
            }
        }
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !tab.isPrivate || WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = tab.zoom
            mediaPlaybackRequiresUserGesture = true
            if (tab.isPrivate) {
                cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                @Suppress("DEPRECATION") saveFormData = false
            }
        }
        applyUa(w, tab)
        w.webViewClient = client(tab)
        w.webChromeClient = chrome(tab)
        w.setFindListener { active, count, done ->
            if (done) { tab.findIndex = if (count == 0) 0 else active + 1; tab.findCount = count }
        }
        w.setDownloadListener(DownloadListener { url, ua, cd, mime, _ ->
            val name = URLUtil.guessFileName(url, cd, mime)
            val req = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mime)
                .addRequestHeader("User-Agent", ua)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
            ctx.getSystemService(DownloadManager::class.java).enqueue(req)
            android.widget.Toast.makeText(ctx, "Downloading $name", android.widget.Toast.LENGTH_SHORT).show()
        })
        tab.webView = w
        if (tab.url.isNotBlank()) w.loadUrl(tab.url)
        return w
    }

    private fun applyUa(w: WebView, tab: TabState) {
        w.settings.apply {
            userAgentString = if (tab.desktop) desktopUa else null
            useWideViewPort = tab.desktop
            loadWithOverviewMode = tab.desktop
        }
    }

    private fun client(tab: TabState) = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
            com.carv.app.data.AdBlock.intercept(store.settings.value.adBlock, request)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            tab.loading = true; tab.url = url; tab.error = null
        }

        override fun onPageFinished(view: WebView, url: String) {
            tab.loading = false
            tab.title = view.title.orEmpty()
            tab.canBack = view.canGoBack(); tab.canForward = view.canGoForward()
            if (!tab.isPrivate) store.addHistory(Site(url, tab.displayTitle))
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            tab.url = url; tab.canBack = view.canGoBack(); tab.canForward = view.canGoForward()
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url.toString()
            if (UrlUtils.isWebScheme(u)) return false
            if (request.url.scheme in setOf("mailto", "tel")) {
                runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) tab.error = error.description?.toString() ?: "Could not load page"
        }

        // Never proceed past certificate errors.
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            tab.error = "This site's security certificate is not trusted, so CARV blocked it."
        }
    }

    private fun chrome(tab: TabState) = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) { tab.progress = newProgress / 100f }
        override fun onReceivedTitle(view: WebView, title: String?) { tab.title = title.orEmpty() }
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            customCallback?.onCustomViewHidden()
            customView = view; customCallback = callback
        }
        override fun onHideCustomView() { customView = null; customCallback = null }
        override fun onPermissionRequest(request: android.webkit.PermissionRequest) { request.deny() }
        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: android.webkit.GeolocationPermissions.Callback) {
            callback.invoke(origin, false, false)
        }
    }

    private fun destroy(t: TabState) {
        t.webView?.let { (it.parent as? android.view.ViewGroup)?.removeView(it); it.destroy() }
        t.webView = null
    }

    private fun deletePrivateProfile() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching { ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE) }
        }
    }

    override fun onCleared() { tabs.forEach(::destroy); deletePrivateProfile() }

    companion object {
        const val PRIVATE_PROFILE = "carv_private"
        private val READER_JS = """
            (function(){
              var root=document.querySelector('article')||document.querySelector('main')||document.body;
              var nodes=root.querySelectorAll('h1,h2,h3,p,img,li');var out='';
              nodes.forEach(function(n){
                if(n.tagName==='IMG'){if(n.width>150)out+='<img src="'+n.src+'">';}
                else if(n.innerText&&n.innerText.trim().length>25||/^H/.test(n.tagName))out+='<'+n.tagName+'>'+n.innerText+'</'+n.tagName+'>';
              });
              document.body.innerHTML='<div id="r">'+out+'</div>';
              document.head.innerHTML='<meta name="viewport" content="width=device-width,initial-scale=1"><style>'+
              'body{background:#111;color:#eee;font:19px/1.65 -apple-system,Roboto,sans-serif;margin:0}'+
              '#r{max-width:680px;margin:auto;padding:24px 18px}img{max-width:100%;border-radius:12px}h1,h2,h3{line-height:1.25}</style>';
            })();
        """.trimIndent()
    }
}
