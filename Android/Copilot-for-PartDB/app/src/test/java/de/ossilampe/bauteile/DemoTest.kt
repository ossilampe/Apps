package de.ossilampe.bauteile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.ossilampe.bauteile.data.Change
import de.ossilampe.bauteile.data.DemoServer
import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.PartDb
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DemoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun demo(language: String) = PartDb("https://demo.invalid", "demo", null, DemoServer(context.withLanguage(language)))

    @Test fun `Demo beherrscht alles ohne Netz`() = runBlocking {
        val db = demo("de")
        assertTrue(db.check())
        assertEquals(listOf(1, 2), db.search("bc547").parts.map { it.id })
        assertEquals(listOf(2, 7), db.lowStock().map { it.id }.sorted())
        val part = db.part(1)
        db.change(part.lots.first().id, Change.Take(4.0), "")
        assertEquals(part.total - 4, db.part(1).total, 0.0)
        assertEquals(1, db.partIdOfLot(part.lots.first().id))
        assertNotNull(db.image(part.picture!!.thumb!!))
        Kind.entries.forEach { k -> db.groups(k).forEach { g -> db.partsOf(k, g.id, 1) } }
        // Schrank A enthält alles aus seinen Fächern
        assertTrue(db.partsOf(Kind.LOCATION, 1, 1).parts.size > 4)
        assertEquals(1, db.search("LM7805").parts.size)
        val sheet = db.part(4).documents.single()
        assertTrue(sheet.internal!!.endsWith(".pdf")) // Das PDF selbst zeichnet nur ein echtes Android
        assertTrue(db.part(5).documents.isEmpty())
    }

    @Test fun `Alle Texte lassen sich in jeder Sprache einsetzen`() {
        val ids = R.string::class.java.fields.filter { it.type == Int::class.java }.map { it.name to it.getInt(null) }
        val own = ids.filter { (_, id) -> context.resources.getResourcePackageName(id) == context.packageName }
        val number = setOf("hits", "hits_more", "low_count", "possible_hits", "err_server")
        languages.forEach { (code, _) ->
            val c = context.withLanguage(code)
            own.filter { (n, _) -> n in setOf("app_name", "do_take", "privacy_text", "demo_resistor_text") + number }.forEach { (n, id) ->
                val text = if (n in number) c.getString(id, 5, "x") else c.getString(id, "7", "x")
                assertTrue("$code $n: $text", text.isNotBlank() && "%1" !in text && "%%" !in text)
            }
            assertEquals(7, c.getString(R.string.privacy_text, "a").split("\n\n").size)
        }
        assertEquals("Zoeken", context.withLanguage("nl").getString(R.string.search))
    }
}
