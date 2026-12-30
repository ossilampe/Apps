package de.ossilampe.notizcopilot

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.ossilampe.notizcopilot.data.Failure
import de.ossilampe.notizcopilot.data.Item
import de.ossilampe.notizcopilot.data.Note
import de.ossilampe.notizcopilot.data.Tool
import de.ossilampe.notizcopilot.ui.MenuPage
import de.ossilampe.notizcopilot.ui.errorText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Archive : Screen
    data object Menu : Screen
    data object Login : Screen
    /** Der Entwurf in [AppModel.draft]. */
    data object Edit : Screen
    data class Page(val page: MenuPage) : Screen
    data class Tools(val tool: Tool) : Screen
    data class Detail(val id: Int, val at: String? = null, val till: String? = null) : Screen
}

/** Kurze Meldung am unteren Rand, auf Wunsch mit einer Taste. */
class Message(@StringRes val text: Int, @StringRes val action: Int? = null, val run: () -> Unit = {})

/** Angefangene Bearbeitung. [base] ist der Stand, auf dem sie beruht, [after] siehe Repo.save. */
data class Draft(val note: Note, val base: Note, val tool: Tool, val after: Int? = null) {
    val dirty get() = !note.sameContent(base)

    fun toJson(): String = JSONObject().put("note", note.toJson()).put("base", base.toJson()).put("tool", tool.name).put("after", after ?: JSONObject.NULL).toString()

    companion object {
        fun parse(s: String) = JSONObject(s).let { Draft(Note.parse(it.getJSONObject("note")), Note.parse(it.getJSONObject("base")), Tool.valueOf(it.getString("tool")), if (it.isNull("after")) null else it.getInt("after")) }
    }
}

class AppModel(app: Application) : AndroidViewModel(app) {
    val settings = (app as App).settings
    val repo = (app as App).repo

    val stack = mutableStateListOf<Screen>(Screen.Home)
    var draft by mutableStateOf<Draft?>(null); private set
    var message by mutableStateOf<Message?>(null)
    /** Läuft gerade eine Änderung auf dem Server? */
    var working by mutableStateOf(false); private set
    /** Grund, warum das Speichern eine Entscheidung braucht: veraltet, im_archiv oder notiz_fehlt. */
    var conflict by mutableStateOf<String?>(null)

