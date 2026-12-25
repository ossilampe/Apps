package de.ossilampe.bauteile.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.Load
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.data.Part
import de.ossilampe.bauteile.data.PartDb
import de.ossilampe.bauteile.data.Txt
import de.ossilampe.bauteile.data.pretty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val CardShape = RoundedCornerShape(14.dp)

@Composable
fun Txt.text(): String = get(LocalContext.current)

@Composable
fun amountText(p: Part): String = when {
    p.lots.isEmpty() -> stringResource(R.string.no_stock)
    p.amountUnknown -> stringResource(R.string.amount_unknown)
    else -> p.total.pretty() + " " + (p.unit ?: stringResource(R.string.pieces))
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, CardShape,
        ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand)) {
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Ic(R.drawable.ic_back, stringResource(R.string.back)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        actions()
    }

@Composable
fun Hint(text: String, @DrawableRes icon: Int, action: String? = null, onAction: () -> Unit = {}) =
    Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Ic(icon, null, Modifier.size(48.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) OutlinedButton(onAction) { Text(action) }
    }

@Composable
fun <T> Loaded(state: Load<T>?, onRetry: () -> Unit, content: @Composable (T) -> Unit) = when (state) {
    null, Load.Busy -> Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
    is Load.Failed -> Hint(state.message.text(), R.drawable.ic_warning, stringResource(R.string.retry), onRetry)
    is Load.Ok -> content(state.value)
}

@Composable
fun CardRow(onClick: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 64.dp).padding(12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content)

@Composable
fun PartRow(part: Part, model: AppModel, onClick: () -> Unit) = CardRow(onClick) {
    RemoteImage(model.thumb(part), model.db, Modifier.size(52.dp))
    Column(Modifier.weight(1f)) {
        Text(part.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        listOf(part.description, listOfNotNull(part.footprint?.name, part.places.ifEmpty { null }).joinToString(" · ")).filter { it.isNotBlank() }.forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Column(horizontalAlignment = Alignment.End) {
        Row(Modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            if (part.low) Ic(R.drawable.ic_warning, stringResource(R.string.low_stock), Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
            Text(when { part.lots.isEmpty() -> "–"; part.amountUnknown -> "?"; else -> part.total.pretty() }, style = MaterialTheme.typography.titleLarge)
        }
        if (part.low) Text(stringResource(R.string.of_minimum, part.minAmount.pretty()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val images = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/** Bild vom Server; ohne Bild erscheint ein Chip-Symbol. */
@Composable
fun RemoteImage(url: String?, db: PartDb?, modifier: Modifier = Modifier, maxPixels: Int = 256, fit: ContentScale = ContentScale.Fit) {
    val key = "${db?.base}|$url|$maxPixels"
    val image by produceState(images[key], key) {
        value = images[key]
        if (value == null && url != null && db != null) value = withContext(Dispatchers.IO) { db.image(url)?.let { decode(it, maxPixels) } }?.also { images.put(key, it) }
    }
    val bitmap = image
    // Bauteilfotos haben meist weißen Grund, daher auch im dunklen Design auf Weiß
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(if (bitmap != null) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh), Alignment.Center) {
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize().padding(2.dp), contentScale = fit)
        else Ic(R.drawable.ic_chip, null, Modifier.size(28.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun decode(bytes: ByteArray, max: Int): ImageBitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0) return null
    o.inJustDecodeBounds = false
    o.inSampleSize = 1
    while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) o.inSampleSize *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)?.asImageBitmap()
}
