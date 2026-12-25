package de.ossilampe.bauteile.data

import android.content.Context
import androidx.annotation.StringRes

/** Meldung, die erst bei der Anzeige in die gewählte Sprache übersetzt wird. */
class Txt(@StringRes val id: Int, vararg val args: Any) {
    fun get(context: Context): String = context.getString(id, *args).trim()
}
