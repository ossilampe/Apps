package de.ossilampe.bauteile.data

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

data class Account(val server: String, val token: String, val canWrite: Boolean) {
    val demo get() = this === Demo
    override fun toString() = "Account($server)" // Token nie in Protokolle schreiben

    companion object { val Demo = Account("https://demo.invalid", "demo", true) }
}

/** Verschlüsselt den API-Token mit einem Schlüssel, der den Android Keystore nie verlässt. */
private object TokenCrypto {
    private const val ALIAS = "partdb-token"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun encrypt(s: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key())
        Base64.encodeToString(iv + doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(s: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        val raw = Base64.decode(s, Base64.NO_WRAP)
        init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(doFinal(raw, 12, raw.size - 12))
    }
}

enum class Design { SYSTEM, LIGHT, DARK }

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var design by mutableStateOf(Design.entries.find { it.name == prefs.getString("design", null) } ?: Design.SYSTEM); private set
    /** Sprachcode oder leer für die Sprache des Geräts. */
    var language by mutableStateOf(prefs.getString("language", null).orEmpty()); private set
    /** Das Dankesfenster erscheint genau einmal je Installation. */
    var thanksSeen by mutableStateOf(prefs.getBoolean("thanksSeen", false)); private set

    fun changeDesign(d: Design) { prefs.edit { putString("design", d.name) }; design = d }
    fun changeLanguage(code: String) { prefs.edit { putString("language", code) }; language = code }
    fun markThanksSeen() { prefs.edit { putBoolean("thanksSeen", true) }; thanksSeen = true }

    fun load(): Account? = runCatching {
        if (prefs.getBoolean("demo", false)) Account.Demo
        else Account(prefs.getString("server", null)!!, TokenCrypto.decrypt(prefs.getString("token", null)!!), prefs.getBoolean("canWrite", false))
    }.getOrNull()

    fun save(a: Account) = prefs.edit {
        if (a.demo) putBoolean("demo", true)
        else putString("server", a.server).putString("token", TokenCrypto.encrypt(a.token)).putBoolean("canWrite", a.canWrite).remove("demo")
    }

    fun signOut() = prefs.edit { remove("server").remove("token").remove("canWrite").remove("demo") }
}
