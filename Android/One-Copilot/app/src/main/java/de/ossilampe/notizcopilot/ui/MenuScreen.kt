package de.ossilampe.notizcopilot.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.BuildConfig
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.Screen
import de.ossilampe.notizcopilot.data.Design
import de.ossilampe.notizcopilot.data.Snapshot
import de.ossilampe.notizcopilot.languages
import java.util.Date

val thanksEnabled = BuildConfig.THANKS_LINK.isNotEmpty()

enum class MenuPage(@StringRes val title: Int, @StringRes val about: Int, val icon: String) {
    SETTINGS(R.string.settings, R.string.settings_about, "regler"),
    HELP(R.string.help, R.string.help_about, "help"),
    THANKS(R.string.thanks, R.string.thanks_about, "heart"),
    PRIVACY(R.string.privacy, R.string.privacy_about, "lock"),
    DEVELOPER(R.string.developer, R.string.developer_about, "info"),
}

@Composable
fun MenuScreen(model: AppModel) = Page(R.string.menu, null) {
    MenuPage.entries.filter { it != MenuPage.THANKS || thanksEnabled }.forEach { p ->
        Panel(onClick = { model.open(Screen.Page(p)) }) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Ic(p.icon, null)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(p.about), style = MaterialTheme.typography.bodyMedium, color = soft)
                }
                Ic("rechts", null, tint = soft)
            }
        }
    }
}

@Composable
private fun Page(@StringRes title: Int, back: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    if (back != null) BackHandler(onBack = back)
    Header(stringResource(title), back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 16.dp), Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Part(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    RadioButton(selected, null)
    Text(text)
}

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun SettingsPage(model: AppModel, data: Snapshot, onLanguage: (String) -> Unit) = Page(R.string.settings, model::back) {
    val settings = model.settings
    var ask by remember { mutableStateOf(false) }
    if (ask) Ask(stringResource(R.string.sign_out), stringResource(R.string.sign_out_text), stringResource(R.string.sign_out), true, { ask = false }) { ask = false; model.signOut() }
    Part(stringResource(R.string.design)) {
        listOf(Design.SYSTEM to R.string.like_system, Design.LIGHT to R.string.light, Design.DARK to R.string.dark).forEach { (d, name) ->
            Choice(stringResource(name), settings.design == d) { settings.changeDesign(d) }
        }
        Small(stringResource(R.string.design_note))
    }
    Part(stringResource(R.string.language)) {
        (listOf("" to stringResource(R.string.like_system)) + languages).forEach { (code, name) ->
            Choice(name, settings.language == code) { if (settings.language != code) onLanguage(code) }
        }
    }
    val current by model.repo.account.collectAsStateWithLifecycle()
    val account = current ?: return@Page
    Part(stringResource(R.string.connection)) {
        InfoLine(stringResource(R.string.server), account.server)
        InfoLine(stringResource(R.string.user), account.name)
        InfoLine(stringResource(R.string.last_sync_label), data.synced?.let { dateTime(it) } ?: stringResource(R.string.never))
        InfoLine(stringResource(R.string.valid_until), date(account.expires / 1000))
        Framed(stringResource(R.string.sync_now), "restore") { model.sync() }
        Framed(stringResource(R.string.sign_in_again), "lock") { model.open(Screen.Login) }
        Framed(stringResource(R.string.sign_out), danger = true) { ask = true }
    }
}

@Composable
fun HelpPage(back: () -> Unit) = Page(R.string.help, back) {
    listOf(
        R.string.help_connect_title to R.string.help_connect, R.string.help_offline_title to R.string.help_offline, R.string.help_edit_title to R.string.help_edit,
        R.string.help_links_title to R.string.help_links, R.string.help_trouble_title to R.string.help_trouble, R.string.help_safety_title to R.string.help_safety,
    ).forEach { (title, text) -> Part(stringResource(title)) { Text(stringResource(text)) } }
}

@Composable
fun ThanksPage(back: () -> Unit) = Page(R.string.thanks, back) {
    val context = LocalContext.current
    Part(stringResource(R.string.thanks_heading)) {
        Text(stringResource(R.string.thanks_text))
        Small(stringResource(R.string.thanks_note))
        BigButton(stringResource(R.string.thanks_open)) { context.openWeb(BuildConfig.THANKS_LINK) }
        Small(stringResource(R.string.thanks_scan))
        Image(painterResource(R.drawable.qr_paypal), stringResource(R.string.thanks_scan), Modifier.size(200.dp))
    }
}

/** Jeder Absatz besteht aus Überschrift und Text. */
@Composable
fun PrivacyPage(back: () -> Unit) = Page(R.string.privacy, back) {
    stringResource(R.string.privacy_text, BuildConfig.CONTACT_EMAIL).split("\n\n")
        .forEach { Part(it.substringBefore('\n')) { Text(it.substringAfter('\n')) } }
}

@Composable
fun DeveloperPage(back: () -> Unit) = Page(R.string.developer, back) {
    val context = LocalContext.current
    val updated = remember {
        val at = Date(context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime)
        "${DateFormat.getLongDateFormat(context).format(at)}, ${DateFormat.getTimeFormat(context).format(at)}"
    }
    Part(stringResource(R.string.app_name)) {
        InfoLine(stringResource(R.string.version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        InfoLine(stringResource(R.string.last_update), updated)
        InfoLine(stringResource(R.string.contact), BuildConfig.CONTACT_EMAIL)
        Framed(stringResource(R.string.write_email)) {
            try { context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:${BuildConfig.CONTACT_EMAIL}".toUri())) } catch (_: ActivityNotFoundException) { }
        }
    }
    Part(stringResource(R.string.licenses)) { Text("One Copilot"); Small("GNU AGPL 3.0 – github.com/ossilampe/Apps"); Text("AndroidX, Jetpack Compose, Kotlin, OkHttp"); Small("Apache License 2.0 – apache.org/licenses/LICENSE-2.0") }
}

@Composable
private fun InfoLine(label: String, value: String) = Column { Small(label); Text(value) }
