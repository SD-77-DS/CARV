package com.carv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.carv.app.mirror.MirrorController
import com.carv.app.ui.browser.BrowserScreen
import com.carv.app.ui.browser.BrowserViewModel
import com.carv.app.ui.devices.DevicesScreen
import com.carv.app.ui.entertainment.EntertainmentScreen
import com.carv.app.ui.entertainment.EntertainmentViewModel
import com.carv.app.ui.home.HomeScreen
import com.carv.app.ui.mirror.MirrorScreen
import com.carv.app.ui.settings.SettingsScreen
import com.carv.app.ui.theme.CarvTheme

enum class Dest(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Dashboard),
    Browser("Browser", Icons.Rounded.Public),
    Mirror("Mirror", Icons.Rounded.Cast),
    Entertainment("Watch", Icons.Rounded.PlayCircle),
    Devices("Devices", Icons.Rounded.Devices),
    Settings("Settings", Icons.Rounded.Settings),
}

class MainActivity : ComponentActivity() {
    private val browser: BrowserViewModel by viewModels()
    private val media: EntertainmentViewModel by viewModels()
    private val requestedDest = mutableStateOf<Dest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        MirrorController.attachActivity(this)
        handleCarRequest(intent)
        intent?.data?.let { browser.open(it.toString(), inNewTab = true); requestedDest.value = Dest.Browser }

        setContent {
            val settings by CarvApp.instance.store.settings.collectAsState()
            var dest by rememberSaveable { mutableStateOf(Dest.Home) }
            LaunchedEffect(requestedDest.value) { requestedDest.value?.let { dest = it; requestedDest.value = null } }

            fun openWeb(url: String) { browser.open(url, inNewTab = browser.current?.isHome != true); dest = Dest.Browser }

            val immersive = browser.fullscreen || browser.customView != null || (settings.immersiveBrowsing && dest == Dest.Browser)
            LaunchedEffect(immersive, browser.customView) {
                val c = WindowInsetsControllerCompat(window, window.decorView)
                if (immersive || browser.customView != null) {
                    c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    c.hide(WindowInsetsCompat.Type.systemBars())
                } else c.show(WindowInsetsCompat.Type.systemBars())
            }

            CarvTheme(settings.theme) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        if (!immersive && !browser.showTabSwitcher) NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
                            Dest.entries.forEach { d ->
                                NavigationBarItem(dest == d, { dest = d }, { Icon(d.icon, d.label) }, label = { Text(d.label) })
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.padding(bottom = pad.calculateBottomPadding())) {
                        AnimatedContent(
                            dest, label = "dest",
                            transitionSpec = {
                                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                (fadeIn(spring(stiffness = 300f)) + slideInHorizontally(spring(0.85f, 350f)) { it / 8 * dir }) togetherWith
                                    (fadeOut(spring(stiffness = 500f)) + slideOutHorizontally(spring(stiffness = 400f)) { -it / 8 * dir })
                            },
                        ) { d ->
                            when (d) {
                                Dest.Home -> HomeScreen(::openWeb, { dest = Dest.Browser }, { dest = Dest.Entertainment }, { dest = Dest.Mirror }, { dest = Dest.Devices }, { dest = Dest.Settings })
                                Dest.Browser -> BrowserScreen(browser)
                                Dest.Mirror -> MirrorScreen()
                                Dest.Entertainment -> EntertainmentScreen(media, ::openWeb)
                                Dest.Devices -> DevicesScreen()
                                Dest.Settings -> SettingsScreen(browser)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleCarRequest(i: android.content.Intent?) {
        if (i?.getBooleanExtra("car_mirror", false) == true) {
            i.removeExtra("car_mirror")
            requestedDest.value = Dest.Mirror
            com.carv.app.mirror.CarMirror.pendingStart.value = true
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleCarRequest(intent)
        intent.data?.let { browser.open(it.toString(), inNewTab = true); requestedDest.value = Dest.Browser }
    }

    override fun onDestroy() {
        if (isFinishing) MirrorController.attachActivity(null)
        super.onDestroy()
    }
}
