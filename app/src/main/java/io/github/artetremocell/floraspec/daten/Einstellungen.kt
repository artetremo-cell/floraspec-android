// FloraSpec – https://github.com/artetremo-cell/floraspec-android (PolyForm Noncommercial 1.0.0)
package io.github.artetremocell.floraspec.daten

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Einstellungen der App. API-Schlüssel werden mit einem Schlüssel aus dem Android-Keystore verschlüsselt
 * gespeichert (der Keystore-Schlüssel verlässt das Gerät nie, auch nicht in Backups).
 */
class Einstellungen(context: Context) {
    private val prefs = context.getSharedPreferences("floraspec", Context.MODE_PRIVATE)

    /** Gewählter Erkennungsdienst: "plantnet" oder "plantid". */
    var dienst: String
        get() = prefs.getString("dienst", "plantnet") ?: "plantnet"
        set(v) = prefs.edit().putString("dienst", v).apply()

    /** Nutzer hat „Entscheidung merken“ angehakt und Internet erlaubt. */
    var internetGemerkt: Boolean
        get() = prefs.getBoolean("internet_gemerkt", false)
        set(v) = prefs.edit().putBoolean("internet_gemerkt", v).apply()

    fun gesehen(anleitung: String) = prefs.getBoolean("gesehen_$anleitung", false)
    fun alsGesehen(anleitung: String) = prefs.edit().putBoolean("gesehen_$anleitung", true).apply()
    fun anleitungenZuruecksetzen() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("gesehen_") }.forEach { e.remove(it) }
        e.apply()
    }

    fun schluessel(dienst: String): String? = prefs.getString("key_$dienst", null)?.let { entschluesseln(it) }

    fun schluesselSetzen(dienst: String, wert: String?) {
        val e = prefs.edit()
        if (wert.isNullOrBlank()) e.remove("key_$dienst") else e.putString("key_$dienst", verschluesseln(wert.trim()))
        e.apply()
    }

    private fun keystoreSchluessel(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun verschluesseln(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreSchluessel())
        val daten = c.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(daten, Base64.NO_WRAP)
    }

    private fun entschluesseln(text: String): String? = try {
        val (iv, daten) = text.split(":").let { Base64.decode(it[0], Base64.NO_WRAP) to Base64.decode(it[1], Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreSchluessel(), GCMParameterSpec(128, iv))
        String(c.doFinal(daten), Charsets.UTF_8)
    } catch (e: Exception) {
        null                         // z. B. nach Wiederherstellung auf neuem Handy: Schlüssel neu eingeben
    }

    private companion object {
        const val ALIAS = "floraspec_api_schluessel"
    }
}
