package de.ossilampe.bauteile.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.BuildConfig
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.Screen
import de.ossilampe.bauteile.data.Design
import de.ossilampe.bauteile.languages
import java.util.Date

val thanksEnabled = BuildConfig.THANKS_LINK.isNotEmpty()

enum class MenuPage(@StringRes val title: Int, @StringRes val about: Int, @DrawableRes val icon: Int) {
    SETTINGS(R.string.settings, R.string.settings_about, R.drawable.ic_settings),
    HELP(R.string.help, R.string.help_about, R.drawable.ic_help),
    THANKS(R.string.thanks, R.string.thanks_about, R.drawable.ic_heart),
    PRIVACY(R.string.privacy, R.string.privacy_about, R.drawable.ic_lock),
    DEVELOPER(R.string.developer, R.string.developer_about, R.drawable.ic_info),
}

@Composable
fun MenuScreen(model: AppModel) = Page(R.string.menu, null) {
    MenuPage.entries.filter { it != MenuPage.THANKS || thanksEnabled }.forEach { p ->
        CardRow({ model.open(Screen.Page(p)) }) {
            Ic(p.icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(p.about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Ic(R.drawable.ic_chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) =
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
fun SettingsPage(model: AppModel, onLanguage: (String) -> Unit) = Page(R.string.settings, model::back) {
    val settings = model.settings
    Block(stringResource(R.string.design)) {
        listOf(Design.SYSTEM to R.string.like_system, Design.LIGHT to R.string.light, Design.DARK to R.string.dark).forEach { (d, name) ->
            Choice(stringResource(name), settings.design == d) { settings.changeDesign(d) }
        }
    }
    Block(stringResource(R.string.language)) {
        (listOf("" to stringResource(R.string.like_system)) + languages).forEach { (code, name) ->
            Choice(name, settings.language == code) { if (settings.language != code) onLanguage(code) }
        }
    }
    val account = model.account ?: return@Page
    Block(stringResource(R.string.connection)) {
        if (account.demo) Text(stringResource(R.string.demo_active))
        else {
            InfoLine(stringResource(R.string.connected_to), account.server)
            Text(stringResource(if (account.canWrite) R.string.can_write else R.string.read_only))
            Small(stringResource(R.string.sign_out_note))
        }
        OutlinedButton(model::signOut) { Text(stringResource(if (account.demo) R.string.end_demo else R.string.sign_out)) }
    }
}

@Composable
fun HelpPage(back: () -> Unit) = Page(R.string.help, back) {
    listOf(
        R.string.help_token_title to R.string.help_token, R.string.help_connect_title to R.string.help_connect,
        R.string.help_scan_title to R.string.help_scan, R.string.help_docs_title to R.string.help_docs, R.string.help_stock_title to R.string.help_stock,
        R.string.help_trouble_title to R.string.help_trouble, R.string.help_safety_title to R.string.help_safety,
    ).forEach { (title, text) -> Block(stringResource(title)) { Text(stringResource(text)) } }
}

/** Kleiner Link oben links, auf jeder Seite sichtbar. */
@Composable
fun SupportLink(onClick: () -> Unit) = Row(
    Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Ic(R.drawable.ic_heart, null, Modifier.size(16.dp), MaterialTheme.colorScheme.primary)
    Text(stringResource(R.string.thanks), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun ThanksPage(back: () -> Unit) = Page(R.string.thanks, back) {
    val context = LocalContext.current
    Block(stringResource(R.string.thanks_heading)) {
        Text(stringResource(R.string.thanks_text))
        Small(stringResource(R.string.thanks_note))
        BigButton(stringResource(R.string.thanks_open)) { context.openWeb(BuildConfig.THANKS_LINK) }
        Small(stringResource(R.string.thanks_scan))
        Image(painterResource(R.drawable.qr_paypal), stringResource(R.string.thanks_scan), Modifier.size(200.dp))
    }
}

/** Einmaliger Hinweis nach dem Einrichten. */
@Composable
fun ThanksDialog(onClose: () -> Unit, onShow: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    icon = { Ic(R.drawable.ic_heart, null) },
    title = { Text(stringResource(R.string.thanks_heading)) },
    text = { Text(stringResource(R.string.thanks_popup)) },
    confirmButton = { TextButton(onShow) { Text(stringResource(R.string.thanks_more)) } },
    dismissButton = { TextButton(onClose) { Text(stringResource(R.string.thanks_no)) } },
)

/** Jeder Absatz besteht aus Überschrift und Text; derselbe Wortlaut steht in store/datenschutz.html. */
@Composable
fun PrivacyPage(back: () -> Unit) = Page(R.string.privacy, back) {
    stringResource(R.string.privacy_text, BuildConfig.CONTACT_EMAIL).split("\n\n")
        .forEach { Block(it.substringBefore('\n')) { Text(it.substringAfter('\n')) } }
}

@Composable
fun DeveloperPage(back: () -> Unit) = Page(R.string.developer, back) {
    val context = LocalContext.current
    val updated = remember {
        val at = Date(context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime)
        "${DateFormat.getLongDateFormat(context).format(at)}, ${DateFormat.getTimeFormat(context).format(at)}"
    }
    Block(stringResource(R.string.app_name)) {
        InfoLine(stringResource(R.string.version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        InfoLine(stringResource(R.string.last_update), updated)
        InfoLine(stringResource(R.string.contact), BuildConfig.CONTACT_EMAIL)
        OutlinedButton({
            try { context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:${BuildConfig.CONTACT_EMAIL}".toUri())) } catch (_: ActivityNotFoundException) { }
        }) { Text(stringResource(R.string.write_email)) }
    }
    Block(stringResource(R.string.credits_title)) {
        Text(stringResource(R.string.credits_text))
        OutlinedButton({ context.openWeb("https://github.com/Part-DB/Part-DB-server") }) { Text(stringResource(R.string.credits_link)) }
        Small(stringResource(R.string.unofficial))
    }
    Block(stringResource(R.string.licenses)) { Text("AndroidX, Jetpack Compose, CameraX, Kotlin, OkHttp, zxing-cpp"); Small("Apache License 2.0 – apache.org/licenses/LICENSE-2.0") }
}

@Composable
private fun InfoLine(label: String, value: String) = Column { Small(label); Text(value) }
