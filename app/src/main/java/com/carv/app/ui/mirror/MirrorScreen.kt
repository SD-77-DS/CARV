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
    val launcher = rememberMirrorLauncher()
    val pending by com.carv.app.mirror.CarMirror.pendingStart.collectAsState()
    LaunchedEffect(pending) {
        if (pending) { com.carv.app.mirror.CarMirror.pendingStart.value = false; launcher.startCar() }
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
                            if (display != null) "${display.name} · ${display.width}×${display.height}" else "No external display.")
                        MirrorState.Starting -> Triple(Warn, "Starting…", "")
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
                        Button({ launcher.startDisplay() }, enabled = s != MirrorState.Starting && display != null) {
                            Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text(if (s is MirrorState.Error && s.canResume) "Resume mirroring" else "Start mirroring")
                        }
                    }
                }
            }
        }

        SectionTitle("Android Auto")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (carState.running) Good else if (carState.projectionReady) Warn else MaterialTheme.colorScheme.onSurfaceVariant, carState.running)
                    Spacer(Modifier.width(10.dp))
                    Text(if (carState.running) "Mirroring to car" else "Mirror to Android Auto", style = MaterialTheme.typography.titleMedium)
                }
                Text(carState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (carState.projectionReady) Button({ com.carv.app.mirror.CarMirror.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) { Text("Stop") }
                else Button({ launcher.startCar() }) { Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text("Mirror to Android Auto") }
            }
        }

        SectionTitle("Wireless")
        GlassCard(Modifier.fillMaxWidth(), onClick = {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CastConnected, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Text("Cast / Smart View", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
