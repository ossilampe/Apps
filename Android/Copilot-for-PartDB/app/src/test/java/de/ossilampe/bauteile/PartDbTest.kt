package de.ossilampe.bauteile

import de.ossilampe.bauteile.data.Change
import de.ossilampe.bauteile.data.Code
import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.PartDb
import de.ossilampe.bauteile.data.above
import de.ossilampe.bauteile.data.Ref
import de.ossilampe.bauteile.data.PartDbException
import de.ossilampe.bauteile.data.isHomeNetwork
import de.ossilampe.bauteile.data.parseAmount
import de.ossilampe.bauteile.data.parseCode
import de.ossilampe.bauteile.data.parsePart
import de.ossilampe.bauteile.data.pretty
import de.ossilampe.bauteile.data.matching
import de.ossilampe.bauteile.data.tree
import java.util.Locale
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PartDbTest {
    private val server = MockWebServer()
    private val other = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()
    private var answer: (RecordedRequest) -> MockResponse = { json("[]") }
    private lateinit var db: PartDb

    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before fun start() {
        Locale.setDefault(Locale.GERMANY)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = synchronized(requests) { requests += request; answer(request) }
        }
        server.start(); other.start()
        db = PartDb(server.url("/").toString(), "tcp_test", null)
    }

    @After fun stop() { server.close(); other.close() }

    private fun lot(amount: String, unknown: Boolean = false) = """{"id":7,"amount":$amount,"instock_unknown":$unknown,"storage_location":null}"""

    private fun change(c: Change, lot: String, patch: MockResponse = json("{}")): JSONObject? = runBlocking {
        answer = { if (it.method == "PATCH") patch else json(lot) }
        db.change(7, c, "Netzteil")
        requests.single { it.method == "PATCH" }.let {
            assertEquals("/api/part_lots/7", it.url.encodedPath)
            assertEquals("Netzteil – App", it.url.queryParameter("_comment"))
            assertEquals("application/merge-patch+json", it.headers["Content-Type"]?.substringBefore(';'))
            JSONObject(it.body!!.utf8())
        }
    }

    private fun failure(block: suspend () -> Unit): PartDbException = runBlocking {
        try { block(); throw AssertionError("Fehler erwartet") } catch (e: PartDbException) { e }
    }

    @Test fun `Entnehmen und Einlagern rechnen mit dem Stand auf dem Server`() {
        assertEquals(79.0, change(Change.Take(5.0), lot("84"))!!.getDouble("amount"), 0.0)
        requests.clear()
        assertEquals(94.0, change(Change.Put(10.0), lot("84"))!!.getDouble("amount"), 0.0)
        requests.clear()
        assertEquals(0.2, change(Change.Take(0.1), lot("0.3"))!!.getDouble("amount"), 0.0)
    }

    @Test fun `Mehr als vorhanden wird nicht gebucht`() {
        failure { change(Change.Take(5.0), lot("4")) }.text.let { assertEquals(R.string.err_not_enough, it.id); assertEquals("4", it.args.single()) }
        assertTrue(requests.none { it.method == "PATCH" })
    }

    @Test fun `Unbekannte Menge muss erst gezählt werden`() {
        failure { change(Change.Put(5.0), lot("0", true)) }
        assertTrue(requests.none { it.method == "PATCH" })
        val body = change(Change.Count(12.0), lot("0", true))!!
        assertEquals(12.0, body.getDouble("amount"), 0.0)
        assertFalse(body.getBoolean("instock_unknown"))
    }

    @Test fun `Fehlende Schreibrechte werden erklärt`() {
        assertEquals(R.string.err_write, failure { change(Change.Take(1.0), lot("4"), json("{}", 403)) }.text.id)
    }

    @Test fun `Token geht nur an den eigenen Server`() {
        answer = { MockResponse.Builder().body("bild").build() }
        assertArrayEquals("bild".toByteArray(), db.image("/media/a.png"))
        assertEquals("Bearer tcp_test", requests.single().headers["Authorization"])
        // Fremde Bilder nur verschlüsselt
        assertNull(db.image(other.url("/b.png").toString()))
        assertEquals(0, other.requestCount)
    }

    @Test fun `Umleitung auf fremden Server nimmt den Token nicht mit`() {
        // Anderer Rechnername, sonst gälte es für OkHttp als derselbe Server
        val target = other.url("/c.png").newBuilder().host("127.0.0.1").build()
        answer = { MockResponse.Builder().code(302).addHeader("Location", target.toString()).build() }
        other.enqueue(MockResponse.Builder().body("x").build())
        db.image("/media/c.png")
        assertNull(other.takeRequest().headers["Authorization"])
    }

    @Test fun `Suche fragt alle Felder und fasst Treffer zusammen`() = runBlocking {
        answer = { r ->
            when {
                r.url.queryParameter("name") != null -> json("""[{"id":2,"name":"SBC547"},{"id":1,"name":"BC547B"}]""")
                r.url.queryParameter("description") != null -> json("""[{"id":1,"name":"BC547B"},{"id":3,"name":"Set"}]""")
                else -> json("[]")
            }
        }
        assertEquals(listOf(1, 2, 3), db.search("bc547").parts.map { it.id })
        assertTrue(requests.any { it.url.queryParameter("name") == "%bc547%" })
        requests.clear()
        db.search("100% 10_k")
        assertTrue(requests.any { it.url.queryParameter("name") == "%100\\%%10\\_k%" })
    }

    @Test fun `Gruppen werden seitenweise vollständig geladen`() = runBlocking {
        answer = { r ->
            json(when (r.url.queryParameter("page")) {
                "1" -> """[{"id":1,"name":"A","full_path":"A"},{"id":2,"name":"A1","full_path":"A → A1","parent":"/api/storage_locations/1"}]"""
                "2" -> """[{"id":3,"name":"B"}]"""
                else -> "[]"
            })
        }
        val all = db.groups(Kind.LOCATION)
        assertEquals(listOf(1, 2, 3), all.map { it.id })
        assertEquals(1, all[1].parentId)
        answer = { json("[]") }
        requests.clear()
        db.partsOf(Kind.LOCATION, 3, 1)
        assertEquals("3++", requests.single().url.queryParameter("storage_location"))
        assertTrue(requests.single().url.encodedQuery!!.contains("storage_location=3%2B%2B"))
    }

    @Test fun `Anmeldung erkennt Leserechte und falschen Token`() = runBlocking {
        answer = { json(if (it.url.encodedPath.endsWith("current")) """{"level":1}""" else "[]") }
        assertFalse(db.check())
        answer = { json(if (it.url.encodedPath.endsWith("current")) """{"level":2}""" else "[]") }
        assertTrue(db.check())
        answer = { json("{}", 401) }
        assertEquals(R.string.err_token, failure { db.check() }.text.id)
        answer = { MockResponse.Builder().body("<html>").build() }
        assertEquals(R.string.err_no_partdb, failure { db.check() }.text.id)
    }

    @Test fun `Bauteil wird gelesen, auch mit fehlenden Feldern`() {
        val p = parsePart(JSONObject("""{"id":5,"name":"LM7805","total_instock":3,"minamount":5,"footprint":null,"category":{"id":1,"name":"Regler"},
            "partLots":[{"id":7,"amount":3,"storage_location":{"id":2,"name":"B2","full_path":"Schrank → B2"}}],
            "master_picture_attachment":{"id":9,"name":"Foto","thumbnail_url":"//x/y.jpg"},
            "parameters":[{"name":"Spannung","value_typical":5,"unit":"V","value_text":""},{"name":"Strom","value_max":1.5,"unit":"A"},{"name":"leer"}]}"""))
        assertTrue(p.low); assertNull(p.footprint); assertEquals("B2", p.places)
        assertEquals(listOf("5 V", "≤ 1,5 A"), p.parameters.map { it.value })
        assertEquals("//x/y.jpg", p.picture!!.thumb)
        assertEquals("", parsePart(JSONObject("""{"id":1}""")).name)
    }

    @Test fun `Etiketten werden wie in Part-DB erkannt`() {
        assertEquals(Code.Part(12), parseCode("https://bauteile.example/scan/part/12"))
        assertEquals(Code.Lot(3), parseCode("https://bauteile.example/de/scan/lot/3/"))
        assertEquals(Code.Location(4), parseCode("S0004"))
        assertEquals(Code.Lot(1), parseCode("L-000001"))
        assertEquals(Code.Location(336), parseCode("\$L00336"))
        assertEquals(Code.Part(1), parseCode("00000012"))
        assertEquals(Code.Other("A1234", null), parseCode("A1234"))
        assertEquals("LM358DR", (parseCode("[)>\u001E06\u001D1PLM358DR\u001DQ10\u001E\u0004") as Code.Other).search)
        assertEquals("RC0402", (parseCode("{pbn:1,pc:C1,pm:RC0402,qty:5}") as Code.Other).search)
    }

    @Test fun `Mengen auf Deutsch`() {
        assertEquals("1200", 1200.0.pretty()); assertEquals("0,5", 0.5.pretty()); assertEquals("0", 0.0.pretty())
        assertEquals(2.5, parseAmount("2,5")!!, 0.0); assertNull(parseAmount("-1")); assertNull(parseAmount("x"))
    }

    @Test fun `Unverschlüsselt nur im Heimnetz`() {
        listOf("192.168.1.10:8092", "10.0.0.5", "172.20.1.1", "100.100.1.2", "nas", "nas.local", "nas.fritz.box").forEach { assertTrue(it, isHomeNetwork("http://$it".toHttpUrl())) }
        listOf("8.8.8.8", "172.32.0.1", "192.169.1.1", "example.com", "192.168.1.1.example.com", "[2001:db8::1]").forEach { assertFalse(it, isHomeNetwork("http://$it".toHttpUrl())) }
    }

    @Test fun `Wechsel von https auf http wird nicht verfolgt`() {
        answer = { MockResponse.Builder().code(302).addHeader("Location", "https://127.0.0.1:1/api").build() }
        assertEquals(R.string.err_no_partdb, failure { db.check() }.text.id)
    }

    @Test fun `Datenblätter als Datei und als Link`() = runBlocking {
        answer = { r -> if (r.url.encodedPath.endsWith("/view")) MockResponse.Builder().addHeader("Content-Type", "application/octet-stream").body("%PDF-1.4").build()
            else json("""{"id":1,"name":"X","manufacturer_product_url":"javascript:alert(1)","attachments":[
                {"id":1,"name":"Foto","picture":true,"internal_path":"/a/1/view"},
                {"id":2,"name":"Blatt","picture":false,"internal_path":"/de/attachment/2/view"},
                {"id":3,"name":"Link","picture":false,"internal_path":null,"external_path":"https://example.com/x.pdf"},
                {"id":4,"name":"Leer","picture":false,"internal_path":null,"external_path":null}]}""") }
        val p = db.part(1)
        assertEquals("", p.productUrl)
        assertEquals(listOf("Blatt", "Link", "Foto"), p.documents.map { it.name })
        assertEquals("https://example.com/x.pdf", p.documents[1].external)
        val (file, type) = db.download(p.documents[0].internal!!, "Blatt", java.io.File(java.nio.file.Files.createTempDirectory("t").toFile(), "docs"))
        assertEquals("%PDF-1.4", file.readText())
        assertEquals("Blatt.pdf" to "application/pdf", file.name to type)
    }

    @Test fun `Pfad führt von oben zur Gruppe`() {
        val all = listOf(Ref(3, "Dioden", parentId = 2), Ref(1, "Komponenten"), Ref(2, "Aktiv", parentId = 1), Ref(8, "X", parentId = 9), Ref(9, "Y", parentId = 8))
        assertEquals(listOf(1, 2), all.above(all[0]).map { it.id })
        assertEquals(listOf(1, 2), all.above(Ref(3, "Dioden")).map { it.id }) // aus einem Bauteil geöffnet, ohne Eltern
        assertTrue(all.above(all[1]).isEmpty())
        assertEquals(listOf(9), all.above(all[3]).map { it.id }) // Kreis endet
        assertTrue(emptyList<Ref>().above(all[0]).isEmpty())
    }

    @Test fun `Beim Stöbern erscheinen alle Ebenen`() {
        val all = listOf(Ref(1, "Regal"), Ref(2, "Fach 10", "Regal → Fach 10", 1), Ref(3, "Fach 2", "Regal → Fach 2", 1), Ref(4, "Dose", "Regal → Fach 2 → Dose", 3), Ref(5, "Kiste", parentId = 99))
        val rows = all.tree()
        assertEquals(listOf(5, 1, 3, 4, 2), rows.map { it.ref.id }) // auch Kiste, deren Eltern fehlen
        assertEquals(listOf(0, 0, 1, 2, 1), rows.map { it.depth })
        assertEquals(listOf(1, 3), rows.filter { it.hasChildren }.map { it.ref.id })
        assertEquals(listOf(5, 1, 3, 2), all.tree(setOf(3)).map { it.ref.id })
        assertEquals(listOf(4), all.matching("regal dose").map { it.id })
        val many = (1..909).map { Ref(it, "Fach $it", parentId = if (it > 6) (it - 7) / 10 + 1 else null) }
        assertEquals((1..909).toSet(), many.tree().map { it.ref.id }.toSet())
    }
}
