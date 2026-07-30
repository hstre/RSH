package de.hstre.korrekturspiegel

import android.content.Context
import de.hstre.korrekturspiegel.data.correction.OpenRouterCorrectionEngine
import de.hstre.korrekturspiegel.data.ocr.CloudVisionConnectionTester
import de.hstre.korrekturspiegel.data.ocr.CloudVisionOcrEngine
import de.hstre.korrekturspiegel.data.ocr.LocalMlKitOcrEngine
import de.hstre.korrekturspiegel.data.pdf.KorrekturPdfWriter
import de.hstre.korrekturspiegel.data.security.ApiKeyStore
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterApi
import de.hstre.korrekturspiegel.data.vision.CloudVisionApi
import de.hstre.korrekturspiegel.domain.model.OcrMode
import de.hstre.korrekturspiegel.domain.correction.CorrectionEngine
import de.hstre.korrekturspiegel.domain.ocr.OcrEngine
import kotlinx.serialization.json.Json

/**
 * Einfacher, manueller Abhaengigkeitsgraph.
 *
 * Bewusst kein Dependency-Injection-Framework: die App hat wenige, klar
 * benannte Bausteine, ein Container reicht und bleibt nachvollziehbar.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * JSON fuer Netzantworten.
     *
     * `coerceInputValues` bildet ein ausdrueckliches `null` bei einem
     * nicht-nullbaren Feld auf dessen Vorgabewert ab, statt die ganze Antwort
     * scheitern zu lassen. Fremde Dienste und Sprachmodelle senden solche
     * Nullwerte durchaus — eine sonst brauchbare Antwort daran zu verlieren,
     * waere unnoetig.
     */
    private val networkJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        coerceInputValues = true
    }

    val settingsRepository = SettingsRepository(appContext)

    val apiKeyStore = ApiKeyStore(appContext)

    val pageImageRepository = PageImageRepository()

    val sessionRepository = SessionRepository(appContext, json)

    /**
     * Die Engines teilen sich das zwischengespeicherte Seitenbild mit der
     * Oberflaeche. Nur so beziehen sich Zeilenkoordinaten und Zeilenausschnitte
     * auf exakt dasselbe Bild.
     */
    val localOcrEngine: OcrEngine = LocalMlKitOcrEngine(
        bitmapLoader = { file -> pageImageRepository.load(file) },
        confidenceThresholdProvider = {
            settingsRepository.currentSettings().ocrConfidenceThreshold
        },
    )

    private val cloudVisionApi = CloudVisionApi(json = networkJson)

    val cloudVisionOcrEngine: OcrEngine = CloudVisionOcrEngine(
        api = cloudVisionApi,
        apiKeyProvider = { apiKeyStore.readKey(ApiKeyStore.CLOUD_VISION) },
        bitmapLoader = { file -> pageImageRepository.load(file) },
        confidenceThresholdProvider = {
            settingsRepository.currentSettings().ocrConfidenceThreshold
        },
    )

    val cloudVisionConnectionTester = CloudVisionConnectionTester(cloudVisionApi)

    private val openRouterApi = OpenRouterApi(json = networkJson)

    /**
     * Korrektur ueber OpenRouter. Es wird ausschliesslich der bestaetigte Text
     * gesendet, nie das Seitenbild.
     */
    val correctionEngine: CorrectionEngine = OpenRouterCorrectionEngine(
        api = openRouterApi,
        apiKeyProvider = { apiKeyStore.readKey(ApiKeyStore.OPEN_ROUTER) },
        modelIdProvider = { settingsRepository.currentSettings().correctionModelId },
        json = networkJson,
    )

    val pdfWriter = KorrekturPdfWriter()

    /** Liefert die Engine zum eingestellten Modus. */
    fun engineFor(mode: OcrMode): OcrEngine = when (mode) {
        OcrMode.LOCAL -> localOcrEngine
        OcrMode.CLOUD_VISION -> cloudVisionOcrEngine
    }
}
