package com.carv.app.ui.home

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carv.app.CarvApp
import com.carv.app.connect.CarLink
import com.carv.app.data.Site
import com.carv.app.data.UrlUtils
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
    val history by app.store.history.collectAsState()

    val carText = when (devices.car) {
        CarLink.AndroidAuto -> "Android Auto connected"
        CarLink.AutomotiveOs -> "Running on car (Automotive OS)"
        CarLink.Disconnected -> "No car connected"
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

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CARV", style = MaterialTheme.typography.headlineLarge.copy(brush = AccentGradient(), letterSpacing = 6.sp))
                    Text("Your phone. Your car. One seamless experience.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = goSettings) { Icon(Icons.Rounded.Settings, "Settings") }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth(), onClick = goDevices) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    StatusRow("Car link", carText, carColor, pulse = devices.car != CarLink.Disconnected)
                    StatusRow("Screen mirroring", mirrorText, mirrorColor, pulse = mirror is MirrorState.Running || mirror is MirrorState.Starting)
                    StatusRow("Network", devices.network.name.let { if (it == "None") "Offline" else it }, if (devices.network.name == "None") Bad else Good, pulse = false)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BigTile("Browser", "Search & browse", Icons.Rounded.Public, Modifier.weight(1f), goBrowser)
                BigTile("Entertainment", "Parked video", Icons.Rounded.PlayCircle, Modifier.weight(1f), goEntertainment)
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth(), onClick = goMirror) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(AccentGradient()), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Cast, null, tint = Color.Black)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Quick connect", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Mirror to a display or cast wirelessly", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SectionTitle("Recently visited") }
        if (history.isEmpty()) {
            item { Text("Sites you visit will show up here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(history.take(10), key = { it.url }) { RecentChip(it) { openUrl(it.url) } }
                }
            }
        }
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
private fun BigTile(title: String, sub: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier.height(140.dp), onClick = onClick) {
        Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RecentChip(site: Site, onClick: () -> Unit) {
    GlassCard(Modifier.width(150.dp), corner = 18, onClick = onClick) {
        Column(Modifier.padding(14.dp)) {
            Monogram(UrlUtils.host(site.url), 36)
            Spacer(Modifier.height(10.dp))
            Text(site.title.ifBlank { UrlUtils.host(site.url) }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(UrlUtils.host(site.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
