package de.ossilampe.notizcopilot.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Der gespeicherte Stand für die Anzeige ohne Verbindung. Ein Abgleich ersetzt ihn in einer einzigen Transaktion:
 * Er gilt entweder ganz oder gar nicht, auch wenn die App mittendrin beendet wird.
 */
class Store(context: Context, name: String? = "notizen.db") : SQLiteOpenHelper(context, name, null, 1) {
    init { setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE icons(hash TEXT PRIMARY KEY, data BLOB NOT NULL)")
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    /** Liest auch Texte, die größer sind als das Lesefenster von Android (2 MB), sonst käme die App nie mehr hoch. */
    private fun long(table: String, column: String, key: String, id: String): String {
        val out = StringBuilder()
        while (true) {
            val part = readableDatabase.rawQuery("SELECT substr($column,${out.codePointCount(0, out.length) + 1},$PART) FROM $table WHERE $key=?", arrayOf(id))
                .use { if (it.moveToFirst()) it.getString(0) else "" }
            out.append(part)
            if (part.codePointCount(0, part.length) < PART) return out.toString()
        }
    }

    private fun rows(): Map<Int, String> {
        val big = mutableListOf<Int>()
        val out = mutableMapOf<Int, String>()
        readableDatabase.rawQuery("SELECT id, CASE WHEN length(json)<$PART THEN json END FROM notes", null).use { c ->
            while (c.moveToNext()) if (c.isNull(1)) big += c.getInt(0) else out[c.getInt(0)] = c.getString(1)
        }
        big.forEach { out[it] = long("notes", "json", "id", "$it") }
        return out
    }

    fun load(): Snapshot {
        val m = meta("stand")?.let(::JSONObject) ?: return Snapshot()
        return Snapshot(rows().values.map { Note.parse(JSONObject(it)) },
            m.getJSONArray("categories").objects().map(::category), m.getJSONArray("calendars").objects().map(::calendar),
            m.getJSONArray("occurrences").let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { Occurrence(it.getInt(0), it.getString(1), it.getString(2)) } } },
            m.getJSONObject("prefs").toString(), m.long("synced"), m.text("eventsUntil"),
            m.optJSONArray("listed")?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.getInt(it) } }.orEmpty())
    }

    private fun head(s: Snapshot) = JSONObject().put("prefs", JSONObject(s.prefs)).put("synced", s.synced ?: JSONObject.NULL).put("eventsUntil", s.eventsUntil ?: JSONObject.NULL).put("listed", JSONArray(s.listed))
        .put("categories", JSONArray(s.categories.map { JSONObject().put("id", it.id).put("tool", it.tool).put("name", it.name).put("color", it.color) }))
        .put("calendars", JSONArray(s.calendars.map { JSONObject().put("id", it.id).put("tool", it.tool).put("name", it.name).put("color", it.color).put("readonly", it.readonly).put("sync_error", it.syncError) }))
        .put("occurrences", JSONArray(s.occurrences.map { JSONArray(listOf(it.note, it.at, it.till)) })).toString()

    /** Macht den gespeicherten Stand gleich [s]. */
    fun replace(s: Snapshot) = transaction { db ->
        val old = rows()
        val ids = s.notes.mapTo(HashSet()) { it.id }
        old.keys.filter { it !in ids }.forEach { db.delete("notes", "id=?", arrayOf("$it")) }
        s.notes.forEach { n -> n.toJson().toString().let { if (old[n.id] != it) db.put("notes", "id" to n.id, "json" to it) } }
        db.put("meta", "key" to "stand", "value" to head(s))
        val used = s.notes.mapTo(HashSet()) { it.icon }
        icons().filter { it !in used }.forEach { db.delete("icons", "hash=?", arrayOf(it)) }
    }

    fun clear() = transaction { db -> listOf("notes", "icons", "meta").forEach { db.delete(it, null, null) } }

    fun icons(): Set<String> = readableDatabase.rawQuery("SELECT hash FROM icons", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
    fun icon(hash: String): ByteArray? = readableDatabase.rawQuery("SELECT data FROM icons WHERE hash=?", arrayOf(hash)).use { if (it.moveToFirst()) it.getBlob(0) else null }
    fun putIcon(hash: String, data: ByteArray) = writableDatabase.put("icons", "hash" to hash, "data" to data)

    /** Angefangene Bearbeitung, damit sie auch dann nicht verloren geht, wenn Android die App im Hintergrund beendet. */
    var draft: String?
        get() = meta("entwurf")
        set(v) { if (v == null) writableDatabase.delete("meta", "key='entwurf'", null) else writableDatabase.put("meta", "key" to "entwurf", "value" to v) }

    var ticks: Ticks
        get() = meta("haken")?.let(::JSONArray)?.objects()?.associate { (it.getInt("note") to it.getString("item")) to it.getBoolean("done") }.orEmpty()
        set(v) { if (v.isEmpty()) writableDatabase.delete("meta", "key='haken'", null) else writableDatabase.put("meta", "key" to "haken", "value" to JSONArray(v.map { (k, done) -> JSONObject().put("note", k.first).put("item", k.second).put("done", done) })) }

    /** Auf diesem Handy aus „Schon einmal gekauft“ entfernte Artikel. */
    var hidden: Set<String>
        get() = meta("ausgeblendet")?.let(::JSONArray)?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } }.orEmpty()
        set(v) = writableDatabase.put("meta", "key" to "ausgeblendet", "value" to JSONArray(v))

    private fun meta(key: String): String? = long("meta", "value", "key", key).ifEmpty { null }

    private fun transaction(block: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try { block(db); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    private fun SQLiteDatabase.put(table: String, vararg values: Pair<String, Any>) {
        val v = ContentValues().apply { values.forEach { (k, x) -> when (x) { is Int -> put(k, x); is ByteArray -> put(k, x); else -> put(k, x.toString()) } } }
        if (insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE) < 0) throw android.database.SQLException("$table: Speichern fehlgeschlagen")
    }

    private companion object { const val PART = 300_000 }
}

fun category(o: JSONObject) = Category(o.getInt("id"), o.getString("tool"), o.getString("name"), o.getString("color"))
fun calendar(o: JSONObject) = Calendar(o.getInt("id"), o.getString("tool"), o.getString("name"), o.getString("color"),
    when (val r = o.opt("readonly")) { is Boolean -> r; is Number -> r.toInt() != 0; else -> false }, o.text("sync_error").orEmpty())
