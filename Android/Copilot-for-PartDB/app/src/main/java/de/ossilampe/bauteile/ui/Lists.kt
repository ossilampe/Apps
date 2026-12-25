package de.ossilampe.bauteile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.ossilampe.bauteile.AppModel
import de.ossilampe.bauteile.Load
import de.ossilampe.bauteile.R
import de.ossilampe.bauteile.Screen
import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.Part
import de.ossilampe.bauteile.data.Ref
import de.ossilampe.bauteile.data.above

private val ListPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp)
private val Gap = Arrangement.spacedBy(8.dp)

private fun LazyListScope.partRows(parts: List<Part>, model: AppModel) =
    items(parts, { "p${it.id}" }) { p -> PartRow(p, model) { model.open(Screen.PartView(p.id)) } }

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun SearchScreen(model: AppModel) = Column(Modifier.fillMaxSize()) {
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) { if (model.low == null) model.loadLow() }
    Header(stringResource(R.string.app_name))
    if (model.account?.demo == true) Text(stringResource(R.string.demo_active), Modifier.padding(start = 16.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary)
    OutlinedTextField(model.query, model::search, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, shape = CardShape,
        placeholder = { Text(stringResource(R.string.search_hint)) }, leadingIcon = { Ic(R.drawable.ic_search, null) },
        trailingIcon = { if (model.query.isNotEmpty()) IconButton({ model.search("") }) { Ic(R.drawable.ic_close, stringResource(R.string.clear_search)) } },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() })
    val low = (model.low as? Load.Ok)?.value.orEmpty()
    if (model.result == null) {
        if (low.isNotEmpty()) CardRow({ model.open(Screen.Low) }, Modifier.padding(16.dp)) {
            Ic(R.drawable.ic_warning, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.low_count, low.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Ic(R.drawable.ic_chevron, null)
        }
        Hint(stringResource(R.string.search_start), R.drawable.ic_chip)
    } else Loaded(model.result, { model.search(model.query) }) { r ->
        if (r.parts.isEmpty()) Hint(stringResource(R.string.nothing_found, model.query.trim()), R.drawable.ic_search)
        else LazyColumn(contentPadding = ListPadding, verticalArrangement = Gap) {
            item { Note(stringResource(if (r.more) R.string.hits_more else R.string.hits, r.parts.size)) }
            partRows(r.parts, model)
        }
    }
}

@Composable
fun LowScreen(model: AppModel) = Column(Modifier.fillMaxSize()) {
    Header(stringResource(R.string.low_title), model::back)
    Loaded(model.low, { model.loadLow() }) { parts ->
        LazyColumn(contentPadding = ListPadding, verticalArrangement = Gap) {
            item { Note(stringResource(R.string.low_about)) }
            partRows(parts, model)
        }
    }
}

@Composable
private fun GroupRow(ref: Ref, kind: Kind, model: AppModel) = CardRow({ model.open(Screen.Group(kind, ref)) }) {
    Ic(if (kind == Kind.LOCATION) R.drawable.ic_box else R.drawable.ic_folder, null, tint = MaterialTheme.colorScheme.primary)
    Text(ref.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Ic(R.drawable.ic_chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun BrowseScreen(model: AppModel) = Column(Modifier.fillMaxSize()) {
    val kind = model.kind
    LaunchedEffect(kind) { if (model.groups[kind] !is Load.Ok) model.loadGroups(kind) }
    Header(stringResource(R.string.browse))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Gap) {
        Kind.entries.forEach { k -> FilterChip(k == kind, { model.kind = k }, { Text(stringResource(k.label)) }) }
    }
    Loaded(model.groups[kind], { model.loadGroups(kind) }) { all ->
        val ids = all.map { it.id }.toSet()
        val top = all.filter { it.parentId == null || it.parentId !in ids }
        if (top.isEmpty()) Hint(stringResource(R.string.empty_group), R.drawable.ic_folder)
        else LazyColumn(contentPadding = ListPadding, verticalArrangement = Gap) { items(top, { it.id }) { GroupRow(it, kind, model) } }
    }
}

/** Pfad bis zur gezeigten Gruppe; jeder Teil außer dem letzten führt dorthin zurück. */
@Composable
private fun GroupPath(model: AppModel, kind: Kind, ref: Ref, all: List<Ref>) = FlowRow(Modifier.padding(horizontal = 16.dp)) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    (listOf(null) + remember(all, ref) { all.above(ref) }).forEach { r ->
        Text(r?.name ?: stringResource(kind.label), Modifier.clickable(role = Role.Button) { model.up(kind, r) }.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
        Text("→", Modifier.padding(horizontal = 6.dp, vertical = 12.dp), color = muted)
    }
    Text(ref.name, Modifier.padding(vertical = 12.dp), color = muted)
}

@Composable
fun GroupScreen(model: AppModel, kind: Kind, ref: Ref) = Column(Modifier.fillMaxSize()) {
    val key = kind to ref.id
    LaunchedEffect(key) {
        if (model.members[key] !is Load.Ok) model.loadMembers(kind, ref.id)
        if (model.groups[kind] !is Load.Ok) model.loadGroups(kind)
    }
    Header(ref.name, model::back)
    val all = (model.groups[kind] as? Load.Ok)?.value.orEmpty()
    GroupPath(model, kind, ref, all)
    val children = all.filter { it.parentId == ref.id }
    Loaded(model.members[key], { model.loadMembers(kind, ref.id) }) { page ->
        LazyColumn(contentPadding = ListPadding, verticalArrangement = Gap) {
            items(children, { "g${it.id}" }) { GroupRow(it, kind, model) }
            item { Note(stringResource(when { page.parts.isEmpty() -> R.string.no_parts; children.isEmpty() -> R.string.parts; else -> R.string.parts_with_children })) }
            partRows(page.parts, model)
            if (page.nextPage != null) item("more") {
                LaunchedEffect(page.nextPage) { model.loadMore(kind, ref.id) }
                Note(stringResource(R.string.loading_more))
            }
        }
    }
}
