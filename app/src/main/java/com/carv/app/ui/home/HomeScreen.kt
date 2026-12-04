package com.carv.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carv.app.CarvApp
import com.carv.app.connect.CarLink
import com.carv.app.data.StreamingServices
import com.carv.app.mirror.CarMirror
import com.carv.app.ui.mirror.rememberMirrorLauncher
import com.carv.app.mirror.MirrorController
import com.carv.app.mirror.MirrorState
import com.carv.app.ui.components.*
import com.carv.app.ui.theme.*

@Composable
fun HomeScreen(
    openUrl: (String) -> Unit,
    goBrowser: () -> Unit,
    goEntertainment: () -> Unit,
    goMirror: () -> Unit,
    goDevices: () -> Unit,
    goSettings: () -> Unit,
) {
    val app = CarvApp.instance
    val devices by app.devices.state.collectAsState()
    val mirror by MirrorController.state.collectAsState()

    val carText = when (devices.car) {
        CarLink.AndroidAuto -> "Connected"
        CarLink.AutomotiveOs -> "Built-in"
        CarLink.Disconnected -> "Not connected"
    }
    val carColor = if (devices.car == CarLink.Disconnected) MaterialTheme.colorScheme.onSurfaceVariant else Good
    val mirrorText = when (val m = mirror) {
        is MirrorState.Running -> "Mirroring to ${m.displayName}"
        MirrorState.Starting -> "Starting…"
        is MirrorState.Error -> m.message
        MirrorState.Idle -> if (devices.presentationDisplay != null) "Display ready" else "Not mirroring"
    }
    val mirrorColor = when (mirror) {
        is MirrorState.Running -> Good; MirrorState.Starting -> Warn; is MirrorState.Error -> Bad
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val settings by app.store.settings.collectAsState()
    val launcher = rememberMirrorLauncher()
    val carMirror by CarMirror.state.collectAsState()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("CARV", style = MaterialTheme.typography.headlineLarge.copy(brush = AccentGradient(), letterSpacing = 6.sp)) }
        item {
            GlassCard(Modifier.fillMaxWidth(), onClick = goDevices) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    StatusRow("Car link", carText, carColor, pulse = devices.car != CarLink.Disconnected)
                    StatusRow("Network", devices.network.name.let { if (it == "None") "Offline" else it }, if (devices.network.name == "None") Bad else Good, pulse = false)
                }
            }
        }

        // Browse module
        item {
            Module("Browse", Icons.Rounded.Public, goBrowser) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { ServiceTile("Search", null, Icons.Rounded.Search) { goBrowser() } }
                    items(StreamingServices, key = { it.url }) { sv -> ServiceTile(sv.title, sv.icon, null) { openUrl(sv.url) } }
                }
            }
        }

        // Screen mirroring module
        item {
            Module("Screen mirroring", Icons.Rounded.Cast, goMirror) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(mirrorColor, pulse = mirror is MirrorState.Running || mirror is MirrorState.Starting)
                        Spacer(Modifier.width(8.dp))
                        Text(mirrorText, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (mirror is MirrorState.Running) {
                            Button({ MirrorController.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) { Text("Disconnect") }
                        } else {
                            Button({ launcher.startDisplay() }, enabled = mirror != MirrorState.Starting && devices.presentationDisplay != null) {
                                Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text("Mirror")
                            }
                        }
                        if (carMirror.projectionReady) {
                            FilledTonalButton({ CarMirror.stop() }) { Text("Stop car") }
                        } else {
                            FilledTonalButton({ launcher.startCar() }) { Icon(Icons.Rounded.DirectionsCar, null); Spacer(Modifier.width(8.dp)); Text("To car") }
                        }
                    }
                }
            }
        }

        // Settings module
        item {
            Module("Settings", Icons.Rounded.Settings, goSettings) {
                Column {
                    QuickToggle("Desktop sites", settings.desktopByDefault) { v -> app.store.update { it.copy(desktopByDefault = v) } }
                    QuickToggle("Block ads", settings.adBlock) { v -> app.store.update { it.copy(adBlock = v) } }
                    QuickToggle("Save history", settings.saveHistory) { v -> app.store.update { it.copy(saveHistory = v) } }
                }
            }
        }
    }
}

/** A titled module card; the header opens the full screen. */
@Composable
private fun Module(title: String, icon: ImageVector, onOpen: () -> Unit, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().pressable(onOpen), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(AccentGradient()), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun ServiceTile(name: String, iconRes: Int?, vector: ImageVector?, onClick: () -> Unit) {
    Column(Modifier.width(72.dp).pressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            if (iconRes != null) Image(painterResource(iconRes), name, Modifier.fillMaxSize())
            else {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Icon(vector!!, name, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickToggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
private fun StatusRow(label: String, value: String, color: Color, pulse: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(color, pulse)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun Monogram(text: String, size: Int) {
    val hue = (text.hashCode().mod(360)).toFloat()
    val c = Color.hsv(hue, 0.55f, 0.85f)
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) { Text(text.firstOrNull()?.uppercase() ?: "?", color = Color.Black, fontWeight = FontWeight.Bold) }
}
