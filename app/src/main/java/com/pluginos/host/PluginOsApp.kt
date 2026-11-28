package com.pluginos.host

import android.app.Application
import com.pluginos.host.core.HostCore

class PluginOsApp : Application() {

    lateinit var core: HostCore
        private set

    override fun onCreate() {
        super.onCreate()
        core = HostCore(this)
        core.start()
    }
}
