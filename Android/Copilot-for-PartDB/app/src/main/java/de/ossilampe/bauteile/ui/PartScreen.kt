package de.ossilampe.bauteile.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.Load
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.Screen
import de.ossilampe.bauteile.data.Attachment
import de.ossilampe.bauteile.data.Change
import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.Lot
import de.ossilampe.bauteile.data.Part
import de.ossilampe.bauteile.data.PartDbException
import de.ossilampe.bauteile.data.Txt
import de.ossilampe.bauteile.data.parseAmount
import de.ossilampe.bauteile.data.pretty
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun PartScreen(model: AppModel, id: Int, lotId: Int?) {
    var sheet by remember { mutableStateOf(false) }
    val state = model.parts[id]
    // Beim Öffnen immer frisch laden, damit der Bestand stimmt
    LaunchedEffect(id) { model.loadPart(id) }
    val part = (state as? Load.Ok)?.value
    Column(Modifier.fillMaxSize()) {
        Header(part?.name ?: stringResource(R.string.part), model::back)
        if (part == null) Loaded(state, { model.loadPart(id) }) {}
        else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) { Details(part, model) }
            if (model.account?.canWrite == true && part.lots.isNotEmpty()) BigButton(stringResource(R.string.change_stock), Modifier.padding(16.dp, 8.dp)) { sheet = true }
        }
    }
    if (sheet && part != null) StockSheet(model, part, lotId) { sheet = false }
}

@Composable
private fun Details(part: Part, model: AppModel) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current
    val picture = (listOfNotNull(part.picture) + part.attachments.filter { it.picture }).firstNotNullOfOrNull { it.internal ?: it.external ?: it.thumb } ?: model.thumb(part)
    if (picture != null) RemoteImage(picture, model.db, Modifier.fillMaxWidth().height(190.dp), 1024)
    if (part.description.isNotBlank()) Text(part.description, style = MaterialTheme.typography.bodyLarge)
    CardRow(null) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.stock), color = muted)
            Text(amountText(part), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
            if (part.minAmount > 0) Text(stringResource(R.string.at_least, part.minAmount.pretty()), color = if (part.low) MaterialTheme.colorScheme.primary else muted)
        }
        if (part.low) Ic(R.drawable.ic_warning, stringResource(R.string.low_stock), tint = MaterialTheme.colorScheme.primary)
    }
    if (part.lots.isEmpty()) Text(stringResource(R.string.no_lots), color = muted)
    part.lots.forEach { lot ->
        CardRow(lot.location?.let { l -> { model.open(Screen.Group(Kind.LOCATION, l)) } }) {
            Ic(R.drawable.ic_box, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(lot.place ?: stringResource(R.string.no_location), style = MaterialTheme.typography.titleMedium)
                val more = listOf(lot.location?.path?.takeIf { it != lot.place }.orEmpty(), lot.description,
                    if (lot.reserved > 0) stringResource(R.string.reserved, lot.reserved.pretty()) else "", if (lot.expires.isNotEmpty()) stringResource(R.string.expires, localDate(lot.expires)) else "",
                    if (lot.needsRefill) stringResource(R.string.needs_refill) else "").filter { it.isNotBlank() }
                if (more.isNotEmpty()) Text(more.joinToString("\n"), color = muted, style = MaterialTheme.typography.bodyMedium)
            }
            Text(if (lot.unknown) "?" else lot.amount.pretty(), style = MaterialTheme.typography.titleLarge)
        }
    }
    Documents(part, model)
    val facts = listOf(stringResource(R.string.category) to part.category?.path, stringResource(R.string.footprint) to part.footprint?.name, stringResource(R.string.manufacturer) to part.manufacturer?.name,
        stringResource(R.string.mpn) to part.mpn, stringResource(R.string.ipn) to part.ipn, stringResource(R.string.tags) to part.tags.replace(",", ", "))
        .mapNotNull { (k, v) -> v?.takeIf { it.isNotBlank() }?.let { k to it } } + part.parameters.map { it.name to it.value }
    if (facts.isNotEmpty()) SelectionContainer { Column { facts.forEach { (k, v) -> Fact(k, v) } } }
    if (part.comment.isNotBlank()) { Text(stringResource(R.string.notes), color = muted); SelectionContainer { Text(part.comment) } }
    Text("", Modifier.height(4.dp))
}

@Composable
private fun Documents(part: Part, model: AppModel) {
    val context = LocalContext.current
    Text(stringResource(R.string.documents), color = MaterialTheme.colorScheme.onSurfaceVariant)
    part.documents.forEach { a ->
        val kind = if (a.internal == null) stringResource(R.string.web_link) else ""
        DocumentRow(a.name.ifEmpty { stringResource(R.string.file) }, listOf(a.type, kind).filter { it.isNotEmpty() }.joinToString(" · ")) { openAttachment(context, model, a) }
    }
    if (part.productUrl.isNotEmpty()) DocumentRow(stringResource(R.string.product_page), part.productUrl.toUri().host.orEmpty()) { context.openWeb(part.productUrl) }
    if (part.documents.all { it.picture }) OutlinedButton({
        context.openWeb("https://duckduckgo.com/?q=" + Uri.encode(part.mpn.ifBlank { part.name } + " datasheet pdf"))
    }) { Text(stringResource(R.string.find_datasheet)) }
}

