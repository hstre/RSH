package de.hstre.korrekturspiegel.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Liefert den AES-Schluessel, mit dem Geheimnisse verschluesselt werden. */
interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
}

/**
 * Erzeugt den AES-Schluessel im Android Keystore und haelt ihn dort.
 *
 * Der Schluessel ist nicht exportierbar: die App bekommt nur ein Handle,
 * das Schluesselmaterial selbst verlaesst den Keystore nie. Damit liegt der
 * API-Schluessel weder im Quellcode noch in BuildConfig noch im Klartext in
 * den Preferences.
 *
 * Bewusst **ohne** `setUserAuthenticationRequired`: die Lehrkraft soll die
 * Erkennung starten koennen, ohne sich fuer jeden Aufruf erneut zu
 * authentifizieren. Der Schutz richtet sich gegen das Auslesen der
 * App-Daten, nicht gegen den Besitzer des entsperrten Geraets.
 */
class AndroidKeystoreSecretKeyProvider(
    private val alias: String = DEFAULT_ALIAS,
) : SecretKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                // Erzwingt einen zufaelligen IV je Verschluesselung.
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    /** Entfernt den Schluessel. Danach sind alle damit verschluesselten Daten wertlos. */
    fun deleteKey() {
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(alias)
        }
    }

    companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_ALIAS = "korrekturspiegel_api_key_v1"
    }
}
