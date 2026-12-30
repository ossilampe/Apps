package de.ossilampe.notizcopilot.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.data.*

@StringRes private fun areaName(area: String?): Int = when (area) {
    "obst" -> R.string.area_fruit; "brot" -> R.string.area_bread; "kuehl" -> R.string.area_dairy; "fleisch" -> R.string.area_meat
    "tk" -> R.string.area_frozen; "vorrat" -> R.string.area_pantry; "suess" -> R.string.area_sweets; "getraenke" -> R.string.area_drinks
    "drogerie" -> R.string.area_care; "haushalt" -> R.string.area_home; "tier" -> R.string.area_pets; else -> R.string.area_other
}

/** Einkaufsliste: oben die offenen Artikel als Kacheln, unter dem Strich ausgegraut, was schon im Wagen liegt. */
@Composable
fun ShopScreen(model: AppModel, data: Snapshot, n: Note) = Tinted(hex(data.colorOf(Tool.LISTS))) {
    val heading = stringResource(R.string.shopping_list)
    val name = titleOf(n)
    var finish by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Item?>(null) }
    val problem by model.repo.problem.collectAsStateWithLifecycle()
    // Nach dem Abschließen ist die Liste kürzer, dann gehört das eben Gekaufte zu den Vorschlägen
    LaunchedEffect(n.id, n.items.size) { model.loadKnown() }
    var asked by remember { mutableStateOf(emptySet<String>()) } // angetippt, der Server antwortet noch
    val hidden by model.repo.hidden.collectAsStateWithLifecycle()
    val again = remember(model.known, n.items, asked, hidden) { val there = n.items.mapTo(HashSet()) { fold(it.text) }; model.known.filter { it !in asked && fold(it) !in there && fold(it) !in hidden } }
    // Beim Tippen ins Feld öffnet sich „Schon einmal gekauft“ und bleibt offen, bis man fertig ist
    var adding by remember(n.id) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    var editing by remember(n.id) { mutableStateOf(false) }
    val close = { adding = false; editing = false; focus.clearFocus() }
    BackHandler(adding) { if (editing) editing = false else close() }
    if (finish) Ask(stringResource(R.string.finish_title), stringResource(R.string.finish_text), stringResource(R.string.finish), onNo = { finish = false }) { finish = false; close(); model.finishShopping(n.id) }
    edit?.let { ArticleDialog(model, n, it) { edit = null } }
    val cart = n.items.filter { it.done }
    val open = n.items.filter { !it.done }.sortedBy { i -> AREAS.indexOf(i.area).let { if (it < 0) AREAS.size else it } }
    Column(Modifier.fillMaxSize()) {
        Header(heading, model::back, { Badge(data, Tool.LISTS, 30.dp) }) { More(model, n) }
        BoxWithConstraints(Modifier.weight(1f)) {
            val columns = ((maxWidth - 24.dp) / 108.dp).toInt().coerceAtLeast(1)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (name != heading) item(key = "name") { Text(name, style = MaterialTheme.typography.titleMedium) }
                if (problem != null) item(key = "ohne") { Text(stringResource(R.string.tick_offline), color = soft, style = MaterialTheme.typography.bodySmall) }
                item(key = "neu") { AddField(model, n, { adding = true }, close) }
                if (open.isEmpty()) item(key = "leer") {
                    Text(stringResource(if (n.items.isEmpty()) R.string.shop_empty else R.string.all_in_cart), Modifier.padding(vertical = 12.dp), color = if (n.items.isEmpty()) soft else MaterialTheme.colorScheme.onSurface)
                }
                items(open.chunked(columns)) { TileRow(model, n, it, columns, false, editing) { i -> edit = i } }
                if (adding) {
                    item(key = "wieder") {
                        Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(4.dp)) {
                            HorizontalDivider(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outline)
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(if (again.isEmpty()) "" else stringResource(R.string.bought_before), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                if (!editing) Quiet(stringResource(R.string.ready), onClick = close)
                            }
                        }
                    }
                    items(again.chunked(columns)) { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                            row.forEach { k -> key(k) { AgainTile(k, Modifier.weight(1f).fillMaxHeight(), if (editing) ({ model.hideArticle(k) }) else null) {
                                asked = asked + k
                                model.addArticles(n.id, k) { error -> asked = asked - k; if (error != null) model.say(error) }
                            } } }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (editing || again.isNotEmpty() || n.items.isNotEmpty()) item(key = "bearbeiten") {
                        Box(Modifier.fillMaxWidth(), Alignment.Center) { Framed(stringResource(if (editing) R.string.ready else R.string.edit)) { focus.clearFocus(); editing = !editing } }
                    }
                }
                if (cart.isNotEmpty()) {
                    item(key = "strich") {
                        Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Ic("korb", null, Modifier.size(20.dp)); Text(stringResource(R.string.in_cart), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    items(cart.chunked(columns)) { TileRow(model, n, it, columns, true, editing) { i -> edit = i } }
                    item(key = "fertig") { BigButton(stringResource(R.string.finish_shopping), Modifier.padding(top = 10.dp)) { finish = true } }
                }
            }
        }
    }
}

