package de.hstre.korrekturspiegel.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val Context.secretsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "korrekturspiegel-geheimnisse",
)

/**
 * Verschluesselte Ablage fuer API-Schluessel.
 *
 * Umsetzung der Vorgaben aus Abschnitt 8.2 der Spezifikation:
 * 1. AES-Schluessel im Android Keystore erzeugen,
 * 2. den API-Schluessel damit per AES-GCM verschluesseln,
 * 3. ausschliesslich Geheimtext und IV im privaten App-Speicher ablegen,
 * 4. erst unmittelbar vor dem HTTP-Aufruf entschluesseln.
 *
 * Der Klartext wird nirgends geloggt und nie in eine Fehlermeldung
 * uebernommen. [describeKey] liefert eine gekuerzte Anzeigeform fuer die
 * Oberflaeche, damit der Nutzer erkennt, ob ein Schluessel hinterlegt ist,
 * ohne ihn vollstaendig sichtbar zu machen.
 */
class ApiKeyStore(
    private val context: Context,
    private val keyProvider: SecretKeyProvider = AndroidKeystoreSecretKeyProvider(),
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    /** Meldet, ob ein Schluessel hinterlegt ist — ohne ihn zu entschluesseln. */
    fun hasKey(name: String): Flow<Boolean> =
        context.secretsDataStore.data.map { it[preferenceKey(name)] != null }

    /** Entschluesselt den Schluessel. `null`, wenn keiner vorliegt oder er unlesbar ist. */
    suspend fun readKey(name: String): String? = withContext(ioDispatcher) {
        val stored = context.secretsDataStore.data.first()[preferenceKey(name)] ?: return@withContext null
        runCatching {
            val secret = json.decodeFromString<EncryptedSecret>(stored)
            CryptoEnvelope.decrypt(keyProvider.getOrCreateKey(), secret)
        }.getOrNull()
    }

    suspend fun writeKey(name: String, value: String): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val trimmed = value.trim()
            require(trimmed.isNotEmpty()) { "Der Schlüssel darf nicht leer sein." }
            val secret = CryptoEnvelope.encrypt(keyProvider.getOrCreateKey(), trimmed)
            context.secretsDataStore.edit { it[preferenceKey(name)] = json.encodeToString(secret) }
            Unit
        }
    }

    suspend fun deleteKey(name: String) = withContext(ioDispatcher) {
        context.secretsDataStore.edit { it.remove(preferenceKey(name)) }
        Unit
    }

    /** Loescht alle hinterlegten Schluessel. */
    suspend fun deleteAll() = withContext(ioDispatcher) {
        context.secretsDataStore.edit { it.clear() }
        Unit
    }

    private fun preferenceKey(name: String) = stringPreferencesKey("secret_$name")

    companion object {
        /** Name des Cloud-Vision-Schluessels. */
        const val CLOUD_VISION = "cloud_vision_api_key"

        /** Name des OpenRouter-Schluessels fuer die Korrektur. */
        const val OPEN_ROUTER = "openrouter_api_key"

        /**
         * Gekuerzte Anzeigeform: nur die letzten vier Zeichen bleiben lesbar.
         * Reine Zeichenkettenoperation, daher hier und nicht in der Oberflaeche.
         */
        fun describeKey(key: String?): String = when {
            key.isNullOrEmpty() -> "kein Schlüssel hinterlegt"
            key.length <= 4 -> "•".repeat(key.length)
            else -> "•".repeat(8) + key.takeLast(4)
        }
    }
}
