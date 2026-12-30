package de.ossilampe.notizcopilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.AppModel.Companion.newItem
import de.ossilampe.notizcopilot.AppModel.Companion.stamp
import de.ossilampe.notizcopilot.Draft
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Webadresse mit Vorsatz: im Heimnetz (IP, .local, Name ohne Punkt) http, sonst https. */
fun fullUrl(text: String): String = text.trim().let { if (it.isEmpty() || "://" in it) it else (serverUrl(it)?.scheme ?: "https") + "://" + it }

private fun canSave(n: Note) = when (n.kind) {
    "link" -> n.url.isNotBlank()
    "termin" -> n.title.isNotBlank() && n.calendar != null
    else -> n.title.isNotBlank() || n.body.isNotBlank() || n.items.any { it.text.isNotBlank() } || n.isShop
}

@Composable
fun EditScreen(model: AppModel, data: Snapshot) {
    val d = model.draft ?: return
    val n = d.note
    var leaving by remember { mutableStateOf(false) }
    val leave = { if (d.dirty) leaving = true else model.close() }
    val save = { if (n.kind == "link") model.edit { it.copy(url = fullUrl(it.url)) }; model.save() }
    BackHandler(onBack = leave)
    if (leaving) AlertDialog({ leaving = false }, title = { Text(stringResource(R.string.leave_title)) }, text = { Text(stringResource(R.string.leave_text)) },
        confirmButton = { if (canSave(n)) Quiet(stringResource(R.string.save)) { leaving = false; save() } },
        dismissButton = { Quiet(stringResource(R.string.discard), danger = true) { leaving = false; model.close() }; Quiet(stringResource(R.string.go_on)) { leaving = false } })
    model.conflict?.let { Conflict(model, it) }
    Tinted(hex(data.colorOf(d.tool))) {
        Column(Modifier.fillMaxSize()) {
            Header(stringResource(if (n.id == 0) d.tool.add() else R.string.edit), leave, { Badge(data, d.tool, 30.dp) }, end = 16.dp) {
                if (n.kind != "termin") IcButton("pin", stringResource(if (n.pinned) R.string.unpin else R.string.pin), if (n.pinned) MaterialTheme.colorScheme.primary else soft, n.pinned) { model.edit { it.copy(pinned = !it.pinned) } }
                Button(save, enabled = !model.working && canSave(n) && (d.dirty || n.id == 0), shape = CardShape) { Text(stringResource(if (model.working) R.string.saving else R.string.save)) }
            }
            when (n.kind) {
                "link" -> LinkForm(model, data, n)
                "termin" -> EventForm(model, data, d)
                "notiz" -> TextForm(model, data, n)
                else -> if (n.isShop) Form { Title(model, n); CategoryChoice(model, data, n) } else ListForm(model, data, n)
            }
        }
    }
}

@Composable
private fun Conflict(model: AppModel, code: String) = AlertDialog({ model.conflict = null },
    title = { Text(stringResource(R.string.conflict_title)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(when (code) { "im_archiv" -> R.string.err_archived; "notiz_fehlt" -> R.string.err_note; else -> R.string.conflict_text }))
            if (code == Failure.STALE) {
                Framed(stringResource(R.string.keep_mine), modifier = Modifier.fillMaxWidth(), onClick = model::keepMine)
                Framed(stringResource(R.string.load_other), modifier = Modifier.fillMaxWidth(), onClick = model::loadOther)
            }
            Framed(stringResource(R.string.save_copy), modifier = Modifier.fillMaxWidth(), onClick = model::saveAsCopy)
        }
    },
    confirmButton = { Quiet(stringResource(R.string.go_on)) { model.conflict = null } })

@Composable
fun <T> Choose(label: String, options: List<Pair<T, String>>, value: T, enabled: Boolean = true, onChange: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Field(options.find { it.first == value }?.second.orEmpty(), label, trailing = { Ic("rechts", null, Modifier.size(18.dp), soft) }) { }
        if (enabled) Box(Modifier.matchParentSize().clickable(onClickLabel = label) { open = true })
        DropdownMenu(open, { open = false }) { options.forEach { (v, name) -> DropdownMenuItem({ Text(name) }, { open = false; onChange(v) }) } }
    }
}

