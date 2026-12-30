package de.ossilampe.notizcopilot.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.data.Note
import de.ossilampe.notizcopilot.data.Snapshot
import de.ossilampe.notizcopilot.data.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val CardShape = RoundedCornerShape(12.dp)
val soft: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

fun Context.openWeb(url: String) {
    val uri = url.trim().toUri()
    if (uri.scheme?.lowercase() !in listOf("https", "http")) return
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show() }
}

/** Färbt Tasten und Haken in der Farbe des Tools. */
@Composable
fun Tinted(color: Color, content: @Composable () -> Unit) {
    val on = inkOn(color)
    MaterialTheme(MaterialTheme.colorScheme.copy(primary = color, onPrimary = on, primaryContainer = color, onPrimaryContainer = on, secondary = color, onSecondary = on), content = content)
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled, CardShape) { Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }

// Beschriftungen in Textfarbe: Gelb auf Weiß wäre nicht lesbar
@Composable
fun Quiet(text: String, icon: String? = null, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)) {
        if (icon != null) { Ic(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text)
    }

@Composable
fun Framed(text: String, icon: String? = null, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier, enabled, CardShape, ButtonDefaults.outlinedButtonColors(contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        if (icon != null) { Ic(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text)
    }

/** Begrenzt nur, was neu dazukommt. Ein schon vorhandener längerer Text wird nie abgeschnitten. */
fun limit(old: String, new: String, max: Int): String = new.take(maxOf(max, old.length))

@Composable
fun Field(value: String, label: String, modifier: Modifier = Modifier, max: Int = 300, single: Boolean = true, error: String? = null, hint: String? = null, keyboard: KeyboardOptions = KeyboardOptions.Default,
          transform: VisualTransformation = VisualTransformation.None, trailing: (@Composable () -> Unit)? = null, onChange: (String) -> Unit) =
    OutlinedTextField(value, { onChange(limit(value, it, max)) }, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = single, minLines = if (single) 1 else 3, shape = CardShape,
        isError = error != null, supportingText = (error ?: hint)?.let { { Text(it) } }, keyboardOptions = keyboard, visualTransformation = transform, trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(focusedLabelColor = MaterialTheme.colorScheme.onSurface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))

@Composable
fun IcButton(icon: String, label: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    IconButton(onClick, enabled = enabled) { Ic(icon, label, Modifier.size(22.dp), tint, filled) }

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, badge: (@Composable () -> Unit)? = null, end: androidx.compose.ui.unit.Dp = 4.dp, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = end), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (onBack != null) IcButton("links", stringResource(R.string.back), MaterialTheme.colorScheme.onSurface, onClick = onBack)
        badge?.invoke()
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        actions()
    }

@Composable
fun Hint(text: String, icon: String) = Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    Ic(icon, null, Modifier.size(44.dp), soft)
    Text(text, color = soft, textAlign = TextAlign.Center)
}

/** Liste, die sich zum Abgleichen nach unten ziehen lässt. */
@Composable
fun Pull(model: AppModel, content: LazyListScope.() -> Unit) {
    val busy by model.repo.busy.collectAsStateWithLifecycle()
    // Der Kreis erscheint nur beim Ziehen; der Abgleich im Hintergrund zeigt sich in der Zeile oben
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(busy, pulled) { if (pulled && !busy) { delay(800); pulled = false } }
    PullToRefreshBox(pulled, { pulled = true; model.sync() }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(16.dp, 4.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, space: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp), Arrangement.spacedBy(space), content = content)

@Composable
fun Section(text: String, count: Int? = null, color: Color? = null, danger: Boolean = false) = Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    if (color != null) Dot(color)
    Text(text, Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    if (count != null) Text("$count", color = soft)
}

@Composable
fun Dot(color: Color, size: Dp = 12.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
fun Badge(s: Snapshot, t: Tool, size: Dp = 34.dp) = hex(s.colorOf(t)).let { c ->
    Box(Modifier.size(size).background(c, RoundedCornerShape(9.dp)), Alignment.Center) { Ic(t.icon, null, Modifier.size(size * 0.6f), inkOn(c)) }
}

@Composable
fun Chips(options: List<Triple<Int, String, Color?>>, selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, name, color) ->
            FilterChip(id == selected, { onSelect(id) }, { Text(name) }, leadingIcon = color?.let { { Dot(it) } }, shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, selectedLabelColor = MaterialTheme.colorScheme.onSurface))
        }
    }

@Composable
fun <T> Switcher(options: List<Pair<T, String>>, value: T, onSelect: (T) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { i, (v, name) ->
        SegmentedButton(v == value, { onSelect(v) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {},
            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, activeContentColor = MaterialTheme.colorScheme.onSurface)) { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onNo, { Quiet(yes, danger = danger, onClick = onYes) }, dismissButton = { Quiet(stringResource(R.string.cancel), onClick = onNo) }, title = { Text(title) }, text = { Text(text) },
)

@Composable
fun Check(done: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Checkbox(done, onChange, enabled = enabled)

// ---------------------------------------------------------------- Link-Icons aus dem gespeicherten Bestand
/** [ink]: 1 fast schwarz, -1 fast weiß. Solche Icons brauchen im gleich hellen Design eine Fläche dahinter. */
class Picture(val image: ImageBitmap, val ink: Int)

private val pictures = object : LruCache<String, Picture>(12 * 1024 * 1024) { override fun sizeOf(key: String, value: Picture) = value.image.width * value.image.height * 4 }

fun decodeIcon(bytes: ByteArray): Picture? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0) return null
    o.inJustDecodeBounds = false
    o.inSampleSize = 1
    while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 144) o.inSampleSize *= 2
    val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: return null
    var seen = 0; var dark = 0; var light = 0
    for (y in 0 until 24) for (x in 0 until 24) {
        val p = b.getPixel(x * b.width / 24, y * b.height / 24)
        if (p ushr 24 > 128) { val l = 0.3 * (p shr 16 and 255) + 0.59 * (p shr 8 and 255) + 0.11 * (p and 255); seen++; if (l < 70) dark++; if (l > 215) light++ }
    }
    Picture(b.asImageBitmap(), if (seen >= 500) 0 else if (dark > seen * 0.75) 1 else if (light > seen * 0.75) -1 else 0)
}.getOrNull()

@Composable
fun LinkMark(n: Note, model: AppModel, size: Dp) {
    val picture by produceState(pictures[n.icon], n.icon) {
        value = pictures[n.icon]
        if (value == null && n.icon.isNotEmpty()) value = withContext(Dispatchers.Default) { model.repo.icon(n.icon)?.let(::decodeIcon) }?.also { pictures.put(n.icon, it) }
    }
    val p = picture
    val dark = LocalDark.current
    val shape = RoundedCornerShape(size / 5)
    if (p != null) {
        val back = if (dark && p.ink == 1) Color(0xFFE9EDF1) else if (!dark && p.ink == -1) Color(0xFF343E49) else null
        Box(Modifier.size(size).then(if (back != null) Modifier.background(back, shape).padding(size / 12) else Modifier), Alignment.Center) { Image(p.image, null, Modifier.fillMaxSize()) }
    } else Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainerHighest, shape), Alignment.Center) {
        Text(titleOf(n).trim().take(1).uppercase(), fontWeight = FontWeight.Bold, style = if (size > 36.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium)
    }
}
