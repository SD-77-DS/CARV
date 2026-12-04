package com.carv.app

import android.app.Application
import com.carv.app.connect.DeviceMonitor
import com.carv.app.data.Store
import com.carv.app.mirror.MirrorController

class CarvApp : Application() {
    lateinit var store: Store
        private set
    lateinit var devices: DeviceMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = Store(this)
        devices = DeviceMonitor(this)
        devices.start()
        com.carv.app.data.AdBlock.init(this)
        MirrorController.init(this)
    }

    companion object {
        lateinit var instance: CarvApp
            private set
    }
}