@Composable
private fun CategoryChoice(model: AppModel, data: Snapshot, n: Note) {
    val cats = data.categoriesOf(data.toolOf(n))
    if (cats.isNotEmpty()) Choose(stringResource(R.string.category), listOf<Pair<Int?, String>>(null to stringResource(R.string.no_category)) + cats.map { it.id to it.name }, n.category) { c -> model.edit { it.copy(category = c) } }
}

@Composable
private fun Title(model: AppModel, n: Note) = Field(n.title, stringResource(R.string.title), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) { t -> model.edit { it.copy(title = t) } }

@Composable
private fun Form(content: @Composable ColumnScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp)) { item { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) } }

// ---------------------------------------------------------------- Notiz
@Composable
private fun TextForm(model: AppModel, data: Snapshot, n: Note) {
    var preview by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp, 4.dp, 16.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
        Title(model, n)
        CategoryChoice(model, data, n)
        Switcher(listOf(false to stringResource(R.string.write), true to stringResource(R.string.preview)), preview) { preview = it }
        if (preview) LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { markdown(n.body).forEach { b -> item { BlockView(b) } } }
        else OutlinedTextField(n.body, { t -> model.edit { it.copy(body = limit(it.body, t, 200_000)) } }, Modifier.weight(1f).fillMaxWidth(), placeholder = { Text(stringResource(R.string.text_hint)) }, shape = CardShape,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
    }
}

// ---------------------------------------------------------------- Listen und ToDo
@Composable
private fun ListForm(model: AppModel, data: Snapshot, n: Note) {
    val todo = n.kind == "todo"
    var focus by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<String?>(null) }
    fun item(id: String, f: (Item) -> Item) = model.edit { x -> x.copy(items = x.items.map { if (it.id == id) f(it) else it }) }
    fun add(after: Int) { val i = newItem(); model.edit { x -> x.copy(items = x.items.toMutableList().apply { add((after + 1).coerceAtMost(size), i) }) }; focus = i.id }
    pick?.let { id -> PickDay(n.items.find { it.id == id }?.due, { pick = null }) { v -> item(id) { it.copy(due = v) } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "kopf") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Title(model, n)
                CategoryChoice(model, data, n)
                if (todo) DayField(stringResource(R.string.due_on), n.due) { v -> model.edit { it.copy(due = v) } }
            }
        }
        itemsIndexed(n.items, { _, i -> i.id }) { index, i ->
            val here = remember { FocusRequester() }
            LaunchedEffect(focus) { if (focus == i.id) { runCatching { here.requestFocus() }; focus = null } }
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Check(i.done) { v -> item(i.id) { it.copy(done = v) } }
                    BasicTextField(i.text, { t ->
                        // Mehrere eingefügte Zeilen werden mehrere Punkte
                        val lines = t.split('\n').map { limit(i.text, it, 2000) }
                        if (lines.size == 1) item(i.id) { it.copy(text = lines[0]) }
                        // Eingabetaste einer angeschlossenen Tastatur: weiter mit einem neuen Punkt
                        else if (lines.drop(1).all { it.isBlank() }) { item(i.id) { it.copy(text = lines[0]) }; add(index) }
                        else model.edit { x -> x.copy(items = x.items.flatMap { o -> if (o.id != i.id) listOf(o) else listOf(o.copy(text = lines[0])) + lines.drop(1).filter { it.isNotBlank() }.map { newItem(it.trim()) } }) }
                    }, Modifier.weight(1f).focusRequester(here).padding(vertical = 10.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (i.done) soft else MaterialTheme.colorScheme.onSurface, textDecoration = if (i.done) TextDecoration.LineThrough else null),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { add(index) }),
                        decorationBox = { inner -> Box { if (i.text.isEmpty()) Text(stringResource(if (todo) R.string.what_to_do else R.string.new_item), color = soft); inner() } })
                    if (todo) IcButton("due", stringResource(R.string.due_on)) { pick = i.id }
                    if (todo) IcButton("stern", stringResource(R.string.important), if (i.star) androidx.compose.ui.graphics.Color(0xFFD99A00) else soft, i.star) { item(i.id) { it.copy(star = !it.star) } }
                    IcButton("close", stringResource(R.string.remove_item)) { model.edit { x -> x.copy(items = x.items.filter { it.id != i.id }) } }
                }
                i.due?.let { due -> Row(Modifier.padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) { Due(due, !i.done); Quiet(stringResource(R.string.remove)) { item(i.id) { it.copy(due = null) } } } }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        item(key = "neu") {
            Row {
                Quiet(stringResource(R.string.add_item), "plus", enabled = n.items.size < 1000) { add(n.items.size) }
                if (!todo && n.items.any { it.done }) Quiet(stringResource(R.string.uncheck_all)) { model.edit { x -> x.copy(items = x.items.map { it.copy(done = false) }) } }
            }
        }
    }
}

