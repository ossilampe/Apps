package de.ossilampe.notizcopilot

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import de.ossilampe.notizcopilot.data.Design
import de.ossilampe.notizcopilot.ui.AppUi

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun attachBaseContext(base: Context) =
        super.attachBaseContext(base.withLanguage((base.applicationContext as App).settings.language))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = when (model.settings.design) { Design.SYSTEM -> isSystemInDarkTheme(); Design.LIGHT -> false; Design.DARK -> true }
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
                onDispose { }
            }
            AppUi(model, dark) { language ->
                model.settings.changeLanguage(language)
                applyLanguage(language)
                recreate()
            }
        }
    }

    override fun onStart() { super.onStart(); model.visible(true) }
    override fun onStop() { model.visible(false); super.onStop() }
}