@Composable
private fun TileRow(model: AppModel, n: Note, row: List<Item>, columns: Int, cart: Boolean, editing: Boolean, onEdit: (Item) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        row.forEach { i -> key(i.id) { ArticleTile(i, cart, Modifier.weight(1f).fillMaxHeight(), { if (editing) onEdit(i) else model.toggle(n, i) }, { onEdit(i) }, if (editing) ({ model.removeArticle(n.id, i.id) { e -> if (e != null) model.say(e) } }) else null) } }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }

/** Eine Kachel, im Bearbeiten-Modus mit einem kleinen Löschen-Symbol in der Ecke. */
@Composable
private fun Deletable(name: String, onDelete: (() -> Unit)?, modifier: Modifier, tile: @Composable (Modifier) -> Unit) = Box(modifier, propagateMinConstraints = true) {
    tile(Modifier)
    if (onDelete != null) Box(Modifier.wrapContentSize(Alignment.TopEnd).size(38.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDelete), Alignment.Center) {
        Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.surface, CircleShape), Alignment.Center) { Ic("trash", stringResource(R.string.remove_named, name), Modifier.size(15.dp), MaterialTheme.colorScheme.error) }
    }
}

/** Antippen wechselt zwischen Liste und Einkaufswagen, langes Drücken öffnet Name, Menge und Abteilung. */
@Composable
private fun ArticleTile(i: Item, cart: Boolean, modifier: Modifier, onTap: () -> Unit, onEdit: () -> Unit, onDelete: (() -> Unit)?) = Deletable(i.text, onDelete, modifier) { inner ->
    val ink = if (cart) soft else MaterialTheme.colorScheme.onPrimary
    Column(inner.heightIn(min = 64.dp).clip(CardShape).background(if (cart) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary)
        .semantics { toggleableState = ToggleableState(cart) }.combinedClickable(role = Role.Checkbox, onLongClickLabel = stringResource(R.string.edit_article), onLongClick = onEdit, onClick = onTap).padding(10.dp, 8.dp)) {
        Text(i.text, Modifier.padding(end = if (onDelete != null) 24.dp else 0.dp), ink, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (!i.qty.isNullOrBlank()) Text(i.qty, color = ink, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.weight(1f))
        Text(stringResource(areaName(i.area)), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
    }
}

/** Schon einmal gekauft, gerade nicht auf der Liste: Antippen setzt den Artikel wieder darauf. */
@Composable
private fun AgainTile(name: String, modifier: Modifier, onDelete: (() -> Unit)?, onTap: () -> Unit) = Deletable(name, onDelete, modifier) { inner ->
    Box(inner.heightIn(min = 48.dp).clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
        .clickable(onDelete == null, stringResource(R.string.add_article), Role.Button, onClick = onTap).padding(8.dp, 6.dp).padding(end = if (onDelete != null) 24.dp else 0.dp), Alignment.Center) {
        Text(name, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Feld zum Hinzufügen. Beim Tippen erscheinen Artikel, die schon einmal gekauft wurden. */
@Composable
private fun AddField(model: AppModel, n: Note, onOpen: () -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun add(v: String) {
        if (v.isBlank()) return
        text = ""
        // Hat es nicht geklappt, steht der Text wieder da
        model.addArticles(n.id, v.trim()) { error -> if (error != null) { if (text.isEmpty()) text = v; model.say(error) } }
    }
    val hidden by model.repo.hidden.collectAsStateWithLifecycle()
    val word = text.takeLastWhile { !it.isWhitespace() && it != ',' }
    val hits = remember(word, model.known, n.items, hidden) {
        if (word.length < 2) emptyList() else {
            val there = n.items.filter { !it.done }.mapTo(HashSet()) { fold(it.text) }
            model.known.filter { k -> fold(k) !in there && fold(k) !in hidden && fold(k).split(' ').any { it.startsWith(fold(word)) } }.take(6)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(text, { text = limit(text, it, 2000) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onOpen() }, placeholder = { Text(stringResource(R.string.add_example), color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = CardShape,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (text.isBlank()) onClose() else add(text) }),
            trailingIcon = { IcButton("plus", stringResource(R.string.add_article), MaterialTheme.colorScheme.onSurface, enabled = text.isNotBlank()) { add(text) } },
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
        if (hits.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            hits.forEach { k -> SuggestionChip({ add(text.dropLast(word.length) + k) }, { Text(k) }, shape = CircleShape) }
        }
    }
}

/** Alles, was selten gebraucht wird, damit die Seite sonst nur die Kacheln zeigt. */
@Composable
private fun More(model: AppModel, n: Note) = Box {
    var open by remember { mutableStateOf(false) }
    IcButton("mehr", stringResource(R.string.menu), MaterialTheme.colorScheme.onSurface, enabled = !model.working) { open = true }
    DropdownMenu(open, { open = false }) {
        DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { open = false; model.edit(n.id) }, leadingIcon = { Ic("stift", null) })
        DropdownMenuItem({ Text(stringResource(if (n.pinned) R.string.unpin else R.string.pin)) }, { open = false; model.pin(n) }, leadingIcon = { Ic("pin", null, filled = n.pinned) })
        DropdownMenuItem({ Text(stringResource(R.string.to_archive)) }, { open = false; model.archive(n.id) }, leadingIcon = { Ic("archive", null) })
    }
}

@Composable
private fun ArticleDialog(model: AppModel, n: Note, i: Item, onClose: () -> Unit) {
    var name by remember { mutableStateOf(i.text) }
    var qty by remember { mutableStateOf(i.qty.orEmpty()) }
    var area by remember { mutableStateOf(i.area.takeIf { it in AREAS } ?: "sonst") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val end = { e: Int? -> busy = false; error = e; if (e == null) onClose() }
    AlertDialog(onClose, title = { Text(stringResource(R.string.edit_article)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(name, stringResource(R.string.article_name), max = 2000, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) { name = it }
                Field(qty, stringResource(R.string.quantity), max = 40) { qty = it }
                Choose(stringResource(R.string.department), AREAS.map { it to stringResource(areaName(it)) }, area) { area = it }
                Text(stringResource(R.string.department_hint), color = soft, style = MaterialTheme.typography.bodySmall)
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                Quiet(stringResource(R.string.remove), "trash", danger = true, enabled = !busy) { busy = true; model.removeArticle(n.id, i.id, end) }
            }
        },
        confirmButton = { Quiet(stringResource(R.string.save), enabled = !busy && name.isNotBlank()) { busy = true; model.changeArticle(n.id, i.id, name, qty, area, end) } },
        dismissButton = { Quiet(stringResource(R.string.cancel), onClick = onClose) })
}

/** Beim Anlegen entscheiden: Einkaufsliste oder normale Liste. */
@Composable
fun ChooseList(model: AppModel, onClose: () -> Unit) {
    val title = stringResource(R.string.shopping_list)
    AlertDialog(onClose, title = { Text(stringResource(R.string.which_list)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Panel(onClick = { onClose(); model.newShop(title) }, space = 2.dp) { Text(title, fontWeight = FontWeight.SemiBold); Text(stringResource(R.string.shopping_list_about), color = soft, style = MaterialTheme.typography.bodySmall) }
                Panel(onClick = { onClose(); model.create(Tool.LISTS) }, space = 2.dp) { Text(stringResource(R.string.normal_list), fontWeight = FontWeight.SemiBold); Text(stringResource(R.string.normal_list_about), color = soft, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { Quiet(stringResource(R.string.cancel), onClick = onClose) })
}
