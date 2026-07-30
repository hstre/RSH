package de.hstre.korrekturspiegel.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Einstellungen der App. */
data class AppSettings(
    /** Schwellenwert, unter dem eine OCR-Konfidenz als unsicher gilt. */
    val ocrConfidenceThreshold: Float = UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "korrekturspiegel-einstellungen",
)

/**
 * Speichert die Einstellungen im privaten App-Verzeichnis.
 *
 * Hier liegen ausschliesslich unkritische Werte. Der OpenRouter-API-Key wird
 * ab Meilenstein 3 **nicht** hier, sondern verschluesselt (Android Keystore,
 * AES-GCM) abgelegt.
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { preferences ->
        AppSettings(
            ocrConfidenceThreshold = UncertaintyDetector.sanitizeThreshold(
                preferences[KEY_CONFIDENCE_THRESHOLD]
                    ?: UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
            ),
        )
    }

    suspend fun currentSettings(): AppSettings = settings.first()

    suspend fun setOcrConfidenceThreshold(value: Float) {
        val sanitized = UncertaintyDetector.sanitizeThreshold(value)
        context.settingsDataStore.edit { it[KEY_CONFIDENCE_THRESHOLD] = sanitized }
    }

    private companion object {
        val KEY_CONFIDENCE_THRESHOLD = floatPreferencesKey("ocr_confidence_threshold")
    }
}
