package com.carv.app.data

import java.net.URI

/** Pure URL helpers (unit-tested, no Android dependencies). */
object UrlUtils {
    const val SEARCH_URL = "https://www.google.com/search?q="
    private val hostLike = Regex("^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9-]+)+(:\\d+)?([/?#].*)?$")

    /** Turns address-bar input into a loadable https URL, or a Google search. Blank stays blank. */
    fun resolve(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("https://", true) -> t
            t.startsWith("http://", true) -> "https://" + t.substring(7) // HTTPS-only browsing
            t.contains(' ') -> search(t)
            t.startsWith("localhost", true) -> "https://$t"
            hostLike.matches(t) -> "https://$t"
            else -> search(t)
        }
    }

    fun search(q: String): String = SEARCH_URL + java.net.URLEncoder.encode(q, "UTF-8")

    fun isSecure(url: String) = url.startsWith("https://", true)

    fun host(url: String): String = try {
        URI(url).host?.removePrefix("www.") ?: url
    } catch (e: Exception) { url }

    /** Only web schemes may be loaded inside the browser. */
    fun isWebScheme(url: String) = url.startsWith("https://", true) || url.startsWith("http://", true)
}
