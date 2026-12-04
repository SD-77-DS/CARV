package com.carv.app.connect

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.car.app.connection.CarConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CarLink { Disconnected, AndroidAuto, AutomotiveOs }
enum class NetKind { None, Wifi, Cellular, Other }

data class DisplayInfo(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
    val isExternal: Boolean,
    val isPresentation: Boolean,
)

data class DeviceState(
    val car: CarLink = CarLink.Disconnected,
    val displays: List<DisplayInfo> = emptyList(),
    val network: NetKind = NetKind.None,
    val usbDevices: Int = 0,
) {
    val presentationDisplay get() = displays.firstOrNull { it.isPresentation }
}

/**
 * Reports only what the OS reports: Android Auto / Automotive link (Car App Library),
 * attached displays (DisplayManager), network transport and USB devices. Nothing is simulated.
 */
class DeviceMonitor(private val context: Context) {
    private val _state = MutableStateFlow(DeviceState())
    val state: StateFlow<DeviceState> = _state.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private val dm = context.getSystemService(DisplayManager::class.java)
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val usb = context.getSystemService(UsbManager::class.java)

    fun start() {
        CarConnection(context).type.observeForever { t ->
            val link = when (t) {
                CarConnection.CONNECTION_TYPE_PROJECTION -> CarLink.AndroidAuto
                CarConnection.CONNECTION_TYPE_NATIVE -> CarLink.AutomotiveOs
                else -> CarLink.Disconnected
            }
            _state.value = _state.value.copy(car = link)
        }
        dm.registerDisplayListener(object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = refreshDisplays()
            override fun onDisplayRemoved(displayId: Int) = refreshDisplays()
            override fun onDisplayChanged(displayId: Int) = refreshDisplays()
        }, main)
        refreshDisplays()
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = setNet(caps)
            override fun onLost(network: Network) = setNetKind(NetKind.None)
        }, main)
        cm.getNetworkCapabilities(cm.activeNetwork)?.let(::setNet)
        refreshUsb()
    }

    fun refreshUsb() {
        _state.value = _state.value.copy(usbDevices = usb.deviceList.size)
    }

    private fun setNet(caps: NetworkCapabilities) = setNetKind(
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetKind.Wifi
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetKind.Cellular
            else -> NetKind.Other
        }
    )

    private fun setNetKind(k: NetKind) { _state.value = _state.value.copy(network = k) }

    private fun refreshDisplays() {
        val presentation = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).filterNot { it.name?.startsWith("CARV") == true }.map { it.displayId }.toSet()
        // Ignore CARV's own virtual mirror display so it never shows up as an "external display".
        val list = dm.displays.filterNot { it.name?.startsWith("CARV") == true }.map { d ->
            val mode = d.mode
            DisplayInfo(
                id = d.displayId,
                name = d.name ?: "Display ${d.displayId}",
                width = mode.physicalWidth,
                height = mode.physicalHeight,
                refreshRate = d.refreshRate,
                isExternal = d.displayId != Display.DEFAULT_DISPLAY,
                isPresentation = d.displayId in presentation,
            )
        }
        _state.value = _state.value.copy(displays = list)
    }
}
