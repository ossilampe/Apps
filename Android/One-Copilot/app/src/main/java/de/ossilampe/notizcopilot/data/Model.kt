package de.ossilampe.notizcopilot.data

import java.time.LocalDate
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Die Tools in der Reihenfolge der Übersicht. [kind] ist die Art der Einträge auf dem Server. */
enum class Tool(val id: String, val kind: String, val icon: String, val color: String) {
    LINKS("links", "link", "link", "#3b8eea"),
    LISTS("listen", "liste", "liste", "#1fa3a3"),
    TODO("todo", "todo", "todo", "#4caf6e"),
    DATES("termine", "termin", "uhr", "#e0567a"),
    NOTES("notizen", "notiz", "notiz", "#f2c200"),
    CALENDAR("kalender", "termin", "due", "#8b6be8");

    val isEvents get() = kind == "termin"
}

/** [qty] und [area] (Menge, Abteilung) gibt es nur bei Einkaufslisten, null = vom Server nicht angegeben. */
data class Item(val id: String, val text: String, val done: Boolean = false, val due: String? = null, val star: Boolean = false, val qty: String? = null, val area: String? = null) {
    val label get() = if (qty.isNullOrBlank()) text else "$qty $text"
}

/** Haken in Einkaufslisten, die noch zum Server müssen: Eintrag und Artikel, abgehakt oder nicht. */
typealias Ticks = Map<Pair<Int, String>, Boolean>

/** Abteilungen im Laden, in der Reihenfolge des Containers. */
val AREAS = listOf("obst", "brot", "kuehl", "fleisch", "tk", "vorrat", "suess", "getraenke", "drogerie", "haushalt", "tier", "sonst")

