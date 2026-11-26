package com.carv.app.mirror

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.carv.app.MainActivity
import com.carv.app.R
import android.app.PendingIntent

/** Foreground service required by Android for any active MediaProjection. */
class MirrorService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data: Intent? = intent?.getParcelableExtra(EXTRA_DATA)
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("mirror", "Screen mirroring", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, "mirror")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("CARV is mirroring your screen")
            .setContentText("Tap to open CARV and stop mirroring")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)

        val mpm = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching { mpm.getMediaProjection(code, data) }.getOrNull()
        val toCar = intent?.getBooleanExtra(EXTRA_CAR, false) == true
        if (projection == null) {
            MirrorController.fail("Screen capture permission was not granted.")
            stopSelf()
        } else if (toCar) CarMirror.setProjection(projection)
        else MirrorController.begin(projection)
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val EXTRA_CAR = "car"
    }
}
