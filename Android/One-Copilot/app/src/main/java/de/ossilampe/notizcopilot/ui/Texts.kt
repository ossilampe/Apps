package de.ossilampe.notizcopilot.ui

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import de.ossilampe.notizcopilot.R
import de.ossilampe.notizcopilot.data.Event
import de.ossilampe.notizcopilot.data.Failure
import de.ossilampe.notizcopilot.data.Note
import de.ossilampe.notizcopilot.data.Tool
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@StringRes fun errorText(code: String): Int = when (code) {
    Failure.NET -> R.string.err_net
    Failure.NO_SERVER -> R.string.err_no_server
    Failure.LOGIN -> R.string.err_login
    Failure.OLD -> R.string.err_old
    Failure.ADDRESS -> R.string.err_address
    Failure.HTTPS -> R.string.err_https
    Failure.STORAGE -> R.string.err_storage
    Failure.STALE -> R.string.err_stale
    "anmeldung_falsch" -> R.string.err_password
    "zu_viele_versuche" -> R.string.err_tries
    "passwort_aendern" -> R.string.err_new_password
    "eingabe" -> R.string.err_input
    "kategorie_fehlt" -> R.string.err_category
    "notiz_fehlt" -> R.string.err_note
    "punkt_fehlt" -> R.string.err_item
    "im_archiv" -> R.string.err_archived
    "nicht_im_archiv" -> R.string.err_not_archived
    "keine_schreibrechte" -> R.string.err_rights
    "link_ungueltig" -> R.string.err_url
    "zeit_ungueltig" -> R.string.err_time
    "kalender_fehlt" -> R.string.err_calendar
    "kalender_nur_lesen" -> R.string.err_readonly
    "google_serie" -> R.string.google_series
    "icon_netz" -> R.string.err_icons
    // Abgleich verbundener Kalender auf dem Server
    "google_schluessel" -> R.string.sync_g_key
    "google_netz" -> R.string.sync_g_net
    "google_spaeter" -> R.string.sync_g_later
    "google_api_aus" -> R.string.sync_g_api
    "google_rechte" -> R.string.sync_g_rights
    "google_fehlt" -> R.string.sync_g_gone
    "google_abgelehnt" -> R.string.sync_g_refused
    "caldav_adresse" -> R.string.sync_d_address
    "caldav_anmeldung" -> R.string.sync_d_login
    "caldav_netz" -> R.string.sync_d_net
    "caldav_rechte" -> R.string.sync_d_rights
    "caldav_fehlt" -> R.string.sync_d_gone
    "caldav_abgelehnt" -> R.string.sync_d_refused
    "abo_adresse" -> R.string.sync_a_address
    "abo_netz" -> R.string.sync_a_net
    "abo_ungueltig" -> R.string.sync_a_bad
    else -> R.string.err_server
}

@StringRes fun Tool.label(): Int = when (this) {
    Tool.LINKS -> R.string.links; Tool.LISTS -> R.string.lists; Tool.TODO -> R.string.todo
    Tool.DATES -> R.string.dates; Tool.NOTES -> R.string.notes; Tool.CALENDAR -> R.string.calendar
}
@StringRes fun Tool.add(): Int = when (this) {
    Tool.LINKS -> R.string.new_link; Tool.LISTS -> R.string.new_list; Tool.TODO -> R.string.new_todo
    Tool.DATES, Tool.CALENDAR -> R.string.new_event; Tool.NOTES -> R.string.new_note
}
@StringRes fun Tool.empty(): Int = when (this) {
    Tool.LINKS -> R.string.empty_links; Tool.LISTS -> R.string.empty_lists; Tool.TODO -> R.string.empty_todo
    Tool.DATES, Tool.CALENDAR -> R.string.empty_events; Tool.NOTES -> R.string.empty_notes
}

@Composable fun titleOf(n: Note): String = n.heading().ifBlank { stringResource(R.string.untitled) }

/** Datum und Zeit in der Schreibweise der gewählten Sprache; [skeleton] nennt nur, was vorkommen soll. */
@Composable
fun pattern(skeleton: String): DateTimeFormatter {
    val locale: Locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

fun local(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
/** Vollständiges Datum mit Uhrzeit, auf Deutsch TT.MM.JJJJ, HH:MM. */
@Composable fun dateTime(millis: Long): String = pattern("ddMMyyyyHHmm").format(local(millis))
@Composable fun date(seconds: Long): String = pattern("ddMMyyyy").format(local(seconds * 1000))
@Composable fun day(iso: String): String = pattern("ddMMyyyy").format(LocalDate.parse(iso))
@Composable fun time(at: String): String = if (at.length > 10) pattern("HHmm").format(LocalDateTime.parse(at)) else ""

@Composable
fun dayName(iso: String): String {
    val d = LocalDate.parse(iso); val now = LocalDate.now()
    return when {
        d == now -> stringResource(R.string.today)
        d == now.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> pattern(if (d.year == now.year) "EEEddMM" else "EEEddMMyyyy").format(d)
    }
}

@Composable
fun dueText(iso: String): Pair<String, Boolean> {
    val diff = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(iso))
    return when {
        diff == 0L -> stringResource(R.string.today)
        diff == 1L -> stringResource(R.string.tomorrow)
        diff == -1L -> stringResource(R.string.due_yesterday)
        diff < 0 -> stringResource(R.string.due_since, day(iso))
        else -> day(iso)
    } to (diff < 0)
}

@Composable
fun span(e: Event): String = when {
    e.note.allDay -> stringResource(R.string.all_day)
    e.at == e.till -> time(e.at)
    else -> "${time(e.at)} – ${time(e.till)}"
}

@Composable
fun whenText(e: Event): String {
    val a = e.firstDay; val b = e.lastDay
    return when {
        a != b -> "${dayName(a)} ${time(e.at)}".trim() + " – " + "${dayName(b)} ${time(e.till)}".trim()
        e.note.allDay -> dayName(a)
        else -> "${dayName(a)}, ${span(e)}"
    }
}

@Composable
fun repeatText(n: Note): String? = when {
    n.series -> stringResource(R.string.google_repeat)
    n.freq == "tag" -> if (n.every > 1) stringResource(R.string.every_days, n.every) else stringResource(R.string.every_day)
    n.freq == "woche" -> if (n.every > 1) stringResource(R.string.every_weeks, n.every) else stringResource(R.string.every_week)
    n.freq == "monat" -> if (n.every > 1) stringResource(R.string.every_months, n.every) else stringResource(R.string.every_month)
    n.freq == "jahr" -> if (n.every > 1) stringResource(R.string.every_years, n.every) else stringResource(R.string.every_year)
    else -> null
}
