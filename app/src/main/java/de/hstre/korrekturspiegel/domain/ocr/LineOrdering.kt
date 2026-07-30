package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.OcrLine

/**
 * Bringt erkannte Zeilen in Leserichtung.
 *
 * Regel laut Spezifikation:
 * 1. primaer nach `boundingBox.top`,
 * 2. bei nahezu gleicher Hoehe nach `boundingBox.left`.
 *
 * Umgesetzt als Gruppierung (nicht als Vergleichsfunktion mit Toleranz):
 * eine Toleranz im Comparator ist nicht transitiv und fuehrt bei
 * `sortedWith` zu "Comparison method violates its general contract".
 * Stattdessen werden Zeilen mit aehnlichem `top` zu einem Band
 * zusammengefasst und innerhalb des Bandes nach `left` sortiert.
 */
object LineOrdering {

    /** Anteil der medianen Zeilenhoehe, der als vertikale Toleranz gilt. */
    const val DEFAULT_TOLERANCE_FRACTION = 0.5f

    /** Untergrenze der Toleranz in normalisierten Einheiten. */
    const val MIN_TOLERANCE = 0.004f

    /**
     * Sortiert [lines] mit einer explizit vorgegebenen vertikalen Toleranz.
     *
     * Zwei Zeilen gelten als "auf gleicher Hoehe", wenn ihr `top` um weniger
     * als [verticalTolerance] auseinanderliegt. Die Toleranz wird immer gegen
     * die *erste* Zeile eines Bandes geprueft, damit sich viele leicht
     * versetzte Zeilen nicht zu einem einzigen Band aufsummieren.
     */
    fun sort(lines: List<OcrLine>, verticalTolerance: Float): List<OcrLine> {
        if (lines.size <= 1) return lines.toList()
        val tolerance = verticalTolerance.coerceAtLeast(0f)

        val byTop = lines.sortedBy { it.boundingBox.top }
        val bands = mutableListOf<MutableList<OcrLine>>()
        var bandTop = 0f

        for (line in byTop) {
            val top = line.boundingBox.top
            if (bands.isEmpty() || top - bandTop > tolerance) {
                bands += mutableListOf(line)
                bandTop = top
            } else {
                bands.last() += line
            }
        }

        return bands.flatMap { band ->
            if (band.size == 1) band else band.sortedBy { it.boundingBox.left }
        }
    }

    /**
     * Sortiert [lines] mit einer aus der medianen Zeilenhoehe abgeleiteten
     * Toleranz. Das ist der Normalfall fuer OCR-Ergebnisse, weil der
     * Zeilenabstand einer Seite unbekannt ist.
     */
    fun sortByReadingOrder(
        lines: List<OcrLine>,
        toleranceFraction: Float = DEFAULT_TOLERANCE_FRACTION,
    ): List<OcrLine> {
        val tolerance = (medianLineHeight(lines) * toleranceFraction)
            .coerceAtLeast(MIN_TOLERANCE)
        return sort(lines, tolerance)
    }

    /** Mediane Hoehe der Zeilen in normalisierten Einheiten, 0 bei leerer Liste. */
    fun medianLineHeight(lines: List<OcrLine>): Float {
        if (lines.isEmpty()) return 0f
        val heights = lines.map { it.boundingBox.height }.sorted()
        val mid = heights.size / 2
        return if (heights.size % 2 == 1) {
            heights[mid]
        } else {
            (heights[mid - 1] + heights[mid]) / 2f
        }
    }

    /**
     * Medianer Abstand aufeinanderfolgender Zeilenoberkanten. Wird ab
     * Meilenstein 2 fuer die Hoehe des letzten Zeilenbandes gebraucht;
     * hier bereits vorhanden, weil die Berechnung zur Zeilenordnung gehoert.
     */
    fun medianLineSpacing(sortedLines: List<OcrLine>): Float {
        if (sortedLines.size < 2) return medianLineHeight(sortedLines)
        val gaps = sortedLines.zipWithNext { a, b ->
            b.boundingBox.top - a.boundingBox.top
        }.filter { it > 0f }.sorted()
        if (gaps.isEmpty()) return medianLineHeight(sortedLines)
        val mid = gaps.size / 2
        return if (gaps.size % 2 == 1) gaps[mid] else (gaps[mid - 1] + gaps[mid]) / 2f
    }
}
