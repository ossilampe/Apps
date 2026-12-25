package de.ossilampe.bauteile

import android.app.Application
import de.ossilampe.bauteile.data.Settings

class App : Application() {
    val settings by lazy { Settings(this) }

    override fun onCreate() {
        super.onCreate()
        settings.language.let { if (it.isNotEmpty()) applyLanguage(it) }
    }
}