// ---------------------------------------------------------------- Link
@Composable
private fun LinkForm(model: AppModel, data: Snapshot, n: Note) = Form {
    Field(n.url, stringResource(R.string.url), max = 2000, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)) { t -> model.edit { it.copy(url = t) } }
    Title(model, n)
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<String>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    val word = q.trim().ifEmpty { if (n.icon.isEmpty()) n.title.trim() else "" }
    LaunchedEffect(word) {
        problem = null
        if (word.length < 2) { hits = emptyList(); return@LaunchedEffect }
        delay(500)
        try { hits = model.repo.findIcons(word) } catch (e: Failure) { hits = emptyList(); problem = e.code }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LinkMark(n, model, 46.dp)
        Field(q, stringResource(R.string.find_icon), Modifier.weight(1f), 100) { q = it }
        if (n.icon.isNotEmpty()) IcButton("close", stringResource(R.string.remove)) { model.edit { it.copy(icon = "", iconName = "") } }
    }
    problem?.let { Text(stringResource(errorText(it)), color = soft, style = MaterialTheme.typography.bodySmall) }
    if (hits.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        hits.take(16).forEach { name -> key(name) {
            val pic by produceState<Picture?>(null, name) { value = try { decodeIcon(model.repo.previewIcon(name)) } catch (_: Failure) { null } }
            Box(Modifier.size(56.dp).clip(CardShape).background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (n.iconName == "$name.png") Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CardShape) else Modifier).clickable(onClickLabel = name) {
                    model.viewModelScope.launch { try { val (hash, file) = model.repo.chooseIcon(name); model.edit { it.copy(icon = hash, iconName = file) } } catch (e: Failure) { problem = e.code } }
                }.padding(8.dp), Alignment.Center) { pic?.let { Image(it.image, name, Modifier.fillMaxSize()) } ?: Text(name.take(8), style = MaterialTheme.typography.labelSmall) }
        } }
    }
    CategoryChoice(model, data, n)
    Field(n.body, stringResource(R.string.description), max = 200_000, single = false) { t -> model.edit { it.copy(body = t) } }
}

// ---------------------------------------------------------------- Termin
private fun parse(s: String): LocalDateTime = if (s.length > 10) LocalDateTime.parse(s) else LocalDate.parse(s).atStartOfDay()

