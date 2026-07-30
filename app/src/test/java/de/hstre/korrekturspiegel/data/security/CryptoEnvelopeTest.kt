package de.hstre.korrekturspiegel.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Prueft die Verschluesselung des API-Schluessels.
 *
 * Auf dem Geraet kommt der AES-Schluessel aus dem Android Keystore; die
 * Krypto-Logik selbst ist davon getrennt und laesst sich hier gegen einen
 * gewoehnlichen Schluessel pruefen.
 */
class CryptoEnvelopeTest {

    private fun key(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `verschluesseln und entschluesseln ergibt den Ausgangswert`() {
        val secretKey = key()
        val plain = "AIzaSyD-Beispielschluessel_1234567890"

        val encrypted = CryptoEnvelope.encrypt(secretKey, plain)

        assertEquals(plain, CryptoEnvelope.decrypt(secretKey, encrypted))
    }

    @Test
    fun `der Klartext taucht im Geheimtext nicht auf`() {
        val plain = "streng-geheimer-schluessel"

        val encrypted = CryptoEnvelope.encrypt(key(), plain)

        assertTrue(!encrypted.cipherTextBase64.contains(plain))
        assertTrue(!encrypted.ivBase64.contains(plain))
    }

    @Test
    fun `gleicher Klartext ergibt zweimal unterschiedlichen Geheimtext`() {
        val secretKey = key()
        val plain = "derselbe-wert"

        val first = CryptoEnvelope.encrypt(secretKey, plain)
        val second = CryptoEnvelope.encrypt(secretKey, plain)

        // Zufaelliger IV je Vorgang: sonst waere erkennbar, dass sich der
        // Schluessel nicht geaendert hat.
        assertNotEquals(first.ivBase64, second.ivBase64)
        assertNotEquals(first.cipherTextBase64, second.cipherTextBase64)
        assertEquals(plain, CryptoEnvelope.decrypt(secretKey, second))
    }

    @Test
    fun `ein falscher Schluessel entschluesselt nicht`() {
        val encrypted = CryptoEnvelope.encrypt(key(), "geheim")

        assertThrows(GeneralSecurityException::class.java) {
            CryptoEnvelope.decrypt(key(), encrypted)
        }
    }

    @Test
    fun `veraenderter Geheimtext wird erkannt`() {
        val secretKey = key()
        val encrypted = CryptoEnvelope.encrypt(secretKey, "geheim")
        val bytes = java.util.Base64.getDecoder().decode(encrypted.cipherTextBase64)
        bytes[0] = (bytes[0].toInt() xor 0x01).toByte()
        val tampered = encrypted.copy(
            cipherTextBase64 = java.util.Base64.getEncoder().encodeToString(bytes),
        )

        // AES-GCM ist authentifiziert: Manipulation faellt auf, statt stillen
        // Datenmuell zu liefern.
        assertThrows(GeneralSecurityException::class.java) {
            CryptoEnvelope.decrypt(secretKey, tampered)
        }
    }

    @Test
    fun `Umlaute und Sonderzeichen ueberstehen den Vorgang`() {
        val secretKey = key()
        val plain = "Schlüssel-mit-Umlauten-äöüß-und-Zeichen/+=_"

        assertEquals(plain, CryptoEnvelope.decrypt(secretKey, CryptoEnvelope.encrypt(secretKey, plain)))
    }

    @Test
    fun `der Initialisierungsvektor hat die vorgesehene Laenge`() {
        val encrypted = CryptoEnvelope.encrypt(key(), "x")

        val iv = java.util.Base64.getDecoder().decode(encrypted.ivBase64)
        assertEquals(CryptoEnvelope.IV_LENGTH_BYTES, iv.size)
    }

    @Test
    fun `die verkuerzte Anzeigeform gibt den Schluessel nicht preis`() {
        val plain = "AIzaSyD-Beispielschluessel-9876"

        val shown = ApiKeyStore.describeKey(plain)

        assertTrue(shown, !shown.contains("AIzaSyD"))
        assertTrue(shown, shown.endsWith("9876"))
        assertEquals("kein Schlüssel hinterlegt", ApiKeyStore.describeKey(null))
        assertEquals("kein Schlüssel hinterlegt", ApiKeyStore.describeKey(""))
    }
}
