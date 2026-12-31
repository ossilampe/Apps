package de.ossilampe.bauteile.data

import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class Ref(val id: Int, val name: String, val path: String = name, val parentId: Int? = null, val thumb: String? = null)

/** Übergeordnete Gruppen von [ref], die oberste zuerst. */
fun List<Ref>.above(ref: Ref): List<Ref> {
    val byId = associateBy { it.id }
    val seen = mutableSetOf(ref.id)
    return generateSequence(byId[(byId[ref.id] ?: ref).parentId]) { byId[it.parentId] }.takeWhile { seen.add(it.id) }.toList().asReversed()
}

/** Zeile einer Baumliste; [depth] ist die Ebene ab 0. */
data class Node(val ref: Ref, val depth: Int, val hasChildren: Boolean)

/** Fach 2 steht vor Fach 10. */
private val naturalOrder = compareBy<Ref> { r -> r.name.lowercase().replace(Regex("\\d+")) { it.value.trimStart('0').padStart(12, '0') } }

/** Alle Gruppen als Baum, Untergruppen direkt unter ihrer Gruppe. Was unter [closed] liegt, fehlt. */
fun List<Ref>.tree(closed: Set<Int> = emptySet()): List<Node> {
    val ids = mapTo(HashSet()) { it.id }
    val children = sortedWith(naturalOrder).groupBy { r -> r.parentId?.takeIf { it in ids } }
    val rows = mutableListOf<Node>()
    fun add(parent: Int?, depth: Int) {
        children[parent]?.forEach { r ->
            rows += Node(r, depth, r.id in children)
            if (r.id !in closed) add(r.id, depth + 1)
        }
    }
    add(null, 0)
    return rows
}

/** Gruppen, deren Pfad alle Wörter enthält. */
fun List<Ref>.matching(text: String): List<Ref> {
    val words = text.trim().split(Regex("\\s+"))
    return tree().map { it.ref }.filter { r -> words.all { r.path.contains(it, true) } }
}

data class Lot(
    val id: Int, val description: String, val location: Ref?, val amount: Double,
    val unknown: Boolean, val reserved: Double, val needsRefill: Boolean, val expires: String,
) {
    val place get() = location?.name
}

data class Attachment(val id: Int, val name: String, val type: String, val picture: Boolean, val internal: String?, val external: String?, val thumb: String?)

data class Parameter(val name: String, val value: String)

data class Part(
    val id: Int, val name: String, val description: String, val comment: String, val ipn: String, val mpn: String,
    val category: Ref?, val footprint: Ref?, val manufacturer: Ref?, val tags: String,
    val total: Double, val minAmount: Double, val unit: String?, val lots: List<Lot>,
    val picture: Attachment?, val attachments: List<Attachment>, val parameters: List<Parameter>, val productUrl: String,
) {
    val low get() = minAmount > 0 && total < minAmount
    val amountUnknown get() = lots.isNotEmpty() && lots.all { it.unknown }
    /** Dateien und Links zum Öffnen, Bilder zuletzt. */
    val documents get() = attachments.filter { it.internal != null || it.external != null }.sortedBy { it.picture }
    val places get() = lots.mapNotNull { it.place }.distinct().joinToString(", ")
}

/** Zahlen ohne Rundungsreste und überflüssige Nullen, mit dem Dezimalzeichen der gewählten Sprache. */
fun Double.pretty(digits: Int = 4): String = NumberFormat.getNumberInstance(Locale.getDefault()).run {
    isGroupingUsed = false; maximumFractionDigits = digits; roundingMode = RoundingMode.HALF_UP
    format(if (this@pretty == 0.0) 0.0 else this@pretty)
}

fun parseAmount(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

internal fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)
private fun JSONObject.num(key: String): Double = if (isNull(key)) 0.0 else optDouble(key, 0.0)
private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
private fun JSONObject.ref(key: String): Ref? = optJSONObject(key)?.let(::parseRef)

fun parseRef(o: JSONObject): Ref = Ref(o.optInt("id"), o.str("name"), o.str("full_path").ifEmpty { o.str("name") }, o.idOf("parent"),
    o.optJSONObject("master_picture_attachment")?.str("thumbnail_url")?.ifEmpty { null })

/** Verknüpfungen liefert Part-DB je nach Abfrage eingebettet oder als Verweis wie /api/categories/1. */
internal fun JSONObject.idOf(key: String): Int? = optJSONObject(key)?.optInt("id") ?: str(key).substringAfterLast('/').toIntOrNull()

fun parseLot(o: JSONObject) = Lot(
    o.optInt("id"), o.str("description"), o.ref("storage_location"), o.num("amount"), o.optBoolean("instock_unknown"),
    o.num("reserved_amount"), o.optBoolean("needs_refill"), o.str("expiration_date").take(10),
)

private fun parseAttachment(o: JSONObject): Attachment {
    fun url(key: String) = o.str(key).ifEmpty { null }
    val thumb = url("thumbnail_url")
    return Attachment(o.optInt("id"), o.str("name"), o.ref("attachment_type")?.name.orEmpty(), o.optBoolean("picture", thumb != null),
        url("internal_path"), url("external_path") ?: url("media_url").takeIf { url("internal_path") == null }, thumb)
}

private fun parseParameter(o: JSONObject): Parameter {
    val unit = o.str("unit").let { if (it.isEmpty()) "" else " $it" }
    fun v(key: String) = if (o.isNull(key)) null else o.optDouble(key).takeIf { it.isFinite() }?.pretty(12)
    val min = v("value_min"); val typ = v("value_typical"); val max = v("value_max")
    val number = when {
        typ != null -> typ + unit
        min != null && max != null -> "$min … $max$unit"
        min != null -> "≥ $min$unit"
        max != null -> "≤ $max$unit"
        else -> ""
    }
    return Parameter(o.str("name").ifEmpty { o.str("symbol") }, listOf(number, o.str("value_text")).filter { it.isNotEmpty() }.joinToString(" · "))
}

fun parsePart(o: JSONObject): Part {
    val attachments = o.optJSONArray("attachments").objects().map(::parseAttachment)
    val picture = o.optJSONObject("master_picture_attachment")?.let(::parseAttachment)
    return Part(
        id = o.getInt("id"), name = o.str("name"), description = o.str("description"), comment = o.str("comment"),
        ipn = o.str("ipn"), mpn = o.str("manufacturer_product_number"),
        category = o.ref("category"), footprint = o.ref("footprint"), manufacturer = o.ref("manufacturer"), tags = o.str("tags"),
        total = o.num("total_instock"), minAmount = o.num("minamount"), unit = o.ref("partUnit")?.name,
        lots = o.optJSONArray("partLots").objects().map(::parseLot),
        picture = picture?.let { p -> attachments.find { it.id == p.id } ?: p },
        attachments = attachments, productUrl = o.str("manufacturer_product_url").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty(),
        parameters = o.optJSONArray("parameters").objects().map(::parseParameter).filter { it.value.isNotEmpty() },
    )
}