/** Ein Eintrag jeder Art. [id] 0 heißt: noch nicht auf dem Server. */
data class Note(
    val id: Int = 0, val kind: String, val title: String = "", val body: String = "", val items: List<Item> = emptyList(),
    val category: Int? = null, val due: String? = null, val pinned: Boolean = false,
    val url: String = "", val icon: String = "", val iconName: String = "",
    val calendar: Int? = null, val starts: String? = null, val ends: String? = null, val allDay: Boolean = false,
    val freq: String = "", val every: Int = 1, val until: String? = null, val place: String = "",
    val created: Long = 0, val updated: Long = 0, val archived: Long? = null, val deleteAt: Long? = null, val rev: Int = 0,
    val series: Boolean = false, val single: Boolean = false,
    /** Einkaufsliste? null = der Server ist älter als 1.12.0 und kennt keine. */
    val shop: Boolean? = null,
    /** Eigene Reihenfolge, wie der Server sie geliefert hat. */
    val pos: Int = 0,
    /** Felder, die diese App-Version nicht kennt. Sie gehen beim Speichern unverändert zurück, sonst gingen sie verloren. */
    val extra: String = "{}",
) {
    val isList get() = kind == "liste" || kind == "todo"
    val isShop get() = kind == "liste" && shop == true
    val done get() = items.count { it.done }
    /** Steht der Kalendereintrag selbst auch unter Termine? null = der Server kennt das nicht. */
    val listed: Boolean? get() = JSONObject(extra).let { if (it.has("listed")) it.optBoolean("listed") else null }

    fun heading(): String = title.ifBlank {
        when (kind) {
            "link" -> host(url)
            "notiz" -> body.trim().substringBefore('\n')
            else -> items.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
        }.take(80)
    }

    fun toJson(): JSONObject = JSONObject(extra).apply {
        put("id", id); put("kind", kind); put("title", title); put("body", body)
        put("items", JSONArray(items.map { i -> JSONObject().put("id", i.id).put("text", i.text).put("done", i.done).put("due", i.due ?: JSONObject.NULL).put("star", i.star).apply { i.qty?.let { put("qty", it) }; i.area?.let { put("area", it) } } }))
        put("category", category ?: JSONObject.NULL); put("due", due ?: JSONObject.NULL); put("pinned", pinned)
        put("url", url); put("icon", icon); put("icon_name", iconName)
        put("calendar", calendar ?: JSONObject.NULL); put("starts", starts ?: JSONObject.NULL); put("ends", ends ?: JSONObject.NULL); put("all_day", allDay)
        put("freq", freq); put("every", every); put("until", until ?: JSONObject.NULL); put("place", place)
        put("created", created); put("updated", updated); put("archived", archived ?: JSONObject.NULL); put("delete_at", deleteAt ?: JSONObject.NULL)
        put("rev", rev); put("series", series); put("single", single); put("_pos", pos)
        shop?.let { put("shop", it) }
    }

    /** Gleicher Inhalt, egal welcher Stand. Damit erkennt die App, ob ein Speichern trotz abgerissener Verbindung angekommen ist. */
    fun sameContent(o: Note) = content() == o.content()

    private fun content() = listOf(kind, title.trim(), body, items.filter { it.text.isNotBlank() }.map { listOf(it.text, it.done, it.due, it.star, it.qty.orEmpty()) }, shop == true, category, due, pinned,
        url.trim(), icon, calendar, starts, ends ?: starts, allDay, freq, if (freq.isEmpty()) 1 else every, if (freq.isEmpty()) null else until, place.trim())

    companion object {
        private val KNOWN = setOf("id", "kind", "title", "body", "items", "category", "due", "pinned", "url", "icon", "icon_name", "calendar", "starts", "ends", "all_day",
            "freq", "every", "until", "place", "created", "updated", "archived", "delete_at", "rev", "series", "single", "_pos", "shop")

        fun parse(o: JSONObject): Note {
            val extra = JSONObject().apply { o.keys().forEach { if (it !in KNOWN) put(it, o.get(it)) } }
            return Note(
                o.getInt("id"), o.getString("kind"), o.getString("title"), o.getString("body"),
                o.getJSONArray("items").objects().map { Item(it.getString("id"), it.getString("text"), it.optBoolean("done"), it.text("due"), it.optBoolean("star"), it.text("qty"), it.text("area")) },
                o.int("category"), o.text("due"), o.optBoolean("pinned"), o.text("url").orEmpty(), o.text("icon").orEmpty(), o.text("icon_name").orEmpty(),
                o.int("calendar"), o.text("starts"), o.text("ends"), o.optBoolean("all_day"), o.text("freq").orEmpty(), o.optInt("every", 1), o.text("until"), o.text("place").orEmpty(),
                o.getLong("created"), o.getLong("updated"), o.long("archived"), o.long("delete_at"), o.getInt("rev"), o.optBoolean("series"), o.optBoolean("single"),
                if (o.isNull("shop")) null else o.optBoolean("shop"),
                o.optInt("_pos"), extra.toString(),
            )
        }
    }
}

data class Category(val id: Int, val tool: String, val name: String, val color: String)
data class Calendar(val id: Int, val tool: String, val name: String, val color: String, val readonly: Boolean, val syncError: String = "")

/** Eine Wiederholung eines Serientermins, vom Server ausgerechnet. */
data class Occurrence(val note: Int, val at: String, val till: String)

/** Ein Termin an einem bestimmten Tag. Zeiten sind Ortszeiten ohne Zone und lassen sich als Text vergleichen. */
data class Event(val note: Note, val at: String, val till: String) {
    val firstDay: String get() = at.take(10)
    /** Letzter Tag; endet der Termin um Mitternacht, zählt der Tag davor. */
    val lastDay: String get() = if (till > at && till.endsWith("T00:00")) LocalDate.parse(till.take(10)).minusDays(1).toString() else till.take(10)
}

data class Task(val list: Note, val item: Item) {
    val due get() = item.due ?: list.due
}

