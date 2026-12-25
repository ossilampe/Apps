package de.ossilampe.bauteile.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.BuildConfig
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.data.Txt
import de.ossilampe.bauteile.data.serverUrl
import kotlinx.coroutines.launch

fun Context.openWeb(url: String) {
    val uri = url.toUri()
    if (uri.scheme != "https" && uri.scheme != "http") return
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }.onFailure { Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show() }
}

@Composable
fun SetupScreen(model: AppModel, onHelp: () -> Unit) {
    var server by rememberSaveable { mutableStateOf(BuildConfig.DEFAULT_SERVER) }
    var token by remember { mutableStateOf("") } // absichtlich nicht im gespeicherten Zustand
    var error by remember { mutableStateOf<Txt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.setup_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(server, { server = it; error = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.address)) }, singleLine = true,
            placeholder = { Text(stringResource(R.string.address_example)) }, supportingText = if (server.trim().startsWith("http://")) { { Text(stringResource(R.string.http_warning)) } } else null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ serverUrl(server)?.let { context.openWeb("$it/user/settings") } ?: run { error = Txt(R.string.err_address) } }) { Text(stringResource(R.string.create_token)) }
            TextButton(onHelp) { Text(stringResource(R.string.help)) }
        }
        OutlinedTextField(token, { token = it; error = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.token)) }, singleLine = true,
            isError = error != null, supportingText = error?.let { { Text(it.text()) } }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password))
        BigButton(stringResource(if (busy) R.string.connecting else R.string.connect), enabled = !busy && token.isNotBlank()) {
            busy = true
            scope.launch { error = model.connect(server, token); busy = false }
        }
        TextButton(model::startDemo, Modifier.fillMaxWidth()) { Text(stringResource(R.string.demo)) }
        Text(stringResource(R.string.unofficial), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

