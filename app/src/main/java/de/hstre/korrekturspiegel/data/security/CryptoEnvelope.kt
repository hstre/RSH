package de.hstre.korrekturspiegel.data.security

import kotlinx.serialization.Serializable
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Verschluesselter Geheimtext samt Initialisierungsvektor.
 *
 * Nur diese beiden Werte werden gespeichert — der Schluessel selbst verlaesst
 * den Android Keystore nie.
 */
@Serializable
data class EncryptedSecret(
    val ivBase64: String,
    val cipherTextBase64: String,
)

/**
 * AES-GCM-Verschluesselung fuer API-Schluessel.
 *
 * Bewusst ohne Android-Abhaengigkeit: die eigentliche Krypto-Logik laesst sich
 * damit in JVM-Unit-Tests gegen einen normalen [SecretKey] pruefen, waehrend
 * auf dem Geraet der Schluessel aus dem Android Keystore kommt
 * ([AndroidKeystoreSecretKeyProvider]).
 *
 * GCM ist authentifiziert: eine Veraenderung an Geheimtext oder IV fuehrt beim
 * Entschluesseln zu einem Fehler und nicht zu stillem Datenmuell.
 */
object CryptoEnvelope {

    const val TRANSFORMATION = "AES/GCM/NoPadding"

    /** 96 Bit ist die fuer GCM empfohlene IV-Laenge. */
    const val IV_LENGTH_BYTES = 12

    /** 128 Bit Authentifizierungs-Tag. */
    const val TAG_LENGTH_BITS = 128

    private val random = SecureRandom()

    fun encrypt(key: SecretKey, plainText: String): EncryptedSecret {
        val iv = ByteArray(IV_LENGTH_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedSecret(
            ivBase64 = iv.toBase64(),
            cipherTextBase64 = cipherText.toBase64(),
        )
    }

    /**
     * @throws GeneralSecurityException wenn der Schluessel nicht passt oder die
     *   Daten veraendert wurden.
     */
    fun decrypt(key: SecretKey, secret: EncryptedSecret): String {
        val iv = secret.ivBase64.fromBase64()
        val cipherText = secret.cipherTextBase64.fromBase64()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

    private fun String.fromBase64(): ByteArray = Base64.getDecoder().decode(this)
}
