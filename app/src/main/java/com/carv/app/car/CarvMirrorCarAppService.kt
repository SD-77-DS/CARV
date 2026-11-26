package com.carv.app.car

import android.content.Intent
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.car.app.validation.HostValidator
import com.carv.app.mirror.CarMirror

/**
 * "CARV Mirror": developer/sideload-only car app that shows the phone screen on the car display.
 * Requires Android Auto > Developer settings > Unknown sources. Not eligible for Play distribution.
 */
class CarvMirrorCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = MirrorCarScreen(carContext)
    }
}

private class MirrorCarScreen(ctx: CarContext) : Screen(ctx) {
    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(c: SurfaceContainer) { CarMirror.setSurface(c.surface, c.width, c.height, c.dpi) }
        override fun onSurfaceDestroyed(c: SurfaceContainer) { CarMirror.setSurface(null, 0, 0, 0) }
    }
    private val speedListener = OnCarDataAvailableListener<Speed> { s ->
        val v = s.rawSpeedMetersPerSecond
        CarMirror.setSpeed(if (v.status == CarValue.STATUS_SUCCESS) v.value else null)
    }

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
        runCatching {
            carContext.getCarService(CarHardwareManager::class.java).carInfo
                .addSpeedListener(ContextCompat.getMainExecutor(carContext), speedListener)
        }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                runCatching { carContext.getCarService(CarHardwareManager::class.java).carInfo.removeSpeedListener(speedListener) }
                CarMirror.setSurface(null, 0, 0, 0)
            }
        })
    }

    override fun onGetTemplate(): Template = NavigationTemplate.Builder()
        .setBackgroundColor(CarColor.createCustom(0xFF05060A.toInt(), 0xFF05060A.toInt()))
        .setActionStrip(
            ActionStrip.Builder().addAction(
                Action.Builder().setTitle("Stop").setOnClickListener {
                    CarMirror.stop(); carContext.finishCarApp()
                }.build()
            ).build()
        ).build()
}
