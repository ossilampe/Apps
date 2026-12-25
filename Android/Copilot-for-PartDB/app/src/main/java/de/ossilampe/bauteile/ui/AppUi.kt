package de.ossilampe.bauteile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.Screen
import de.ossilampe.bauteile.data.Kind

private val tabs = listOf(
    Triple(Screen.Search, R.string.search, R.drawable.ic_search),
    Triple(Screen.Scan, R.string.scan, R.drawable.ic_scan),
    Triple(Screen.Browse, R.string.browse, R.drawable.ic_folder),
    Triple(Screen.Menu, R.string.menu, R.drawable.ic_menu),
)

@Composable
fun AppUi(model: AppModel, dark: Boolean, onLanguage: (String) -> Unit) = BauteileTheme(dark) {
    val screen = model.stack.last()
    val holder = rememberSaveableStateHolder()
    val ready = model.account != null
    var help by rememberSaveable { mutableStateOf(false) }
    val thanks = { model.tab(Screen.Menu); model.open(Screen.Page(MenuPage.THANKS)) }
    // Bilder der Bauformen dienen als Ersatz für fehlende Bauteilbilder
    LaunchedEffect(model.account) { if (ready && model.groups[Kind.FOOTPRINT] == null) model.loadGroups(Kind.FOOTPRINT) }
    BackHandler(model.stack.size > 1, model::back)
    if (ready && thanksEnabled && !model.settings.thanksSeen) ThanksDialog({ model.settings.markThanksSeen() }) { model.settings.markThanksSeen(); thanks() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (ready) NavigationBar {
                val current = model.stack.last { s -> tabs.any { it.first == s } }
                tabs.forEach { (s, label, icon) ->
                    NavigationBarItem(s == current, { model.tab(s) }, { Ic(icon, null) }, label = { Text(stringResource(label), maxLines = 1) })
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (ready && thanksEnabled) SupportLink(thanks)
            Box(Modifier.weight(1f)) {
                if (!ready) { if (help) HelpPage { help = false } else SetupScreen(model) { help = true } }
                else holder.SaveableStateProvider(screen.toString()) {
                    when (screen) {
                        Screen.Search -> SearchScreen(model)
                        Screen.Scan -> ScanScreen(model)
                        Screen.Browse -> BrowseScreen(model)
                        Screen.Low -> LowScreen(model)
                        Screen.Menu -> MenuScreen(model)
                        is Screen.Page -> when (screen.page) {
                            MenuPage.SETTINGS -> SettingsPage(model, onLanguage)
                            MenuPage.HELP -> HelpPage(model::back)
                            MenuPage.THANKS -> ThanksPage(model::back)
                            MenuPage.PRIVACY -> PrivacyPage(model::back)
                            MenuPage.DEVELOPER -> DeveloperPage(model::back)
                        }
                        is Screen.Group -> GroupScreen(model, screen.kind, screen.ref)
                        is Screen.PartView -> PartScreen(model, screen.id, screen.lotId)
                    }
                }
            }
        }
    }
}