@Composable
private fun DocumentRow(title: String, detail: String, onClick: () -> Unit) = CardRow(onClick) {
    Ic(R.drawable.ic_doc, null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail.isNotEmpty()) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    Ic(R.drawable.ic_chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(16.dp)) {
        Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.4f), textAlign = TextAlign.End)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

private fun localDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())) }.getOrDefault(iso)

private fun openAttachment(context: Context, model: AppModel, a: Attachment) {
    val db = model.db ?: return
    val internal = a.internal ?: return context.openWeb(a.external ?: return)
    model.viewModelScope.launch {
        Toast.makeText(context, R.string.file_loading, Toast.LENGTH_SHORT).show()
        try {
            val (file, type) = db.download(internal, a.name, File(context.cacheDir, "docs"))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: PartDbException) {
            // Liegt die Datei nicht mehr auf dem Server, hilft vielleicht noch die ursprüngliche Adresse
            if (a.external != null) context.openWeb(a.external) else Toast.makeText(context, e.text.get(context), Toast.LENGTH_LONG).show()
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_viewer, Toast.LENGTH_LONG).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockSheet(model: AppModel, part: Part, lotId: Int?, onClose: () -> Unit) {
    var lotKey by remember { mutableStateOf(lotId ?: part.lots.first().id) }
    val lot: Lot = part.lots.find { it.id == lotKey } ?: part.lots.first()
    var take by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Txt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val value = parseAmount(text)
    // Ohne Maßeinheit zählt Part-DB in ganzen Stücken
    val valid = value != null && (value > 0 || lot.unknown) && (part.unit != null || value % 1.0 == 0.0)
    val after = when { !valid -> null; lot.unknown -> value; take -> lot.amount - value; else -> lot.amount + value }
    val unit = part.unit ?: stringResource(R.string.pieces)
    fun step(by: Double) { text = maxOf(if (lot.unknown) 0.0 else 1.0, (value ?: 0.0) + by).pretty(); error = null }

    ModalBottomSheet({ if (!busy) onClose() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
            Text(part.name, style = MaterialTheme.typography.titleLarge)
            if (part.lots.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                part.lots.forEach { l -> FilterChip(l.id == lot.id, { lotKey = l.id; error = null }, { Text(listOf(l.place ?: stringResource(R.string.no_location), l.description).filter { it.isNotBlank() }.joinToString(" · ")) }) }
            } else Text(lot.place ?: stringResource(R.string.no_location), color = muted)
            if (lot.unknown) Text(stringResource(R.string.count_first), color = muted)
            else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(true to stringResource(R.string.take), false to stringResource(R.string.put)).forEachIndexed { i, (t, label) ->
                    SegmentedButton(take == t, { take = t; error = null }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                FilledTonalIconButton({ step(-1.0) }, Modifier.size(64.dp), shape = CardShape) { Ic(R.drawable.ic_minus, stringResource(R.string.less), Modifier.size(30.dp)) }
                OutlinedTextField(text, { if (it.length <= 9) { text = it; error = null } }, Modifier.weight(1f), singleLine = true, shape = CardShape,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = if (part.unit == null) KeyboardType.Number else KeyboardType.Decimal))
                FilledTonalIconButton({ step(1.0) }, Modifier.size(64.dp), shape = CardShape) { Ic(R.drawable.ic_plus, stringResource(R.string.more), Modifier.size(30.dp)) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                listOf("1", "10", "50", "100").forEach { n -> OutlinedButton({ text = n; error = null }, Modifier.weight(1f), shape = CardShape) { Text(n, maxLines = 1) } }
            }
            OutlinedTextField(note, { note = it.take(150) }, Modifier.fillMaxWidth(), singleLine = true, shape = CardShape, label = { Text(stringResource(R.string.note)) })
            if (after != null) Row(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.after), Modifier.weight(1f), color = muted)
                Text(if (after < 0) stringResource(R.string.only_left, lot.amount.pretty()) else after.pretty(), style = MaterialTheme.typography.titleMedium,
                    color = if (after < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            error?.let { Text(it.text(), color = MaterialTheme.colorScheme.error) }
            val label = when {
                busy -> stringResource(R.string.saving)
                !valid -> stringResource(R.string.enter_amount)
                else -> stringResource(if (lot.unknown) R.string.do_count else if (take) R.string.do_take else R.string.do_put, value.pretty(), unit)
            }
            BigButton(label, enabled = !busy && after != null && after >= 0) {
                val amount = value ?: return@BigButton
                busy = true
                scope.launch {
                    error = model.change(part.id, lot.id, when { lot.unknown -> Change.Count(amount); take -> Change.Take(amount); else -> Change.Put(amount) }, note)
                    busy = false
                    if (error == null) onClose()
                }
            }
        }
    }
}
