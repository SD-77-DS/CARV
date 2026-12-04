package com.carv.app.ui.mirror

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.carv.app.CarvApp
import com.carv.app.mirror.MirrorController
import com.carv.app.mirror.CarMirror
import com.carv.app.mirror.MirrorService
import com.carv.app.mirror.MirrorState
import com.carv.app.ui.components.*
import com.carv.app.ui.theme.*

@Composable
fun MirrorScreen() {
    val ctx = LocalContext.current
    val state by MirrorController.state.collectAsState()
    val devices by CarvApp.instance.devices.state.collectAsState()
    val display = devices.presentationDisplay

    val carState by com.carv.app.mirror.CarMirror.state.collectAsState()
    var toCar by remember { mutableStateOf(false) }
    lateinit var launchCapture: () -> Unit
    // Ask for notifications first, then (regardless of the answer) the capture prompt, so the
    // two system dialogs never compete. The foreground service works even if notifications are denied.
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { launchCapture() }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            if (!toCar) MirrorController.markStarting()
            ContextCompat.startForegroundService(
                ctx, Intent(ctx, MirrorService::class.java).putExtra(MirrorService.EXTRA_CODE, r.resultCode).putExtra(MirrorService.EXTRA_DATA, data).putExtra(MirrorService.EXTRA_CAR, toCar),
            )
        } else if (!toCar) MirrorController.fail("Screen capture permission was declined.")
    }

    launchCapture = { capture.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
    fun askAndCapture() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notif.launch(android.Manifest.permission.POST_NOTIFICATIONS) else launchCapture()
    }

    fun startCar() {
        toCar = true
        askAndCapture()
    }

    fun start() {
        toCar = false
        if (MirrorController.targetDisplay() == null) { MirrorController.fail("No external display detected."); return }
        askAndCapture()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Mirror", style = MaterialTheme.typography.headlineLarge)

        GlassCard(Modifier.fillMaxWidth()) {
            AnimatedContent(
                state, label = "mirror-state",
                transitionSpec = { (fadeIn() + scaleIn(spring(0.7f, 350f), initialScale = 0.92f)) togetherWith fadeOut() },
            ) { s ->
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val (color, title, detail) = when (s) {
                        MirrorState.Idle -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, "Not mirroring",
                            if (display != null) "${display.name} · ${display.width}×${display.height} is ready." else "No external display is connected. Plug in a USB-C display, or use Cast below.")
                        MirrorState.Starting -> Triple(Warn, "Starting…", "Waiting for the display to accept the stream.")
                        is MirrorState.Running -> Triple(Good, "Mirroring to ${s.displayName}", "${s.width}×${s.height} @ ${"%.0f".format(s.refreshRate)} Hz · live")
                        is MirrorState.Error -> Triple(Bad, "Mirroring stopped", s.message)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(color, pulse = s is MirrorState.Running || s == MirrorState.Starting)
                        Spacer(Modifier.width(10.dp)); Text(title, style = MaterialTheme.typography.titleLarge)
                    }
                    Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (s is MirrorState.Running) {
                        Button({ MirrorController.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) { Text("Disconnect") }
                    } else {
                        Button({ start() }, enabled = s != MirrorState.Starting && display != null) {
                            Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text(if (s is MirrorState.Error && s.canResume) "Resume mirroring" else "Start mirroring")
                        }
                    }
                }
            }
        }

        SectionTitle("Android Auto · developer mode")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (carState.running) Good else if (carState.projectionReady) Warn else MaterialTheme.colorScheme.onSurfaceVariant, carState.running)
                    Spacer(Modifier.width(10.dp))
                    Text(if (carState.running) "Mirroring to car" else "Mirror to Android Auto", style = MaterialTheme.typography.titleMedium)
                }
                Text(carState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("1. Start here (approve screen capture).  2. On the car screen open the \"CARV\" app.  Needs Android Auto developer mode › Unknown sources. Not for Play release.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (carState.projectionReady) Button({ com.carv.app.mirror.CarMirror.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) { Text("Stop") }
                else Button({ startCar() }) { Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text("Mirror to Android Auto") }
            }
        }

        SectionTitle("Wireless · works on any TV or wireless display")
        GlassCard(Modifier.fillMaxWidth(), onClick = {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CastConnected, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Cast / Smart View (recommended)", style = MaterialTheme.typography.titleMedium)
                    Text("Use Android's built-in Cast / Smart View to a TV or wireless display.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionTitle("How it works")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "CARV mirrors to displays Android exposes as presentation displays (USB-C DisplayPort, HDMI adapters, Miracast/Cast screens).",
                    "Standard Android Auto does not accept arbitrary phone-screen mirroring. CARV never tries to bypass this.",
                    "Android asks for your approval every time screen capture starts. DRM-protected video appears black on the mirror.",
                    "Keep CARV open while mirroring. If the display drops, CARV tells you and offers to resume.",
                ).forEach { Row { Text("•  "); Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            }
        }
    }
}
