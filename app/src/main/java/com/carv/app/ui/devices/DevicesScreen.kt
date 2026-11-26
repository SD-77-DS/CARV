package com.carv.app.ui.devices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carv.app.CarvApp
import com.carv.app.connect.CarLink
import com.carv.app.connect.NetKind
import com.carv.app.ui.components.*
import com.carv.app.ui.theme.*

@Composable
fun DevicesScreen() {
    val devices by CarvApp.instance.devices.state.collectAsState()
    LaunchedEffect(Unit) { CarvApp.instance.devices.refreshUsb() }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Devices", style = MaterialTheme.typography.headlineLarge)

        SectionTitle("Car")
        GlassCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                val ok = devices.car != CarLink.Disconnected
                StatusDot(if (ok) Good else MaterialTheme.colorScheme.onSurfaceVariant, ok)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(when (devices.car) { CarLink.Disconnected -> "Not connected"; CarLink.AndroidAuto -> "Android Auto"; CarLink.AutomotiveOs -> "Android Automotive" }, style = MaterialTheme.typography.titleMedium)
                    Text(if (ok) "Reported by the Android Auto framework." else "Plug in via USB or pair wirelessly in Android Auto settings.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionTitle("Displays")
        devices.displays.forEach { d ->
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (d.isExternal) Icons.Rounded.Tv else Icons.Rounded.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(d.name, style = MaterialTheme.typography.titleMedium)
                        Text("${d.width}×${d.height} · ${"%.0f".format(d.refreshRate)} Hz" + if (d.isPresentation) " · mirroring-capable" else if (d.isExternal) " · external" else " · built-in", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        SectionTitle("Connections")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Network: " + when (devices.network) { NetKind.Wifi -> "Wi-Fi"; NetKind.Cellular -> "Cellular"; NetKind.Other -> "Connected"; NetKind.None -> "Offline" })
                Text("USB devices attached: ${devices.usbDevices}")
            }
        }

        SectionTitle("Troubleshooting")
        Faq("Android Auto won't connect", "Use a data-capable USB cable, enable Android Auto in phone settings, and for wireless make sure Wi-Fi and Bluetooth are on and the car is in pairing mode.")
        Faq("No external display shows up", "Use a USB-C to HDMI/DisplayPort adapter that supports video output, or start Cast from the Mirror tab. Many phones don't support wired video out.")
        Faq("Mirroring screen is black", "The app on screen uses DRM-protected content (e.g. some streaming apps), which Android blocks from capture.")
        Faq("Mirroring stopped on its own", "The display was disconnected or the system revoked capture. Start again from the Mirror tab; Android requires fresh approval.")

        SectionTitle("Compatibility")
        Text("Android 10 and later. Android Auto shows CARV's status and shortcuts only; Google does not allow browsers or video apps on Android Auto. Video and browsing run on the phone or a mirrored display.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Faq(q: String, a: String) {
    var open by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth().animateContentSize(), corner = 20, onClick = { open = !open }) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(q, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            if (open) Text(a, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
