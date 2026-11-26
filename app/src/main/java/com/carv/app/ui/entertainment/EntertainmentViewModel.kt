package com.carv.app.ui.entertainment

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.carv.app.CarvApp

class EntertainmentViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CarvApp.instance.store
    val player: ExoPlayer = ExoPlayer.Builder(app).build()
    var current by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)

    init {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { error = "Playback failed: ${e.errorCodeName}" }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) error = null }
        })
        store.lastMedia()?.let { prepare(it, autoPlay = false) }
    }

    fun play(uri: String) = prepare(uri, autoPlay = true)

    private fun prepare(uri: String, autoPlay: Boolean) {
        savePosition()
        current = uri; error = null
        player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)), store.playbackPosition(uri))
        player.prepare()
        player.playWhenReady = autoPlay
        store.saveLastMedia(uri)
    }

    fun savePosition() {
        val c = current ?: return
        val d = player.duration
        // Don't resume from the last 5 seconds.
        store.savePlaybackPosition(c, if (d > 0 && player.currentPosition > d - 5_000) 0 else player.currentPosition)
    }

    fun pause() { player.pause(); savePosition() }

    override fun onCleared() { savePosition(); player.release() }

    companion object {
        const val SAMPLE = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
    }
}
