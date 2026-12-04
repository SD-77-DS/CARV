package com.carv.app.ui.mirror

import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.carv.app.mirror.MirrorController
import com.carv.app.mirror.MirrorService

class MirrorLauncher(val startDisplay: () -> Unit, val startCar: () -> Unit)

/** Shared by the Home module and the Mirror screen: handles notification + screen-capture consent. */
@Composable
fun rememberMirrorLauncher(): MirrorLauncher {
    val ctx = LocalContext.current
    var toCar by remember { mutableStateOf(false) }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            if (!toCar) MirrorController.markStarting()
            ContextCompat.startForegroundService(
                ctx, Intent(ctx, MirrorService::class.java)
                    .putExtra(MirrorService.EXTRA_CODE, r.resultCode).putExtra(MirrorService.EXTRA_DATA, data).putExtra(MirrorService.EXTRA_CAR, toCar),
            )
        } else if (!toCar) MirrorController.fail("Screen capture permission was declined.")
    }
    fun launchCapture() = capture.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    // Notification prompt first, then the capture prompt, so the two dialogs never compete.
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { launchCapture() }
    fun go() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notif.launch(android.Manifest.permission.POST_NOTIFICATIONS) else launchCapture()
    }
    return remember {
        MirrorLauncher(
            startDisplay = {
                toCar = false
                if (MirrorController.targetDisplay() == null) MirrorController.fail("No external display detected.") else go()
            },
            startCar = { toCar = true; go() },
        )
    }
}