@Composable
private fun EventForm(model: AppModel, data: Snapshot, d: Draft) = Form {
    val n = d.note
    val start = n.starts ?: return@Form
    val end = n.ends ?: start
    Title(model, n)
    val calendars = data.calendars.filter { it.tool == d.tool.id && (!it.readonly || it.id == n.calendar) }
    Choose(stringResource(if (d.tool == Tool.DATES) R.string.date_list else R.string.calendar), calendars.map { it.id as Int? to it.name }, n.calendar, !n.series && !n.single) { c -> model.edit { it.copy(calendar = c) } }
    if (n.series) Text(stringResource(R.string.google_series), color = soft, style = MaterialTheme.typography.bodySmall)
    else {
        Row(Modifier.fillMaxWidth().clickable { model.edit { allDay(it, !it.allDay) } }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.all_day), Modifier.weight(1f)); Switch(n.allDay, { v -> model.edit { allDay(it, v) } })
        }
        // Verschiebt sich der Beginn, wandert das Ende mit
        Moment(stringResource(R.string.begins), start) { v -> model.edit { it.copy(starts = v, ends = write(parse(v).plusMinutes(ChronoUnit.MINUTES.between(parse(start), parse(end))), it.allDay)) } }
        Moment(stringResource(R.string.ends), end, if (parse(end) < parse(start)) stringResource(R.string.end_before) else null) { v -> model.edit { it.copy(ends = v) } }
        if (!n.single) {
            Choose(stringResource(R.string.repeat), listOf("" to stringResource(R.string.once), "tag" to stringResource(R.string.every_day), "woche" to stringResource(R.string.every_week), "monat" to stringResource(R.string.every_month), "jahr" to stringResource(R.string.every_year)), n.freq) { f ->
                model.edit { it.copy(freq = f, every = if (f.isEmpty()) 1 else it.every, until = if (f.isEmpty()) null else it.until) }
            }
            if (n.freq.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Text(stringResource(R.string.interval, repeatText(n).orEmpty()), Modifier.weight(1f))
                    TextButton({ model.edit { it.copy(every = (it.every - 1).coerceAtLeast(1)) } }) { Text("−", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) }
                    TextButton({ model.edit { it.copy(every = (it.every + 1).coerceAtMost(99)) } }) { Text("+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) }
                }
                DayField(stringResource(R.string.repeat_until), n.until) { v -> model.edit { it.copy(until = v) } }
                if (n.id != 0) Text(stringResource(R.string.all_repeats), color = soft, style = MaterialTheme.typography.bodySmall)
            }
        } else Text(stringResource(R.string.google_single), color = soft, style = MaterialTheme.typography.bodySmall)
    }
    Field(n.place, stringResource(R.string.place)) { t -> model.edit { it.copy(place = t) } }
    Field(n.body, stringResource(R.string.description), max = 200_000, single = false) { t -> model.edit { it.copy(body = t) } }
}

private fun write(t: LocalDateTime, allDay: Boolean) = if (allDay) t.toLocalDate().toString() else stamp(t)

private fun allDay(n: Note, on: Boolean): Note {
    if (n.allDay == on || n.starts == null) return n
    val a = parse(n.starts); val b = parse(n.ends ?: n.starts)
    return if (on) n.copy(allDay = true, starts = write(a, true), ends = write(b, true))
    else a.with(LocalTime.of(9, 0)).let { n.copy(allDay = false, starts = stamp(it), ends = stamp(if (b.toLocalDate() > a.toLocalDate()) b.with(LocalTime.of(10, 0)) else it.plusHours(1))) }
}

@Composable
private fun Moment(label: String, value: String, error: String? = null, onChange: (String) -> Unit) {
    var days by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(false) }
    val timed = value.length > 10
    if (days) PickDay(value.take(10), { days = false }) { onChange(it + value.drop(10)) }
    if (clock) {
        val t = LocalTime.parse(value.drop(11))
        val state = rememberTimePickerState(t.hour, t.minute, android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current))
        AlertDialog({ clock = false }, { Quiet(stringResource(R.string.ok)) { clock = false; onChange(value.take(11) + "%02d:%02d".format(java.util.Locale.ROOT, state.hour, state.minute)) } },
            dismissButton = { Quiet(stringResource(R.string.cancel)) { clock = false } }, text = { TimePicker(state) })
    }
    Column {
        Text(label, color = soft, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Framed(pattern("EEEddMMyyyy").format(LocalDate.parse(value.take(10))), "due", Modifier.weight(1f)) { days = true }
            if (timed) Framed(time(value), "uhr") { clock = true }
        }
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DayField(label: String, value: String?, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) PickDay(value, { open = false }) { onChange(it) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Framed(value?.let { day(it) } ?: stringResource(R.string.none), "due") { open = true }
        if (value != null) IcButton("close", stringResource(R.string.remove)) { onChange(null) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDay(value: String?, onClose: () -> Unit, onPick: (String) -> Unit) {
    val state = rememberDatePickerState((value?.let(LocalDate::parse) ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(onClose, { Quiet(stringResource(R.string.ok)) { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }; onClose() } },
        dismissButton = { Quiet(stringResource(R.string.cancel), onClick = onClose) }) { DatePicker(state) }
}
