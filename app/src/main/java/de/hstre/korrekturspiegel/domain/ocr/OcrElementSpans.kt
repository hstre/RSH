package de.hstre.korrekturspiegel.domain.ocr

/**
 * Ein einzelnes OCR-Element (in der Regel ein Wort) mit seiner Lage im
 * Zeilentext und dem Konfidenzwert der Engine.
 *
 * [confidence] ist `null`, wenn die Engine keinen Wert geliefert hat. Ein
 * fehlender Wert ist ausdruecklich **kein** Hinweis auf einen Fehler.
 */
data class OcrElementSpan(
    val text: String,
    val start: Int,
    val end: Int,
    val confidence: Float? = null,
)

/**
 * Ordnet die Wort-Elemente einer OCR-Engine ihren Zeichenpositionen im
 * Zeilentext zu.
 *
 * ML Kit liefert den Zeilentext und die Elemente getrennt, aber keine
 * Zeichenoffsets. Die Offsets werden hier rekonstruiert, indem die Elemente in
 * ihrer Reihenfolge fortlaufend im Zeilentext gesucht werden. Damit bleiben
 * die Indizes konsistent mit `OcrUncertainty.start/end`, die sich auf
 * Kotlin-String-Indizes beziehen.
 */
object OcrElementSpans {

    /**
     * @param lineText vollstaendiger Text der Zeile
     * @param elements Elementtexte in der von der Engine gelieferten Reihenfolge
     * @param confidences Konfidenzen parallel zu [elements]; kuerzere Listen
     *   werden mit `null` aufgefuellt
     * @return Spannen fuer alle Elemente, die im Zeilentext gefunden wurden.
     *   Nicht auffindbare Elemente werden uebersprungen, statt falsche Offsets
     *   zu erzeugen.
     */
    fun locate(
        lineText: String,
        elements: List<String>,
        confidences: List<Float?> = emptyList(),
    ): List<OcrElementSpan> {
        val result = mutableListOf<OcrElementSpan>()
        var cursor = 0
        elements.forEachIndexed { index, element ->
            val confidence = confidences.getOrNull(index)
            if (element.isEmpty()) {
                // Leeres Element: keine Position bestimmbar, aber melden, damit
                // die Unsicherheitsprüfung es sehen kann.
                result += OcrElementSpan(
                    text = element,
                    start = cursor,
                    end = cursor,
                    confidence = confidence,
                )
                return@forEachIndexed
            }
            val found = lineText.indexOf(element, startIndex = cursor)
            if (found < 0) return@forEachIndexed
            result += OcrElementSpan(
                text = element,
                start = found,
                end = found + element.length,
                confidence = confidence,
            )
            cursor = found + element.length
        }
        return result
    }
}
