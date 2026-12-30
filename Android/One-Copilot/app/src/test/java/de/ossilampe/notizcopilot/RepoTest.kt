package de.ossilampe.notizcopilot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.ossilampe.notizcopilot.data.*
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ein kleiner Nachbau des Containers im Speicher, der sich gezielt stören lässt. */
class FakeServer : Dispatcher() {
    val notes = linkedMapOf<Int, JSONObject>()
    val seen = mutableListOf<String>()
    var token = "nc_geheim"
    var version = "1.6.0"
    var name = "Notiz-Copilot"
    var calendarError: String? = null
    var calendarListed = 0
    /** Pfadanfang, ab dem die Verbindung gestört ist. */
    var broken: String? = null
    /** Läuft einmal vor der Antwort auf diesen Pfad. */
    var before: Pair<String, () -> Unit>? = null
    /** Änderung ausführen, aber die Antwort geht verloren. */
    var loseAnswer = false
    private var next = 1

    fun add(kind: String, title: String, body: String = "", vararg more: Pair<String, Any>): Int = next++.also { id ->
        notes[id] = Note(id, kind, title, body, created = 1000, updated = 1000, rev = 1).toJson().apply { remove("_pos"); more.forEach { put(it.first, it.second) } }
    }
    fun bump(id: Int, vararg v: Pair<String, Any>) = notes.getValue(id).apply { v.forEach { put(it.first, it.second) }; put("rev", getInt("rev") + 1); put("updated", getLong("updated") + 1) }
    private fun short(o: JSONObject) = JSONObject(o.toString()).apply { put("body", getString("body").let { it.substring(0, it.offsetByCodePoints(0, minOf(400, it.codePointCount(0, it.length)))) }) }
    private fun json(x: Any, code: Int = 200) = MockResponse.Builder().code(code).body(x.toString()).build()
    private fun error(code: Int, detail: String) = json(JSONObject().put("detail", detail), code)

    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath.removePrefix("/api/v1/")
        val auth = request.headers["Authorization"]
        seen += "${request.method} $path" + if (auth != null) " +token" else ""
        before?.takeIf { path.startsWith(it.first) }?.let { before = null; it.second() }
        if (broken?.let { path.startsWith(it) } == true) return MockResponse.Builder().code(502).build()
        if (path == "status") return json(JSONObject().put("name", name).put("version", version).put("setup", false))
        if (path == "app-login") {
            val b = JSONObject(request.body!!.utf8())
            return if (b.getString("password") == "richtig") json(JSONObject().put("id", 1).put("token", token).put("days", 90)) else error(401, "anmeldung_falsch")
        }
        if (auth != "Bearer $token") return error(401, "nicht_angemeldet")
        val parts = path.split('/')
        if (path == "me") return json(JSONObject().put("id", 1).put("prefs", JSONObject().put("accent", "#3b8eea")))
        if (path == "overview") return json(JSONObject().put("categories", JSONArray().put(JSONObject().put("id", 5).put("tool", "notizen").put("name", "Haushalt").put("color", "#4caf6e")))
            .put("calendars", JSONArray().put(JSONObject().put("id", 7).put("tool", "kalender").put("name", "Kalender").put("color", "#8b6be8").put("readonly", 0).put("google_id", "dav:https://x/cal/").put("sync_error", calendarError ?: JSONObject.NULL).put("listed", calendarListed))))
        if (path == "events") return json(JSONArray(notes.values.filter { it.getString("kind") == "termin" }.flatMap { n -> (0L..3L).map { w -> val d = LocalDate.now().plusWeeks(w).toString(); short(n).put("at", d).put("till", d) } }))
        if (path == "shopping/known") return json(JSONArray(listOf("Milch", "Brot")))
        if (path.startsWith("icons/")) return MockResponse.Builder().body("bild").build()
        if (path == "notes" && request.method == "GET") {
            val old = request.url.queryParameter("archive") == "true"; val kind = request.url.queryParameter("kind")
            return json(JSONArray(notes.values.filter { it.isNull("archived") != old && (kind == null || it.getString("kind") == kind) }.map(::short)))
        }
        if (path == "notes") {
            val b = JSONObject(request.body!!.utf8()); val id = next++
            notes[id] = b.apply { put("id", id); put("rev", 1); put("created", 2000); put("updated", 2000); put("archived", JSONObject.NULL) }
            return if (loseAnswer) { loseAnswer = false; MockResponse.Builder().code(502).build() } else json(b)
        }
        val n = notes[parts[1].toInt()] ?: return error(404, "notiz_fehlt")
        val id = n.getInt("id")
        return when {
            parts.size == 2 && request.method == "GET" -> json(n)
            parts.size == 2 && request.method == "PUT" -> {
                val b = JSONObject(request.body!!.utf8())
                if (b.getInt("rev") != n.getInt("rev")) return error(409, "veraltet")
                notes[id] = b.put("rev", b.getInt("rev") + 1)
                if (loseAnswer) { loseAnswer = false; MockResponse.Builder().code(502).build() } else json(b)
            }
            parts.size == 2 && parts[0] == "notes" -> { bump(id, "archived" to 5000); json(JSONObject().put("ok", true)) }
            parts.size == 2 -> { notes.remove(id); json(JSONObject().put("ok", true)) }
            parts[2] == "restore" -> { bump(id, "archived" to JSONObject.NULL); json(JSONObject().put("ok", true)) }
            parts[2] == "listed" -> { n.put("listed", JSONObject(request.body!!.utf8()).getBoolean("listed")); json(JSONObject().put("ok", true)) }
            parts[2] == "bought" -> { n.put("items", JSONArray(n.getJSONArray("items").objects().filter { !it.optBoolean("done") })); json(bump(id)) }
            parts[2] == "items" && request.method == "POST" -> {
                JSONObject(request.body!!.utf8()).getString("text").split(", ").forEach { n.getJSONArray("items").put(JSONObject().put("id", "s$it").put("text", it).put("done", false).put("qty", "").put("area", "sonst")) }
                json(bump(id))
            }
            parts[2] == "items" && request.method == "PUT" -> { val b = JSONObject(request.body!!.utf8()); n.getJSONArray("items").objects().first { it.getString("id") == parts[3] }.apply { b.keys().forEach { put(it, b.get(it)) } }; json(bump(id)) }
            parts[2] == "items" && request.method == "DELETE" -> { n.put("items", JSONArray(n.getJSONArray("items").objects().filter { it.getString("id") != parts[3] })); json(bump(id)) }
            parts[2] == "items" -> { (n.getJSONArray("items").objects().firstOrNull { it.getString("id") == parts[3] } ?: return error(404, "punkt_fehlt")).put("done", JSONObject(request.body!!.utf8()).getBoolean("done")); json(short(bump(id))) }
            else -> error(404, "nicht_gefunden")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RepoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val web = MockWebServer()
    private val fake = FakeServer()
    private val crypto = object : Crypto {
        override fun encrypt(s: String) = s.reversed()
        override fun decrypt(s: String) = s.reversed()
    }
    private lateinit var store: Store
    private lateinit var repo: Repo
    private val url get() = "http://127.0.0.1:${web.port}"
    private val long = "ä😀 langer Text ".repeat(80)

    /** Wie ein Neustart der App: neue Objekte, nur der Speicher des Handys bleibt. */
    private fun restart() {
        if (::store.isInitialized) store.close()
        store = Store(context)
        repo = Repo(store, Settings(context, crypto), CoroutineScope(Dispatchers.IO))
        runBlocking { repo.load() }
    }
    private fun failure(block: suspend () -> Unit): String = try { runBlocking { block() }; "kein Fehler" } catch (e: Failure) { e.code }
    private fun login() = runBlocking { repo.login(url, "Demo", "richtig", "Test") }

    @Before fun start() { web.dispatcher = fake; web.start(); restart() }
    @After fun stop() { store.close(); web.close() }

    @Test fun `vollständiger Stand übersteht Neustart ohne Server`() {
        val id = fake.add("notiz", "Lang", long, "category" to 5)
        fake.add("link", "Seite", "", "url" to "https://example.com/", "icon" to "a".repeat(64))
        fake.add("notiz", "Alt", "weg", "archived" to 3000)
        fake.add("termin", "Sport", "", "calendar" to 7, "starts" to LocalDate.now().toString(), "ends" to LocalDate.now().toString(), "all_day" to true, "freq" to "woche")
        login()
        val before = repo.data.value
        assertNotNull(before.synced)
        web.close()
        restart()
        assertFalse(runBlocking { repo.sync() })
        val s = repo.data.value
        assertEquals(Failure.NET, repo.problem.value)
        assertEquals("Zeitpunkt bleibt der des letzten Abgleichs", before.synced, s.synced)
        assertEquals("Text ist vollständig, nicht gekürzt", long, s.note(id)!!.body)
        assertEquals("Haushalt", s.category(5)!!.name)
        assertEquals("#3b8eea", s.accent)
        assertEquals(1, s.archive.size)
        assertEquals("Wiederholungen sind gespeichert", 4, s.events.size)
        assertEquals("bild", String(runBlocking { repo.icon("a".repeat(64)) }!!))
        assertEquals(listOf("Lang"), s.search("LANGER haushalt").map { it.title })
    }

    @Test fun `halber Abgleich ändert nichts und erneuert die Zeit nicht`() {
        fake.add("notiz", "Eins"); login()
        val before = repo.data.value
        fake.add("notiz", "Zwei", long)
        listOf("status", "me", "overview", "notes", "notes/2", "events").forEach { path ->
            fake.broken = path
            assertFalse(path, runBlocking { repo.sync() })
            assertEquals(path, before, repo.data.value)
            assertEquals(path, before, Store(context).use { it.load() })
        }
        fake.broken = null
        assertTrue(runBlocking { repo.sync() })
        assertNull(repo.problem.value)
        assertEquals(2, repo.data.value.notes.size)
        assertTrue(repo.data.value.synced!! >= before.synced!!)
    }

    @Test fun `lange Texte werden nur bei neuem Stand nachgeladen`() {
        val id = fake.add("notiz", "Lang", long); login()
        fake.seen.clear(); runBlocking { repo.sync() }
        assertFalse(fake.seen.any { it.startsWith("GET notes/") })
        fake.bump(id, "body" to long + "Ende"); fake.seen.clear(); runBlocking { repo.sync() }
        assertEquals(1, fake.seen.count { it.startsWith("GET notes/") })
        assertTrue(repo.data.value.note(id)!!.body.endsWith("Ende"))
    }

    @Test fun `auf dem Server Gelöschtes verschwindet erst mit vollständigem Abgleich`() {
        val id = fake.add("notiz", "Weg"); login()
        fake.notes.remove(id)
        fake.broken = "events"; runBlocking { repo.sync() }
        assertNotNull(repo.data.value.note(id))
        fake.broken = null; runBlocking { repo.sync() }
        assertNull(repo.data.value.note(id))
    }

    @Test fun `eigene Änderung während eines Abgleichs geht nicht verloren`() {
        val id = fake.add("liste", "Einkauf", "", "items" to JSONArray().put(JSONObject().put("id", "x").put("text", "Milch").put("done", false))); login()
        // Der Abgleich hat die alte Liste schon geholt, dann wird abgehakt
        fake.before = "events" to { runBlocking { val n = repo.data.value.note(id)!!; repo.check(n, n.items[0], true) } }
        runBlocking { repo.sync() }
        assertTrue(repo.data.value.note(id)!!.items[0].done)
    }

    @Test fun `abgelaufener Token behält die Daten`() {
        fake.add("notiz", "Bleibt"); login()
        val before = repo.data.value
        fake.token = "nc_neu"
        assertFalse(runBlocking { repo.sync() })
        assertEquals(Failure.LOGIN, repo.problem.value)
        assertEquals(before, repo.data.value)
        restart()
        assertEquals("Bleibt", repo.data.value.notes[0].title)
        login()
        assertNull(repo.problem.value)
    }

    @Test fun `Passwort wird nicht gespeichert und der Token nur verschlüsselt`() {
        login()
        val file = context.getSharedPreferences("settings", Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse(file.contains("richtig"))
        assertFalse(file.contains(fake.token))
    }

    @Test fun `Token geht nie an einen fremden Server unter derselben Adresse`() {
        fake.add("notiz", "Eins"); login()
        fake.name = "Drucker"; fake.seen.clear()
        assertFalse(runBlocking { repo.sync() })
        assertEquals(Failure.NO_SERVER, failure { repo.archive(1) })
        assertTrue(fake.seen.toString(), fake.seen.none { it.endsWith("+token") })
        assertEquals(1, repo.data.value.notes.size)
    }

    @Test fun `zu alter Server und falsches Passwort`() {
        assertEquals("anmeldung_falsch", failure { repo.login(url, "Demo", "falsch", "Test") })
        fake.version = "1.5.1"
        assertEquals(Failure.OLD, failure { repo.login(url, "Demo", "richtig", "Test") })
        assertEquals(Failure.HTTPS, failure { repo.login("http://example.com", "Demo", "richtig", "Test") })
        assertNull(repo.account.value)
    }

    @Test fun `anderer Zugang ersetzt die Daten`() {
        fake.add("notiz", "Von Demo"); login()
        fake.notes.clear()
        runBlocking { repo.login(url, "Anna", "richtig", "Test") }
        assertTrue(repo.data.value.notes.isEmpty())
    }

    @Test fun `ohne Verbindung wird nichts geändert`() {
        fake.add("notiz", "Eins"); login()
        val before = repo.data.value
        fake.broken = "status"
        assertEquals(Failure.NET, failure { repo.archive(1) })
        assertEquals(Failure.NET, failure { repo.save(before.notes[0].copy(title = "Neu"), null) })
        assertEquals(before, repo.data.value)
    }

    @Test fun `veralteter Stand wird nicht überschrieben`() {
        val id = fake.add("notiz", "Alt"); login()
        val mine = runBlocking { repo.fresh(id) }.copy(title = "Meins")
        fake.bump(id, "title" to "Anderes Gerät")
        assertEquals(Failure.STALE, failure { repo.save(mine, null) })
        assertEquals("Anderes Gerät", fake.notes[id]!!.getString("title"))
    }

    @Test fun `verlorene Antwort führt weder zu Doppeltem noch zu falschem Konflikt`() {
        val id = fake.add("notiz", "Eins"); login()
        val new = Note(kind = "notiz", title = "Neu", body = long)
        fake.loseAnswer = true
        assertEquals(Failure.NET, failure { repo.save(new, null) })
        runBlocking { repo.save(new, id) }
        assertEquals(1, fake.notes.values.count { it.getString("title") == "Neu" })
        val change = runBlocking { repo.fresh(id) }.copy(title = "Eins geändert")
        fake.loseAnswer = true
        assertEquals(Failure.NET, failure { repo.save(change, null) })
        assertEquals("Eins geändert", runBlocking { repo.save(change, null) }.title)
    }

    @Test fun `unbekannte Felder neuerer Server bleiben beim Speichern erhalten`() {
        val id = fake.add("notiz", "Eins", "", "neues_feld" to "wichtig"); login()
        runBlocking { repo.save(repo.fresh(id).copy(title = "Zwei"), null) }
        assertEquals("wichtig", fake.notes[id]!!.getString("neues_feld"))
    }

    @Test fun `archivieren, wiederherstellen, endgültig löschen`() {
        val id = fake.add("notiz", "Eins"); login()
        runBlocking { repo.archive(id) }; assertEquals(1, repo.data.value.archive.size)
        runBlocking { repo.restore(id) }; assertEquals(0, repo.data.value.archive.size)
        runBlocking { repo.archive(id); repo.destroy(id) }; assertNull(repo.data.value.note(id))
    }

    @Test fun `sehr große Einträge lassen sich wieder lesen`() {
        val big = "Zeile mit Umlaut ä und 😀\n".repeat(150_000) // über 2 MB, mehr als ein Lesefenster von Android
        store.replace(Snapshot(listOf(Note(1, "notiz", "Groß", big)), synced = 1))
        assertEquals(big, store.load().note(1)!!.body)
    }

    @Test fun `Abgleichfehler eines Kalenders bleibt gespeichert und verschwindet wieder`() {
        fake.calendarError = "caldav_netz"; login(); restart()
        assertEquals("caldav_netz", repo.data.value.calendar(7)!!.syncError)
        fake.calendarError = null; runBlocking { repo.sync() }
        assertEquals("", repo.data.value.calendar(7)!!.syncError)
    }

    @Test fun `Kalender mit Haken steht auch unter Termine, ohne nicht`() {
        val id = fake.add("termin", "Müll"); fake.notes[id]!!.put("calendar", 7); login()
        val n = repo.data.value.note(id)!!
        assertTrue(repo.data.value.belongs(n, Tool.CALENDAR)); assertFalse(repo.data.value.belongs(n, Tool.DATES))
        fake.calendarListed = 1; runBlocking { repo.sync() }; restart()
        assertTrue(repo.data.value.belongs(n, Tool.DATES)); assertTrue(repo.data.value.belongs(n, Tool.CALENDAR))
    }

    @Test fun `Einkaufsliste anlegen, füllen, abhaken und abschließen`() {
        login()
        val id = runBlocking { repo.newShop("Einkaufsliste", null).id }
        assertTrue(fake.notes[id]!!.getBoolean("shop"))
        runBlocking { repo.addArticles(id, "Milch, Brot"); repo.changeArticle(id, "sMilch", "Milch", "2 l", "kuehl") }
        restart()
        val n = repo.data.value.note(id)!!
        assertTrue(n.isShop); assertEquals(listOf("2 l Milch", "Brot"), n.items.map { it.label }); assertEquals("kuehl", n.items[0].area)
        runBlocking { repo.check(n, n.items[0], true) }; assertEquals(1, repo.data.value.note(id)!!.done)
        runBlocking { repo.bought(id) }; assertEquals(listOf("Brot"), repo.data.value.note(id)!!.items.map { it.text })
        runBlocking { repo.removeArticle(id, "sBrot") }; assertTrue(repo.data.value.note(id)!!.items.isEmpty())
    }

    @Test fun `schon Gekauftes kommt in der Reihenfolge des Servers`() { login(); assertEquals(listOf("Milch", "Brot"), runBlocking { repo.knownArticles() }) }

    @Test fun `ausgeblendete Artikel bleiben weg, bis man sie wieder braucht`() {
        login(); val id = runBlocking { repo.newShop("Einkaufsliste", null).id }
        runBlocking { repo.hide("Milch", true); repo.hide("Brot", true); repo.hide("Brot", false) }; restart()
        assertEquals(setOf("milch"), repo.hidden.value)
        runBlocking { repo.addArticles(id, "Käse") }; assertEquals(setOf("milch"), repo.hidden.value)
        runBlocking { repo.addArticles(id, "Milch") }; restart(); assertTrue(repo.hidden.value.isEmpty())
        runBlocking { repo.hide("Milch", true); repo.signOut() }; restart(); assertTrue(repo.hidden.value.isEmpty())
    }

    private fun shopOffline(): Int {
        login()
        val id = runBlocking { repo.newShop("Einkaufsliste", null).id }
        runBlocking { repo.addArticles(id, "Milch, Brot, Käse"); repo.sync() }
        fake.broken = "status"
        runBlocking { repo.tick(id, "sMilch", true); repo.tick(id, "sBrot", true); repo.tick(id, "sBrot", false); assertThrows(Failure::class.java) { runBlocking { repo.sendTicks() } } }
        restart()
        assertEquals(listOf("sMilch"), repo.data.value.ticked(repo.ticks.value).note(id)!!.items.filter { it.done }.map { it.id })
        assertFalse(fake.notes[id]!!.getJSONArray("items").getJSONObject(0).getBoolean("done"))
        return id
    }

    @Test fun `Haken ohne Verbindung überstehen den Neustart und kommen mit dem Abgleich an`() {
        val id = shopOffline()
        fake.broken = null; assertTrue(runBlocking { repo.sync() })
        assertTrue(repo.ticks.value.isEmpty()); assertTrue(store.ticks.isEmpty())
        assertEquals(listOf(true, false, false), fake.notes[id]!!.getJSONArray("items").objects().map { it.getBoolean("done") })
        assertEquals(1, repo.data.value.note(id)!!.done)
    }

    @Test fun `Einkauf abschließen nimmt Haken von unterwegs mit und geht ohne Verbindung nicht`() {
        val id = shopOffline()
        assertThrows(Failure::class.java) { runBlocking { repo.bought(id) } }; assertEquals(3, fake.notes[id]!!.getJSONArray("items").length())
        fake.broken = null; runBlocking { repo.bought(id) }
        assertEquals(listOf("Brot", "Käse"), repo.data.value.note(id)!!.items.map { it.text }); assertTrue(repo.ticks.value.isEmpty())
    }

    @Test fun `ein inzwischen gelöschter Artikel hält den Abgleich nicht auf`() {
        val id = shopOffline()
        fake.notes[id]!!.put("items", JSONArray()); fake.bump(id); fake.broken = null
        assertTrue(runBlocking { repo.sync() }); assertTrue(repo.ticks.value.isEmpty()); assertTrue(repo.data.value.note(id)!!.items.isEmpty())
    }

    @Test fun `Abmelden vergisst gemerkte Haken`() {
        shopOffline(); runBlocking { repo.signOut() }; restart(); assertTrue(repo.ticks.value.isEmpty())
    }

    @Test fun `Kalendereintrag auch unter Termine zeigen`() {
        val id = fake.add("termin", "Müll", "", "listed" to false); fake.notes[id]!!.put("calendar", 7); login()
        runBlocking { repo.list(id, true) }
        assertTrue(fake.notes[id]!!.getBoolean("listed")); assertTrue(repo.data.value.belongs(repo.data.value.note(id)!!, Tool.DATES)); assertEquals(true, repo.data.value.note(id)!!.listed)
        runBlocking { repo.list(id, false) }; assertFalse(repo.data.value.belongs(repo.data.value.note(id)!!, Tool.DATES))
    }

    @Test fun `Module in eigener Reihenfolge, fehlende am Ende`() {
        val s = Snapshot(prefs = """{"order":["notizen","listen","gibtsnicht"],"off":["todo"]}""")
        assertEquals(listOf(Tool.NOTES, Tool.LISTS, Tool.LINKS, Tool.DATES, Tool.CALENDAR), s.tools)
    }

    @Test fun `Menge und Abteilung bleiben beim Speichern der ganzen Liste erhalten`() {
        login()
        val id = runBlocking { repo.newShop("Einkaufsliste", null).id }
        runBlocking { repo.addArticles(id, "Milch"); repo.changeArticle(id, "sMilch", "Milch", "2 l", "kuehl"); repo.save(repo.fresh(id).copy(title = "Markt"), null) }
        val i = fake.notes[id]!!.getJSONArray("items").getJSONObject(0)
        assertEquals("2 l", i.getString("qty")); assertEquals("kuehl", i.getString("area")); assertTrue(fake.notes[id]!!.getBoolean("shop"))
    }

    @Test fun `ältere Server ohne Einkaufslisten bekommen keine neuen Felder`() {
        val id = fake.add("liste", "Alt"); login()
        assertFalse(repo.data.value.knowsShop)
        runBlocking { repo.save(repo.fresh(id).copy(title = "Neu", items = listOf(Item("a", "Eins"))), null) }
        assertFalse(fake.notes[id]!!.has("shop")); assertFalse(fake.notes[id]!!.getJSONArray("items").getJSONObject(0).has("qty"))
    }

    @Test fun `Abmelden löscht alles vom Handy`() {
        fake.add("notiz", "Eins"); login()
        runBlocking { repo.signOut() }; restart()
        assertNull(repo.account.value); assertTrue(repo.data.value.notes.isEmpty()); assertNull(repo.data.value.synced)
    }
}
