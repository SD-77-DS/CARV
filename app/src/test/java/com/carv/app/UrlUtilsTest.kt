package com.carv.app

import com.carv.app.data.UrlUtils
import org.junit.Assert.*
import org.junit.Test

class UrlUtilsTest {
    @Test fun blankStaysBlank() = assertEquals("", UrlUtils.resolve("   "))
    @Test fun domainGetsHttps() = assertEquals("https://example.com", UrlUtils.resolve("example.com"))
    @Test fun httpIsUpgraded() = assertEquals("https://example.com/a", UrlUtils.resolve("http://example.com/a"))
    @Test fun httpsKept() = assertEquals("https://example.com", UrlUtils.resolve("https://example.com"))
    @Test fun wordsBecomeSearch() = assertEquals("https://www.google.com/search?q=best+pizza", UrlUtils.resolve("best pizza"))
    @Test fun singleWordIsSearch() = assertTrue(UrlUtils.resolve("pizza").startsWith(UrlUtils.SEARCH_URL))
    @Test fun hostStripsWww() = assertEquals("example.com", UrlUtils.host("https://www.example.com/x"))
    @Test fun secureDetection() { assertTrue(UrlUtils.isSecure("https://a.b")); assertFalse(UrlUtils.isSecure("http://a.b")) }
    @Test fun onlyWebSchemes() { assertTrue(UrlUtils.isWebScheme("https://a.b")); assertFalse(UrlUtils.isWebScheme("intent://x")); assertFalse(UrlUtils.isWebScheme("file:///x")) }
}
