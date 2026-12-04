package com.carv.app.mirror

import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.os.Bundle
import android.view.Display
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import com.carv.app.CarvApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

sealed interface MirrorState {
    data object Idle : MirrorState
    data object Starting : MirrorState
    data class Running(val displayName: String, val width: Int, val height: Int, val refreshRate: Float) : MirrorState
    data class Error(val message: String, val canResume: Boolean = false) : MirrorState
}

/**
 * Mirrors this phone's screen onto an external (presentation) display using the supported
 * MediaProjection + VirtualDisplay + Presentation APIs. State only becomes [MirrorState.Running]
 * once the VirtualDisplay has really been created on the target surface.
 *
 * Android requires fresh user consent for every projection, so reconnecting after a display
 * drop re-asks for permission instead of silently reusing a stale token.
 */
object MirrorController {
    private val _state = MutableStateFlow<MirrorState>(MirrorState.Idle)
    val state: StateFlow<MirrorState> = _state.asStateFlow()

    private lateinit var app: Context
    private var activity: WeakReference<Activity>? = null
    private var projection: MediaProjection? = null
    private var presentation: Presentation? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var wasRunning = false

    fun init(context: Context) {
        app = context.applicationContext
        val dm = app.getSystemService(DisplayManager::class.java)
        dm.registerDisplayListener(object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                if (wasRunning && _state.value is MirrorState.Error &&
                    CarvApp.instance.store.settings.value.autoReconnectMirror
                ) {
                    _state.value = MirrorState.Error("Display is back. Tap Start to resume mirroring.", canResume = true)
                }
            }
            override fun onDisplayRemoved(displayId: Int) {
                if (presentation?.display?.displayId == displayId) {
                    teardown()
                    _state.value = MirrorState.Error("External display disconnected.")
                }
            }
            override fun onDisplayChanged(displayId: Int) {}
        }, null)
    }

    fun attachActivity(a: Activity?) { activity = a?.let { WeakReference(it) } }

    fun targetDisplay(): Display? =
        app.getSystemService(DisplayManager::class.java)
            .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull { it.name?.startsWith("CARV") != true }

    fun markStarting() { _state.value = MirrorState.Starting }
    fun fail(msg: String) { teardown(); _state.value = MirrorState.Error(msg) }

    /** Called by [MirrorService] once it holds a live projection (after startForeground). */
    fun begin(p: MediaProjection) {
        val act = activity?.get()
        val display = targetDisplay()
        if (act == null || display == null) {
            p.stop()
            fail(if (display == null) "No external display found." else "CARV must be open to mirror.")
            return
        }
        projection = p
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                teardown()
                if (_state.value is MirrorState.Running || _state.value is MirrorState.Starting) _state.value = MirrorState.Idle
            }
        }, null)
        presentation = MirrorPresentation(act, display, p) { name, w, h, hz ->
            wasRunning = true
            _state.value = MirrorState.Running(name, w, h, hz)
        }.also { it.show() }
    }

    fun stop() {
        wasRunning = false
        teardown()
        _state.value = MirrorState.Idle
        app.stopService(Intent(app, MirrorService::class.java))
    }

    private fun teardown() {
        runCatching { presentation?.dismiss() }
        presentation = null
        virtualDisplay?.release(); virtualDisplay = null
        projection?.stop(); projection = null
        app.stopService(Intent(app, MirrorService::class.java))
    }

    private class MirrorPresentation(
        ctx: Context,
        private val target: Display,
        private val projection: MediaProjection,
        private val onRunning: (String, Int, Int, Float) -> Unit,
    ) : Presentation(ctx, target) {
        private var vd: VirtualDisplay? = null

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val sv = SurfaceView(context)
            setContentView(sv)
            sv.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {}
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
                    if (vd != null || w <= 0 || h <= 0) return
                    val dpi = context.resources.displayMetrics.densityDpi
                    vd = runCatching {
                        projection.createVirtualDisplay(
                            "CARV-mirror", w, h, dpi,
                            android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                            holder.surface, null, null,
                        )
                    }.getOrNull()
                    virtualDisplay = vd
                    if (vd != null) onRunning(target.name ?: "External display", w, h, target.refreshRate)
                    else fail("Could not create the mirror surface.")
                }
                override fun surfaceDestroyed(holder: SurfaceHolder) { vd?.release(); vd = null }
            })
        }
    }
}
