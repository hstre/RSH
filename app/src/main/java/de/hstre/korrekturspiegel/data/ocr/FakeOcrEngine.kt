package de.hstre.korrekturspiegel.data.ocr

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import de.hstre.korrekturspiegel.domain.ocr.LineOrdering
import de.hstre.korrekturspiegel.domain.ocr.OcrEngine
import de.hstre.korrekturspiegel.domain.ocr.OcrInputImage
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector

/**
 * Attrappe einer OCR-Engine.
 *
 * Ausdruecklich **keine** Erkennung: sie liefert feste Testdaten und ist nur
 * fuer automatisierte Tests und Vorschauen gedacht. Sie wird in der App nicht
 * als Erkennungsmodus angeboten.
 */
class FakeOcrEngine(
    override val id: String = ENGINE_ID,
    override val displayName: String = "Test-Erkennung (Attrappe, keine echte OCR)",
    private val result: (OcrInputImage) -> Result<OcrPage> = { input ->
        Result.success(SampleOcrPages.studentPage(input.width, input.height))
    },
) : OcrEngine {

    override val requiresNetwork: Boolean = false

    override suspend fun recognize(image: OcrInputImage): Result<OcrPage> = result(image)

    companion object {
        const val ENGINE_ID = "fake-test-engine"
    }
}

/** Erzeugt reproduzierbare [OcrPage]-Testdaten ohne Android-Abhaengigkeiten. */
object SampleOcrPages {

    const val PAGE_ID = "sample-page"

    /** Linker Rand der Textspalte in normalisierten Koordinaten. */
    const val TEXT_LEFT = 0.10f

    /** Oberkante der ersten Zeile. */
    const val FIRST_LINE_TOP = 0.09f

    /** Abstand zweier Zeilenoberkanten. */
    const val LINE_SPACING = 0.075f

    /** Hoehe einer Zeilenbox. */
    const val LINE_HEIGHT = 0.042f

    /**
     * Beispielseite mit den Zeilen aus [SampleStudentText], gleichmaessigen
     * Zeilenabstaenden und drei unsicheren Stellen.
     */
    fun studentPage(imageWidth: Int = 1240, imageHeight: Int = 1754): OcrPage {
        val lines = SampleStudentText.LINES.mapIndexed { index, text ->
            val top = FIRST_LINE_TOP + index * LINE_SPACING
            // Breite grob proportional zur Zeichenzahl, damit die Boxen
            // realistisch unterschiedlich lang sind.
            val right = (TEXT_LEFT + text.length * 0.0225f).coerceAtMost(0.94f)
            OcrLine(
                id = "sample-line-$index",
                originalText = text,
                editedText = text,
                boundingBox = NormalizedRect(
                    left = TEXT_LEFT,
                    top = top,
                    right = right,
                    bottom = top + LINE_HEIGHT,
                ),
                uncertainties = uncertaintiesFor(index, text),
                confidence = SampleStudentText.UNCERTAIN_SPANS[index]?.confidence,
                manuallyConfirmed = false,
            )
        }
        return OcrPage(
            pageId = PAGE_ID,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            lines = LineOrdering.sortByReadingOrder(lines),
        )
    }

    private fun uncertaintiesFor(index: Int, text: String): List<OcrUncertainty> {
        val sample = SampleStudentText.UNCERTAIN_SPANS[index] ?: return emptyList()
        val start = text.indexOf(sample.word)
        if (start < 0) return emptyList()
        return listOf(
            OcrUncertainty(
                start = start,
                end = start + sample.word.length,
                alternatives = sample.alternatives,
                confidence = sample.confidence,
                reason = UncertaintyDetector.REASON_LOW_CONFIDENCE,
            ),
        )
    }
}
