package de.ossilampe.notizcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.AppModel.Companion.nowText
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.Screen
import de.ossilampe.notizcopilot.data.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

private val NO_CALENDAR = Color(0xFF9AA5B1)
private fun AppModel.show(e: Event) = open(Screen.Detail(e.note.id, e.at, e.till))
private fun Snapshot.colorOf(n: Note) = calendar(n.calendar)?.let { hex(it.color) } ?: NO_CALENDAR

// ---------------------------------------------------------------- Übersicht
@Composable
fun HomeScreen(model: AppModel, data: Snapshot) = Column(Modifier.fillMaxSize()) {
    Header(stringResource(R.string.overview))
    Pull(model) {
        item { Text(pattern("EEEEdMMMMyyyy").format(LocalDate.now()), color = soft) }
        if (data.tools.isEmpty()) item { Hint(stringResource(R.string.no_modules), "info") }
        items(data.tools, { it.id }) { t -> Tinted(hex(data.colorOf(t))) { ToolTile(model, data, t) } }
    }
}

@Composable
private fun ToolTile(model: AppModel, data: Snapshot, t: Tool) = Panel(onClick = { model.open(Screen.Tools(t)) }, space = 2.dp) {
    val context = LocalContext.current
    val now = nowText()
    val events = if (t.isEvents) data.upcoming(t, now).take(4) else emptyList()
    val notes = if (t.isEvents || t == Tool.TODO) emptyList() else data.notesOf(t)
    val tasks = if (t == Tool.TODO) data.tasks else emptyList()
    val late = tasks.count { it.due != null && it.due!! < now.take(10) }
    val count = when { t.isEvents -> data.notes.count { it.archived == null && it.kind == "termin" && data.belongs(it, t) }; t == Tool.TODO -> tasks.size; else -> notes.size }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Badge(data, t)
        Text(stringResource(t.label()), style = MaterialTheme.typography.titleMedium)
        if (count > 0) Text("$count", color = soft)
        Spacer(Modifier.weight(1f))
        if (late > 0) Text(stringResource(R.string.overdue_count, late), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
        var choose by remember { mutableStateOf(false) }
        if (choose) ChooseList(model, { choose = false })
        IcButton("plus", stringResource(t.add())) { if (t == Tool.LISTS && data.knowsShop) choose = true else model.create(t) }
    }
    when {
        t.isEvents -> events.forEach { e -> Line({ model.show(e) }) { Dot(data.colorOf(e.note), 10.dp); Name(titleOf(e.note)); Side(whenText(e)) } }
        t == Tool.TODO -> tasks.take(4).forEach { TaskLine(model, it, false) }
        else -> notes.take(4).forEach { n -> Line({ if (t == Tool.LINKS) context.openWeb(n.url) else model.open(Screen.Detail(n.id)) }) {
            if (t == Tool.LINKS) LinkMark(n, model, 24.dp)
            Name(titleOf(n))
            Side(when (t) { Tool.LINKS -> host(n.url); Tool.LISTS -> stringResource(R.string.x_of_y, n.done, n.items.size); else -> date(n.updated) })
        } }
    }
    if (events.isEmpty() && notes.isEmpty() && tasks.isEmpty()) Text(stringResource(t.empty()), Modifier.padding(vertical = 6.dp), color = soft)
}

