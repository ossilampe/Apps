package de.ossilampe.notizcopilot.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ossilampe.notizcopilot.AppModel
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.Screen
import de.ossilampe.notizcopilot.data.*

@Composable
fun DetailScreen(model: AppModel, data: Snapshot, screen: Screen.Detail) {
    val n = data.note(screen.id)
    if (n == null) { Column { Header("", model::back); Hint(stringResource(R.string.err_note), "archive") }; return }
    val t = data.toolOf(n)
    val old = n.archived != null
    val locked = data.calendar(n.calendar)?.readonly == true
    val free = !model.working
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    if (ask) Ask(stringResource(R.string.destroy_title), stringResource(R.string.destroy_text, titleOf(n)), stringResource(R.string.destroy), true, { ask = false }) { ask = false; model.destroy(n.id) }
    Tinted(hex(data.colorOf(t))) {
        Column(Modifier.fillMaxSize()) {
            Header(stringResource(t.label()), model::back, { Badge(data, t, 30.dp) }) {
                if (old) IcButton("restore", stringResource(R.string.restore), enabled = free) { model.restore(n.id) }
                if (old) IcButton("trash", stringResource(R.string.destroy), MaterialTheme.colorScheme.error, enabled = free) { ask = true }
                if (!old && n.kind != "termin") IcButton("pin", stringResource(if (n.pinned) R.string.unpin else R.string.pin), if (n.pinned) MaterialTheme.colorScheme.primary else soft, n.pinned, free) { model.pin(n) }
                if (!old && !locked) IcButton("archive", stringResource(R.string.to_archive), enabled = free) { model.archive(n.id) }
                if (!old && !locked) IcButton("stift", stringResource(R.string.edit), MaterialTheme.colorScheme.onSurface, enabled = free) { model.edit(n.id) }
            }
            val blocks = remember(n.body) { markdown(n.body) }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectionContainer { Text(titleOf(n), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
                        Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            data.category(n.category)?.let { Dot(hex(it.color)); Text(it.name, color = soft) }
                            data.calendar(n.calendar)?.let { Dot(hex(it.color)); Text(it.name, color = soft) }
                            if (!old) n.due?.let { Due(it) }
                            if (n.isList && n.items.isNotEmpty()) Text(stringResource(R.string.done_of, n.items.count { it.done }, n.items.size), color = soft, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(if (old) archiveText(n) else stringResource(R.string.changed, dateTime(n.updated * 1000)), color = soft, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (n.kind == "link") item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { LinkMark(n, model, 52.dp); SelectionContainer(Modifier.weight(1f)) { Text(n.url, color = soft) } }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Framed(stringResource(R.string.open), "world") { context.openWeb(n.url) }
                            Framed(stringResource(R.string.copy)) { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("URL", n.url)) }
                        }
                    }
                }
                if (n.kind == "termin" && n.starts != null) item {
                    val e = Event(n, screen.at ?: n.starts, screen.till ?: n.ends ?: n.starts)
                    Panel {
                        Fact(R.string.time, whenText(e) + if (e.note.allDay && e.firstDay == e.lastDay) " · " + stringResource(R.string.all_day) else "")
                        repeatText(n)?.let { r -> Fact(R.string.repeat, r + (n.until?.let { " · " + stringResource(R.string.until, day(it)) } ?: "")) }
                        if (n.place.isNotBlank()) Fact(R.string.place, n.place)
                        if (locked) Text(stringResource(R.string.err_readonly), color = soft, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // Steht schon der ganze Kalender unter Termine, gibt es hier nichts zu entscheiden
                if (t == Tool.CALENDAR && !old && n.listed != null && Tool.DATES in data.tools && (n.listed == true || n.id !in data.listed)) item {
                    Row(Modifier.fillMaxWidth().toggleable(n.listed == true, free, Role.Switch) { model.list(n, it) }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(stringResource(R.string.also_dates), Modifier.weight(1f)); Switch(n.listed == true, null, enabled = free)
                    }
                }
                items(n.items, { it.id }) { i -> ItemRow(i, !old && free) { model.check(n, i, it) } }
                items(blocks) { SelectionContainer { BlockView(it) } }
            }
        }
    }
}

@Composable
private fun Fact(label: Int, value: String) = Column { Text(stringResource(label), color = soft, style = MaterialTheme.typography.bodySmall); SelectionContainer { Text(value) } }
