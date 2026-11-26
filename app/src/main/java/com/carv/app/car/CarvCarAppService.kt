package com.carv.app.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.*
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.carv.app.CarvApp
import com.carv.app.R
import com.carv.app.connect.CarLink
import com.carv.app.connect.DeviceState
import com.carv.app.connect.NetKind
import com.carv.app.mirror.MirrorController
import com.carv.app.mirror.MirrorState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Android Auto surface. Car App Library only allows template UIs for approved categories;
 * browsers, video and phone-screen mirroring are not permitted on Android Auto, so this shows
 * real, live status and points the user to the phone for the rich experience.
 * Publishing on Play requires the matching app-category approval (see README).
 */
class CarvCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = HomeScreen(carContext)
    }
}

/** Live snapshot used by every car screen, so the UI always mirrors real state. */
private data class Snapshot(val devices: DeviceState, val mirror: MirrorState) {
    val carText get() = when (devices.car) {
        CarLink.AndroidAuto -> "Connected"
        CarLink.AutomotiveOs -> "Built-in"
        CarLink.Disconnected -> "Not connected"
    }
    val netText get() = when (devices.network) {
        NetKind.Wifi -> "Wi-Fi"; NetKind.Cellular -> "Cellular"; NetKind.Other -> "Online"; NetKind.None -> "Offline"
    }
    val netColor get() = if (devices.network == NetKind.None) CarColor.RED else CarColor.GREEN
    val mirrorText get() = when (mirror) {
        is MirrorState.Running -> "Mirroring"
        MirrorState.Starting -> "Starting…"
        is MirrorState.Error -> "Stopped"
        MirrorState.Idle -> if (devices.presentationDisplay != null) "Display ready" else "Off"
    }
    val mirrorColor get() = when (mirror) {
        is MirrorState.Running -> CarColor.GREEN
        MirrorState.Starting -> CarColor.YELLOW
        is MirrorState.Error -> CarColor.RED
        else -> CarColor.DEFAULT
    }
}

private fun snapshot() = Snapshot(CarvApp.instance.devices.state.value, MirrorController.state.value)

private fun CarContext.icon(res: Int, color: CarColor = CarColor.DEFAULT) =
    CarIcon.Builder(IconCompat.createWithResource(this, res)).setTint(color).build()

/** Re-renders a screen whenever real device or mirror state changes. */
private fun Screen.refreshOnChanges() {
    lifecycleScope.launch {
        combine(CarvApp.instance.devices.state, MirrorController.state) { d, m -> d to m }
            .collect { invalidate() }
    }
}

private class HomeScreen(ctx: CarContext) : Screen(ctx) {
    init { refreshOnChanges() }

    override fun onGetTemplate(): Template {
        val s = snapshot()
        val ok = s.devices.car != CarLink.Disconnected
        fun item(title: String, text: String, icon: Int, color: CarColor, onClick: () -> Unit) =
            GridItem.Builder().setTitle(title).setText(text)
                .setImage(carContext.icon(icon, color), GridItem.IMAGE_TYPE_ICON)
                .setOnClickListener(onClick).build()

        val grid = ItemList.Builder()
            .addItem(item("Car link", s.carText, R.drawable.ic_car_link, if (ok) CarColor.GREEN else CarColor.DEFAULT) {
                screenManager.push(DetailScreen(carContext, Detail.Car))
            })
            .addItem(item("Mirroring", s.mirrorText, R.drawable.ic_car_cast, s.mirrorColor) {
                screenManager.push(DetailScreen(carContext, Detail.Mirror))
            })
            .addItem(item("Network", s.netText, R.drawable.ic_car_wifi, s.netColor) {
                screenManager.push(DetailScreen(carContext, Detail.Network))
            })
            .addItem(item("Browser", "On your phone", R.drawable.ic_car_public, CarColor.PRIMARY) {
                screenManager.push(DetailScreen(carContext, Detail.Browser))
            })
            .addItem(item("Watch", "When parked", R.drawable.ic_car_play, CarColor.PRIMARY) {
                screenManager.push(DetailScreen(carContext, Detail.Watch))
            })
            .addItem(item("Devices", "Displays & USB", R.drawable.ic_car_devices, CarColor.DEFAULT) {
                screenManager.push(DetailScreen(carContext, Detail.Devices))
            })
            .build()

        return GridTemplate.Builder()
            .setTitle("CARV")
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(grid)
            .build()
    }
}

private enum class Detail { Car, Mirror, Network, Browser, Watch, Devices }

private class DetailScreen(ctx: CarContext, private val kind: Detail) : Screen(ctx) {
    init { refreshOnChanges() }

    override fun onGetTemplate(): Template {
        val s = snapshot()
        val d = s.devices
        fun row(title: String, text: String) = Row.Builder().setTitle(title).addText(text).build()

        val (title, rows) = when (kind) {
            Detail.Car -> "Car link" to listOf(
                row("Status", when (d.car) {
                    CarLink.AndroidAuto -> "Connected to Android Auto"
                    CarLink.AutomotiveOs -> "Running on the car's built-in system"
                    CarLink.Disconnected -> "Not connected"
                }),
                row("Safety", "Video is paused and browsing stays on the phone while driving."),
            )
            Detail.Mirror -> "Mirroring" to listOf(
                row("Status", when (val m = s.mirror) {
                    is MirrorState.Running -> "Mirroring to ${m.displayName} · ${m.width}×${m.height}"
                    MirrorState.Starting -> "Starting…"
                    is MirrorState.Error -> m.message
                    MirrorState.Idle -> "Not mirroring"
                }),
                row("Not on the car screen", "Android doesn't allow phone mirroring here. Use Cast or a USB-C display from the Mirror tab."),
            )
            Detail.Network -> "Network" to listOf(
                row("Connection", s.netText),
                row("Browser", if (d.network == NetKind.None) "Offline: pages can't load." else "Ready to browse on your phone."),
            )
            Detail.Browser -> "Browser" to listOf(
                row("Not available in the car", "Google doesn't allow web browsing on the Android Auto screen."),
                row("When parked", "Open CARV on your phone to browse, or mirror the phone to a display."),
            )
            Detail.Watch -> "Watch" to listOf(
                row("Not available in the car", "Video isn't allowed on the Android Auto screen."),
                row("When parked", "Open Entertainment in CARV on your phone."),
            )
            Detail.Devices -> "Devices" to listOf(
                row("Displays", "${d.displays.size} detected" + if (d.presentationDisplay != null) " · external ready" else ""),
                row("USB devices", "${d.usbDevices} attached"),
                row("Network", s.netText),
            )
        }

        val pane = Pane.Builder().apply {
            rows.forEach { addRow(it) }
            if (kind == Detail.Browser || kind == Detail.Watch || kind == Detail.Mirror) {
                addAction(
                    Action.Builder().setTitle("Open on phone").setIcon(carContext.icon(R.drawable.ic_car_phone))
                        .setBackgroundColor(CarColor.PRIMARY)
                        .setOnClickListener {
                            CarToast.makeText(carContext, "Open CARV on your phone", CarToast.LENGTH_LONG).show()
                        }.build()
                )
            }
        }.build()

        return PaneTemplate.Builder(pane).setTitle(title).setHeaderAction(Action.BACK).build()
    }
}
