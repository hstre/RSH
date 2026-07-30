package de.hstre.korrekturspiegel.data.vision

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.ocr.LineOrdering
import de.hstre.korrekturspiegel.domain.ocr.OcrElementSpan
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import de.hstre.korrekturspiegel.util.CoordinateMapper

/** Fehler, die beim Auswerten einer Cloud-Vision-Antwort auftreten koennen. */
class CloudVisionResponseException(message: String) : Exception(message)

/**
 * Wandelt eine Cloud-Vision-Antwort in das Seitenmodell der App.
 *
 * Der heikle Teil ist die **Zeilenbildung**: Cloud Vision kennt keine
 * Zeilenebene. Die Hierarchie ist Seite → Block → Absatz → Wort → Zeichen, und
 * ein sichtbarer Zeilenumbruch steckt in `property.detectedBreak` des jeweils
 * letzten Zeichens eines Wortes. Die Zeilen werden hier daraus rekonstruiert.
 *
 * Damit bleibt Grundsatz 2.1 gewahrt: die sichtbaren Zeilenumbrueche der
 * Schuelerarbeit werden uebernommen und nicht neu gesetzt.
 *
 * Reine Funktion ohne Android- und Netzabhaengigkeit, damit sie in
 * JVM-Unit-Tests gegen aufgezeichnete Antworten geprueft werden kann.
 */
object CloudVisionMapper {

    /**
     * @param submittedWidth Breite des **tatsaechlich gesendeten** Bildes. Die
     *   Koordinaten der Antwort beziehen sich darauf, nicht auf das Original.
     * @param lineIdFactory erzeugt stabile Zeilen-Ids (injiziert, damit Tests
     *   reproduzierbar bleiben).
     */
    fun toOcrPage(
        response: VisionBatchResponse,
        submittedWidth: Int,
        submittedHeight: Int,
        confidenceThreshold: Float,
        pageId: String,
        lineIdFactory: (Int) -> String,
    ): Result<OcrPage> = runCatching {
        response.error?.let { error ->
            throw CloudVisionResponseException(describe(error))
        }
        val first = response.responses.firstOrNull()
            ?: throw CloudVisionResponseException("Die Antwort enthielt kein Ergebnis.")
        first.error?.let { error ->
            throw CloudVisionResponseException(describe(error))
        }

        val annotation = first.fullTextAnnotation
        // Kein Text gefunden ist kein Fehler, sondern ein leeres Ergebnis.
            ?: return@runCatching OcrPage(
                pageId = pageId,
                imageWidth = submittedWidth,
                imageHeight = submittedHeight,
                lines = emptyList(),
            )

        // Vision meldet die Bildmasse selbst zurueck; sie sind massgeblich,
        // falls sie von den uebergebenen abweichen.
        val width = annotation.pages.firstOrNull()?.width?.takeIf { it > 0 } ?: submittedWidth
        val height = annotation.pages.firstOrNull()?.height?.takeIf { it > 0 } ?: submittedHeight

        val raw = mutableListOf<RawLine>()
        for (page in annotation.pages) {
            for (block in page.blocks) {
                for (paragraph in block.paragraphs) {
                    collectLines(paragraph, raw)
                }
            }
        }

        val lines = raw.mapIndexedNotNull { index, rawLine ->
            rawLine.toOcrLine(
                id = lineIdFactory(index),
                imageWidth = width,
                imageHeight = height,
                confidenceThreshold = confidenceThreshold,
            )
        }

        OcrPage(
            pageId = pageId,
            imageWidth = width,
            imageHeight = height,
            lines = LineOrdering.sortByReadingOrder(lines),
        )
    }

    /** Ein Wort mit seiner Lage im zusammengesetzten Zeilentext. */
    private data class RawWord(
        val text: String,
        val confidence: Float?,
        val boundingBox: VisionBoundingPoly?,
    )

    private class RawLine {
        val words = mutableListOf<RawWord>()
        val separators = mutableListOf<String>()
        var trailingHyphen: Boolean = false
    }

