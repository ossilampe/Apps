package de.ossilampe.bauteile.data

import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import de.ossilampe.bauteile.R
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Fehler mit einer Meldung, die direkt angezeigt werden kann. */
class PartDbException(val text: Txt, val status: Int = 0) : IOException("Part-DB $status") {
    constructor(@StringRes id: Int, status: Int = 0) : this(Txt(id), status)
}

/** Eingetippte Adresse ohne Schrägstrich am Ende; https wird ergänzt. Null, wenn sie ungültig ist. */
fun serverUrl(text: String): String? =
    text.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }.takeIf { it.toHttpUrlOrNull() != null }

/** Unverschlüsseltes http:// ist nur für Adressen erlaubt, die im Heimnetz oder VPN liegen. */
fun isHomeNetwork(u: HttpUrl): Boolean {
    val ip = Regex("(\\d+)\\.(\\d+)\\.\\d+\\.\\d+").matchEntire(u.host)?.groupValues
    if (ip != null) {
        val a = ip[1].toInt(); val b = ip[2].toInt()
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
    }
    return ':' !in u.host && ('.' !in u.host || listOf(".local", ".lan", ".home.arpa", ".fritz.box", ".internal").any { u.host.endsWith(it) })
}

enum class Kind(@StringRes val label: Int, val path: String, val filter: String) {
    CATEGORY(R.string.categories, "categories", "category"),
    LOCATION(R.string.locations, "storage_locations", "storage_location"),
    MANUFACTURER(R.string.manufacturers, "manufacturers", "manufacturer"),
    FOOTPRINT(R.string.footprints, "footprints", "footprint"),
}

data class PartPage(val parts: List<Part>, val nextPage: Int?)

data class SearchResult(val parts: List<Part>, val more: Boolean)

sealed interface Change {
    data class Take(val amount: Double) : Change
    data class Put(val amount: Double) : Change
    /** Gezählter Bestand, für Lagerbestände mit unbekannter Menge. */
    data class Count(val amount: Double) : Change
}

/** [demo] beantwortet statt eines Servers alle Anfragen. */
class PartDb(server: String, private val token: String, cacheDir: File?, demo: Interceptor? = null) {
    val base: HttpUrl = server.trimEnd('/').plus("/").toHttpUrl()

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        // Kein stiller Wechsel zwischen https und http, sonst ginge der Token ungeschützt weiter
        .followSslRedirects(false)
        .apply { if (cacheDir != null) cache(Cache(File(cacheDir, "http"), 50L * 1024 * 1024)) }
        .addInterceptor { chain ->
            val r = chain.request()
            // Der Token geht nur an den eigenen Server, nie an fremde Bild- oder Datenblattadressen
            chain.proceed(if (isOwn(r.url)) r.newBuilder().header("Authorization", "Bearer $token").build() else r)
        }.apply { demo?.let(::addInterceptor) }.build()

    private fun isOwn(u: HttpUrl) = u.scheme == base.scheme && u.host == base.host && u.port == base.port

    fun resolve(url: String): HttpUrl? = base.resolve(url)

    // ---- Lesen ----

    /** Prüft Adresse und Token. Ergebnis: true, wenn der Token auch schreiben darf. */
    suspend fun check(): Boolean {
        val level = JSONObject(get("tokens/current")).optInt("level", 1)
        get("parts", "itemsPerPage" to "1")
        return level >= 2
    }

    suspend fun search(text: String): SearchResult = coroutineScope {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return@coroutineScope SearchResult(emptyList(), false)
        val like = words.joinToString("%", "%", "%", transform = ::escapeLike)
        // Part-DB verknüpft mehrere Filter mit UND, daher je Feld eine Anfrage
        val hits = listOf("name", "manufacturer_product_number", "ipn", "description", "comment")
            .map { field -> async { parts(1, field to like).parts } }.awaitAll()
        val tagged = parts(1, "tags" to text.trim()).parts
        SearchResult(rank(hits + listOf(tagged), text), hits.any { it.size >= PAGE })
    }

