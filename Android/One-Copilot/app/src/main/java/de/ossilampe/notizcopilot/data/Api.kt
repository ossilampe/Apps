package de.ossilampe.notizcopilot.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Fehler mit dem Kennwort des Servers (zum Beispiel „veraltet“) oder einem eigenen, siehe [Failure.Companion]. */
class Failure(val code: String, cause: Throwable? = null) : Exception(code, cause) {
    /** Der Server war nicht zu erreichen, oder unter seiner Adresse antwortet gerade etwas anderes. */
    val offline get() = code == NET || code == NO_SERVER

    companion object {
        const val NET = "netz"
        const val NO_SERVER = "kein_server"
        const val LOGIN = "nicht_angemeldet"
        const val OLD = "server_alt"
        const val ADDRESS = "adresse"
        const val HTTPS = "https_noetig"
        const val SERVER = "server_fehler"
        const val STALE = "veraltet"
        const val STORAGE = "speicher"
    }
}

const val MIN_SERVER = "1.6.0"

/** Adresse mit http:// oder https://. Ohne Vorsatz: im Heimnetz http, sonst https. */
fun serverUrl(text: String): HttpUrl? {
    val t = text.trim().trimEnd('/')
    if ("://" in t) return t.toHttpUrlOrNull()
    val local = "http://$t".toHttpUrlOrNull() ?: return null
    return if (isHomeNetwork(local)) local else "https://$t".toHttpUrlOrNull()
}

/** Unverschlüsseltes http:// ist nur für Adressen erlaubt, die im Heimnetz oder VPN liegen. */
fun isHomeNetwork(u: HttpUrl): Boolean {
    val ip = Regex("(\\d+)\\.(\\d+)\\.\\d+\\.\\d+").matchEntire(u.host)?.groupValues
    if (ip != null) {
        val a = ip[1].toInt(); val b = ip[2].toInt()
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
    }
    return ':' !in u.host && ('.' !in u.host || listOf(".local", ".lan", ".home.arpa", ".fritz.box", ".internal").any { u.host.endsWith(it) })
}

fun versionAtLeast(version: String, min: String): Boolean {
    fun parts(v: String) = v.split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 } + listOf(0, 0, 0)
    return parts(version).zip(parts(min)).firstOrNull { it.first != it.second }?.let { it.first > it.second } ?: true
}

/** Spricht mit dem Container. Alle Aufrufe blockieren und gehören auf einen Hintergrund-Thread. */
class Api(private val base: HttpUrl, private val token: String? = null, private val http: OkHttpClient = client) {
    init { if (!base.isHttps && !isHomeNetwork(base)) throw Failure(Failure.HTTPS) }

    /** Prüft ohne Token, ob hier wirklich der eigene Server antwortet. Erst danach darf der Token gesendet werden. */
    fun status() {
        val s = try { JSONObject(call("GET", "status", auth = false)) } catch (e: JSONException) { throw Failure(Failure.NO_SERVER, e) }
        if (s.optString("name") != "Notiz-Copilot") throw Failure(Failure.NO_SERVER)
        if (!versionAtLeast(s.optString("version"), MIN_SERVER)) throw Failure(Failure.OLD)
    }

    fun obj(path: String, method: String = "GET", body: JSONObject? = null, vararg query: Pair<String, String>): JSONObject = json { JSONObject(call(method, path, body, query = query)) }
    fun list(path: String, vararg query: Pair<String, String>): JSONArray = json { JSONArray(call("GET", path, query = query)) }

    fun bytes(path: String): ByteArray = send(request("GET", path, null, true, emptyArray())) { it.body.bytes() }

    private fun <T> json(read: () -> T): T = try { read() } catch (e: JSONException) { throw Failure(Failure.NO_SERVER, e) }

    private fun call(method: String, path: String, body: JSONObject? = null, auth: Boolean = true, query: Array<out Pair<String, String>> = emptyArray()) =
        send(request(method, path, body, auth, query)) { it.body.string() }

    private fun request(method: String, path: String, body: JSONObject?, auth: Boolean, query: Array<out Pair<String, String>>): Request {
        val url = base.newBuilder().addPathSegments("api/v1/$path").apply { query.forEach { addQueryParameter(it.first, it.second) } }.build()
        val data = if (method == "GET") null else (body?.toString() ?: "").toRequestBody("application/json".toMediaType())
        return Request.Builder().url(url).method(method, data).apply { if (auth && token != null) header("Authorization", "Bearer $token") }.build()
    }

    private fun <T> send(r: Request, read: (okhttp3.Response) -> T): T = try {
        // Schreibende Aufrufe nie von selbst wiederholen, sonst entstünde ein Eintrag womöglich doppelt
        (if (r.method == "GET") http else http.newBuilder().retryOnConnectionFailure(false).build()).newCall(r).execute().use { a ->
            if (a.isSuccessful) read(a) else throw failure(a.code, runCatching { a.body.string() }.getOrDefault(""))
        }
    } catch (e: IOException) { throw Failure(Failure.NET, e) }

    private fun failure(status: Int, text: String): Failure {
        val detail = runCatching { JSONObject(text).opt("detail") as? String }.getOrNull()
        return Failure(when {
            detail != null -> detail
            status == 422 -> "eingabe"
            status in 502..504 -> Failure.NET
            status >= 500 -> Failure.SERVER
            else -> Failure.NO_SERVER
        })
    }

    companion object {
        // Keine Weiterleitungen: Der Token geht nur an die eingetragene Adresse
        val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    }
}
