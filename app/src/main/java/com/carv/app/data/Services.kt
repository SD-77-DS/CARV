package com.carv.app.data

import androidx.annotation.DrawableRes
import com.carv.app.R

data class Service(val title: String, val url: String, @DrawableRes val icon: Int)

val StreamingServices = listOf(
    Service("YouTube", "https://www.youtube.com", R.drawable.svc_youtube),
    Service("Netflix", "https://www.netflix.com", R.drawable.svc_netflix),
    Service("Prime Video", "https://www.primevideo.com", R.drawable.svc_prime),
    Service("Spotify", "https://open.spotify.com", R.drawable.svc_spotify),
    Service("Apple Music", "https://music.apple.com", R.drawable.svc_applemusic),
)
