package de.ossilampe.notizcopilot

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Wählbare Sprachen, dieselben wie im Container; ein leerer Code folgt dem Gerät. */
val languages = listOf("de" to "Deutsch", "en" to "English", "fr" to "Français", "it" to "Italiano", "nl" to "Nederlands", "sv" to "Svenska")

private fun locale(language: String): Locale =
    if (language.isEmpty()) Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(language)

/** Datumsangaben richten sich nach der Standardsprache des Prozesses. */
fun applyLanguage(language: String) = Locale.setDefault(locale(language))

/** Kontext mit Texten in der gewählten Sprache, auch vor Android 13. */
fun Context.withLanguage(language: String): Context =
    if (language.isEmpty()) this
    else createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale(language)) })
