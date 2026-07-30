package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.OcrUncertainty

/**
 * Markiert Stellen, an denen die Erkennung nicht verlaesslich ist.
 *
 * Grundsatz: unsichere Stellen werden sichtbar gemacht und nicht
 * stillschweigend geraten. Meilenstein 1 kennt drei Quellen von Unsicherheit:
 *
 * 1. ein vorhandener Konfidenzwert unterhalb des Schwellenwerts,
 * 2. ein Element ohne erkannten Text,
 * 3. ungewoehnliche Zeichen, die in deutschem Schuelertext nicht vorkommen.
 *
 * Ein **fehlender** Konfidenzwert gilt ausdruecklich nicht als Fehler.
 * Der Vergleich zweier OCR-Engines und die Selbstmeldung eines Modells
 * (Spezifikation Abschnitt 6.3) gehoeren zu Meilenstein 4 und sind hier
 * nicht implementiert.
 */
object UncertaintyDetector {

    const val DEFAULT_CONFIDENCE_THRESHOLD = 0.75f
    const val MIN_CONFIDENCE_THRESHOLD = 0.0f
    const val MAX_CONFIDENCE_THRESHOLD = 1.0f

    const val REASON_LOW_CONFIDENCE = "Niedrige Erkennungssicherheit"
    const val REASON_NO_TEXT = "Kein Text erkannt"
    const val REASON_UNUSUAL_CHARACTER = "Ungewoehnliches Zeichen"

    /**
     * Zeichen, die in einer deutschen Schuelerarbeit erwartbar sind. Alles
     * ausserhalb dieser Menge wird als Ersatz- bzw. Stoerzeichen behandelt.
     */
    private const val EXPECTED_PUNCTUATION = ".,;:!?-–—'\"„“”‚‘’()[]{}/&%§+*=<>_\\|@#~^°"

    private fun isExpectedChar(c: Char): Boolean = when {
        c.isLetter() -> true
        c.isDigit() -> true
        c.isWhitespace() -> true
        EXPECTED_PUNCTUATION.contains(c) -> true
        else -> false
    }

    /**
     * Ermittelt die unsicheren Spannen einer Zeile.
     *
     * @param lineText Text der Zeile, auf den sich die Indizes beziehen
     * @param elements Wortspannen der Zeile (siehe [OcrElementSpans.locate])
     * @param confidenceThreshold Schwellenwert; Werte darunter gelten als unsicher
     * @param lineConfidence Konfidenz der gesamten Zeile, falls vorhanden
     */
    fun detect(
        lineText: String,
        elements: List<OcrElementSpan>,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD,
        lineConfidence: Float? = null,
    ): List<OcrUncertainty> {
        val raw = mutableListOf<OcrUncertainty>()

        // 1. Zeile ohne Text: vollstaendig unsicher.
        if (lineText.isBlank()) {
            return listOf(
                OcrUncertainty(
                    start = 0,
                    end = lineText.length,
                    confidence = lineConfidence,
                    reason = REASON_NO_TEXT,
                ),
            )
        }

        // 2. Elemente mit niedriger oder fehlender Erkennung.
        for (element in elements) {
            val start = element.start.coerceIn(0, lineText.length)
            val end = element.end.coerceIn(start, lineText.length)
            when {
                element.text.isBlank() -> raw += OcrUncertainty(
                    start = start,
                    end = end,
                    confidence = element.confidence,
                    reason = REASON_NO_TEXT,
                )

                element.confidence != null && element.confidence < confidenceThreshold ->
                    raw += OcrUncertainty(
                        start = start,
                        end = end,
                        confidence = element.confidence,
                        reason = REASON_LOW_CONFIDENCE,
                    )
            }
        }

        // 3. Ungewoehnliche Zeichen, unabhaengig von Elementgrenzen.
        var index = 0
        while (index < lineText.length) {
            if (!isExpectedChar(lineText[index])) {
                var end = index + 1
                while (end < lineText.length && !isExpectedChar(lineText[end])) end++
                raw += OcrUncertainty(
                    start = index,
                    end = end,
                    reason = REASON_UNUSUAL_CHARACTER,
                )
                index = end
            } else {
                index++
            }
        }

        // Falls die Engine fuer die ganze Zeile eine niedrige Konfidenz meldet,
        // aber keine Elementspannen vorliegen: gesamte Zeile markieren.
        if (raw.isEmpty() && elements.isEmpty() &&
            lineConfidence != null && lineConfidence < confidenceThreshold
        ) {
            raw += OcrUncertainty(
                start = 0,
                end = lineText.length,
                confidence = lineConfidence,
                reason = REASON_LOW_CONFIDENCE,
            )
        }

        return merge(raw)
    }

    /**
     * Fasst ueberlappende und direkt benachbarte Spannen zusammen, damit die
     * blaue Markierung in der Oberflaeche nicht zerstueckelt wirkt.
     * Der niedrigste Konfidenzwert und der erste Grund bleiben erhalten.
     */
    fun merge(uncertainties: List<OcrUncertainty>): List<OcrUncertainty> {
        // Spannen der Breite 0 lassen sich nicht einfaerben; sie werden hier
        // entfernt. Eine vollstaendig leere Zeile wird stattdessen in der
        // Pruefansicht als "kein Text erkannt" ausgewiesen.
        val valid = uncertainties
            .filter { it.end > it.start }
            .sortedWith(compareBy({ it.start }, { it.end }))
        if (valid.size <= 1) return valid

        val merged = mutableListOf<OcrUncertainty>()
        var current = valid.first()
        for (next in valid.drop(1)) {
            if (next.start <= current.end) {
                current = OcrUncertainty(
                    start = current.start,
                    end = maxOf(current.end, next.end),
                    alternatives = (current.alternatives + next.alternatives).distinct(),
                    confidence = listOfNotNull(current.confidence, next.confidence).minOrNull(),
                    reason = current.reason ?: next.reason,
                )
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }

    /** Begrenzt einen aus den Einstellungen gelesenen Schwellenwert. */
    fun sanitizeThreshold(value: Float): Float =
        if (value.isNaN()) DEFAULT_CONFIDENCE_THRESHOLD
        else value.coerceIn(MIN_CONFIDENCE_THRESHOLD, MAX_CONFIDENCE_THRESHOLD)
}