    private val network = app.getSystemService(ConnectivityManager::class.java)
    private var front: Job? = null
    private var pending: Job? = null
    /** Erst nach dem Einlesen darf ein gespeicherter Entwurf ersetzt werden. */
    private var restored = false
    private val onNetwork = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { sync() }
        override fun onLost(network: Network) { sync() }
    }

    init {
        viewModelScope.launch {
            repo.load()
            withContext(Dispatchers.IO) { runCatching { repo.draft?.let(Draft::parse) }.getOrNull() }?.let { d ->
                if (repo.account.value != null && draft == null) { draft = d; stack.add(Screen.Edit); message = Message(R.string.draft_restored) }
            }
            restored = true
        }
    }

    // ---------------------------------------------------------------- Abgleich
    /** Solange die App zu sehen ist: beim Öffnen abgleichen, bei jedem Netzwechsel und ohne Verbindung alle 30 Sekunden. */
    fun visible(on: Boolean) {
        front?.cancel()
        if (on) {
            network.registerDefaultNetworkCallback(onNetwork)
            front = viewModelScope.launch {
                sync()
                while (true) { delay(30_000); if (repo.problem.value == Failure.NET) repo.sync() }
            }
        } else {
            network.unregisterNetworkCallback(onNetwork)
            if (!restored) return
            val d = draft?.takeIf { it.dirty }?.toJson()
            viewModelScope.launch(NonCancellable + Dispatchers.IO) { runCatching { repo.draft = d } }
        }
    }

    /** Fasst mehrere Auslöser im selben Moment zusammen, zum Beispiel Öffnen und Netzwechsel. */
    fun sync() {
        pending?.cancel()
        pending = viewModelScope.launch { delay(250); viewModelScope.launch { repo.load(); repo.sync() } }
    }

    // ---------------------------------------------------------------- Wege durch die App
    fun open(s: Screen) { if (stack.last() != s) stack.add(s) }
    fun tab(s: Screen) { stack.clear(); stack.add(Screen.Home); if (s != Screen.Home) stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun say(@StringRes text: Int) { message = Message(text) }

    // ---------------------------------------------------------------- Ändern
    /** Führt eine Änderung aus. Ohne Verbindung sagt die App klar, dass nichts geändert wurde. */
    private fun change(onError: (Failure) -> Boolean = { false }, block: suspend () -> Unit) {
        if (working) return
        if (repo.account.value?.token == null) { open(Screen.Login); return }
        working = true
        viewModelScope.launch {
            try { block() } catch (e: Failure) {
                if (!onError(e)) message = if (e.offline) Message(R.string.offline_read_only) else Message(errorText(e.code))
                if (e.code in setOf("notiz_fehlt", "punkt_fehlt", "im_archiv", "nicht_im_archiv")) sync()
            } finally { working = false }
        }
    }

    fun check(n: Note, i: Item, done: Boolean) { if (n.isShop) toggle(n, i) else change { repo.check(n, i, done) } }
    fun list(n: Note, on: Boolean) = change { repo.list(n.id, on) }
    fun pin(n: Note) = change { repo.pin(n, !n.pinned) }
    fun restore(id: Int) = change { repo.restore(id); say(R.string.restored) }
    fun destroy(id: Int) = change { repo.destroy(id); leave(id) }
    fun archive(id: Int) = change {
        repo.archive(id)
        leave(id)
        message = Message(R.string.archived, R.string.undo) { restore(id) }
    }

    private fun leave(id: Int) { if ((stack.last() as? Screen.Detail)?.id == id) back() }

    // ---------------------------------------------------------------- Einkaufsliste
    /** Eins nach dem anderen, damit schnelles Tippen nichts durcheinanderbringt. */
    private val shopping = Mutex()
    /** Vorschläge beim Hinzufügen: schon gekaufte Artikel. */
    var known by mutableStateOf<List<String>>(emptyList()); private set

    /** [onEnd] erhält null oder den Fehlertext; ohne [onEnd] erscheint der Fehler unten am Rand. */
    private fun shop(onEnd: ((Int?) -> Unit)? = null, block: suspend () -> Unit) {
        if (repo.account.value?.token == null) { open(Screen.Login); return }
        viewModelScope.launch {
            val error = shopping.withLock {
                try { block(); null } catch (e: Failure) {
                    if (e.code in setOf("notiz_fehlt", "punkt_fehlt", "im_archiv")) sync()
                    if (e.offline) R.string.offline_read_only else errorText(e.code)
                }
            }
            if (onEnd != null) onEnd(error) else if (error != null) message = Message(error)
        }
    }

    /** Gilt sofort auf dem Handy, mit oder ohne Verbindung. Schlägt das Übertragen fehl, holt der nächste Abgleich es nach. */
    fun toggle(n: Note, i: Item) {
        viewModelScope.launch {
            repo.tick(n.id, i.id, !i.done)
            if (repo.problem.value != Failure.NET && repo.account.value?.token != null) try { repo.sendTicks() } catch (_: Failure) { /* steht oben auf jeder Seite */ }
        }
    }

    fun addArticles(id: Int, text: String, onEnd: (Int?) -> Unit) = shop(onEnd) { repo.addArticles(id, text) }
    fun changeArticle(id: Int, item: String, text: String, qty: String, area: String, onEnd: (Int?) -> Unit) = shop(onEnd) { repo.changeArticle(id, item, text.trim(), qty.trim(), area) }
    fun removeArticle(id: Int, item: String, onEnd: (Int?) -> Unit) = shop(onEnd) { repo.removeArticle(id, item) }
    fun hideArticle(name: String) {
        viewModelScope.launch { repo.hide(name, true); message = Message(R.string.article_hidden, R.string.undo) { viewModelScope.launch { repo.hide(name, false) } } }
    }
    fun finishShopping(id: Int) = shop { repo.bought(id) }
    fun newShop(title: String, category: Int? = null) = change { open(Screen.Detail(repo.newShop(title, category).id)) }
    fun loadKnown() { viewModelScope.launch { try { known = repo.knownArticles() } catch (_: Failure) { /* Vorschläge sind nur eine Hilfe */ } } }

    // ---------------------------------------------------------------- Bearbeiten
    fun create(t: Tool, category: Int? = null, day: LocalDate? = null) = change {
        // Gleich am Anfang prüfen, damit niemand einen langen Text schreibt, der sich dann nicht speichern lässt
        if (repo.problem.value != null && !repo.sync()) throw Failure(repo.problem.value ?: Failure.NET)
        val s = repo.data.value
        var n = Note(kind = t.kind, category = category, items = if (t == Tool.LISTS || t == Tool.TODO) listOf(newItem()) else emptyList())
        if (t.isEvents) {
            val start = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1).let { if (day != null) LocalDateTime.of(day, it.toLocalTime()) else it }
            n = n.copy(calendar = s.calendars.firstOrNull { it.tool == t.id && !it.readonly }?.id, starts = stamp(start), ends = stamp(start.plusHours(1)))
        }
        begin(Draft(n, n, t))
    }

    /** Bearbeitet immer den aktuellen Stand vom Server, nicht den gespeicherten. */
    fun edit(id: Int) = change {
        val n = repo.fresh(id)
        if (n.archived != null) throw Failure("im_archiv")
        begin(Draft(n, n, repo.data.value.toolOf(n)))
    }

    private fun begin(d: Draft) { conflict = null; draft = d; open(Screen.Edit) }
    fun edit(f: (Note) -> Note) { draft = draft?.let { it.copy(note = f(it.note)) } }

    /** [overwrite] nur nach ausdrücklicher Entscheidung: ersetzt eine inzwischen geänderte Fassung auf dem Server. */
    fun save(overwrite: Boolean = false) {
        var d = draft ?: return
        if (d.note.id == 0 && d.after == null) d = d.copy(after = repo.data.value.notes.maxOfOrNull { it.id } ?: 0)
        change({ e ->
            // Beim nächsten Versuch erst nachsehen, ob der Eintrag trotz abgerissener Verbindung angekommen ist
            if (e.offline) { draft = draft?.copy(after = d.after); message = Message(R.string.not_saved_offline, R.string.retry) { save() }; true }
            else if (d.note.id != 0 && e.code in setOf(Failure.STALE, "im_archiv", "notiz_fehlt")) { conflict = e.code; true } else false
        }) {
            // Bei Einkaufslisten ändert der Editor nur Name und Kategorie. Die Artikel kommen immer frisch vom Server
            if (d.note.isShop && d.note.id != 0) {
                val now = repo.fresh(d.note.id)
                if (now.archived != null) throw Failure("im_archiv")
                d = d.copy(note = now.copy(title = d.note.title, category = d.note.category, pinned = d.note.pinned)); draft = d
            }
            if (overwrite) { d = d.copy(note = d.note.copy(rev = repo.fresh(d.note.id).rev)); draft = d }
            repo.save(d.note, draft?.after)
            close()
            say(R.string.saved)
        }
    }

    fun keepMine() { conflict = null; save(overwrite = true) }

    fun loadOther() {
        conflict = null
        val d = draft ?: return
        change { val n = repo.fresh(d.note.id); draft = d.copy(note = n, base = n) }
    }

    fun saveAsCopy() {
        conflict = null
        // Die Kopie ist ein neuer, eigener Eintrag und gehört nicht mehr zur Serie im verbundenen Kalender
        edit { it.copy(id = 0, rev = 0, series = false, single = false, archived = null) }
        save()
    }

    fun close() {
        draft = null; conflict = null
        if (stack.last() == Screen.Edit) back()
        viewModelScope.launch(NonCancellable + Dispatchers.IO) { runCatching { repo.draft = null } }
    }

    // ---------------------------------------------------------------- Anmeldung
    suspend fun login(server: String, name: String, password: String): Failure? = try {
        repo.login(server, name, password, Build.MODEL ?: "App")
        if (stack.last() == Screen.Login) back()
        null
    } catch (e: Failure) { e }

    fun signOut() { viewModelScope.launch { draft = null; known = emptyList(); repo.signOut(); tab(Screen.Home) } }

    companion object {
        fun newItem(text: String = "") = Item("n" + java.util.UUID.randomUUID().toString().filter { it != '-' }.take(12), text)
        fun stamp(t: LocalDateTime): String = t.truncatedTo(ChronoUnit.MINUTES).toString().take(16)
        fun nowText(): String = stamp(LocalDateTime.now())
    }
}
