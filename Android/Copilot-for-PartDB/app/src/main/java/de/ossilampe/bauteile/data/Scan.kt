package de.ossilampe.bauteile.data

sealed interface Code {
    data class Part(val id: Int) : Code
    data class Lot(val id: Int) : Code
    data class Location(val id: Int) : Code
    /** Kein Part-DB-Etikett; [search] ist die Herstellernummer, falls das Etikett eines Händlers eine enthält. */
    data class Other(val text: String, val search: String?) : Code
}

private val url = Regex("^https?://.*/scan/(\\w+)/(\\d{1,9})/?$")
private val short = Regex("^([LPS])(?:-?)(\\d{4,9})$")
private val oldLocation = Regex("^\\\$L(\\d{5,9})$")
private val oldPart = Regex("^(\\d{7})\\d?$")
private val lcsc = Regex("[{,]pm:([^,}]+)")

/** Gleiche Regeln wie BarcodeScanHelper in Part-DB. */
fun parseCode(raw: String): Code {
    val s = raw.trim()
    url.find(s)?.let {
        val id = it.groupValues[2].toInt()
        when (it.groupValues[1].lowercase()) {
            "part" -> return Code.Part(id)
            "lot" -> return Code.Lot(id)
            "location" -> return Code.Location(id)
        }
    }
    short.find(s)?.let {
        val id = it.groupValues[2].toInt()
        return when (it.groupValues[1]) { "P" -> Code.Part(id); "L" -> Code.Lot(id); else -> Code.Location(id) }
    }
    oldLocation.find(s)?.let { return Code.Location(it.groupValues[1].toInt()) }
    oldPart.find(s)?.let { return Code.Part(it.groupValues[1].toInt()) }
    // Händleretiketten: Mouser, DigiKey und andere (Feld 1P) sowie LCSC (Feld pm)
    val mpn = s.split('\u001D', '\u001E').firstOrNull { it.startsWith("1P") && it.length > 3 }?.drop(2)?.takeIf { s.startsWith("[)>") }
        ?: lcsc.find(s)?.groupValues?.get(1)
    return Code.Other(s, mpn?.trim())
}
