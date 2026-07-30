package de.hstre.korrekturspiegel.data.ocr

import android.graphics.Bitmap
import de.hstre.korrekturspiegel.data.vision.CloudVisionApi
import de.hstre.korrekturspiegel.data.vision.CloudVisionMapper
import de.hstre.korrekturspiegel.data.vision.VisionAnnotateImageRequest
import de.hstre.korrekturspiegel.data.vision.VisionBatchRequest
import de.hstre.korrekturspiegel.data.vision.VisionFeature
import de.hstre.korrekturspiegel.data.vision.VisionImage
import de.hstre.korrekturspiegel.data.vision.VisionImageContext
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.ocr.OcrEngine
import de.hstre.korrekturspiegel.domain.ocr.OcrInputImage
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import de.hstre.korrekturspiegel.util.ImageUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Wird gemeldet, wenn kein API-Schluessel hinterlegt ist. */
class MissingApiKeyException : Exception(
    "Es ist kein Cloud-Vision-Schlüssel hinterlegt. Bitte in den Einstellungen eintragen.",
)

/**
 * Transkription ueber die Cloud Vision API (`DOCUMENT_TEXT_DETECTION`).
 *
 * **Diese Engine überträgt das Seitenbild an Google.** Sie wird nur benutzt,
 * wenn der Nutzer sie ausdruecklich auswaehlt und einen Schluessel hinterlegt
 * hat; der Standard bleibt die lokale Erkennung.
 *
 * Gegenueber einem Sprachmodell hat sie fuer diese App zwei Vorteile:
 * sie liefert Wortkoordinaten und Konfidenzwerte gleich mit, und sie
 * "verbessert" den Text nicht — sie transkribiert, was dasteht. Damit bleibt
 * Grundsatz 2.1 (keine stille Korrektur) auch technisch gewahrt und nicht nur
 * per Anweisung erbeten.
 */
class CloudVisionOcrEngine(
    private val api: CloudVisionApi,
    private val apiKeyProvider: suspend () -> String?,
    private val bitmapLoader: suspend (File) -> Bitmap?,
    private val confidenceThresholdProvider: suspend () -> Float = {
        UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : OcrEngine {

    override val id: String = ENGINE_ID
    override val displayName: String = "Cloud Vision (überträgt das Bild an Google)"
    override val requiresNetwork: Boolean = true

    override suspend fun recognize(image: OcrInputImage): Result<OcrPage> {
        val apiKey = apiKeyProvider()
        if (apiKey.isNullOrBlank()) return Result.failure(MissingApiKeyException())

        val threshold = UncertaintyDetector.sanitizeThreshold(confidenceThresholdProvider())

        val upload = withContext(ioDispatcher) {
            runCatching {
                val bitmap = bitmapLoader(image.imageFile)
                    ?: error("Das Arbeitsbild konnte nicht geladen werden.")
                ImageUtils.encodeForUpload(bitmap)
            }
        }.getOrElse { return Result.failure(it) }

        val request = VisionBatchRequest(
            requests = listOf(
                VisionAnnotateImageRequest(
                    image = VisionImage(content = upload.base64),
                    features = listOf(
                        VisionFeature(type = CloudVisionApi.FEATURE_DOCUMENT_TEXT_DETECTION),
                    ),
                    imageContext = VisionImageContext(languageHints = listOf(LANGUAGE_HINT)),
                ),
            ),
        )

        return api.annotate(request, apiKey).mapCatching { response ->
            CloudVisionMapper.toOcrPage(
                response = response,
                submittedWidth = upload.width,
                submittedHeight = upload.height,
                confidenceThreshold = threshold,
                pageId = UUID.randomUUID().toString(),
                lineIdFactory = { UUID.randomUUID().toString() },
            ).getOrThrow()
        }
    }

    companion object {
        const val ENGINE_ID = "google-cloud-vision-eu"

        /**
         * Sprachhinweis. Google empfiehlt fuer viele Faelle, gar keinen zu
         * setzen; bei deutschem Text hilft er jedoch bei Umlauten und ß.
         */
        const val LANGUAGE_HINT = "de"
    }
}
