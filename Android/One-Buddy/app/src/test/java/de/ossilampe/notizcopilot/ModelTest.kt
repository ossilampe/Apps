package de.ossilampe.notizcopilot

import de.ossilampe.notizcopilot.data.*
import de.ossilampe.notizcopilot.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ModelTest {
    @Test fun `http nur im Heimnetz`() {
        listOf("192.168.1.10:8098", "10.0.2.2:8200", "nas:8098", "nas.local").forEach { assertEquals(it, "http", serverUrl(it)!!.scheme) }
        assertEquals("https", serverUrl("notiz.example.com")!!.scheme)
        listOf("http://example.com", "http://8.8.8.8", "http://192.168.1.2.example.com").forEach { assertFalse(it, isHomeNetwork(serverUrl(it)!!)) }
        assertNull(serverUrl("ht tp://"))
    }

    @Test fun versionen() {
        assertTrue(versionAtLeast("1.6.0", "1.6.0")); assertTrue(versionAtLeast("1.10", "1.6.0")); assertTrue(versionAtLeast("2.0.0-beta", "1.6.0"))
        assertFalse(versionAtLeast("1.5.9", "1.6.0")); assertFalse(versionAtLeast("", "1.6.0"))
    }

    @Test fun `Termin bis Mitternacht zählt nicht am nächsten Tag`() {
        val n = Note(1, "termin")
        assertEquals("2027-01-31", Event(n, "2027-01-31T20:00", "2027-02-01T00:00").lastDay)
        assertEquals("2027-02-01", Event(n, "2027-01-31T20:00", "2027-02-01T06:00").lastDay)
    }

    @Test fun `Markdown wird in Blöcke zerlegt`() {
        val b = markdown("# Titel\nText **fett**\nzweite Zeile\n\n- [x] fertig\n  - innen\n1. eins\n> Zitat\n```\n# Code\n```\n---")
        assertEquals(listOf(Block.Heading(1, "Titel"), Block.Paragraph("Text **fett**\nzweite Zeile"), Block.Bullet(0, "☑", "fertig"), Block.Bullet(1, "•", "innen"),
            Block.Bullet(0, "1.", "eins"), Block.Quote("Zitat"), Block.Code("# Code"), Block.Rule), b)
        val links = mutableListOf<String>()
        fun text(s: String) = inline(s, androidx.compose.ui.graphics.Color.Black) { links += it }
        assertEquals("fett und kursiv, Seite", text("**fett** und *kursiv*, [Seite](https://a.de)").text)
        assertEquals(1, text("[Seite](https://a.de)").getLinkAnnotations(0, 5).size)
        assertEquals("Skripte werden nie anklickbar", 0, text("[böse](javascript:alert)").getLinkAnnotations(0, 4).size)
        assertEquals("datei_name_x bleibt 2 * 3 * 4", text("datei_name_x bleibt 2 * 3 * 4").text)
    }

    @Test fun `Entwurf übersteht das Beenden`() {
        val n = Note(3, "todo", "Haus", items = listOf(Item("a", "Rufen", due = "2027-01-01", star = true)), rev = 4)
        val d = Draft(n.copy(title = "Neu"), n, Tool.TODO, 9)
        assertEquals(d, Draft.parse(d.toJson())); assertTrue(d.dirty)
    }

    @Test fun `Adresse bekommt den passenden Vorsatz`() {
        assertEquals("https://example.com/a", fullUrl(" example.com/a ")); assertEquals("http://192.168.1.5:80/x", fullUrl("192.168.1.5:80/x")); assertEquals("http://a.de", fullUrl("http://a.de"))
    }

    @Test fun `lange vorhandene Texte werden nie gekürzt`() {
        assertEquals("abcdef", limit("abcdef", "abcdefg", 3)); assertEquals("abcde", limit("abcdef", "abcde", 3)); assertEquals("abc", limit("ab", "abcd", 3))
    }

    @Test fun `Zeitraum nimmt mehrtägige Termine mit und lässt die Nachbarn weg`() {
        fun e(id: Int, at: String, till: String) = Event(Note(id, "termin"), at, till)
        val l = listOf(e(1, "2026-12-27T20:00", "2026-12-28T00:00"), e(2, "2026-12-27T20:00", "2026-12-28T02:00"), e(3, "2027-01-03T23:00", "2027-01-04T01:00"), e(4, "2027-01-04T00:00", "2027-01-04T01:00"))
        val monday = java.time.LocalDate.parse("2026-12-28")
        assertEquals(listOf(2, 3), l.between(monday, monday.plusDays(7)).map { it.note.id })
        assertEquals(listOf(2), l.between(monday, monday.plusDays(1)).map { it.note.id })
    }

    @Test fun vorschautextOhneAuszeichnung() {
        assertEquals("Titel\nMit fett und kursiv, 3 * 4 * 5\n☑ fertig\n☐ offen", de.ossilampe.notizcopilot.ui.plain("# Titel\nMit **fett** und *kursiv*, 3 * 4 * 5\n- [x] fertig\n- [ ] offen"))
    }
}
