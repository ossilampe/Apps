package de.ossilampe.notizcopilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.Screen
import de.ossilampe.notizcopilot.data.Failure

private val tabs = listOf(
    Triple(Screen.Home, R.string.overview, "start"), Triple(Screen.Search, R.string.search, "search"),
    Triple(Screen.Archive, R.string.archive, "archive"), Triple(Screen.Menu, R.string.menu, "menu"),
)

@Composable
fun AppUi(model: AppModel, dark: Boolean, onLanguage: (String) -> Unit) {
    val stored by model.repo.data.collectAsStateWithLifecycle()
    val ticks by model.repo.ticks.collectAsStateWithLifecycle()
    val data = remember(stored, ticks) { stored.ticked(ticks) }
    NotizTheme(dark, hex(data.accent)) {
        val ready by model.repo.ready.collectAsStateWithLifecycle()
        val account by model.repo.account.collectAsStateWithLifecycle()
        val holder = rememberSaveableStateHolder()
        val bar = remember { SnackbarHostState() }
        val message = model.message
        val text = message?.let { stringResource(it.text) }
        val action = message?.action?.let { stringResource(it) }
        LaunchedEffect(message) {
            if (message == null || text == null) return@LaunchedEffect
            val r = bar.showSnackbar(text, action, duration = if (action != null || text.length > 40) SnackbarDuration.Long else SnackbarDuration.Short)
            if (model.message === message) model.message = null
            if (r == SnackbarResult.ActionPerformed) message.run()
        }
        val screen = model.stack.last()
        BackHandler(model.stack.size > 1 && screen != Screen.Edit, model::back)
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(bar, Modifier.imePadding()) },
            bottomBar = {
                if (account != null && screen != Screen.Edit && screen != Screen.Login) NavigationBar {
                    val current = model.stack.last { s -> tabs.any { it.first == s } }
                    tabs.forEach { (s, label, icon) -> NavigationBarItem(s == current, { model.tab(s) }, { Ic(icon, null) }, label = { Text(stringResource(label), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer, selectedIconColor = MaterialTheme.colorScheme.onSurface, selectedTextColor = MaterialTheme.colorScheme.onSurface)) }
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (!ready) return@Column
                if (account == null) { LoginScreen(model, data, null); return@Column }
                if (screen != Screen.Login) SyncBar(model, data.synced)
                holder.SaveableStateProvider(screen.toString()) {
                    when (screen) {
                        Screen.Home -> HomeScreen(model, data)
                        Screen.Search -> SearchScreen(model, data)
                        Screen.Archive -> ArchiveScreen(model, data)
                        Screen.Menu -> MenuScreen(model)
                        Screen.Login -> LoginScreen(model, data, model::back)
                        Screen.Edit -> EditScreen(model, data)
                        is Screen.Page -> when (screen.page) {
                            MenuPage.SETTINGS -> SettingsPage(model, data, onLanguage)
                            MenuPage.HELP -> HelpPage(model::back)
                            MenuPage.THANKS -> ThanksPage(model::back)
                            MenuPage.PRIVACY -> PrivacyPage(model::back)
                            MenuPage.DEVELOPER -> DeveloperPage(model::back)
                        }
                        is Screen.Tools -> ToolScreen(model, data, screen.tool)
                        is Screen.Detail -> data.note(screen.id).let { n -> if (n != null && n.isShop && n.archived == null) ShopScreen(model, data, n) else DetailScreen(model, data, screen) }
                    }
                }
            }
        }
    }
}

/** Steht auf jeder Seite oben: wie alt der gezeigte Stand ist, und deutlich hervorgehoben, wenn der Server fehlt. */
@Composable
fun SyncBar(model: AppModel, synced: Long?) {
    val problem by model.repo.problem.collectAsStateWithLifecycle()
    val busy by model.repo.busy.collectAsStateWithLifecycle()
    val last = if (synced == null) stringResource(R.string.never_synced) else stringResource(R.string.last_sync, dateTime(synced))
    val p = problem
    if (p == null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (busy) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp) else if (synced != null) Ic("check", null, Modifier.size(14.dp), soft)
        Text(if (busy && synced == null) stringResource(R.string.syncing) else last, style = MaterialTheme.typography.labelMedium, color = soft)
    } else {
        val colors = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().background(colors.errorContainer).clickable { if (p == Failure.LOGIN) model.open(Screen.Login) else model.sync() }.semantics(true) { liveRegion = LiveRegionMode.Polite }.padding(16.dp, 10.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Ic(if (p == Failure.NET) "offline" else if (p == Failure.LOGIN) "lock" else "info", null, tint = colors.onErrorContainer)
            Column(Modifier.weight(1f)) {
                val title = stringResource(if (p == Failure.NET) R.string.no_connection else errorText(p))
                Text(if (p == Failure.NET) "$title · $last" else title, color = colors.onErrorContainer, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(if (p == Failure.NET) stringResource(R.string.read_only_now) else last, color = colors.onErrorContainer, style = MaterialTheme.typography.bodySmall)
            }
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), colors.onErrorContainer, strokeWidth = 2.dp)
            else Text(stringResource(if (p == Failure.LOGIN) R.string.sign_in else R.string.retry_short), color = colors.onErrorContainer, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
        }
    }
}
