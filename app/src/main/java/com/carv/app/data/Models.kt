package com.carv.app.data

data class Site(val url: String, val title: String, val time: Long = 0L)

enum class ThemeMode { System, Dark, Light }

data class Settings(
    val theme: ThemeMode = ThemeMode.Dark,
    val desktopByDefault: Boolean = false,
    val blockVideoInCar: Boolean = true,
    val immersiveBrowsing: Boolean = false,
    val autoReconnectMirror: Boolean = true,
    val saveHistory: Boolean = true,
    val carMirrorTestMode: Boolean = false,
)

val DefaultShortcuts = listOf(
    Site("https://www.google.com", "Google"),
    Site("https://www.youtube.com", "YouTube"),
    Site("https://www.netflix.com", "Netflix"),
    Site("https://www.primevideo.com", "Prime Video"),
    Site("https://open.spotify.com", "Spotify"),
    Site("https://music.apple.com", "Apple Music"),
    Site("https://maps.google.com", "Google Maps"),
)
