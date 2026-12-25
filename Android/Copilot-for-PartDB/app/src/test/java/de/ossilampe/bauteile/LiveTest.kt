package de.ossilampe.bauteile

import de.ossilampe.bauteile.data.Kind
import de.ossilampe.bauteile.data.PartDb
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Liest aus einer echten Part-DB, ändert nichts. Läuft nur, wenn PARTDB_URL und PARTDB_TOKEN gesetzt sind. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTest {
    @Test fun `Echte Part-DB wird richtig gelesen`() = runBlocking {
        val url = System.getenv("PARTDB_URL"); val token = System.getenv("PARTDB_TOKEN")
        assumeTrue(url != null && token != null)
        val db = PartDb(url!!, token!!, null)
        println("LIVE schreiben erlaubt: ${db.check()}")
        val page = db.parts(1)
        assertTrue(page.parts.isNotEmpty() && page.parts.all { it.id > 0 && it.name.isNotEmpty() })
        val first = page.parts.first()
        assertEquals(first.name, db.part(first.id).name)
        assertTrue(db.search(first.name).parts.any { it.id == first.id })
        println("LIVE niedriger Bestand: ${db.lowStock().size}")
        Kind.entries.forEach { k ->
            val all = db.groups(k); val ids = all.map { it.id }.toSet()
            println("LIVE ${k.label}: ${all.size}, oberste Ebene ${all.count { it.parentId == null }}, mit Bild ${all.count { it.thumb != null }}")
            assertTrue(all.all { it.parentId == null || it.parentId in ids })
            assertEquals(all.count { "→" in it.path }, all.count { it.parentId != null })
        }
        val place = page.parts.firstNotNullOf { p -> p.lots.firstNotNullOfOrNull { it.location } }
        assertTrue(db.partsOf(Kind.LOCATION, place.id, 1).parts.isNotEmpty())
        val lot = page.parts.first { it.lots.isNotEmpty() }
        assertEquals(lot.id, db.partIdOfLot(lot.lots.first().id))
        val thumb = db.groups(Kind.FOOTPRINT).firstNotNullOf { it.thumb }
        assertNotNull(db.image(thumb))
    }
}