/** Alles, was beim letzten vollständigen Abgleich auf dem Server stand. */
data class Snapshot(
    val notes: List<Note> = emptyList(), val categories: List<Category> = emptyList(), val calendars: List<Calendar> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(), val prefs: String = "{}",
    /** Zeitpunkt des letzten vollständigen Abgleichs in Millisekunden, null = noch nie. */
    val synced: Long? = null,
    /** Bis zu diesem Tag sind Wiederholungen von Terminen gespeichert. */
    val eventsUntil: String? = null,
    /** Kalendereinträge, die auf dem Server auch unter Termine stehen (ab 1.7.1). */
    val listed: Set<Int> = emptySet(),
) {
    private val byId by lazy { notes.associateBy { it.id } }
    private val prefsJson by lazy { JSONObject(prefs) }
    private val open by lazy { notes.filter { it.archived == null } }

    fun note(id: Int) = byId[id]
    fun category(id: Int?) = categories.find { it.id == id }
    fun calendar(id: Int?) = calendars.find { it.id == id }
    fun categoriesOf(t: Tool) = categories.filter { it.tool == t.id }

    val archive: List<Note> get() = notes.filter { it.archived != null }.sortedByDescending { it.archived }

    // ---- Einstellungen des Containers: Farben, ausgeschaltete Module, Sortierung ----
    val accent: String get() = color(prefsJson.text("accent")) ?: "#f28c1e"
    val tools: List<Tool> get() {
        val off = prefsJson.optJSONArray("off")?.let { a -> (0 until a.length()).map(a::optString) }.orEmpty()
        // Eigene Reihenfolge aus dem Browser; was dort fehlt, steht am Ende
        val order = prefsJson.optJSONArray("order")?.let { a -> (0 until a.length()).map(a::optString) }.orEmpty()
        return Tool.entries.filter { it.id !in off }.sortedBy { t -> order.indexOf(t.id).let { if (it < 0) order.size else it } }
    }
    private fun toolPref(t: Tool) = prefsJson.optJSONObject("tools")?.optJSONObject(t.id)
    /** Zuletzt im Browser gewählter Zeitraum der Termine: tag, woche oder alle. */
    val span: String get() = toolPref(Tool.DATES)?.text("span")?.takeIf { it == "tag" || it == "woche" } ?: "alle"
    fun colorOf(t: Tool): String = color(toolPref(t)?.text("color")) ?: t.color
    fun viewOf(t: Tool): String? = toolPref(t)?.text("view")
    /** Kennt der Server Einkaufslisten? Ohne einen einzigen Eintrag lässt sich das nicht sagen, dann gilt ja. */
    val knowsShop: Boolean by lazy { notes.isEmpty() || notes.any { it.shop != null } }
    /** Listen-Seite: zuerst die Einkaufslisten oder die normalen? */
    val shopFirst: Boolean get() = toolPref(Tool.LISTS)?.text("part") != "normal"
    /** Zeigt der Kalender auch die Terminlisten? */
    val listsInCalendar: Boolean get() = Tool.DATES in tools && toolPref(Tool.CALENDAR)?.optBoolean("lists", true) != false

    fun toolOf(n: Note): Tool = if (n.kind == "termin") Tool.entries.find { it.id == calendar(n.calendar)?.tool } ?: Tool.CALENDAR else Tool.entries.first { it.kind == n.kind }

    fun notesOf(t: Tool): List<Note> {
        val sort = toolPref(t)?.text("sort") ?: if (t == Tool.LINKS) "eigene" else "geaendert"
        val order: Comparator<Note> = when (sort) {
            "eigene" -> compareBy { it.pos }
            "erstellt" -> compareByDescending { it.created }
            "titel" -> compareBy { fold(it.heading()) }
            else -> compareByDescending { it.updated }
        }
        return open.filter { it.kind == t.kind }.sortedWith(compareByDescending<Note> { it.pinned }.then(order).thenByDescending { it.id })
    }

    /** Offene Aufgaben aus allen ToDo-Listen: zuerst nach Termin, dann wichtige. */
    val tasks: List<Task> by lazy {
        open.filter { it.kind == "todo" }.flatMap { l -> l.items.filter { !it.done }.map { Task(l, it) } }
            .sortedWith(compareBy<Task> { it.due ?: "9999" }.thenByDescending { it.item.star })
    }

    /** Alle Termine einzeln. Nur Serien brauchen die gespeicherten Wiederholungen, einmalige Termine kennt die App selbst. */
    val events: List<Event> by lazy {
        val all = open.filter { it.kind == "termin" && it.starts != null }
        val repeating = all.filter { it.freq.isNotEmpty() || it.series }.associateBy { it.id }
        (all.filter { it.id !in repeating }.map { Event(it, it.starts!!, it.ends ?: it.starts) } +
            occurrences.mapNotNull { o -> repeating[o.note]?.let { Event(it, o.at, o.till) } })
            .distinctBy { it.note.id to it.at }.sortedWith(compareBy({ it.at }, { it.note.title.lowercase() }, { it.note.id }))
    }

    /** Gehört der Termin auf die Seite [t]? Manche Kalendereinträge stehen zusätzlich unter Termine. */
    fun belongs(n: Note, t: Tool) = toolOf(n) == t || (t == Tool.DATES && n.id in listed)

    /** [now] ist die Ortszeit als Text, zum Beispiel 2027-01-31T18:30. */
    fun upcoming(t: Tool, now: String): List<Event> = events.filter { belongs(it.note, t) && (if (it.note.allDay) it.lastDay >= now.take(10) else it.till >= now) }

    /** Alle Wörter müssen vorkommen: in Titel, Text, Punkten, Adresse, Ort oder im Namen der Kategorie. */
    fun search(q: String): List<Note> {
        val words = fold(q).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return notes.filter { n ->
            val text = fold((listOf(n.title, n.body, n.url, n.place, category(n.category)?.name.orEmpty()) + n.items.map { it.text }).joinToString("\n"))
            words.all { it in text }
        }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })
    }

    fun with(n: Note): Snapshot {
        val old = note(n.id)
        val new = n.copy(pos = old?.pos ?: ((notes.maxOfOrNull { it.pos } ?: 0) + 1))
        return copy(notes = if (old == null) notes + new else notes.map { if (it.id == n.id) new else it },
            occurrences = if (n.kind != "termin") occurrences
            // Die übrigen Wiederholungen rechnet der Server aus, sie kommen mit dem nächsten Abgleich
            else occurrences.filter { it.note != n.id } + listOfNotNull(n.starts?.let { Occurrence(n.id, it, n.ends ?: it) }))
    }

    /** Derselbe Stand mit den Haken, die der Server noch nicht kennt. */
    fun ticked(ticks: Ticks): Snapshot {
        if (ticks.isEmpty()) return this
        val ids = ticks.keys.mapTo(HashSet()) { it.first }
        return copy(notes = notes.map { n -> if (n.id !in ids) n else n.copy(items = n.items.map { i -> ticks[n.id to i.id]?.let { i.copy(done = it) } ?: i }) })
    }

    fun without(ids: Set<Int>) = copy(notes = notes.filter { it.id !in ids }, occurrences = occurrences.filter { it.note !in ids })
}

/** Termine, die mindestens einen Tag von [from] bis vor [to] berühren. */
fun List<Event>.between(from: java.time.LocalDate, to: java.time.LocalDate) = filter { it.firstDay < to.toString() && it.lastDay >= from.toString() }

private val HEX = Regex("#[0-9a-fA-F]{6}")
private fun color(s: String?) = s?.takeIf { HEX.matches(it) }

fun fold(text: String): String = text.lowercase(Locale.ROOT).replace("ß", "ss").split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
fun host(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@').removePrefix("www.").ifEmpty { url }

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)
fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key)
fun JSONObject.int(key: String): Int? = if (isNull(key)) null else getInt(key)
fun JSONObject.long(key: String): Long? = if (isNull(key)) null else getLong(key)
