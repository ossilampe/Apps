package de.ossilampe.bauteile.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import de.ossilampe.bauteile.R
import java.io.ByteArrayOutputStream
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject

/** Spielt für die Demo eine Part-DB mit erfundenen Bauteilen. So läuft die App durch denselben Code wie mit einem echten Server. */
class DemoServer(private val context: Context) : Interceptor {
    private class Group(val id: Int, val name: String, val parent: Group? = null, val picture: String? = null) {
        val path: String get() = parent?.let { "${it.path} → $name" } ?: name
        fun within(top: Int): Boolean = id == top || parent?.within(top) == true
    }
    private class DemoLot(val id: Int, val place: Group, var amount: Double)
    private class DemoPart(val id: Int, val name: String, val text: String, val category: Group, val footprint: Group, val minimum: Int,
        val picture: String, val lots: List<DemoLot>, val values: List<Triple<String, Double, String>>)

    private fun s(id: Int, vararg args: Any = arrayOf("")) = context.getString(id, *args)

    private val cabinets = listOf("A", "B").mapIndexed { i, n -> Group(i + 1, s(R.string.demo_cabinet, n)) }
    private val drawers = (1..8).map { Group(it + 2, s(R.string.demo_drawer, "${"AB"[(it - 1) / 4]}${(it - 1) % 4 + 1}"), cabinets[(it - 1) / 4]) }
    private val semi = Group(1, s(R.string.demo_semiconductors))
    private val passive = Group(2, s(R.string.demo_passive))
    private val transistors = Group(3, s(R.string.demo_transistors), semi)
    private val regulators = Group(4, s(R.string.demo_regulators), semi)
    private val leds = Group(5, s(R.string.demo_leds), semi)
    private val to92 = Group(1, "TO-92", picture = "to92")
    private val sot23 = Group(2, "SOT-23", picture = "sot23")
    private val to220 = Group(3, "TO-220", picture = "to220")
    private val axial = Group(4, "0207", picture = "resistor")
    private val round = Group(5, "5 mm", picture = "led")
    private val radial = Group(6, "RM 5", picture = "capacitor")
    private val maker = Group(1, "Example Parts")
    private val groups = mapOf(
        "categories" to listOf(semi, passive, transistors, regulators, leds), "storage_locations" to cabinets + drawers,
        "footprints" to listOf(to92, sot23, to220, axial, round, radial), "manufacturers" to listOf(maker),
    )
    private val volts = s(R.string.demo_voltage)
    private val amps = s(R.string.demo_current)
    private val resistor = s(R.string.demo_resistor_text)

    private val parts = listOf(
        part(1, "BC547B", s(R.string.demo_npn), transistors, to92, 20, listOf(2 to 84), Triple(volts, 45.0, "V"), Triple(amps, 100.0, "mA")),
        part(2, "BC547C", s(R.string.demo_npn), transistors, to92, 20, listOf(3 to 6), Triple(volts, 45.0, "V"), Triple(amps, 100.0, "mA")),
        part(3, "BC847B", s(R.string.demo_npn), transistors, sot23, 0, listOf(1 to 210, 5 to 40), Triple(volts, 45.0, "V"), Triple(amps, 100.0, "mA")),
        part(4, "LM7805", s(R.string.demo_7805), regulators, to220, 5, listOf(4 to 12), Triple(volts, 5.0, "V"), Triple(amps, 1.5, "A")),
        part(5, "LED 5 mm", s(R.string.demo_led), leds, round, 0, listOf(6 to 63)),
        part(6, s(R.string.demo_resistor, "220 Ω"), resistor, passive, axial, 0, listOf(0 to 150)),
        part(7, s(R.string.demo_resistor, "4,7 kΩ"), resistor, passive, axial, 50, listOf(0 to 35)),
        part(8, s(R.string.demo_resistor, "10 kΩ"), resistor, passive, axial, 0, listOf(0 to 320)),
        part(9, s(R.string.demo_capacitor), s(R.string.demo_capacitor_text), passive, radial, 0, listOf(5 to 95), Triple(volts, 50.0, "V")),
    )

    private fun part(id: Int, name: String, text: String, category: Group, footprint: Group, minimum: Int, lots: List<Pair<Int, Int>>, vararg values: Triple<String, Double, String>) =
        DemoPart(id, name, text, category, footprint, minimum, footprint.picture!!,
            lots.mapIndexed { i, (drawer, amount) -> DemoLot(id * 10 + i, drawers[drawer], amount.toDouble()) }, values.toList())

    private fun picture(name: String) = JSONObject().put("id", 1).put("name", name).put("picture", true)
        .put("internal_path", "/media/$name.png").put("thumbnail_url", "/media/$name.png")

    private fun json(g: Group) = JSONObject().put("id", g.id).put("name", g.name).put("full_path", g.path)
        .put("parent", g.parent?.let { "/api/x/${it.id}" }).put("master_picture_attachment", g.picture?.let(::picture))

    private fun json(l: DemoLot) = JSONObject().put("id", l.id).put("amount", l.amount).put("storage_location", json(l.place))

    private fun json(p: DemoPart) = JSONObject().put("id", p.id).put("name", p.name).put("description", p.text)
        .put("category", json(p.category)).put("footprint", json(p.footprint)).put("manufacturer", json(maker))
        .put("minamount", p.minimum).put("total_instock", p.lots.sumOf { it.amount }).put("partLots", JSONArray(p.lots.map(::json)))
        .put("master_picture_attachment", picture(p.picture))
        .put("attachments", JSONArray(if (p.values.isEmpty()) listOf() else listOf(JSONObject().put("id", 2).put("name", s(R.string.demo_datasheet, p.name)).put("picture", false).put("internal_path", "/media/${p.id}.pdf"))))
        .put("parameters", JSONArray(p.values.map { (n, v, u) -> JSONObject().put("name", n).put("value_typical", v).put("unit", u) }))

