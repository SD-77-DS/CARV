package com.carv.app.ui.entertainment

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.ui.PlayerView
import com.carv.app.CarvApp
import com.carv.app.connect.CarLink
import com.carv.app.data.DefaultShortcuts
import com.carv.app.ui.components.*
import com.carv.app.ui.home.Monogram
import com.carv.app.ui.theme.*

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun EntertainmentScreen(vm: EntertainmentViewModel, openWeb: (String) -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val settings by CarvApp.instance.store.settings.collectAsState()
    val devices by CarvApp.instance.devices.state.collectAsState()
    val blocked = settings.blockVideoInCar && devices.car != CarLink.Disconnected
    var landscape by remember { mutableStateOf(false) }
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    var url by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.play(it.toString())
        }
    }

    // Pause when the app leaves the foreground or the car link makes video unsafe.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) vm.pause() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(blocked) { if (blocked) vm.pause() }
    DisposableEffect(landscape) {
        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Entertainment", style = MaterialTheme.typography.headlineLarge)

        if (blocked) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, null, tint = Warn)
                    Text("Video is paused while a car is connected", style = MaterialTheme.typography.titleMedium)
                    Text("For safety CARV doesn't play video while Android Auto or the car is connected. Disconnect, or turn this off in Settings if you're a passenger.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            GlassCard(Modifier.fillMaxWidth().aspectRatio(16f / 9f), corner = 24) {
                AndroidView(
                    factory = { c -> PlayerView(c).apply { player = vm.player; setShowNextButton(false); setShowPreviousButton(false) } },
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),
                )
            }
            vm.error?.let { Text(it, color = Bad) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Volume")
                Slider(volume, { volume = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = 0f..maxVol)
                IconButton({ landscape = !landscape }) { Icon(if (landscape) Icons.Rounded.StayCurrentPortrait else Icons.Rounded.ScreenRotation, "Landscape") }
                IconButton({ runCatching { ctx.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Icon(Icons.Rounded.Cast, "Cast") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(url, { url = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Video URL (https)") }, shape = RoundedCornerShape(16.dp))
                FilledIconButton({ if (url.startsWith("https://")) vm.play(url.trim()) }, enabled = url.startsWith("https://")) { Icon(Icons.Rounded.PlayArrow, "Play URL") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton({ picker.launch(arrayOf("video/*", "audio/*")) }) { Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text("Open file") }
                FilledTonalButton({ vm.play(EntertainmentViewModel.SAMPLE) }) { Icon(Icons.Rounded.PlayCircle, null); Spacer(Modifier.width(6.dp)); Text("Sample") }
            }
        }

        SectionTitle("Web entertainment")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(DefaultShortcuts.filter { it.title in setOf("YouTube", "Netflix", "Prime Video", "Spotify", "Apple Music") }) { s ->
                GlassCard(Modifier.width(120.dp), corner = 20, onClick = { if (!blocked) openWeb(s.url) }) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Monogram(s.title, 44); Spacer(Modifier.height(8.dp))
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
