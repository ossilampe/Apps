package de.ossilampe.notizcopilot

import android.app.Application
import de.ossilampe.notizcopilot.data.Repo
import de.ossilampe.notizcopilot.data.Settings
import de.ossilampe.notizcopilot.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    val settings by lazy { Settings(this) }
    val repo by lazy { Repo(Store(this), settings, CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

    override fun onCreate() {
        super.onCreate()
        settings.language.let { if (it.isNotEmpty()) applyLanguage(it) }
    }
}
