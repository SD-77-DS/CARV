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
                        Text("${d.width}×${d.height} · ${"%.0f".format(d.refreshRate)} Hz" + if (d.isPresentation) " · mirror-ready" else if (d.isExternal) " · external" else " · built-in", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    }
}