    /**
     * Zerlegt einen Absatz in sichtbare Zeilen.
     *
     * Der Umbruchtyp haengt am letzten Zeichen eines Wortes und beschreibt, was
     * **danach** folgt. `HYPHEN` bedeutet laut Schnittstelle einen Trennstrich
     * am Zeilenende, der im gelieferten Text fehlt — er wird hier wieder
     * eingefuegt, weil die Transkription buchstabengetreu sein muss.
     */
    private fun collectLines(paragraph: VisionParagraph, into: MutableList<RawLine>) {
        var current = RawLine()
        // Trennzeichen, das vor dem *naechsten* Wort einzufuegen ist. Bewusst
        // lokal: eine Zustandsvariable am Singleton waere zwischen Aufrufen
        // und zwischen Threads geteilt.
        var pendingSeparator = ""

        for (word in paragraph.words) {
            val text = word.symbols.joinToString(separator = "") { it.text }
            if (text.isNotEmpty()) {
                if (current.words.isNotEmpty()) current.separators += pendingSeparator
                current.words += RawWord(
                    text = text,
                    confidence = word.confidence,
                    boundingBox = word.boundingBox,
                )
            }

            val breakType = word.symbols.lastOrNull()?.property?.detectedBreak?.type
            pendingSeparator = when {
                VisionBreakType.endsLine(breakType) -> {
                    if (breakType == VisionBreakType.HYPHEN) current.trailingHyphen = true
                    if (current.words.isNotEmpty()) into += current
                    current = RawLine()
                    ""
                }

                VisionBreakType.addsSpace(breakType) -> " "
                else -> ""
            }
        }
        if (current.words.isNotEmpty()) into += current
    }

    private fun RawLine.toOcrLine(
        id: String,
        imageWidth: Int,
        imageHeight: Int,
        confidenceThreshold: Float,
    ): OcrLine? {
        if (words.isEmpty()) return null

        val builder = StringBuilder()
        val spans = mutableListOf<OcrElementSpan>()
        words.forEachIndexed { index, word ->
            if (index > 0) builder.append(separators.getOrElse(index - 1) { " " })
            val start = builder.length
            builder.append(word.text)
            spans += OcrElementSpan(
                text = word.text,
                start = start,
                end = builder.length,
                confidence = word.confidence,
            )
        }
        if (trailingHyphen) builder.append('-')

        val text = builder.toString()
        if (text.isBlank()) return null

        val boxes = words.mapNotNull { it.boundingBox?.toNormalizedRect(imageWidth, imageHeight) }
        val boundingBox = boxes.reduceOrNull { acc, rect -> acc.union(rect) } ?: NormalizedRect.EMPTY

        val confidences = words.mapNotNull { it.confidence }
        val lineConfidence = confidences.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        return OcrLine(
            id = id,
            originalText = text,
            editedText = text,
            boundingBox = boundingBox,
            uncertainties = UncertaintyDetector.detect(
                lineText = text,
                elements = spans,
                confidenceThreshold = confidenceThreshold,
                lineConfidence = lineConfidence,
            ),
            confidence = lineConfidence,
            manuallyConfirmed = false,
        )
    }

    /**
     * Wandelt ein Vision-Polygon in ein achsenparalleles, normalisiertes
     * Rechteck. Vision liefert vier Eckpunkte, die bei schraeg fotografierten
     * Seiten gedreht sein koennen — es wird die umschliessende Box gebildet.
     */
    fun VisionBoundingPoly.toNormalizedRect(imageWidth: Int, imageHeight: Int): NormalizedRect? {
        if (vertices.isNotEmpty()) {
            val xs = vertices.map { it.x }
            val ys = vertices.map { it.y }
            return CoordinateMapper.normalize(
                left = xs.min(),
                top = ys.min(),
                right = xs.max(),
                bottom = ys.max(),
                imageWidth = imageWidth,
                imageHeight = imageHeight,
            )
        }
        if (normalizedVertices.isNotEmpty()) {
            val xs = normalizedVertices.map { it.x }
            val ys = normalizedVertices.map { it.y }
            return NormalizedRect(
                left = xs.min().coerceIn(0f, 1f),
                top = ys.min().coerceIn(0f, 1f),
                right = xs.max().coerceIn(0f, 1f),
                bottom = ys.max().coerceIn(0f, 1f),
            )
        }
        return null
    }

    private fun describe(error: VisionStatus): String = buildString {
        append("Cloud Vision meldet einen Fehler")
        if (error.code != 0) append(" (Code ${error.code})")
        if (error.message.isNotBlank()) append(": ${error.message}")
        else append(".")
    }
}