    override fun intercept(chain: Interceptor.Chain): Response {
        val r = chain.request()
        val name = r.url.pathSegments.last()
        return when {
            name.endsWith(".png") -> answer(r, draw(name.removeSuffix(".png")), "image/png")
            name.endsWith(".pdf") -> answer(r, pdf(name.removeSuffix(".pdf")), "application/pdf")
            else -> synchronized(this) { api(r) }?.let { answer(r, it.toString().toByteArray(), "application/json") } ?: answer(r, "{}".toByteArray(), "application/json", 404)
        }
    }

    private fun api(r: Request): Any? {
        val (type, id) = r.url.pathSegments.drop(1).let { it[0] to it.getOrNull(1) }
        fun q(key: String) = r.url.queryParameter(key)
        val page = q("page")?.toInt() ?: 1; val size = q("itemsPerPage")?.toInt() ?: 30
        fun list(all: List<JSONObject>) = JSONArray(all.drop((page - 1) * size).take(size))
        if (type == "tokens") return JSONObject().put("level", 2)
        groups[type]?.let { all -> return if (id == null) list(all.map(::json)) else all.find { "${it.id}" == id }?.let(::json) }
        if (type == "part_lots") {
            if (id == null) return JSONArray()
            val part = parts.find { p -> p.lots.any { "${it.id}" == id } } ?: return null
            val lot = part.lots.first { "${it.id}" == id }
            if (r.method == "PATCH") lot.amount = JSONObject(Buffer().also { r.body!!.writeTo(it) }.readUtf8()).getDouble("amount")
            return json(lot).put("part", JSONObject().put("id", part.id).put("name", part.name))
        }
        if (type != "parts") return null
        if (id != null) return parts.find { "${it.id}" == id }?.let(::json)
        if (q("ipn") != null || q("comment") != null || q("tags") != null) return JSONArray()
        fun like(value: String, pattern: String?) = pattern == null || Regex(pattern.split("%").joinToString(".*") { Regex.escape(it) }, RegexOption.IGNORE_CASE).matches(value)
        fun inside(g: Group, filter: String?) = filter == null || g.within(filter.trimEnd('+').toInt())
        return list(parts.filter { p ->
            like(p.name, q("name")) && like(p.name, q("manufacturer_product_number")) && like(p.text, q("description")) &&
                inside(p.category, q("category")) && inside(p.footprint, q("footprint")) && inside(maker, q("manufacturer")) &&
                p.lots.any { inside(it.place, q("storage_location")) } && (q("minamount[gt]") == null || p.minimum > 0)
        }.sortedBy { it.name }.map(::json))
    }

    private fun answer(r: Request, body: ByteArray, type: String, code: Int = 200) = Response.Builder().request(r).protocol(Protocol.HTTP_1_1)
        .code(code).message("Demo").body(body.toResponseBody(type.toMediaType())).build()

    /** Einfache eigene Zeichnungen, damit keine fremden Bilder nötig sind. */
    private fun draw(name: String): ByteArray {
        val bitmap = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap).apply { drawColor(Color.WHITE) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun box(color: Long, l: Int, t: Int, r: Int, b: Int, round: Float = 0f) { p.color = color.toInt(); c.drawRoundRect(RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()), round, round, p) }
        val metal = 0xFFB4B8BE; val black = 0xFF2B2B2E
        when (name) {
            "to92" -> { listOf(200, 236, 272).forEach { box(metal, it, 190, it + 9, 340) }; box(black, 170, 50, 310, 200, 24f); box(0xFF3C3C40, 170, 110, 310, 200) }
            "to220" -> { listOf(188, 234, 280).forEach { box(metal, it, 230, it + 13, 345) }; box(metal, 160, 20, 320, 110, 6f); p.color = Color.WHITE; c.drawCircle(240f, 58f, 20f, p); box(black, 160, 100, 320, 240, 6f) }
            "sot23" -> { box(metal, 228, 70, 252, 120); listOf(165, 291).forEach { box(metal, it, 230, it + 24, 285) }; box(black, 140, 110, 340, 240, 8f) }
            "resistor" -> { box(metal, 30, 176, 450, 184); box(0xFF6FA8C9, 130, 140, 350, 220, 34f); listOf(0xFFC0392B, 0xFF7D3C98, 0xFF1C1C1C, 0xFF6E3B1E).forEachIndexed { i, x -> box(x, 170 + i * 40, 142, 186 + i * 40, 218) } }
            "led" -> { box(metal, 212, 220, 221, 345); box(metal, 259, 220, 268, 320); box(0xFFF5C400, 180, 60, 300, 230, 60f); box(0xFFE0AE00, 168, 205, 312, 232, 8f) }
            else -> { box(metal, 200, 200, 208, 345); box(metal, 272, 200, 280, 345); box(0xFFD9822B, 160, 70, 320, 215, 70f) }
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun pdf(id: String): ByteArray {
        val part = parts.find { "${it.id}" == id }
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f }
        page.canvas.drawText(part?.name.orEmpty(), 50f, 80f, p)
        p.textSize = 14f
        page.canvas.drawText(part?.text.orEmpty(), 50f, 110f, p)
        page.canvas.drawText(s(R.string.demo_active), 50f, 140f, p)
        doc.finishPage(page)
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }
}
