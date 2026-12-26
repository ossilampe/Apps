package de.ossilampe.bauteile

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.ossilampe.bauteile.data.Account
import de.ossilampe.bauteile.data.Change
import de.ossilampe.bauteile.data.Code
import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.Part
import de.ossilampe.bauteile.data.PartDb
import de.ossilampe.bauteile.data.PartDbException
import de.ossilampe.bauteile.data.PartPage
import de.ossilampe.bauteile.data.Ref
import de.ossilampe.bauteile.data.SearchResult
import de.ossilampe.bauteile.data.DemoServer
import de.ossilampe.bauteile.data.Settings
import de.ossilampe.bauteile.data.Txt
import de.ossilampe.bauteile.data.isHomeNetwork
import de.ossilampe.bauteile.ui.MenuPage
import de.ossilampe.bauteile.data.parseCode
import de.ossilampe.bauteile.data.serverUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl

sealed interface Load<out T> {
    data object Busy : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Failed(val message: Txt) : Load<Nothing>
}

sealed interface Screen {
    data object Search : Screen
    data object Scan : Screen
    data object Browse : Screen
    data object Low : Screen
    data object Menu : Screen
    data class Page(val page: MenuPage) : Screen
    data class Group(val kind: Kind, val ref: Ref) : Screen
    data class PartView(val id: Int, val lotId: Int? = null) : Screen
}

/** Ergebnis eines Scans; [open] ist null, wenn nichts gefunden wurde. */
data class ScanHit(val open: Screen?, val name: String, val part: Part? = null, val count: Int = 0)

class AppModel(app: Application) : AndroidViewModel(app) {
    val settings: Settings = (app as App).settings
    var account by mutableStateOf(settings.load()); private set
    var db: PartDb? = account?.let(::connection); private set

    val stack = mutableStateListOf<Screen>(Screen.Search)
    val parts = mutableStateMapOf<Int, Load<Part>>()
    val groups = mutableStateMapOf<Kind, Load<List<Ref>>>()
    val members = mutableStateMapOf<Pair<Kind, Int>, Load<PartPage>>()
    var low by mutableStateOf<Load<List<Part>>?>(null); private set
    var kind by mutableStateOf(Kind.LOCATION)
    /** Zugeklappte Gruppen und Filtertext beim Stöbern, bleiben beim Zurückgehen erhalten. */
    val closed = mutableStateMapOf<Kind, Set<Int>>()
    var filter by mutableStateOf("")

    var query by mutableStateOf(""); private set
    var result by mutableStateOf<Load<SearchResult>?>(null); private set
    private var searchJob: Job? = null

    var scan by mutableStateOf<Load<ScanHit>?>(null); private set
    private var lastCode: String? = null

    // ---- Anmeldung ----

    private fun connection(a: Account): PartDb {
        val app = getApplication<Application>()
        return if (a.demo) PartDb(a.server, a.token, null, DemoServer(app.withLanguage(settings.language))) else PartDb(a.server, a.token, app.cacheDir)
    }

    private fun use(a: Account, connection: PartDb) {
        settings.save(a)
        db = connection
        account = a
        loadLow()
        loadGroups(Kind.FOOTPRINT)
    }

    fun startDemo() = use(Account.Demo, connection(Account.Demo))

    /** Die Demo-Daten sind übersetzt und werden daher neu erzeugt. */
    fun languageChanged() {
        if (account?.demo != true) return
        reset()
        startDemo()
    }

    suspend fun connect(server: String, token: String): Txt? {
        val address = serverUrl(server) ?: return Txt(R.string.err_address)
        val url = address.toHttpUrl()
        if (!url.isHttps && !isHomeNetwork(url)) return Txt(R.string.err_https)
        if (!Regex("tcp_[0-9a-zA-Z]+").matches(token.trim())) return Txt(R.string.err_token_format)
        return try {
            val candidate = PartDb(address, token.trim(), getApplication<Application>().cacheDir)
            val a = Account(address, token.trim(), candidate.check())
            use(a, candidate)
            null
        } catch (e: PartDbException) {
            e.text
        }
    }

    private fun reset() {
        viewModelScope.coroutineContext[Job]?.children?.forEach { it.cancel() }
        low = null; result = null; query = ""; scan = null; lastCode = null
        parts.clear(); groups.clear(); members.clear(); closed.clear(); filter = ""
    }

    fun signOut() {
        settings.signOut()
        reset()
        account = null; db = null
        stack.clear(); stack += Screen.Search
        getApplication<Application>().cacheDir.deleteRecursively()
    }

    // ---- Navigation ----

