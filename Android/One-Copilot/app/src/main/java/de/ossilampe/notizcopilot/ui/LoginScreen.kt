package de.ossilampe.notizcopilot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.data.Snapshot
import de.ossilampe.notizcopilot.data.serverUrl
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(model: AppModel, data: Snapshot, back: (() -> Unit)?) {
    val account by model.repo.account.collectAsStateWithLifecycle()
    val old = account
    var server by rememberSaveable { mutableStateOf(old?.server.orEmpty()) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var password by remember { mutableStateOf("") } // absichtlich nicht im gespeicherten Zustand
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf(false) }
    val url = serverUrl(server)
    fun go() {
        busy = true; error = null
        model.viewModelScope.launch {
            val e = model.login(server, name, password)
            busy = false
            if (e == null) password = "" else error = e.code
        }
    }
    if (other) Ask(stringResource(R.string.other_title), stringResource(R.string.other_text), stringResource(R.string.sign_in), true, { other = false }) { other = false; go() }
    Column(Modifier.fillMaxSize()) {
        if (back != null) Header(stringResource(R.string.sign_in_again), back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(14.dp)) {
            if (back == null) {
                Box(Modifier.size(72.dp).background(Color(0xFF10151C), RoundedCornerShape(16.dp))) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize()) }
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            }
            Text(stringResource(if (back == null) R.string.login_text else R.string.login_again_text), color = soft)
            Field(server, stringResource(R.string.server), max = 300, hint = when { url != null && !url.isHttps -> stringResource(R.string.http_hint); server.isBlank() -> stringResource(R.string.server_example); else -> null },
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)) { server = it; error = null }
            Field(name, stringResource(R.string.user), Modifier.semantics { contentType = ContentType.Username }, 60, keyboard = KeyboardOptions(autoCorrectEnabled = false)) { name = it; error = null }
            Field(password, stringResource(R.string.password), Modifier.semantics { contentType = ContentType.Password }, 200, transform = PasswordVisualTransformation(),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)) { password = it; error = null }
            error?.let { Text(stringResource(errorText(it)), color = MaterialTheme.colorScheme.error) }
            BigButton(stringResource(if (busy) R.string.signing_in else R.string.sign_in), enabled = !busy && server.isNotBlank() && name.isNotBlank() && password.isNotEmpty()) {
                if (old != null && data.synced != null && !old.sameOwner(url.toString(), name.trim())) other = true else go()
            }
            Text(stringResource(R.string.login_note), color = soft, style = MaterialTheme.typography.bodySmall)
        }
    }
}