@Composable
private fun Line(onClick: () -> Unit, divider: Boolean = true, content: @Composable RowScope.() -> Unit) = Column {
    if (divider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, content)
}
@Composable private fun RowScope.Name(text: String) = Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
@Composable private fun Side(text: String) = Text(text, Modifier.widthIn(max = 170.dp), color = soft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun Due(iso: String, showLate: Boolean = true) = dueText(iso).let { (text, late) ->
    val c = if (late && showLate) MaterialTheme.colorScheme.error else soft
    Row(Modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Ic("due", null, Modifier.size(15.dp), c); Text(text, color = c, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun TaskLine(model: AppModel, t: Task, full: Boolean, divider: Boolean = true) = Line({ model.open(Screen.Detail(t.list.id)) }, divider) {
    Check(t.item.done, !model.working) { model.check(t.list, t.item, it) }
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Text(t.item.text, maxLines = if (full) 6 else 1, overflow = TextOverflow.Ellipsis)
        if (full) Text(titleOf(t.list), color = soft, style = MaterialTheme.typography.bodySmall)
    }
    if (t.item.star) Ic("stern", stringResource(R.string.important), Modifier.size(16.dp), Color(0xFFD99A00), true)
    t.due?.let { Due(it) }
}

// ---------------------------------------------------------------- Seite eines Tools
@Composable
fun ToolScreen(model: AppModel, data: Snapshot, t: Tool) = Tinted(hex(data.colorOf(t))) {
    var category by rememberSaveable { mutableIntStateOf(0) } // 0 = alle, -1 = ohne Kategorie, bei Terminen der Kalender
    var view by rememberSaveable { mutableStateOf(model.settings.view(t) ?: when (t) { Tool.TODO -> if (data.viewOf(t) in listOf("kacheln", "zeilen")) "listen" else "faellig"; Tool.DATES -> data.span; Tool.CALENDAR -> if (data.viewOf(t) == "agenda") "liste" else "monat"; Tool.LISTS, Tool.NOTES -> if (data.viewOf(t) == "zeilen") "zeilen" else "kacheln"; else -> "" }) }
    fun choose(v: String) { view = v; model.settings.changeView(t, v) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var past by rememberSaveable { mutableStateOf(false) }
    var part by rememberSaveable { mutableStateOf(model.settings.shopPart ?: data.shopFirst) }
    val shop = t == Tool.LISTS && data.knowsShop && part
    val shopTitle = stringResource(R.string.shopping_list)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(stringResource(t.label()), model::back, { Badge(data, t) })
            Pull(model) {
                when (t) {
                    Tool.TODO -> item { Switcher(listOf("faellig" to stringResource(R.string.by_due), "listen" to stringResource(R.string.lists)), view, ::choose) }
                    Tool.DATES -> item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Beim Wechsel des Zeitraums geht es immer bei heute los
                        Switcher(listOf("tag" to stringResource(R.string.daily), "woche" to stringResource(R.string.weekly), "alle" to stringResource(R.string.all_dates)), view) { choose(it); day = LocalDate.now().toString() }
                        if (view == "alle") Switcher(listOf(false to stringResource(R.string.coming), true to stringResource(R.string.past)), past) { past = it }
                    } }
                    Tool.CALENDAR -> item { Switcher(listOf("monat" to stringResource(R.string.month), "liste" to stringResource(R.string.list)), view, ::choose) }
                    Tool.LISTS, Tool.NOTES -> item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (t == Tool.LISTS && data.knowsShop) Switcher(listOf(true to stringResource(R.string.shopping_lists), false to stringResource(R.string.lists)), part) { part = it; model.settings.shopPart = it }
                        if (!shop) Switcher(listOf("kacheln" to stringResource(R.string.tiles), "zeilen" to stringResource(R.string.list)), view, ::choose)
                    } }
                    else -> {}
                }
                if (t.isEvents) {
                    val mine = data.events.filter { data.belongs(it.note, t) }.mapTo(HashSet()) { it.note.calendar }.let { used ->
                        data.calendars.filter { it.tool == t.id || (if (t == Tool.CALENDAR) data.listsInCalendar else it.id in used) }
                    }
                    if (mine.size > 1) item { Chips(listOf(Triple(0, stringResource(R.string.all), null)) + mine.map { Triple(it.id, it.name, hex(it.color)) }, category) { category = it } }
                    mine.filter { it.syncError.isNotEmpty() }.forEach { c -> item(key = "fehler${c.id}") {
                        Text("${c.name}: ${stringResource(errorText(c.syncError))}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } }
                    val ids = mine.map { it.id }.filter { category == 0 || it == category }
                    val events = data.events.filter { it.note.calendar in ids && (t == Tool.CALENDAR || data.belongs(it.note, t)) }
                    if (t == Tool.DATES && view != "alle") range(model, data, events, LocalDate.parse(day), view == "woche") { day = it.toString() }
                    else if (t == Tool.DATES) dates(model, data, events, past)
                    else if (view == "monat") month(model, data, events, LocalDate.parse(day)) { day = it.toString() }
                    else agenda(model, data, events.filter { it.lastDay >= LocalDate.now().toString() }.take(200))
                } else notes(model, data, t, category, view, shop) { category = it }
            }
        }
        FloatingActionButton({ if (shop) model.newShop(shopTitle, category.takeIf { it > 0 }) else model.create(t, category.takeIf { it > 0 && !t.isEvents }, when {
            t == Tool.CALENDAR && view == "monat" || t == Tool.DATES && view == "tag" -> LocalDate.parse(day)
            t == Tool.DATES && view == "woche" -> monday(LocalDate.parse(day)).let { m -> if (LocalDate.now() in m..m.plusDays(6)) null else m }
            else -> null
        }?.takeIf { it != LocalDate.now() }) },
            Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Ic("plus", stringResource(if (shop) R.string.new_shopping_list else t.add())) }
    }
}

private fun LazyListScope.notes(model: AppModel, data: Snapshot, t: Tool, category: Int, view: String, shop: Boolean, onCategory: (Int) -> Unit) {
    val all = data.notesOf(t).filter { it.isShop == shop }
    val cats = data.categoriesOf(t)
    if (cats.isNotEmpty()) item {
        val none = all.any { it.category == null }
        Chips(listOf(Triple(0, stringResource(R.string.all), null)) + cats.map { Triple(it.id, it.name, hex(it.color)) } + (if (none) listOf(Triple(-1, stringResource(R.string.no_category), null)) else emptyList()), category, onCategory)
    }
    val shown = all.filter { category == 0 || it.category == category || (category == -1 && it.category == null) }
    if (t == Tool.TODO && view == "faellig") { val ids = shown.map { it.id }; tasks(model, data.tasks.filter { it.list.id in ids }); return }
    if (shown.isEmpty()) { item { if (shop) Hint(stringResource(R.string.empty_shopping), "korb") else Hint(stringResource(t.empty()), t.icon) }; return }
    (cats + null).forEach { c ->
        val list = shown.filter { it.category == c?.id }
        if (list.isEmpty()) return@forEach
        if (cats.isNotEmpty()) item(key = "k${c?.id}") { Section(c?.name ?: stringResource(R.string.no_category), list.size, c?.let { hex(it.color) } ?: NO_CALENDAR) }
        val tiles = view == "kacheln" || (t == Tool.LINKS && data.viewOf(t) !in listOf("zeilen", "karten"))
        if (shop) item(key = "e${c?.id}") { Panel(space = 0.dp) { list.forEachIndexed { i, n -> Line({ model.open(Screen.Detail(n.id)) }, i > 0) {
            Ic("korb", null, Modifier.size(20.dp), soft); Name(titleOf(n))
            if (n.pinned) Ic("pin", stringResource(R.string.pinned), Modifier.size(14.dp), MaterialTheme.colorScheme.primary, true)
            Side(stringResource(R.string.x_of_y, n.done, n.items.size))
        } } } }
        else if (tiles) items(list.chunked(3), { "r${it[0].id}" }) { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { if (t == Tool.LINKS) LinkTile(model, it, Modifier.weight(1f).fillMaxHeight()) else NameTile(model, it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        else if (t == Tool.LINKS && data.viewOf(t) == "zeilen") item(key = "z${c?.id}") { Panel(space = 0.dp) { list.forEach { LinkLine(model, it) } } }
        else items(list, { it.id }) { NoteCard(model, data, it) }
    }
}

/** Kachel für Notizen und Listen: nur der Name, bei Listen dazu, wie viel erledigt ist. Der Inhalt öffnet sich beim Antippen. */
@Composable
private fun NameTile(model: AppModel, n: Note, modifier: Modifier) = Box(
    modifier.heightIn(min = 76.dp).clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape).clickable { model.open(Screen.Detail(n.id)) },
) {
    Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(8.dp, 16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Text(titleOf(n), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (n.isList && n.items.isNotEmpty()) Text("${n.items.count { it.done }}/${n.items.size}", color = soft, style = MaterialTheme.typography.bodySmall)
    }
    if (n.pinned) Ic("pin", stringResource(R.string.pinned), Modifier.padding(6.dp).size(14.dp), MaterialTheme.colorScheme.primary, true)
}

@Composable
private fun LinkTile(model: AppModel, n: Note, modifier: Modifier) {
    val context = LocalContext.current
    Box(modifier.clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
        .combinedClickable(onLongClickLabel = stringResource(R.string.details), onLongClick = { model.open(Screen.Detail(n.id)) }) { context.openWeb(n.url) }) {
        Column(Modifier.fillMaxWidth().padding(8.dp, 18.dp, 8.dp, 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            LinkMark(n, model, 46.dp)
            Text(titleOf(n), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        }
        Box(Modifier.align(Alignment.TopEnd).size(34.dp).clickable { model.open(Screen.Detail(n.id)) }, Alignment.Center) { Ic("info", stringResource(R.string.details), Modifier.size(15.dp), soft.copy(alpha = 0.7f)) }
        if (n.pinned) Ic("pin", null, Modifier.padding(8.dp).size(14.dp), MaterialTheme.colorScheme.primary, true)
    }
}

@Composable
private fun LinkLine(model: AppModel, n: Note) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable { context.openWeb(n.url) }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LinkMark(n, model, 28.dp); Name(titleOf(n)); IcButton("info", stringResource(R.string.details)) { model.open(Screen.Detail(n.id)) }
    }
}

/** Karte für Listen, ToDo-Listen, Notizen und Suchtreffer. */
@Composable
fun NoteCard(model: AppModel, data: Snapshot, n: Note) = Panel(onClick = { model.open(Screen.Detail(n.id)) }) {
    val old = n.archived != null
    Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (n.kind == "link") LinkMark(n, model, 24.dp) else Ic(if (n.isShop) "korb" else data.toolOf(n).icon, null, Modifier.size(18.dp), soft)
        Text(titleOf(n), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (n.pinned) Ic("pin", stringResource(R.string.pinned), Modifier.size(18.dp), MaterialTheme.colorScheme.primary, true)
    }
    if (n.kind == "link") Text(host(n.url), color = soft, style = MaterialTheme.typography.bodySmall)
    if (n.kind == "termin" && n.starts != null) Row(Modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Dot(data.colorOf(n), 9.dp); Text(whenText(Event(n, n.starts, n.ends ?: n.starts)), color = soft, style = MaterialTheme.typography.bodySmall) }
    val teaser = remember(n.body, n.title) { plain((if (n.kind == "notiz" && n.title.isBlank()) n.body.trim().substringAfter('\n', "") else n.body).take(600)) }
    if (teaser.isNotEmpty()) Text(teaser, color = soft, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
    if (n.isList) {
        n.items.sortedBy { it.done }.take(5).forEach { i -> ItemRow(i, !old && !model.working, 2) { model.check(n, i, it) } }
        if (n.items.size > 5) Text(stringResource(R.string.and_more, n.items.size - 5), color = soft, style = MaterialTheme.typography.bodySmall)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (!old) n.due?.let { Due(it) }
        if (n.isList && n.items.isNotEmpty()) Text(stringResource(R.string.done_of, n.items.count { it.done }, n.items.size), color = soft, style = MaterialTheme.typography.bodySmall)
        if (old) Text(archiveText(n), color = soft, style = MaterialTheme.typography.bodySmall)
        else if (n.due == null && n.kind != "termin") Text(date(n.updated), color = soft, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun archiveText(n: Note) = n.deleteAt?.let { stringResource(R.string.will_delete, date(it)) } ?: stringResource(R.string.deleted_on, date(n.archived ?: 0))

@Composable
fun ItemRow(i: Item, enabled: Boolean, lines: Int = Int.MAX_VALUE, onCheck: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) { Check(i.done, enabled, onCheck) }
    Text(i.label, Modifier.weight(1f), color = if (i.done) soft else MaterialTheme.colorScheme.onSurface, textDecoration = if (i.done) TextDecoration.LineThrough else null, maxLines = lines, overflow = TextOverflow.Ellipsis)
    if (i.star) Ic("stern", stringResource(R.string.important), Modifier.size(16.dp), Color(0xFFD99A00), true)
    i.due?.let { Due(it, !i.done) }
}

private fun LazyListScope.tasks(model: AppModel, tasks: List<Task>) {
    val now = LocalDate.now()
    val today = now.toString(); val tomorrow = now.plusDays(1).toString(); val week = now.plusDays(7).toString()
    listOf<Pair<Int, (String?) -> Boolean>>(
        R.string.overdue to { it != null && it < today }, R.string.today to { it == today }, R.string.tomorrow to { it == tomorrow },
        R.string.next_days to { it != null && it > tomorrow && it <= week }, R.string.later to { it != null && it > week }, R.string.no_date to { it == null },
    ).forEach { (name, fits) ->
        val l = tasks.filter { fits(it.due) }
        if (l.isNotEmpty()) item(key = "f$name") { Section(stringResource(name), l.size, danger = name == R.string.overdue); Panel(Modifier.padding(top = 8.dp), space = 0.dp) { l.forEachIndexed { i, t -> TaskLine(model, t, true, i > 0) } } }
    }
    if (tasks.isEmpty()) item { Hint(stringResource(R.string.empty_todo), "todo") }
}

// ---------------------------------------------------------------- Termine und Kalender
@Composable
private fun EventLine(model: AppModel, data: Snapshot, e: Event, withDay: Boolean) = Row(
    Modifier.fillMaxWidth().clickable { model.show(e) }.height(IntrinsicSize.Min).padding(vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(Modifier.width(3.dp).fillMaxHeight().background(data.colorOf(e.note)))
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
        Text(titleOf(e.note), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOf(if (withDay || e.firstDay != e.lastDay) whenText(e) else span(e), e.note.place, data.calendar(e.note.calendar)?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
            color = soft, style = MaterialTheme.typography.bodySmall)
    }
    repeatText(e.note)?.let { Ic("immer", it, Modifier.size(17.dp), soft) }
}

private fun LazyListScope.dates(model: AppModel, data: Snapshot, events: List<Event>, past: Boolean) {
    val today = LocalDate.now().toString()
    if (past) {
        val from = LocalDate.now().minusDays(365).toString()
        val l = events.filter { it.lastDay < today && it.lastDay >= from }.reversed()
        if (l.isEmpty()) item { Hint(stringResource(R.string.empty_past), "uhr") }
        else items(l, { "${it.note.id}${it.at}" }) { Panel(space = 0.dp) { EventLine(model, data, it, true) } }
    } else {
        // Von Wiederholungen nur die nächste
        val seen = HashSet<Int>()
        agenda(model, data, events.filter { it.lastDay >= today && seen.add(it.note.id) })
    }
}

private fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Termine eines Tages oder einer Woche zum Blättern. */
private fun LazyListScope.range(model: AppModel, data: Snapshot, events: List<Event>, day: LocalDate, week: Boolean, onDay: (LocalDate) -> Unit) {
    val from = if (week) monday(day) else day
    val to = from.plusDays(if (week) 7 else 1)
    val step = if (week) 7L else 1L
    item(key = "zeitraum") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = if (week) "${pattern("dMMM").format(from)} – ${pattern("dMMMyyyy").format(to.minusDays(1))} · ${stringResource(R.string.week_no, "${from.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}")}"
            else pattern(if (day.year == LocalDate.now().year) "EEEEdMMMM" else "EEEEdMMMMyyyy").format(day)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Quiet(stringResource(R.string.today)) { onDay(LocalDate.now()) }
            IcButton("links", stringResource(R.string.back)) { onDay(day.minusDays(step)) }
            IcButton("rechts", stringResource(R.string.next)) { onDay(day.plusDays(step)) }
        }
    }
    val shown = events.between(from, to)
    if (shown.isNotEmpty() && week) agenda(model, data, shown, from)
    else if (shown.isNotEmpty()) item(key = "tag") { Panel(space = 4.dp) { shown.forEach { EventLine(model, data, it, false) } } }
    else {
        item { Hint(stringResource(if (week) R.string.empty_week else R.string.empty_day), "uhr") }
        // Ist der Zeitraum leer, führt ein Knopf zum nächsten Termin
        events.firstOrNull { it.firstDay >= to.toString() }?.let { e -> item(key = "weiter") {
            Framed(stringResource(R.string.next_event, "${dayName(e.firstDay)} · ${titleOf(e.note)}"), modifier = Modifier.fillMaxWidth()) { onDay(LocalDate.parse(e.firstDay)) }
        } }
    }
    data.eventsUntil?.takeIf { to.toString() > it }?.let { until -> item { Text(stringResource(R.string.repeats_until, de.ossilampe.notizcopilot.ui.day(until)), color = soft, style = MaterialTheme.typography.bodySmall) } }
}

private fun LazyListScope.agenda(model: AppModel, data: Snapshot, events: List<Event>, from: LocalDate = LocalDate.now()) {
    if (events.isEmpty()) { item { Hint(stringResource(R.string.empty_events), "due") }; return }
    events.groupBy { maxOf(it.firstDay, from.toString()) }.toSortedMap().forEach { (d, l) ->
        item(key = d) { Section(dayName(d)); Panel(Modifier.padding(top = 8.dp), space = 4.dp) { l.forEach { EventLine(model, data, it, false) } } }
    }
}

private fun LazyListScope.month(model: AppModel, data: Snapshot, events: List<Event>, day: LocalDate, onDay: (LocalDate) -> Unit) {
    val month = YearMonth.from(day)
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    val shown = events.filter { it.firstDay <= last.toString() && it.lastDay >= first.toString() }
    item(key = "monat") {
        Panel(space = 4.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(pattern("MMMMyyyy").format(day), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Quiet(stringResource(R.string.today)) { onDay(LocalDate.now()) }
                IcButton("links", stringResource(R.string.month_before)) { onDay(month.minusMonths(1).atDay(1)) }
                IcButton("rechts", stringResource(R.string.month_after)) { onDay(month.plusMonths(1).atDay(1)) }
            }
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            Row { DayOfWeek.entries.forEach { Text(it.getDisplayName(TextStyle.SHORT, locale), Modifier.weight(1f), color = soft, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) } }
            generateSequence(first) { it.plusDays(7) }.takeWhile { it <= last }.forEach { week ->
                Row { (0L..6L).forEach { i -> val d = week.plusDays(i); DayCell(data, d, d == day, YearMonth.from(d) == month, shown.filter { it.firstDay <= d.toString() && it.lastDay >= d.toString() }, Modifier.weight(1f)) { onDay(d) } } }
            }
        }
    }
    data.eventsUntil?.takeIf { last.toString() >= it }?.let { until -> item { Text(stringResource(R.string.repeats_until, de.ossilampe.notizcopilot.ui.day(until)), color = soft, style = MaterialTheme.typography.bodySmall) } }
    item(key = "tag") {
        val l = shown.filter { it.firstDay <= day.toString() && it.lastDay >= day.toString() }
        Section(pattern("EEEEdMMMM").format(day))
        if (l.isEmpty()) Text(stringResource(R.string.empty_day), Modifier.padding(top = 8.dp), color = soft) else Panel(Modifier.padding(top = 8.dp), space = 4.dp) { l.forEach { EventLine(model, data, it, false) } }
    }
}

@Composable
private fun DayCell(data: Snapshot, d: LocalDate, selected: Boolean, inMonth: Boolean, events: List<Event>, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.heightIn(min = 50.dp).clip(CardShape).then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CardShape) else Modifier).clickable(onClick = onClick).padding(vertical = 5.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
) {
    val today = d == LocalDate.now()
    Box(Modifier.size(27.dp).background(if (today) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape), Alignment.Center) {
        Text("${d.dayOfMonth}", color = if (today) MaterialTheme.colorScheme.onPrimary else if (inMonth) MaterialTheme.colorScheme.onSurface else soft.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { events.take(4).forEach { Dot(data.colorOf(it.note), 6.dp) } }
}

// ---------------------------------------------------------------- Suche und Archiv
@Composable
fun SearchScreen(model: AppModel, data: Snapshot) = Column(Modifier.fillMaxSize()) {
    var q by rememberSaveable { mutableStateOf("") }
    Field(q, stringResource(R.string.search_all), Modifier.padding(16.dp, 8.dp), 100, keyboard = KeyboardOptions(imeAction = ImeAction.Search),
        trailing = { if (q.isEmpty()) Ic("search", null, tint = soft) else IcButton("close", stringResource(R.string.clear)) { q = "" } }) { q = it }
    val hits = remember(q, data) { data.search(q) }
    Pull(model) {
        if (q.isNotBlank() && hits.isEmpty()) item { Hint(stringResource(R.string.no_hits), "search") }
        Tool.entries.forEach { t ->
            val l = hits.filter { it.archived == null && data.toolOf(it) == t }
            if (l.isNotEmpty()) { item(key = t.id) { Section(stringResource(t.label()), l.size, hex(data.colorOf(t))) }; items(l, { it.id }) { Tinted(hex(data.colorOf(t))) { NoteCard(model, data, it) } } }
        }
        val old = hits.filter { it.archived != null }
        if (old.isNotEmpty()) { item(key = "archiv") { Section(stringResource(R.string.in_archive), old.size) }; items(old, { it.id }) { NoteCard(model, data, it) } }
    }
}

@Composable
fun ArchiveScreen(model: AppModel, data: Snapshot) = Column(Modifier.fillMaxSize()) {
    Header(stringResource(R.string.archive))
    Pull(model) {
        item { Text(stringResource(R.string.archive_text), color = soft) }
        val l = data.archive
        if (l.isEmpty()) item { Hint(stringResource(R.string.archive_empty), "archive") }
        items(l, { it.id }) { NoteCard(model, data, it) }
    }
}
