package de.hstre.korrekturspiegel.domain.pdf

/** Ein Textabschnitt mit einer Farbe. */
data class TextSegment(val text: String, val color: PrintColor)

/**
 * Zerlegt einen Text an den Grenzen seiner Farbabschnitte.
 *
 * Wird beim Zeichnen gebraucht, weil `Canvas.drawText` nur eine Farbe je
 * Aufruf kennt. Entscheidend ist, dass dabei **kein Zeichen verlorengeht und
 * keines doppelt** gezeichnet wird — sonst waere der Ausdruck stillschweigend
 * falsch. Ueberlappende, unsortierte oder ausserhalb liegende Spannen werden
 * deshalb bereinigt.
 *
 * Reine Funktion, damit genau diese Eigenschaft ohne Android pruefbar ist.
 */
object TextSegmentation {

    fun split(
        text: String,
        spans: List<ColoredSpan>,
        baseColor: PrintColor,
    ): List<TextSegment> {
        if (text.isEmpty()) return emptyList()

        val valid = spans
            .mapNotNull { span ->
                val start = span.start.coerceIn(0, text.length)
                val end = span.end.coerceIn(start, text.length)
                if (end > start) span.copy(start = start, end = end) else null
            }
            .sortedWith(compareBy({ it.start }, { it.end }))

        if (valid.isEmpty()) return listOf(TextSegment(text, baseColor))

        val segments = mutableListOf<TextSegment>()
        var cursor = 0
        for (span in valid) {
            // Bereits abgedeckte Bereiche nicht erneut einfaerben.
            if (span.end <= cursor) continue
            val start = maxOf(span.start, cursor)
            if (start > cursor) segments += TextSegment(text.substring(cursor, start), baseColor)
            segments += TextSegment(text.substring(start, span.end), span.color)
            cursor = span.end
        }
        if (cursor < text.length) segments += TextSegment(text.substring(cursor), baseColor)
        return segments
    }
}
