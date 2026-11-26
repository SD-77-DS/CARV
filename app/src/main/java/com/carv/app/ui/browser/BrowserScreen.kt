package com.carv.app.ui.browser

import android.content.Intent
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.carv.app.CarvApp
import com.carv.app.data.Site
import com.carv.app.data.UrlUtils
import com.carv.app.ui.components.*
import com.carv.app.ui.home.Monogram
import com.carv.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: BrowserViewModel) {
    val ctx = LocalContext.current
    val store = CarvApp.instance.store
    val tab = vm.current ?: return
    val bookmarks by store.bookmarks.collectAsState()
    val history by store.history.collectAsState()
    var sheet by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }

    BackHandler(enabled = vm.customView != null || vm.showTabSwitcher || finding || tab.canBack || !tab.isHome) {
        when {
            vm.customView != null -> vm.exitCustomView()
            vm.showTabSwitcher -> vm.showTabSwitcher = false
            finding -> { finding = false; vm.endFind(tab) }
            else -> vm.back(tab)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            if (!vm.fullscreen) {
                AddressBar(tab, vm, onMenu = { menu = true }, menuContent = {
                    DropdownMenu(menu, { menu = false }) {
                        val bm = bookmarks.any { it.url == tab.url }
                        MenuItem(if (bm) "Remove bookmark" else "Add bookmark", Icons.Rounded.Star) { vm.toggleBookmark(tab); menu = false }
                        MenuItem("Bookmarks & history", Icons.Rounded.History) { sheet = true; menu = false }
                        MenuItem("New tab", Icons.Rounded.Add) { vm.newTab(); menu = false }
                        MenuItem("New private tab", Icons.Rounded.VisibilityOff) { vm.newTab(private = true); menu = false }
                        MenuItem(if (tab.desktop) "Mobile site" else "Desktop site", Icons.Rounded.DesktopWindows) { vm.toggleDesktop(tab); menu = false }
                        MenuItem("Find in page", Icons.Rounded.Search) { finding = true; menu = false }
                        MenuItem("Reader mode", Icons.Rounded.Article) { vm.readerMode(tab); menu = false }
                        MenuItem("Zoom in (${tab.zoom}%)", Icons.Rounded.ZoomIn) { vm.setZoom(tab, tab.zoom + 10) }
                        MenuItem("Zoom out", Icons.Rounded.ZoomOut) { vm.setZoom(tab, tab.zoom - 10) }
                        MenuItem("Share", Icons.Rounded.Share) {
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tab.url), null)); menu = false
                        }
                        MenuItem("Downloads", Icons.Rounded.Download) {
                            ctx.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); menu = false
                        }
                        MenuItem("Full screen", Icons.Rounded.Fullscreen) { vm.fullscreen = true; menu = false }
                    }
                })
            }
            AnimatedVisibility(finding && !vm.fullscreen) { FindBar(tab, vm) { finding = false; vm.endFind(tab) } }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab.isHome) StartPage(vm, tab) else {
                    key(tab.id) {
                        AndroidView(
                            factory = { c ->
                                vm.webViewFor(c, tab).also { w -> (w.parent as? ViewGroup)?.removeView(w) }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    tab.error?.let { ErrorCard(it) { vm.reloadOrStop(tab) } }
                }
                if (vm.fullscreen) {
                    FilledTonalIconButton(
                        onClick = { vm.fullscreen = false },
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
                    ) { Icon(Icons.Rounded.FullscreenExit, "Exit full screen") }
                }
            }

            if (!vm.fullscreen) BottomBar(tab, vm)
        }

        // Tab switcher with spring scale/fade.
        AnimatedVisibility(
            vm.showTabSwitcher,
            enter = fadeIn() + scaleIn(spring(0.8f, 400f), initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) { TabSwitcher(vm) }

        // Web video full screen (WebChromeClient custom view)
        vm.customView?.let { v ->
            AndroidView({ (v.parent as? ViewGroup)?.removeView(v); v }, Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
        }
    }

    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }) {
        LibrarySheet(bookmarks, history, onOpen = { vm.open(it); sheet = false })
    }
}

