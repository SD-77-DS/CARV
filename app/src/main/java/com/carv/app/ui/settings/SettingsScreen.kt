package com.carv.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carv.app.CarvApp
import com.carv.app.data.ThemeMode
import com.carv.app.ui.browser.BrowserViewModel
import com.carv.app.ui.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(browser: BrowserViewModel) {
    val store = CarvApp.instance.store
    val s by store.settings.collectAsState()
    var confirm by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)

        SectionTitle("Appearance")
        GlassCard(Modifier.fillMaxWidth()) {
            SingleChoiceSegmentedButtonRow(Modifier.padding(16.dp).fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(s.theme == m, { store.update { it.copy(theme = m) } }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size)) { Text(m.name) }
                }
            }
        }

        SectionTitle("Browser")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ToggleRow("Desktop sites by default", s.desktopByDefault) { v -> store.update { it.copy(desktopByDefault = v) } }
                ToggleRow("Save browsing history", s.saveHistory) { v -> store.update { it.copy(saveHistory = v) } }
            }
        }

        SectionTitle("Car & mirroring")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ToggleRow("Pause video while a car is connected", s.blockVideoInCar) { v -> store.update { it.copy(blockVideoInCar = v) } }
                ToggleRow("Car mirroring test mode (allow when car speed is unavailable)", s.carMirrorTestMode) { v -> store.update { it.copy(carMirrorTestMode = v) } }
                ToggleRow("Offer to resume mirroring when display returns", s.autoReconnectMirror) { v -> store.update { it.copy(autoReconnectMirror = v) } }
            }
        }

        SectionTitle("Privacy")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton({ confirm = "history" }) { Text("Clear browsing history") }
                TextButton({ confirm = "web" }) { Text("Clear cookies & website data") }
                TextButton({ confirm = "all" }) { Text("Clear everything") }
                TextButton({ store.resetShortcuts() }) { Text("Reset shortcuts") }
                Text("CARV has no accounts, analytics or ads. Everything is stored on this phone only. All pages load over HTTPS and certificate errors are always blocked.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionTitle("About")
        Text("CARV 1.0.0", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    confirm?.let { what ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Clear data?") }, text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton({
                    when (what) {
                        "history" -> store.clearHistory()
                        "web" -> browser.clearWebData()
                        else -> { store.clearAll(); browser.clearWebData() }
                    }
                    confirm = null
                }) { Text("Clear") }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}
