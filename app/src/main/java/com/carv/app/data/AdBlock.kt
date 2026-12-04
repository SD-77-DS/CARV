package com.carv.app.data

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Built-in ad & tracker blocking (DNS/host-list style, like AdGuard's base filters).
 * Requests to listed domains, and any subdomain of them, are answered with an empty response.
 */
object AdBlock {
    @Volatile private var domains: Set<String> = emptySet()
    private val builtIn = """
        doubleclick.net googlesyndication.com googleadservices.com google-analytics.com googletagmanager.com
        googletagservices.com adservice.google.com pagead2.googlesyndication.com 2mdn.net admob.com
        adsrvr.org adnxs.com adsafeprotected.com advertising.com taboola.com outbrain.com criteo.com criteo.net
        rubiconproject.com pubmatic.com openx.net casalemedia.com contextweb.com indexww.com sharethrough.com
        amazon-adsystem.com moatads.com scorecardresearch.com quantserve.com quantcount.com chartbeat.com
        hotjar.com mixpanel.com segment.io segment.com amplitude.com fullstory.com crazyegg.com mouseflow.com
        facebook.net connect.facebook.net an.facebook.com ads.twitter.com analytics.twitter.com ads-twitter.com
        ads.linkedin.com ads.pinterest.com ads.tiktok.com analytics.tiktok.com ads.yahoo.com yieldmo.com
        smartadserver.com adform.net adition.com bidswitch.net media.net teads.tv teads.com zedo.com
        revcontent.com mgid.com popads.net popcash.net propellerads.com exoclick.com juicyads.com trafficjunky.net
        adcolony.com unityads.unity3d.com applovin.com mopub.com inmobi.com vungle.com chartboost.com
        ads.youtube.com imasdk.googleapis.com
        branch.io app-measurement.com crashlytics.com flurry.com appsflyer.com adjust.com kochava.com
        sentry.io bugsnag.com newrelic.com nr-data.net optimizely.com bat.bing.com clarity.ms
        ad.doubleclick.net securepubads.g.doubleclick.net tpc.googlesyndication.com
        serving-sys.com adsymptotic.com bluekai.com demdex.net krxd.net rlcdn.com tapad.com turn.com
        lijit.com spotxchange.com springserve.com 33across.com sovrn.com undertone.com conversantmedia.com
    """.trim().split(Regex("\\s+")).toHashSet()
    init { domains = builtIn }

    private const val LIST_URL = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    /** Loads the cached AdGuard DNS filter and refreshes it in the background when older than a week. */
    fun init(context: android.content.Context) {
        val f = java.io.File(context.filesDir, "adguard-dns.txt")
        Thread {
            runCatching { if (f.exists()) domains = builtIn + parse(f.readLines()) }
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > MAX_AGE_MS) runCatching {
                val c = java.net.URL(LIST_URL).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 20_000
                val lines = c.inputStream.bufferedReader().readLines()
                val parsed = parse(lines)
                if (parsed.size > 1000) { f.writeText(lines.joinToString("\n")); domains = builtIn + parsed }
            }
        }.start()
    }

    /** Keeps plain `||domain^` blocking rules; ignores exceptions and anything with modifiers/paths. */
    private fun parse(lines: List<String>): Set<String> {
        val out = HashSet<String>(60_000)
        for (l in lines) {
            if (!l.startsWith("||") || !l.endsWith("^")) continue
            val d = l.substring(2, l.length - 1)
            if (d.isNotEmpty() && d.all { it.isLetterOrDigit() || it == '.' || it == '-' } && '.' in d) out.add(d.lowercase())
        }
        return out
    }

    fun isBlocked(host: String?): Boolean {
        var h = host?.lowercase() ?: return false
        val set = domains
        while (true) {
            if (h in set) return true
            val i = h.indexOf('.')
            if (i < 0 || h.indexOf('.', i + 1) < 0) return false
            h = h.substring(i + 1)
        }
    }

    /** Returns an empty response for blocked requests, or null to let the request through. */
    fun intercept(enabled: Boolean, request: WebResourceRequest): WebResourceResponse? {
        if (!enabled || request.isForMainFrame || !isBlocked(request.url.host)) return null
        return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }
}
