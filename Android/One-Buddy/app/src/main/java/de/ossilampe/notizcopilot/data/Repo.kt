package de.ossilampe.notizcopilot.data

import android.database.SQLException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Gekürzte Texte in der Liste des Servers haben genau diese Länge. */
private const val EXCERPT = 400
private const val DAYS_BACK = 365L
private const val DAYS_AHEAD = 430L

/**
 * Hält den gespeicherten Stand und gleicht ihn mit dem Server ab. Gelesen wird immer aus dem Gespeicherten,
 * geändert immer zuerst auf dem Server. So kann ohne Verbindung nichts auseinanderlaufen oder still verloren gehen.
 * Einzige Ausnahme sind die Haken in Einkaufslisten ([ticks]): Im Laden fehlt die Verbindung oft.
 */
class Repo(private val store: Store, private val settings: Settings, private val scope: CoroutineScope, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val _data = MutableStateFlow(Snapshot())
    val data: StateFlow<Snapshot> = _data.asStateFlow()
    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()
    /** Kennwort des Problems beim letzten Kontakt mit dem Server, null = alles in Ordnung. */
    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _ticks = MutableStateFlow<Ticks>(emptyMap())
    /** Haken in Einkaufslisten, die der Server noch nicht kennt. Sie überstehen auch das Beenden der App. */
    val ticks: StateFlow<Ticks> = _ticks.asStateFlow()
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    /** Aus „Schon einmal gekauft“ entfernte Artikel, in vereinfachter Schreibweise. Der Server kann sie nicht löschen, das gilt nur auf diesem Handy. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()
    private val sending = Mutex()
    private val storing = Mutex()

    private val syncing = Mutex()
    /** Schützt den gespeicherten Stand; wird nie während einer Übertragung gehalten. */
    private val gate = Mutex()
    /** Zählt eigene Änderungen. Ein Abgleich, der davor begonnen hat, kennt sie nicht und darf sie nicht überschreiben. */
    private var changes = 0
    private var soon: Job? = null

    suspend fun load() = withContext(io) {
        gate.withLock {
            if (_ready.value) return@withLock
            _account.value = settings.load()
            if (_account.value?.token == null && _account.value != null) _problem.value = Failure.LOGIN
            _data.value = store.load()
            _ticks.value = store.ticks
            _hidden.value = store.hidden
            _ready.value = true
        }
    }

    // ---------------------------------------------------------------- Anmeldung
    /** Tauscht Name und Passwort gegen einen Token. Das Passwort wird nirgends gespeichert. */
    suspend fun login(server: String, name: String, password: String, device: String) {
        withContext(io) {
            val base = serverUrl(server) ?: throw Failure(Failure.ADDRESS)
            val api = Api(base)
            api.status()
            val r = api.obj("app-login", "POST", JSONObject().put("name", name.trim()).put("password", password).put("device", device.take(60).ifBlank { "App" }))
            val a = Account(base.toString(), name.trim(), r.getString("token"), System.currentTimeMillis() + r.optLong("days", 90) * 86_400_000)
            gate.withLock {
                changes++
                if (_account.value?.sameOwner(a.server, a.name) != true) { store.clear(); _data.value = Snapshot(); _ticks.value = emptyMap(); _hidden.value = emptySet() }
                settings.save(a)
                _account.value = a
                _problem.value = null
            }
        }
        sync()
    }

    suspend fun signOut() = withContext(io) {
        gate.withLock {
            changes++
            settings.signOut(); store.clear()
            _account.value = null; _data.value = Snapshot(); _ticks.value = emptyMap(); _hidden.value = emptySet(); _problem.value = null
        }
    }

    // ---------------------------------------------------------------- Abgleich
    /** Holt den ganzen Stand. Erst wenn alles da ist, ersetzt er den gespeicherten; sonst bleiben Daten und Zeitpunkt, wie sie waren. */
    suspend fun sync(): Boolean = syncing.withLock {
        val a = _account.value ?: return false
        if (a.token == null) { _problem.value = Failure.LOGIN; return false }
        _busy.value = true
        try {
            // Erst die eigenen Haken hinbringen, dann den neuen Stand holen
            try { sendTicks() } catch (e: Failure) { if (e.code != Failure.SERVER) throw e }
            withContext(io) {
                val loaded = HashMap<Int, Note>() // vollständige Texte, falls ein zweiter Anlauf nötig ist
                repeat(5) {
                    val (before, known) = gate.withLock { changes to _data.value }
                    val new = fetch(Api(serverUrl(a.server) ?: throw Failure(Failure.ADDRESS), a.token), known, loaded)
                    val done = gate.withLock {
                        if (_account.value !== a) return@withContext false
                        if (changes != before) return@withLock false
                        store.replace(new)
                        _data.value = new
                        _problem.value = null
                        true
                    }
                    if (done) return@withContext true
                }
                false
            }
        } catch (e: Failure) {
            if (_account.value === a) note(e)
            false
        } catch (_: JSONException) { _problem.value = Failure.SERVER; false
        } catch (_: SQLException) { _problem.value = Failure.STORAGE; false
        } finally { _busy.value = false }
    }

    private fun fetch(api: Api, known: Snapshot, loaded: MutableMap<Int, Note>): Snapshot {
        api.status()
        val today = LocalDate.now()
        val until = today.plusDays(DAYS_AHEAD)
        val prefs = api.obj("me").optJSONObject("prefs") ?: JSONObject()
        val overview = api.obj("overview")
        val short = listOf("false", "true").flatMap { api.list("notes", "archive" to it, "sort" to "eigene").objects().map(Note::parse) }.distinctBy { it.id }
        val events = api.list("events", "start" to today.minusDays(DAYS_BACK).toString(), "end" to until.toString()).objects()
        val notes = short.mapIndexedNotNull { i, n ->
            complete(n, listOfNotNull(loaded[n.id], known.note(n.id))) { try { Note.parse(api.obj("notes/${n.id}")).also { loaded[n.id] = it } } catch (e: Failure) { if (e.code == "notiz_fehlt") null else throw e } }
                ?.copy(pos = i)
        }
        // „Auch unter Termine zeigen“ gilt je Eintrag, je Kalender oder für eine ganze Serie; bei Serien weiß nur der Server, was dazugehört
        val listedCalendars = overview.getJSONArray("calendars").objects().filter { it.optInt("listed") != 0 || it.optBoolean("listed") }.map { it.getInt("id") }
        val listed = notes.filter { it.kind == "termin" && (it.calendar in listedCalendars || JSONObject(it.extra).optBoolean("listed")) }.mapTo(HashSet()) { it.id }
        if (listed.isNotEmpty()) api.list("events", "start" to today.minusDays(DAYS_BACK).toString(), "end" to until.toString(), "tool" to "termine").objects().mapTo(listed) { it.getInt("id") }
        val have = store.icons()
        notes.mapTo(HashSet()) { it.icon }.filter { it.isNotEmpty() && it !in have }.forEach { hash ->
            // Ein einzelnes fehlendes Bild hält den Abgleich nicht auf, eine abgerissene Verbindung schon
            try { store.putIcon(hash, api.bytes("icons/$hash")) } catch (e: Failure) { if (e.code != "nicht_gefunden") throw e }
        }
        return Snapshot(notes, overview.getJSONArray("categories").objects().map(::category), overview.getJSONArray("calendars").objects().map(::calendar),
            events.filter { it.text("freq").orEmpty().isNotEmpty() || it.optBoolean("series") }.map { Occurrence(it.getInt("id"), it.getString("at"), it.getString("till")) },
            prefs.toString(), System.currentTimeMillis(), until.toString(), listed)
    }

    /** Ergänzt einen womöglich gekürzten Text: aus einer Fassung mit gleichem Stand, sonst über [load]. */
    private fun complete(n: Note, candidates: List<Note>, load: () -> Note?): Note? {
        if (n.body.codePointCount(0, n.body.length) < EXCERPT) return n
        val same = candidates.find { it.rev == n.rev && it.updated == n.updated && it.created == n.created && it.body.startsWith(n.body) }
        return if (same != null) n.copy(body = same.body) else load()
    }

    private fun note(e: Failure) {
        if (e.offline) _problem.value = Failure.NET
        else if (e.code == Failure.LOGIN || e.code == Failure.OLD || e.code == Failure.SERVER) _problem.value = e.code
        else _problem.value = Failure.SERVER
    }

    /** Abgleich kurz nach einer Änderung, mehrere Änderungen hintereinander nur einmal. */
    private fun syncSoon() { soon?.cancel(); soon = scope.launch { delay(1500); launch { sync() } } }

    // ---------------------------------------------------------------- Ändern, immer zuerst auf dem Server
    private suspend fun <T> write(block: (Api) -> T): T = withContext(io) {
        val a = _account.value
        val token = a?.token ?: throw Failure(Failure.LOGIN)
        try {
            // Vor dem Token prüfen, ob es wirklich der eigene Server ist: In einem fremden WLAN kann dieselbe Adresse jemand anderem gehören
            val api = Api(serverUrl(a.server) ?: throw Failure(Failure.ADDRESS), token).also { it.status() }
            block(api).also { _problem.value = null }
        } catch (e: Failure) {
            if (e.offline || e.code == Failure.LOGIN || e.code == Failure.OLD) note(e)
            throw e
        } catch (e: JSONException) { throw Failure(Failure.SERVER, e) }
    }

    /** Merkt sich den neuen Stand. Klappt das nicht, ist er trotzdem auf dem Server und kommt mit dem nächsten Abgleich. */
    private fun put(s: Snapshot) { _data.value = s; try { store.replace(s) } catch (_: SQLException) { _problem.value = Failure.STORAGE } }

    private suspend fun keep(n: Note) = withContext(io) {
        gate.withLock {
            changes++
            val old = _data.value.note(n.id)
            if (old == null || old.rev <= n.rev) put(_data.value.with(n))
        }
        syncSoon()
    }

    private suspend fun drop(ids: Set<Int>) = withContext(io) {
        gate.withLock { changes++; put(_data.value.without(ids)) }
        syncSoon()
    }

    /** Der aktuelle Stand vom Server, die Grundlage jeder Bearbeitung. */
    suspend fun fresh(id: Int): Note = write { Note.parse(it.obj("notes/$id")) }

    /**
     * Speichert und liefert den neuen Stand. [after] ist die höchste bekannte Nummer beim ersten Versuch, einen neuen Eintrag anzulegen:
     * Brach dabei die Verbindung ab, wird erst nachgesehen, ob er doch angekommen ist.
     */
    suspend fun save(n: Note, after: Int?): Note {
        val saved = write { api ->
            val clean = n.copy(items = n.items.filter { it.text.isNotBlank() })
            if (n.id == 0) {
                val lost = if (after == null) null else api.list("notes", "kind" to n.kind).objects().map(Note::parse).filter { it.id > after }
                    .map { Note.parse(api.obj("notes/${it.id}")) }.find { it.sameContent(clean) }
                lost ?: Note.parse(api.obj("notes", "POST", clean.toJson()))
            } else try { Note.parse(api.obj("notes/${n.id}", "PUT", clean.toJson())) } catch (e: Failure) {
                if (e.code != Failure.STALE) throw e
                Note.parse(api.obj("notes/${n.id}")).takeIf { it.archived == null && it.sameContent(clean) } ?: throw e
            }
        }
        if (saved.icon.isNotEmpty()) runCatching { write { api -> if (saved.icon !in store.icons()) store.putIcon(saved.icon, api.bytes("icons/${saved.icon}")) } }
        keep(saved)
        return saved
    }

    suspend fun check(n: Note, item: Item, done: Boolean) = check(n.id, item.id, done)
    private suspend fun check(id: Int, item: String, done: Boolean) = keep(write { api ->
        val r = Note.parse(api.obj("notes/$id/items/$item", "PATCH", JSONObject().put("done", done)))
        // Diese Antwort enthält nur den Anfang des Textes
        if (r.body.codePointCount(0, r.body.length) < EXCERPT) r else Note.parse(api.obj("notes/$id"))
    })

    // ---- Einkaufslisten: Der Server ändert nur den einen Artikel, damit sich zwei Geräte nicht stören ----
    suspend fun newShop(title: String, category: Int?): Note = write { Note.parse(it.obj("notes", "POST", Note(kind = "liste", title = title, category = category, shop = true).toJson())) }.also { keep(it) }
    /** „2 l Milch, Brot“ ergibt zwei Artikel, das zerlegt der Server. */
    suspend fun addArticles(id: Int, text: String) {
        val n = write { Note.parse(it.obj("notes/$id/items", "POST", JSONObject().put("text", text))) }
        keep(n)
        // Wer einen ausgeblendeten Artikel wieder braucht, bekommt ihn auch wieder vorgeschlagen
        val there = n.items.mapTo(HashSet()) { fold(it.text) }
        if (_hidden.value.any { it in there }) changeHidden { it - there }
    }
    suspend fun hide(article: String, on: Boolean) = changeHidden { if (on) it + fold(article) else it - fold(article) }
    private suspend fun changeHidden(f: (Set<String>) -> Set<String>) {
        _hidden.update(f)
        withContext(io) { storing.withLock { try { store.hidden = _hidden.value } catch (_: SQLException) { _problem.value = Failure.STORAGE } } }
    }
    suspend fun changeArticle(id: Int, item: String, text: String, qty: String, area: String) =
        keep(write { Note.parse(it.obj("notes/$id/items/$item", "PUT", JSONObject().put("text", text).put("qty", qty).put("area", area))) })
    suspend fun removeArticle(id: Int, item: String) = keep(write { Note.parse(it.obj("notes/$id/items/$item", "DELETE")) })
    /** Hakt einen Artikel sofort auf dem Handy ab. [sendTicks] oder der nächste Abgleich bringt das zum Server. */
    suspend fun tick(id: Int, item: String, done: Boolean) { _ticks.update { it + ((id to item) to done) }; storeTicks() }

    private suspend fun storeTicks() = withContext(io) { storing.withLock { try { store.ticks = _ticks.value } catch (_: SQLException) { _problem.value = Failure.STORAGE } } }

    /** Überträgt die gemerkten Haken. Ohne Verbindung bleiben sie stehen; was der Server nicht mehr kennt, fällt weg. */
    suspend fun sendTicks() = sending.withLock {
        while (true) {
            val (key, done) = _ticks.value.entries.firstOrNull() ?: break
            try { check(key.first, key.second, done) } catch (e: Failure) {
                if (e.offline || e.code in setOf(Failure.LOGIN, Failure.OLD, Failure.SERVER, Failure.ADDRESS)) throw e
                syncSoon()
            }
            // Wurde inzwischen noch einmal getippt, kommt der neue Haken als Nächstes dran
            _ticks.update { if (it[key] == done) it - key else it }
            storeTicks()
        }
    }

    /** Einkauf abschließen: Alles Abgehakte verschwindet von der Liste, auch was noch nicht übertragen war. */
    suspend fun bought(id: Int) { sendTicks(); clearCart(id) }
    private suspend fun clearCart(id: Int) = keep(write { Note.parse(it.obj("notes/$id/bought", "POST")) })
    /** Schon gekaufte Artikel als Vorschläge, häufige zuerst. */
    suspend fun knownArticles(): List<String> = write { it.list("shopping/known") }.let { a -> (0 until a.length()).map(a::getString) }

    /** Zeigt einen Kalendereintrag auch unter Termine. Geht auch bei Kalendern nur zum Lesen, weil es nur hier gilt. */
    suspend fun list(id: Int, on: Boolean) {
        val n = write { it.obj("notes/$id/listed", "PATCH", JSONObject().put("listed", on)); Note.parse(it.obj("notes/$id")) }
        withContext(io) { gate.withLock { changes++; _data.value.let { s -> put(s.copy(notes = s.notes.map { if (it.id == id) n.copy(pos = it.pos) else it }, listed = if (on) s.listed + id else s.listed - id)) } } }
        syncSoon()
    }

    suspend fun pin(n: Note, on: Boolean) = keep(write { it.obj("notes/${n.id}/pin", "PATCH", JSONObject().put("pinned", on)); Note.parse(it.obj("notes/${n.id}")) })
    suspend fun archive(id: Int) = keep(write { it.obj("notes/$id", "DELETE"); Note.parse(it.obj("notes/$id")) })
    suspend fun restore(id: Int) = keep(write { it.obj("archive/$id/restore", "POST"); Note.parse(it.obj("notes/$id")) })
    suspend fun destroy(id: Int) { write { it.obj("archive/$id", "DELETE") }; drop(setOf(id)) }

    // ---------------------------------------------------------------- Icons
    suspend fun icon(hash: String): ByteArray? = withContext(io) { store.icon(hash) }
    suspend fun findIcons(q: String): List<String> = write { api -> api.list("icons/search", "q" to q).let { a -> (0 until a.length()).map(a::getString) } }.filter { ICON_NAME.matches(it) }
    suspend fun previewIcon(name: String): ByteArray = write { it.bytes("icons/net/$name") }
    suspend fun chooseIcon(name: String): Pair<String, String> = write { api ->
        val r = api.obj("icons/net/$name", "POST")
        val hash = r.getString("icon")
        store.putIcon(hash, api.bytes("icons/$hash"))
        hash to r.getString("icon_name")
    }

    var draft: String?
        get() = store.draft
        set(v) { store.draft = v }

    private companion object { val ICON_NAME = Regex("[a-z0-9][a-z0-9._-]{0,99}") }
}
