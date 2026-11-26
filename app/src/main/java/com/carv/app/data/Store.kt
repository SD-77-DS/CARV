package com.carv.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only persistence (SharedPreferences, app-private, no backup, no network).
 * Nothing sensitive is stored: bookmarks, shortcuts, non-private history and preferences.
 * Private tabs never write here.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("carv", Context.MODE_PRIVATE)

    private val _bookmarks = MutableStateFlow(readSites("bookmarks"))
    val bookmarks: StateFlow<List<Site>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow(readSites("history"))
    val history: StateFlow<List<Site>> = _history.asStateFlow()

    private val _shortcuts = MutableStateFlow(
        if (prefs.contains("shortcuts")) readSites("shortcuts") else DefaultShortcuts
    )
    val shortcuts: StateFlow<List<Site>> = _shortcuts.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun toggleBookmark(site: Site) {
        val cur = _bookmarks.value
        _bookmarks.value = if (cur.any { it.url == site.url }) cur.filterNot { it.url == site.url } else listOf(site) + cur
        writeSites("bookmarks", _bookmarks.value)
    }

    fun isBookmarked(url: String) = _bookmarks.value.any { it.url == url }

    fun addHistory(site: Site) {
        if (!_settings.value.saveHistory || site.url.isBlank()) return
        val entry = site.copy(time = System.currentTimeMillis())
        _history.value = (listOf(entry) + _history.value.filterNot { it.url == site.url }).take(500)
        writeSites("history", _history.value)
    }

    fun removeHistory(url: String) {
        _history.value = _history.value.filterNot { it.url == url }
        writeSites("history", _history.value)
    }

    fun clearHistory() {
        _history.value = emptyList()
        writeSites("history", emptyList())
    }

    fun addShortcut(site: Site) {
        if (_shortcuts.value.any { it.url == site.url }) return
        _shortcuts.value = _shortcuts.value + site
        writeSites("shortcuts", _shortcuts.value)
    }

    fun removeShortcut(url: String) {
        _shortcuts.value = _shortcuts.value.filterNot { it.url == url }
        writeSites("shortcuts", _shortcuts.value)
    }

    fun resetShortcuts() {
        _shortcuts.value = DefaultShortcuts
        writeSites("shortcuts", DefaultShortcuts)
    }

    fun update(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit()
            .putString("theme", s.theme.name)
            .putBoolean("desktop", s.desktopByDefault)
            .putBoolean("blockVideo", s.blockVideoInCar)
            .putBoolean("immersive", s.immersiveBrowsing)
            .putBoolean("autoReconnect", s.autoReconnectMirror)
            .putBoolean("saveHistory", s.saveHistory)
            .putBoolean("carMirrorTest", s.carMirrorTestMode)
            .apply()
    }

    // Resume playback positions (Entertainment)
    fun playbackPosition(key: String): Long = prefs.getLong("pos_$key", 0L)
    fun savePlaybackPosition(key: String, ms: Long) { prefs.edit().putLong("pos_$key", ms).apply() }
    fun lastMedia(): String? = prefs.getString("lastMedia", null)
    fun saveLastMedia(uri: String) { prefs.edit().putString("lastMedia", uri).apply() }

    fun clearAll() {
        clearHistory()
        prefs.edit().remove("lastMedia").apply()
        prefs.all.keys.filter { it.startsWith("pos_") }.forEach { prefs.edit().remove(it).apply() }
    }

    private fun readSettings() = Settings(
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", "Dark")!!) }.getOrDefault(ThemeMode.Dark),
        desktopByDefault = prefs.getBoolean("desktop", false),
        blockVideoInCar = prefs.getBoolean("blockVideo", true),
        immersiveBrowsing = prefs.getBoolean("immersive", false),
        autoReconnectMirror = prefs.getBoolean("autoReconnect", true),
        saveHistory = prefs.getBoolean("saveHistory", true),
        carMirrorTestMode = prefs.getBoolean("carMirrorTest", false),
    )

    private fun readSites(key: String): List<Site> = runCatching {
        val arr = JSONArray(prefs.getString(key, "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Site(o.getString("u"), o.optString("t"), o.optLong("ts"))
        }
    }.getOrDefault(emptyList())

    private fun writeSites(key: String, list: List<Site>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title).put("ts", it.time)) }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
