package io.github.eggplants.findap

import android.app.Application
import android.content.Context
import io.github.eggplants.findap.core.SettingsRepository
import io.github.eggplants.findap.motion.MotionSensors
import io.github.eggplants.findap.wifi.WifiScanner

class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val scanner = WifiScanner(context)
    val motion = MotionSensors(context)
}

class FindapApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as FindapApp).container
