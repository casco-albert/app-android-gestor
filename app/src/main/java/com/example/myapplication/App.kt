package com.example.myapplication

import android.app.Application
import android.content.pm.ApplicationInfo

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        instancia = this
        SesionManager.init(this)
    }

    companion object {
        lateinit var instancia: App
            private set

        /** Build debug (Run desde Android Studio); false en el APK release. */
        val esDebug: Boolean
            get() = (instancia.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
}