@Composable
private fun MenuItem(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
private fun AddressBar(tab: TabState, vm: BrowserViewModel, onMenu: () -> Unit, menuContent: @Composable () -> Unit) {
    var text by remember(tab.id, tab.url) { mutableStateOf(tab.url) }
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassCard(Modifier.weight(1f).height(52.dp), corner = 26) {
                Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val secure = UrlUtils.isSecure(tab.url)
                    Icon(
                        when { tab.isPrivate -> Icons.Rounded.VisibilityOff; tab.isHome -> Icons.Rounded.Search; secure -> Icons.Rounded.Lock; else -> Icons.Rounded.LockOpen },
                        if (secure) "Secure connection" else "Not secure",
                        tint = if (secure && !focused) Good else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicAddressField(
                        value = if (focused) text else if (tab.isHome) "" else UrlUtils.host(tab.url),
                        onChange = { text = it },
                        focused = focused,
                        onFocus = { focused = it; if (it) text = tab.url },
                        onGo = { vm.open(text); focus.clearFocus() },
                        modifier = Modifier.weight(1f),
                    )
                    if (tab.loading) IconButton(onClick = { vm.reloadOrStop(tab) }) { Icon(Icons.Rounded.Close, "Stop") }
                    else if (!tab.isHome) IconButton(onClick = { vm.reloadOrStop(tab) }) { Icon(Icons.Rounded.Refresh, "Reload") }
                }
            }
            Box {
                IconButton(onClick = onMenu) { Icon(Icons.Rounded.MoreVert, "Menu") }
                menuContent()
            }
        }
        if (tab.isPrivate) Text("Private tab · history isn't saved", style = MaterialTheme.typography.labelMedium, color = Accent2, modifier = Modifier.padding(start = 20.dp, top = 4.dp))
        AnimatedVisibility(tab.loading) {
            LinearProgressIndicator(progress = { tab.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BasicAddressField(value: String, onChange: (String) -> Unit, focused: Boolean, onFocus: (Boolean) -> Unit, onGo: () -> Unit, modifier: Modifier) {
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) },
        decorationBox = { inner ->
            if (value.isEmpty() && !focused) Text("Search or enter address", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            inner()
        },
    )
}

@Composable
private fun FindBar(tab: TabState, vm: BrowserViewModel, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(q, { q = it; vm.find(tab, it) }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Find in page") }, shape = RoundedCornerShape(16.dp))
        Text(if (tab.findCount == 0) "0" else "${tab.findIndex}/${tab.findCount}", Modifier.padding(horizontal = 8.dp))
        IconButton({ vm.findNext(tab, false) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
        IconButton({ vm.findNext(tab, true) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
        IconButton(onClose) { Icon(Icons.Rounded.Close, "Close find") }
    }
}

@Composable
private fun BottomBar(tab: TabState, vm: BrowserViewModel) {
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton({ vm.back(tab) }, enabled = tab.canBack || !tab.isHome) { Icon(Icons.Rounded.ArrowBackIosNew, "Back") }
        IconButton({ vm.forward(tab) }, enabled = tab.canForward) { Icon(Icons.Rounded.ArrowForwardIos, "Forward") }
        IconButton({ vm.goHome(tab) }) { Icon(Icons.Rounded.Home, "Start page") }
        BadgedBox(badge = { Badge { Text("${vm.tabs.size}") } }) {
            IconButton({ vm.showTabSwitcher = true }) { Icon(Icons.Rounded.Tab, "Tabs") }
        }
    }
}

@Composable
private fun StartPage(vm: BrowserViewModel, tab: TabState) {
    val store = CarvApp.instance.store
    val shortcuts by store.shortcuts.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Site?>(null) }
    LazyVerticalGrid(
        GridCells.Adaptive(92.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(shortcuts, key = { it.url }) { s ->
            GlassCard(Modifier.aspectRatio(1f), corner = 22, onClick = { vm.open(s.url) }) {
                Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Monogram(s.title, 44)
                    Spacer(Modifier.height(8.dp))
                    Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
                IconButton({ removing = s }, Modifier.align(Alignment.TopEnd).size(28.dp)) { Icon(Icons.Rounded.Close, "Remove shortcut", Modifier.size(14.dp)) }
            }
        }
        item {
            GlassCard(Modifier.aspectRatio(1f), corner = 22, onClick = { adding = true }) {
                Icon(Icons.Rounded.Add, "Add shortcut", Modifier.align(Alignment.Center).size(32.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (adding) AddShortcutDialog({ adding = false }) { t, u -> store.addShortcut(Site(UrlUtils.resolve(u), t.ifBlank { UrlUtils.host(UrlUtils.resolve(u)) })); adding = false }
    removing?.let { s ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remove ${s.title}?") },
            confirmButton = { TextButton({ store.removeShortcut(s.url); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } })
    }
}

@Composable
private fun AddShortcutDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("Website") }, singleLine = true)
            }
        },
        confirmButton = { TextButton({ onAdd(title, url) }, enabled = UrlUtils.resolve(url).startsWith("https://") && !url.contains(' ')) { Text("Add") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable
private fun ErrorCard(msg: String, retry: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.padding(32.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Warn, modifier = Modifier.size(40.dp))
                Text("Can't open this page", style = MaterialTheme.typography.titleMedium)
                Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(retry) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun TabSwitcher(vm: BrowserViewModel) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${vm.tabs.size} tabs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (vm.tabs.any { it.isPrivate }) TextButton({ vm.closeAllPrivate() }) { Text("Close private") }
            TextButton({ vm.newTab(private = true) }) { Icon(Icons.Rounded.VisibilityOff, null); Spacer(Modifier.width(4.dp)); Text("Private") }
            FilledIconButton({ vm.newTab() }) { Icon(Icons.Rounded.Add, "New tab") }
        }
        LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
            items(vm.tabs, key = { it.id }) { t ->
                val sel = t.id == vm.currentId
                GlassCard(Modifier.animateItem().height(150.dp), corner = 20, onClick = { vm.select(t.id) }) {
                    Column(Modifier.padding(14.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Row {
                            Monogram(UrlUtils.host(t.url).ifBlank { "N" }, 32)
                            Spacer(Modifier.weight(1f))
                            if (t.isPrivate) Icon(Icons.Rounded.VisibilityOff, null, tint = Accent2)
                        }
                        Column {
                            Text(t.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(if (sel) "Current" else UrlUtils.host(t.url), style = MaterialTheme.typography.labelMedium, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton({ vm.close(t.id) }, Modifier.align(Alignment.TopEnd).size(32.dp)) { Icon(Icons.Rounded.Close, "Close tab", Modifier.size(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun LibrarySheet(bookmarks: List<Site>, history: List<Site>, onOpen: (String) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val store = CarvApp.instance.store
    Column(Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 600.dp).padding(horizontal = 16.dp)) {
        TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Bookmarks") })
            Tab(tab == 1, { tab = 1 }, text = { Text("History") })
        }
        val list = if (tab == 0) bookmarks else history
        if (list.isEmpty()) Text(if (tab == 0) "No bookmarks yet." else "No history.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(list, key = { it.url }) { s ->
                ListItem(
                    headlineContent = { Text(s.title.ifBlank { s.url }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(UrlUtils.host(s.url)) },
                    trailingContent = {
                        IconButton({ if (tab == 0) store.toggleBookmark(s) else store.removeHistory(s.url) }) { Icon(Icons.Rounded.Delete, "Delete") }
                    },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.pressable { onOpen(s.url) },
                )
            }
        }
        if (tab == 1 && history.isNotEmpty()) TextButton({ store.clearHistory() }, Modifier.align(Alignment.End)) { Text("Clear history") }
        Spacer(Modifier.height(24.dp))
    }
}
