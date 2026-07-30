package de.hstre.korrekturspiegel

import android.content.Context
import de.hstre.korrekturspiegel.data.ocr.LocalMlKitOcrEngine
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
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

    val settingsRepository = SettingsRepository(appContext)

    val pageImageRepository = PageImageRepository()

    val sessionRepository = SessionRepository(appContext, json)

    /**
     * Die lokale Engine teilt sich das zwischengespeicherte Seitenbild mit der
     * Oberflaeche. Nur so beziehen sich Zeilenkoordinaten und Zeilenausschnitte
     * auf exakt dasselbe Bild.
     */
    val localOcrEngine: OcrEngine = LocalMlKitOcrEngine(
        bitmapLoader = { file -> pageImageRepository.load(file) },
        confidenceThresholdProvider = {
            settingsRepository.currentSettings().ocrConfidenceThreshold
        },
    )
}
