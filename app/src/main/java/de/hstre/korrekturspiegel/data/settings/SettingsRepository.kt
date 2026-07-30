package de.hstre.korrekturspiegel.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.hstre.korrekturspiegel.domain.model.OcrMode
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Einstellungen der App. */
data class AppSettings(
    /** Schwellenwert, unter dem eine OCR-Konfidenz als unsicher gilt. */
    val ocrConfidenceThreshold: Float = UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
    /** Gewaehlter Erkennungsmodus. Standard ist die lokale Erkennung. */
    val ocrMode: OcrMode = OcrMode.LOCAL,
    /**
     * Frei eintragbare OpenRouter-Modell-ID fuer die Korrektur. Bewusst keine
     * fest eingebaute Vorgabe (Abschnitt 8.1 der Spezifikation).
     */
    val correctionModelId: String = "",
    /** Temporaere Daten nach erfolgreichem Druck automatisch loeschen. */
    val deleteAfterPrint: Boolean = false,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "korrekturspiegel-einstellungen",
)

/**
 * Speichert die Einstellungen im privaten App-Verzeichnis.
 *
 * Hier liegen ausschliesslich unkritische Werte. Der Cloud-Vision-API-Key wird
 * **nicht** hier abgelegt, sondern verschluesselt in
 * [de.hstre.korrekturspiegel.data.security.ApiKeyStore].
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { preferences ->
        AppSettings(
            ocrConfidenceThreshold = UncertaintyDetector.sanitizeThreshold(
                preferences[KEY_CONFIDENCE_THRESHOLD]
                    ?: UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
            ),
            ocrMode = OcrMode.fromName(preferences[KEY_OCR_MODE]),
            correctionModelId = preferences[KEY_CORRECTION_MODEL].orEmpty(),
            deleteAfterPrint = preferences[KEY_DELETE_AFTER_PRINT] ?: false,
        )
    }

    suspend fun currentSettings(): AppSettings = settings.first()

    suspend fun setOcrConfidenceThreshold(value: Float) {
        val sanitized = UncertaintyDetector.sanitizeThreshold(value)
        context.settingsDataStore.edit { it[KEY_CONFIDENCE_THRESHOLD] = sanitized }
    }

    suspend fun setOcrMode(mode: OcrMode) {
        context.settingsDataStore.edit { it[KEY_OCR_MODE] = mode.name }
    }

    suspend fun setCorrectionModelId(value: String) {
        context.settingsDataStore.edit { it[KEY_CORRECTION_MODEL] = value.trim() }
    }

    suspend fun setDeleteAfterPrint(value: Boolean) {
        context.settingsDataStore.edit { it[KEY_DELETE_AFTER_PRINT] = value }
    }

    private companion object {
        val KEY_CONFIDENCE_THRESHOLD = floatPreferencesKey("ocr_confidence_threshold")
        val KEY_OCR_MODE = stringPreferencesKey("ocr_mode")
        val KEY_CORRECTION_MODEL = stringPreferencesKey("correction_model_id")
        val KEY_DELETE_AFTER_PRINT = booleanPreferencesKey("delete_after_print")
    }
}