    fun open(s: Screen) { if (stack.last() != s) stack += s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Aus einer Gruppe heraus zu einer übergeordneten, null steht für die ganze Liste. Der Weg dorthin zurück wird dabei abgebaut. */
    fun up(k: Kind, to: Ref?) {
        if (to == null) { kind = k; return tab(Screen.Browse) }
        val known = stack.indexOfLast { it is Screen.Group && it.kind == k && it.ref.id == to.id }
        if (known >= 0) stack.removeRange(known + 1, stack.size)
        else {
            while (stack.size > 1 && (stack.last() as? Screen.Group)?.kind == k) stack.removeAt(stack.lastIndex)
            stack += Screen.Group(k, to)
        }
    }
    fun tab(s: Screen) { stack.clear(); if (s != Screen.Search) stack += Screen.Search; stack += s }

    // ---- Laden ----

    private fun <T> load(set: (Load<T>) -> Unit, block: suspend (PartDb) -> T): Job? {
        val db = db ?: return null
        set(Load.Busy)
        return viewModelScope.launch {
            try {
                set(Load.Ok(block(db)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                set(Load.Failed((e as? PartDbException)?.text ?: Txt(R.string.err_answer)))
            }
        }
    }

    fun search(text: String) {
        query = text
        searchJob?.cancel()
        if (text.trim().length < 2) { result = null; return }
        searchJob = load({ result = it }) { delay(400); it.search(text) }
    }

    /** Ein schon bekannter Stand bleibt während des Auffrischens sichtbar. */
    fun loadPart(id: Int) = load({ if (it != Load.Busy || parts[id] !is Load.Ok) parts[id] = it }) { it.part(id) }
    fun loadGroups(k: Kind) = load({ groups[k] = it }) { it.groups(k) }
    fun loadLow() = load({ low = it }) { it.lowStock() }
    fun loadMembers(k: Kind, id: Int) = load({ members[k to id] = it }) { it.partsOf(k, id, 1) }

    suspend fun loadMore(k: Kind, id: Int) {
        val now = (members[k to id] as? Load.Ok)?.value ?: return
        val next = try { db?.partsOf(k, id, now.nextPage ?: return) ?: return } catch (_: PartDbException) { return }
        members[k to id] = Load.Ok(PartPage((now.parts + next.parts).distinctBy { it.id }, next.nextPage))
    }

    /** Wie in Part-DB: eigenes Bild, sonst das der Bauform. */
    fun thumb(p: Part): String? = p.picture?.thumb
        ?: p.footprint?.let { f -> (groups[Kind.FOOTPRINT] as? Load.Ok)?.value?.find { it.id == f.id }?.thumb }

    // ---- Bestand ----

    /** Liefert eine Fehlermeldung oder null bei Erfolg. */
    suspend fun change(partId: Int, lotId: Int, change: Change, note: String): Txt? {
        val db = db ?: return Txt(R.string.err_offline)
        val error = try { db.change(lotId, change, note); null } catch (e: PartDbException) { e.text }
        // Auch nach einem Fehler den wahren Stand holen
        try { show(db.part(partId)) } catch (_: PartDbException) { parts.remove(partId) }
        return error
    }

    /** Trägt den neuen Stand überall ein, damit Listen ihre Position behalten. */
    private fun show(p: Part) {
        fun List<Part>.swap() = map { if (it.id == p.id) p else it }
        parts[p.id] = Load.Ok(p)
        (result as? Load.Ok)?.let { result = Load.Ok(it.value.copy(parts = it.value.parts.swap())) }
        members.toMap().forEach { (k, v) -> if (v is Load.Ok) members[k] = Load.Ok(v.value.copy(parts = v.value.parts.swap())) }
        (low as? Load.Ok)?.let { l -> low = Load.Ok((l.value.filter { it.id != p.id } + listOf(p).filter { it.low }).sortedBy { it.name.lowercase() }) }
    }

    // ---- Scannen ----

    fun resetScan() { scan = null; lastCode = null }

    fun scanned(text: String) {
        if (text == lastCode || scan is Load.Busy) return
        lastCode = text
        load({ scan = it }) { db ->
            fun hit(p: Part, lot: Int? = null): ScanHit {
                parts[p.id] = Load.Ok(p)
                return ScanHit(Screen.PartView(p.id, lot), p.name, p)
            }
            when (val code = parseCode(text)) {
                is Code.Part -> hit(db.part(code.id))
                is Code.Lot -> hit(db.part(db.partIdOfLot(code.id)), code.id)
                is Code.Location -> db.group(Kind.LOCATION, code.id).let { ScanHit(Screen.Group(Kind.LOCATION, it), it.name) }
                is Code.Other -> {
                    db.findUserBarcode(code.text)?.let { (part, lot) -> return@load hit(db.part(part), lot) }
                    db.findIpn(code.text)?.let { return@load hit(db.part(it.id)) }
                    val found = code.search?.let { db.search(it).parts }.orEmpty()
                    if (found.size == 1) hit(db.part(found[0].id))
                    else if (found.isNotEmpty()) ScanHit(Screen.Search, code.search!!, count = found.size)
                    else ScanHit(null, code.search ?: code.text.take(80))
                }
            }
        }
    }

    fun openScan(hit: ScanHit) {
        if (hit.open == Screen.Search) { tab(Screen.Search); search(hit.name) } else hit.open?.let(::open)
    }
}
