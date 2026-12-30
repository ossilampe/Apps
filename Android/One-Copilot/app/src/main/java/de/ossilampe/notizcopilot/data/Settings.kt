package de.ossilampe.notizcopilot.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** [token] fehlt, wenn er abgelaufen oder nicht mehr lesbar ist; die gespeicherten Daten bleiben dann sichtbar. */
data class Account(val server: String, val name: String, val token: String?, val expires: Long) {
    override fun toString() = "Account($server)" // Token nie in Protokolle schreiben
    fun sameOwner(server: String, name: String) = this.server == server && this.name.equals(name, true)
}

interface Crypto {
    fun encrypt(s: String): String
    fun decrypt(s: String): String
}

/** Verschlüsselt den Token mit einem Schlüssel, der den Android Keystore nie verlässt. */
object KeystoreCrypto : Crypto {
    private const val ALIAS = "notiz-copilot-token"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    override fun encrypt(s: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key())
        Base64.encodeToString(iv + doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    override fun decrypt(s: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        val raw = Base64.decode(s, Base64.NO_WRAP)
        init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(doFinal(raw, 12, raw.size - 12))
    }
}

enum class Design { SYSTEM, LIGHT, DARK }

class Settings(context: Context, private val crypto: Crypto = KeystoreCrypto) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var design by mutableStateOf(Design.entries.find { it.name == prefs.getString("design", null) } ?: Design.SYSTEM); private set
    /** Sprachcode oder leer für die Sprache des Geräts. */
    var language by mutableStateOf(prefs.getString("language", null).orEmpty()); private set

    fun changeDesign(d: Design) { prefs.edit { putString("design", d.name) }; design = d }
    fun changeLanguage(code: String) { prefs.edit { putString("language", code) }; language = code }

    /** Auf dem Handy gewählte Ansicht eines Tools, null = wie im Browser eingestellt. */
    fun view(t: Tool): String? = prefs.getString("view_${t.id}", null)
    fun changeView(t: Tool, view: String) = prefs.edit { putString("view_${t.id}", view) }

    /** Zuletzt gewählter Teil der Listen-Seite: Einkaufslisten (true) oder normale, null = wie im Browser. */
    var shopPart: Boolean?
        get() = if (prefs.contains("shop_part")) prefs.getBoolean("shop_part", true) else null
        set(v) = prefs.edit { if (v == null) remove("shop_part") else putBoolean("shop_part", v) }

    fun load(): Account? {
        val server = prefs.getString("server", null) ?: return null
        val token = prefs.getString("token", null)?.let { runCatching { crypto.decrypt(it) }.getOrNull() }
        return Account(server, prefs.getString("name", null).orEmpty(), token, prefs.getLong("expires", 0))
    }

    fun save(a: Account) = prefs.edit(commit = true) {
        putString("server", a.server).putString("name", a.name).putLong("expires", a.expires)
        if (a.token == null) remove("token") else putString("token", crypto.encrypt(a.token))
    }

    fun signOut() = prefs.edit(commit = true) { remove("server").remove("name").remove("token").remove("expires") }
}
