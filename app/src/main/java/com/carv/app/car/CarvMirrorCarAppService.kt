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
import androidx.car.app.CarToast
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Toggle
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.carv.app.MainActivity
import com.carv.app.R
import com.carv.app.data.StreamingServices
import kotlinx.coroutines.launch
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

private fun CarContext.icon(res: Int, tint: Boolean = true) =
    CarIcon.Builder(IconCompat.createWithResource(this, res)).apply { if (tint) setTint(CarColor.PRIMARY) }.build()

private fun CarContext.gridLimit() = runCatching {
    getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID)
}.getOrDefault(6)

/** Root: three modules. */
private class HomeCarScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template {
        fun tile(title: String, icon: Int, go: () -> Screen) = GridItem.Builder().setTitle(title)
            .setImage(carContext.icon(icon), GridItem.IMAGE_TYPE_ICON)
            .setOnClickListener { screenManager.push(go()) }.build()
        val list = ItemList.Builder()
            .addItem(tile("Browse", R.drawable.ic_car_public) { BrowseCarScreen(carContext) })
            .addItem(tile("Mirror", R.drawable.ic_car_cast) { MirrorModuleScreen(carContext) })
            .addItem(tile("Settings", R.drawable.ic_car_settings) { SettingsCarScreen(carContext) })
            .build()
        return GridTemplate.Builder().setTitle("CARV").setHeaderAction(Action.APP_ICON).setSingleList(list).build()
    }
}

/** Browsing module: search plus streaming-service tiles. */
private class BrowseCarScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        list.addItem(
            GridItem.Builder().setTitle("Search").setImage(carContext.icon(R.drawable.ic_car_search), GridItem.IMAGE_TYPE_ICON)
                .setOnClickListener { screenManager.push(SearchCarScreen(carContext)) }.build()
        )
        StreamingServices.take(carContext.gridLimit() - 1).forEach { sv ->
            list.addItem(
                GridItem.Builder().setTitle(sv.title).setImage(carContext.icon(sv.icon, tint = false), GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener { screenManager.push(WebCarScreen(carContext, sv.url)) }.build()
            )
        }
        return GridTemplate.Builder().setTitle("Browse").setHeaderAction(Action.BACK).setSingleList(list.build()).build()
    }
}

/** Mirroring module: status and the start / stop action. */
private class MirrorModuleScreen(ctx: CarContext) : Screen(ctx) {
    init {
        lifecycleScope.launch { CarMirror.state.collect { invalidate() } }
    }

    override fun onGetTemplate(): Template {
        val st = CarMirror.state.value
        val action = if (st.projectionReady) {
            Action.Builder().setTitle("Show phone screen").setBackgroundColor(CarColor.PRIMARY)
                .setOnClickListener { screenManager.push(MirrorCarScreen(carContext)) }.build()
        } else {
            Action.Builder().setTitle("Start mirroring").setBackgroundColor(CarColor.PRIMARY).setOnClickListener {
                val ok = runCatching {
                    carContext.startActivity(
                        Intent(carContext, MainActivity::class.java).putExtra("car_mirror", true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }.isSuccess
                CarToast.makeText(carContext, if (ok) "Approve screen capture on your phone" else "Open CARV on your phone to start", CarToast.LENGTH_LONG).show()
            }.build()
        }
        val pane = Pane.Builder()
            .addRow(Row.Builder().setTitle(if (st.projectionReady) "Ready" else "Not started").addText(st.message).build())
            .addAction(action)
            .apply {
                if (st.projectionReady) addAction(Action.Builder().setTitle("Stop").setOnClickListener { CarMirror.stop() }.build())
            }.build()
        return PaneTemplate.Builder(pane).setTitle("Mirror").setHeaderAction(Action.BACK).build()
    }
}

/** Settings module. */
private class SettingsCarScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): Template {
        val store = CarvApp.instance.store
        val list = ItemList.Builder()
            .addItem(
                Row.Builder().setTitle("Desktop sites")
                    .setToggle(Toggle.Builder { on -> store.update { it.copy(desktopByDefault = on) } }
                        .setChecked(store.settings.value.desktopByDefault).build()).build()
            )
            .addItem(
                Row.Builder().setTitle("Block ads & trackers")
                    .setToggle(Toggle.Builder { on -> store.update { it.copy(adBlock = on) } }
                        .setChecked(store.settings.value.adBlock).build()).build()
            )
            .addItem(
                Row.Builder().setTitle("Clear browsing data").setOnClickListener {
                    CarBrowser.clearData()
                    CarToast.makeText(carContext, "Cleared", CarToast.LENGTH_SHORT).show()
                }.build()
            ).build()
        return ListTemplate.Builder().setTitle("Settings").setHeaderAction(Action.BACK).setSingleList(list).build()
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
