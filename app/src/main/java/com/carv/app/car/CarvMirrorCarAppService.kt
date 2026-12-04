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
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Pane
import com.carv.app.CarvApp
import com.carv.app.data.DefaultShortcuts
import com.carv.app.data.UrlUtils
import com.carv.app.mirror.CarMirror

/**
 * "CARV": developer/sideload-only car app that shows the phone screen on the car display.
 * Requires Android Auto > Developer settings > Unknown sources. Not eligible for Play distribution.
 */
class CarvMirrorCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = HomeCarScreen(carContext)
    }
}

/** Root: search, shortcuts, recent sites, and phone-screen mirroring. */
private class HomeCarScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template {
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6)
        fun row(title: String, onClick: () -> Unit) = Row.Builder().setTitle(title).setBrowsable(false).setOnClickListener(onClick).build()
        val items = ItemList.Builder()
        items.addItem(row("Search") { screenManager.push(SearchCarScreen(carContext)) })
        items.addItem(row("Mirror phone screen") { screenManager.push(MirrorCarScreen(carContext)) })
        var n = 2
        val sites = DefaultShortcuts + CarvApp.instance.store.history.value.take(10)
        for (s in sites.distinctBy { it.url }) {
            if (n >= limit) break
            items.addItem(row(s.title.ifBlank { UrlUtils.host(s.url) }) { screenManager.push(WebCarScreen(carContext, s.url)) })
            n++
        }
        return ListTemplate.Builder().setTitle("CARV").setHeaderAction(Action.APP_ICON).setSingleList(items.build()).build()
    }
}

private class SearchCarScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template = SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
        override fun onSearchTextChanged(searchText: String) {}
        override fun onSearchSubmitted(searchText: String) {
            val u = UrlUtils.resolve(searchText)
            if (u.isNotBlank()) screenManager.push(WebCarScreen(carContext, u))
        }
    }).setHeaderAction(Action.BACK).setShowKeyboardByDefault(true).build()
}

/** Native browser rendered onto the car surface. */
private class WebCarScreen(ctx: CarContext, private val url: String) : Screen(ctx) {
    private val cb = object : SurfaceCallback {
        override fun onSurfaceAvailable(c: SurfaceContainer) {
            c.surface?.let { CarBrowser.attach(it, c.width, c.height, c.dpi) }
            CarBrowser.open(url)
        }
        override fun onSurfaceDestroyed(c: SurfaceContainer) { CarBrowser.detach() }
        override fun onClick(x: Float, y: Float) { CarBrowser.tap(x, y) }
        override fun onScroll(dx: Float, dy: Float) { CarBrowser.scroll(dx, dy) }
        override fun onFling(vx: Float, vy: Float) { CarBrowser.fling(vx, vy) }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(cb)
            }
            override fun onDestroy(owner: LifecycleOwner) { CarBrowser.detach() }
        })
    }

    override fun onGetTemplate(): Template {
        fun act(t: String, f: () -> Unit) = Action.Builder().setTitle(t).setOnClickListener(f).build()
        return NavigationTemplate.Builder()
            .setBackgroundColor(CarColor.createCustom(0xFF05060A.toInt(), 0xFF05060A.toInt()))
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(act("Back") { CarBrowser.back() })
                    .addAction(act("Forward") { CarBrowser.forward() })
                    .addAction(act("Reload") { CarBrowser.reload() })
                    .addAction(act("Home") { screenManager.popToRoot() })
                    .build()
            )
            .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
            .setPanModeListener { }
            .build()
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
        runCatching {
            carContext.getCarService(CarHardwareManager::class.java).carInfo
                .addSpeedListener(ContextCompat.getMainExecutor(carContext), speedListener)
        }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
            }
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
                    CarMirror.stop(); screenManager.pop()
                }.build()
            ).build()
        ).build()
}