    suspend fun parts(page: Int, vararg filter: Pair<String, String>): PartPage {
        val list = array(get("parts", "itemsPerPage" to "$PAGE", "page" to "$page", "order[name]" to "asc", *filter)).map(::parsePart)
        return PartPage(list.distinctBy { it.id }, if (list.size >= PAGE) page + 1 else null)
    }

    /** Bauteile einer Gruppe samt aller Untergruppen. */
    suspend fun partsOf(kind: Kind, id: Int, page: Int) = parts(page, kind.filter to "$id++")

    suspend fun lowStock(): List<Part> {
        val all = mutableListOf<Part>()
        var page: Int? = 1
        while (page != null) parts(page, "minamount[gt]" to "0").let { all += it.parts; page = it.nextPage }
        return all.filter { it.low }.distinctBy { it.id }
    }

    suspend fun part(id: Int): Part = parsePart(JSONObject(get("parts/$id")))

    suspend fun groups(kind: Kind): List<Ref> {
        val all = LinkedHashMap<Int, Ref>()
        var page = 1
        while (true) {
            val list = array(get(kind.path, "itemsPerPage" to "200", "page" to "$page", "order[name]" to "asc")).map(::parseRef)
            // Endet auch dann richtig, wenn der Server weniger Einträge je Seite liefert als gewünscht
            if (list.count { all.put(it.id, it) == null } == 0) return all.values.toList()
            page++
        }
    }

    suspend fun group(kind: Kind, id: Int): Ref = parseRef(JSONObject(get("${kind.path}/$id")))

    suspend fun partIdOfLot(lotId: Int): Int = partIdOf(JSONObject(get("part_lots/$lotId")))

    /** Selbst vergebener Barcode eines Lagerbestands: Bauteil- und Bestandsnummer. */
    suspend fun findUserBarcode(code: String): Pair<Int, Int>? =
        array(get("part_lots", "user_barcode" to escapeLike(code))).firstOrNull { it.str("user_barcode").equals(code, true) }
            ?.let { partIdOf(it) to it.getInt("id") }

    suspend fun findIpn(code: String): Part? = parts(1, "ipn" to escapeLike(code)).parts.firstOrNull { it.ipn.equals(code, true) }

    private fun partIdOf(lot: JSONObject): Int = lot.idOf("part") ?: throw PartDbException(R.string.err_gone)

    // ---- Schreiben ----

    /** Ändert die Menge eines Lagerbestands. Gerechnet wird mit dem aktuellen Stand auf dem Server, nicht mit dem angezeigten. */
    suspend fun change(lotId: Int, change: Change, note: String) {
        val lot = parseLot(JSONObject(get("part_lots/$lotId")))
        if (lot.unknown && change !is Change.Count) throw PartDbException(R.string.err_unknown_amount)
        val new = when (change) {
            is Change.Take -> lot.amount - change.amount
            is Change.Put -> lot.amount + change.amount
            is Change.Count -> change.amount
        }.let { Math.round(it * 1e6) / 1e6 }
        if (new < 0) throw PartDbException(Txt(R.string.err_not_enough, lot.amount.pretty()))
        val body = JSONObject().put("amount", new)
        if (lot.unknown) body.put("instock_unknown", false)
        val url = url("part_lots/$lotId", "_comment" to listOf(note.trim(), "App").filter { it.isNotEmpty() }.joinToString(" – "))
        try {
            call(Request.Builder().url(url).patch(body.toString().toRequestBody("application/merge-patch+json".toMediaType())))
        } catch (e: PartDbException) {
            throw if (e.status == 403) PartDbException(R.string.err_write, 403)
            else if (e.status == 0) PartDbException(R.string.err_unsure)
            else e
        }
    }

    // ---- Dateien ----

    /** Lädt ein Bild; null, wenn es keins gibt. Blockiert, im IO-Dispatcher aufrufen. */
    fun image(url: String): ByteArray? = runCatching {
        val u = resolve(url)!!
        if (!u.isHttps && !isOwn(u)) return null
        http.newCall(Request.Builder().url(u).build()).execute().use { r ->
            if (!r.isSuccessful || r.body.contentLength() > 10_000_000) null else r.body.bytes()
        }
    }.getOrNull()

