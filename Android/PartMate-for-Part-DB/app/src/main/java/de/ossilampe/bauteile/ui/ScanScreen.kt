package de.ossilampe.bauteile.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.Load
import de.ossilampe.bauteile.R
import java.util.concurrent.Executors
import zxingcpp.BarcodeReader

@Composable
fun ScanScreen(model: AppModel) = Column(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { model.resetScan(); if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    // Erlaubnis kann zwischenzeitlich in den Android-Einstellungen erteilt worden sein
    LifecycleResumeEffect(Unit) { allowed = granted(); onPauseOrDispose { } }
    Header(stringResource(R.string.scan))
    if (!allowed) return@Column Hint(stringResource(R.string.camera_needed), R.drawable.ic_scan, stringResource(R.string.open_settings)) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    Camera(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).clip(CardShape), model::scanned)
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        when (val s = model.scan) {
            null -> CardRow(null) { Text(stringResource(R.string.scan_hint), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Load.Busy -> CardRow(null) { Text(stringResource(R.string.scanning)) }
            is Load.Failed -> CardRow(null) { Ic(R.drawable.ic_warning, null, tint = MaterialTheme.colorScheme.primary); Text(s.message.text()) }
            is Load.Ok -> {
                CardRow(null) {
                    Ic(if (s.value.open != null) R.drawable.ic_check else R.drawable.ic_warning, null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        val hit = s.value
                        val detail = when {
                            hit.part != null -> listOf(amountText(hit.part), hit.part.places).filter { it.isNotEmpty() }.joinToString(" · ")
                            hit.count > 0 -> stringResource(R.string.possible_hits, hit.count)
                            else -> stringResource(if (hit.open == null) R.string.not_found else R.string.location)
                        }
                        Text(hit.name, style = MaterialTheme.typography.titleMedium)
                        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (s.value.open != null) BigButton(stringResource(R.string.open)) { model.openScan(s.value) }
            }
        }
    }
}

@Composable
private fun Camera(modifier: Modifier, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var torch by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context).apply { setEnabledUseCases(CameraController.IMAGE_ANALYSIS) } }
    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val reader = BarcodeReader(BarcodeReader.Options(tryHarder = true, tryRotate = true, tryInvert = true, tryDownscale = true, textMode = BarcodeReader.TextMode.PLAIN))
        controller.setImageAnalysisAnalyzer(worker) { image ->
            val text = runCatching { image.use(reader::read) }.getOrNull()?.firstNotNullOfOrNull { r -> r.text?.takeIf { it.isNotBlank() } }
            if (text != null) main.execute { onCode(text) }
        }
        controller.bindToLifecycle(owner)
        onDispose { controller.clearImageAnalysisAnalyzer(); controller.unbind(); worker.shutdown() }
    }
    Box(modifier) {
        AndroidView({ PreviewView(it).apply { this.controller = controller; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.Center).size(220.dp).border(3.dp, Brand, CardShape))
        FilledTonalIconButton({ torch = !torch; controller.enableTorch(torch) }, Modifier.align(Alignment.BottomCenter).padding(12.dp).size(52.dp)) {
            Ic(R.drawable.ic_bulb, stringResource(if (torch) R.string.light_off else R.string.light_on))
        }
    }
}
