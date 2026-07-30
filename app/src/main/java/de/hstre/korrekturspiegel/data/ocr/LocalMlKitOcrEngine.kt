package de.hstre.korrekturspiegel.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.ocr.LineOrdering
import de.hstre.korrekturspiegel.domain.ocr.OcrElementSpans
import de.hstre.korrekturspiegel.domain.ocr.OcrEngine
import de.hstre.korrekturspiegel.domain.ocr.OcrInputImage
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import de.hstre.korrekturspiegel.util.CoordinateMapper
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

/**
 * Lokale Transkription mit ML Kit Text Recognition V2 (lateinische Schrift).
 *
 * Diese Engine ist der Standardmodus und arbeitet vollstaendig offline. Sie
 * liefert die Zeilenpositionen, auf die sich alle weiteren Schritte beziehen.
 *
 * Sie ist ausdruecklich **keine** zuverlaessige Handschrifterkennung: das
 * Modell ist auf gedruckten Text trainiert. Verbundene Handschrift wird oft
 * unvollstaendig oder falsch erkannt. Genau deshalb sind die manuelle
 * Nachbearbeitung und die blaue Unsicherheitsmarkierung Pflichtbestandteile
 * des Ablaufs.
 *
 * @param bitmapLoader liefert das Bitmap zum Arbeitsbild. Wird injiziert, damit
 *   dasselbe zwischengespeicherte Bild verwendet wird wie in der Oberflaeche —
 *   nur so passen OCR-Koordinaten und Zeilenausschnitte zusammen.
 */
class LocalMlKitOcrEngine(
    private val bitmapLoader: suspend (File) -> Bitmap?,
    private val confidenceThresholdProvider: suspend () -> Float = {
        UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD
    },
) : OcrEngine {

    override val id: String = ENGINE_ID
    override val displayName: String = "Lokale Erkennung (ML Kit)"
    override val requiresNetwork: Boolean = false

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognize(image: OcrInputImage): Result<OcrPage> = runCatching {
        val bitmap = bitmapLoader(image.imageFile)
            ?: error("Das Arbeitsbild konnte nicht geladen werden.")
        val threshold = UncertaintyDetector.sanitizeThreshold(confidenceThresholdProvider())

        // Das Arbeitsbild ist bereits EXIF-normalisiert, deshalb Drehung 0.
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val recognized = recognizer.process(inputImage).await()

        toOcrPage(
            text = recognized,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            confidenceThreshold = threshold,
        )
    }

    private fun toOcrPage(
        text: Text,
        imageWidth: Int,
        imageHeight: Int,
        confidenceThreshold: Float,
    ): OcrPage {
        val lines = text.textBlocks
            .flatMap { block -> block.lines }
            .mapNotNull { line -> toOcrLine(line, imageWidth, imageHeight, confidenceThreshold) }

        return OcrPage(
            pageId = UUID.randomUUID().toString(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            lines = LineOrdering.sortByReadingOrder(lines),
        )
    }

    private fun toOcrLine(
        line: Text.Line,
        imageWidth: Int,
        imageHeight: Int,
        confidenceThreshold: Float,
    ): OcrLine? {
        val box = line.boundingBox ?: return null
        val lineText = line.text
        val lineConfidence = line.confidence.asConfidenceOrNull()

        val elements = line.elements
        val spans = OcrElementSpans.locate(
            lineText = lineText,
            elements = elements.map { it.text },
            confidences = elements.map { it.confidence.asConfidenceOrNull() },
        )

        return OcrLine(
            id = UUID.randomUUID().toString(),
            originalText = lineText,
            editedText = lineText,
            boundingBox = CoordinateMapper.normalize(
                left = box.left,
                top = box.top,
                right = box.right,
                bottom = box.bottom,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
            ),
            uncertainties = UncertaintyDetector.detect(
                lineText = lineText,
                elements = spans,
                confidenceThreshold = confidenceThreshold,
                lineConfidence = lineConfidence,
            ),
            confidence = lineConfidence,
            manuallyConfirmed = false,
        )
    }

    companion object {
        const val ENGINE_ID = "local-mlkit-text-v2"

        /**
         * ML Kit liefert `Text.Line.getConfidence()` bzw.
         * `Text.Element.getConfidence()` als primitives `float`. Fuer das
         * gebuendelte Latin-Modell ist der Wert in der Praxis nicht gesetzt und
         * kommt als `0.0` (oder `NaN`) an. Beides wird hier als "kein Wert
         * vorhanden" behandelt, denn ein fehlender Konfidenzwert darf laut
         * Spezifikation nicht als Fehler gelten.
         */
        internal fun Float.asConfidenceOrNull(): Float? =
            if (isNaN() || this <= 0f || this > 1f) null else this
    }
}