    /** Lädt eine auf dem Server gespeicherte Datei in [dir] und liefert sie samt Dateityp. */
    suspend fun download(url: String, name: String, dir: File): Pair<File, String> = withContext(Dispatchers.IO) {
        val u = resolve(url)?.takeIf(::isOwn) ?: throw PartDbException(R.string.err_file)
        io {
            http.newCall(Request.Builder().url(u).build()).execute().use { r ->
                val type = r.body.contentType()
                if (!r.isSuccessful || type?.subtype == "html") throw PartDbException(R.string.err_file, r.code)
                dir.deleteRecursively(); dir.mkdirs()
                val source = r.body.source()
                val pdf = source.request(4) && source.buffer[0] == '%'.code.toByte() && source.buffer.snapshot(4).utf8() == "%PDF"
                val mime = if (pdf) "application/pdf" else type?.let { "${it.type}/${it.subtype}" } ?: "*/*"
                // Die Adresse endet meist auf „view“, der echte Dateiname steht dann im Kopf der Antwort
                val original = r.header("Content-Disposition").orEmpty().substringAfterLast("filename=", "").trim('"', ' ')
                val map = MimeTypeMap.getSingleton()
                val ext = if (pdf) "pdf" else original.substringAfterLast('.', "").ifEmpty { u.pathSegments.last().substringAfterLast('.', "") }
                    .ifEmpty { map.getExtensionFromMimeType(mime).orEmpty() }.lowercase().filter { it.isLetterOrDigit() }.take(5)
                val file = File(dir, name.replace(Regex("[^\\p{L}\\p{N} _-]"), "_").take(60).ifBlank { "Part-DB" } + if (ext.isEmpty()) "" else ".$ext")
                file.outputStream().use { out -> source.inputStream().copyTo(out) }
                // Manche Server liefern nur „octet-stream“, damit fände Android keine passende App
                file to (mime.takeIf { it != "application/octet-stream" && it != "*/*" } ?: map.getMimeTypeFromExtension(ext) ?: "*/*")
            }
        }
    }

    // ---- HTTP ----

    private fun url(path: String, vararg query: Pair<String, String>): HttpUrl = base.newBuilder().addPathSegments("api/$path")
        .apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    private suspend fun get(path: String, vararg query: Pair<String, String>): String =
        call(Request.Builder().url(url(path, *query)).cacheControl(CacheControl.Builder().noStore().build()))

    private suspend fun call(request: Request.Builder): String = withContext(Dispatchers.IO) {
        io {
            http.newCall(request.header("Accept", "application/json").build()).execute().use { r ->
                val text = r.body.string()
                if (!r.isSuccessful) throw PartDbException(message(r.code, text), r.code)
                if (text.trimStart().firstOrNull() !in listOf('{', '[')) throw PartDbException(R.string.err_no_partdb, r.code)
                text
            }
        }
    }

    private inline fun <T> io(block: () -> T): T = try {
        block()
    } catch (e: PartDbException) {
        throw e
    } catch (_: IOException) {
        throw PartDbException(R.string.err_offline)
    }

    private fun message(code: Int, body: String) = when (code) {
        in 300..399 -> Txt(R.string.err_no_partdb)
        401 -> Txt(R.string.err_token)
        403 -> Txt(R.string.err_rights)
        404 -> Txt(R.string.err_gone)
        else -> Txt(R.string.err_server, code, runCatching { JSONObject(body).str("detail") }.getOrDefault("").take(200))
    }

    companion object {
        const val PAGE = 50

        fun escapeLike(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

        fun array(json: String): List<JSONObject> = JSONArray(json).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

        /** Genaue Namen zuerst, dann Namensanfang, danach in der Reihenfolge der Felder. */
        fun rank(lists: List<List<Part>>, text: String): List<Part> {
            val q = text.trim()
            return lists.flatten().distinctBy { it.id }.sortedBy {
                when { it.name.equals(q, true) -> 0; it.name.startsWith(q, true) -> 1; else -> 2 }
            }
        }
    }
}
