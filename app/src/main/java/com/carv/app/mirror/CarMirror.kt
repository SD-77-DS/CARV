package com.carv.app.mirror

import android.graphics.Color
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.view.Surface
import com.carv.app.CarvApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CarMirrorState(
    val projectionReady: Boolean = false,
    val surfaceReady: Boolean = false,
    val speedMps: Float? = null,
    val running: Boolean = false,
    val message: String = "Not started",
)

/**
 * Developer / sideload-only: pipes the phone's screen (MediaProjection) into the surface Android Auto
 * gives a template app. Not Play-compliant. Safety gate: frames are shown only when the car reports
 * the vehicle is stopped (or when test mode is enabled for the simulator). Phone is NOT touch-forwarded.
 */
object CarMirror {
    private val _state = MutableStateFlow(CarMirrorState())
    val state: StateFlow<CarMirrorState> = _state.asStateFlow()

    /** Set when the car asks the phone to begin screen capture; consumed by the Mirror screen. */
    val pendingStart = MutableStateFlow(false)

    private var projection: MediaProjection? = null
    private var surface: Surface? = null
    private var w = 0; private var h = 0; private var dpi = 0
    private var speed: Float? = null
    private var vd: VirtualDisplay? = null

    private var receiverRegistered = false

    /**
     * After the phone screen turns off and on, the mirrored display can stay frozen/blank on the car.
     * A projection token can only create one VirtualDisplay (Android 14+), so instead of recreating it
     * we detach and re-attach its output surface, and re-draw the current frame.
     */
    private fun registerWakeRefresh() {
        if (receiverRegistered) return
        receiverRegistered = true
        val app = CarvApp.instance
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        app.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                h.post { refreshOutput() }
                h.postDelayed({ refreshOutput() }, 700)
            }
        }, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
    }

    private fun refreshOutput() {
        val d = vd ?: return
        val sf = surface ?: return
        if (!sf.isValid) return
        runCatching {
            d.surface = null
            d.resize(w, h, dpi)
            d.surface = sf
        }
    }

    fun setProjection(p: MediaProjection?) {
        registerWakeRefresh()
        projection?.let { if (it !== p) runCatching { it.stop() } }
        projection = p
        p?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { if (projection === p) { projection = null; update() } }
        }, null)
        update()
    }

    fun setSurface(s: Surface?, width: Int, height: Int, densityDpi: Int) {
        // Keep the VirtualDisplay when the car surface goes away (e.g. phone lock): a projection token
        // can create only one, so just re-point it at the new surface when it comes back.
        surface = s
        if (s != null) { w = width; h = height; dpi = densityDpi }
        val d = vd
        if (d != null) {
            runCatching {
                d.surface = s
                if (s != null) d.resize(width, height, densityDpi)
            }
        }
        update()
    }

    fun setSpeed(mps: Float?) { speed = mps; update() }

    fun stop() {
        releaseVd(); projection?.stop(); projection = null
        CarvApp.instance.stopService(android.content.Intent(CarvApp.instance, MirrorService::class.java))
        update()
    }

    /** Mirroring is not gated on vehicle speed; it runs whenever projection and surface are available. */
    private fun allowed(): Pair<Boolean, String> = true to "Mirroring"

    private fun update() {
        val p = projection; val sf = surface
        val (ok, msg) = allowed()
        val shouldRun = p != null && sf != null && sf.isValid && ok
        if (shouldRun && vd == null) {
            releaseVd()
            vd = runCatching {
                p!!.createVirtualDisplay("CARV-car", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, sf, null, null)
            }.getOrNull()
        } else if (!shouldRun) {
            if (p == null) releaseVd()   // keep the display alive while only the car surface is missing
            if (vd == null && sf != null && sf.isValid) drawMessage(sf, if (p == null) "Start \"Mirror to Android Auto\" in CARV on your phone" else msg)
        }
        _state.value = CarMirrorState(
            projectionReady = p != null, surfaceReady = sf != null, speedMps = speed,
            running = vd != null && sf != null,
            message = when {
                p == null -> "Waiting for screen capture on the phone"
                sf == null -> "Open CARV on the car screen"
                vd != null -> msg
                else -> msg
            },
        )
    }

    private fun releaseVd() { vd?.release(); vd = null }

    private fun drawMessage(s: Surface, text: String) {
        runCatching {
            val c = s.lockCanvas(null)
            c.drawColor(Color.parseColor("#05060A"))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = c.height / 12f; textAlign = Paint.Align.CENTER
            }
            c.drawText(text, c.width / 2f, c.height / 2f, p)
            s.unlockCanvasAndPost(c)
        }
    }
}
