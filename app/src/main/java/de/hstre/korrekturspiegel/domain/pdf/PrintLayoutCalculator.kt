package de.hstre.korrekturspiegel.domain.pdf

import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.ocr.LineOrdering
import de.hstre.korrekturspiegel.util.DiffCalculator

/**
 * Misst die Breite eines Textes bei einer gegebenen Schriftgroesse.
 *
 * Injiziert, damit die Layout-Berechnung ohne `android.graphics.Paint`
 * auskommt und in JVM-Unit-Tests gegen ein einfaches Ersatzmass laufen kann.
 */
fun interface TextWidthMeasurer {
    fun widthPt(text: String, fontSizePt: Float): Float
}

/**
 * Berechnet das Drucklayout einer Seite.
 *
 * Grundidee (Abschnitt 12 der Spezifikation): jede erkannte handschriftliche
 * Zeile bildet ein festes senkrechtes Band. Das Band beginnt an der
 * urspruenglichen Position der Schuelerzeile, oben steht die Transkription,
 * unten die Korrektur. Dadurch verdoppelt sich nicht die Seitenhoehe, und der
 * Ausdruck laesst sich neben die Originalarbeit legen.
 *
 * Reine Berechnung: das Ergebnis enthaelt ausschliesslich fertig positionierte
 * Texte. Der Renderer trifft keine Entscheidungen mehr.
 */
object PrintLayoutCalculator {

    /** Obergrenze der Schriftgroesse. */
    const val MAX_FONT_PT = 9f

    /** Angestrebte Untergrenze. */
    const val PREFERRED_MIN_FONT_PT = 6f

    /** Harte Untergrenze — darunter wird nicht verkleinert. */
    const val ABSOLUTE_MIN_FONT_PT = 5f

    /** Schrittweite beim Verkleinern. */
    const val FONT_STEP_PT = 0.25f

    /**
     * Mindestabstand der beiden Grundlinien eines Bandes als Vielfaches der
     * Schriftgroesse. Verhindert, dass Transkription und Korrektur bei sehr
     * flachen Baendern uebereinander liegen.
     */
    const val MIN_BASELINE_SEPARATION_FACTOR = 1.15f

    /** Schriftgroesse der Zeilennummern. */
    const val LINE_NUMBER_FONT_PT = 5f

    const val FOOTER_FONT_PT = 6f

    /** Zeichen, das eine nicht passende Zeile am rechten Rand markiert. */
    const val OVERFLOW_MARKER = "!"

    /**
     * @param page bestaetigte Transkription
     * @param corrections korrigierte Fassungen je Zeilen-Id. Fehlt ein Eintrag,
     *   wird die Transkription unveraendert als untere Zeile gesetzt und das
     *   Band als [LineBand.correctionIsPlaceholder] gekennzeichnet.
     * @param footerText optionaler Hinweis am Seitenfuss
     */
    fun calculate(
        page: OcrPage,
        geometry: PrintGeometry,
        measurer: TextWidthMeasurer,
        corrections: Map<String, String> = emptyMap(),
        footerText: String? = null,
    ): PrintPageLayout {
        // Die Reihenfolge der Seite ist massgeblich und wird **nicht** erneut
        // sortiert. Sie wird von der OCR-Engine in Leserichtung gebracht und
        // von den Zeilenoperationen erhalten. Ein erneutes Sortieren koennte
        // eine von Hand eingefuegte Zeile verschieben — dann stimmten die
        // gedruckten Zeilennummern nicht mehr mit der Pruefansicht ueberein.
        val lines = page.lines
        if (lines.isEmpty()) {
            return PrintPageLayout(
                geometry = geometry,
                bands = emptyList(),
                footer = footerText?.let { footer(it, geometry) },
            )
        }

        val medianSpacing = LineOrdering.medianLineSpacing(lines)
        val bands = lines.mapIndexed { index, line ->
            band(
                line = line,
                index = index,
                next = lines.getOrNull(index + 1),
                medianSpacing = medianSpacing,
                geometry = geometry,
                measurer = measurer,
                correction = corrections[line.id],
            )
        }

        return PrintPageLayout(
            geometry = geometry,
            bands = bands,
            footer = footerText?.let { footer(it, geometry) },
        )
    }

    private fun band(
        line: OcrLine,
        index: Int,
        next: OcrLine?,
        medianSpacing: Float,
        geometry: PrintGeometry,
        measurer: TextWidthMeasurer,
        correction: String?,
    ): LineBand {
        val topPt = toPageY(line.boundingBox.top, geometry)
        // Das Band reicht bis zur Oberkante der naechsten Zeile. Bei der
        // letzten Zeile bis zu ihrer Unterkante zuzueglich des medianen
        // Zeilenabstands.
        val bottomNormalized = next?.boundingBox?.top
            ?: (line.boundingBox.bottom + medianSpacing)
        val bottomPt = toPageY(bottomNormalized, geometry)
            .coerceAtMost(geometry.contentBottomPt)
            .coerceAtLeast(topPt)

        val heightPt = bottomPt - topPt
        val textLeftPt = toPageX(line.boundingBox.left, geometry)
        val availableWidthPt =
            (geometry.contentRightPt - PrintGeometry.OVERFLOW_MARKER_WIDTH_PT - textLeftPt)
                .coerceAtLeast(1f)

        val transcriptionText = line.editedText
        val correctionText = correction ?: transcriptionText
        val isPlaceholder = correction == null

        // Beide Zeilen bekommen dieselbe Groesse, sonst wirkt das Band unruhig.
        val fontSizePt = fitFontSize(
            texts = listOf(transcriptionText, correctionText),
            availableWidthPt = availableWidthPt,
            bandHeightPt = heightPt,
            measurer = measurer,
        )
        val overflow = listOf(transcriptionText, correctionText).any { text ->
            text.isNotEmpty() && measurer.widthPt(text, fontSizePt) > availableWidthPt
        }

        // Transkription im oberen, Korrektur im unteren Drittel des Bandes.
        val transcriptionBaseline = (topPt + heightPt / 3f)
            .coerceAtMost(geometry.contentBottomPt)
        // Sehr flache Baender entstehen, wenn zwei erkannte Zeilen dieselbe
        // Oberkante haben - etwa bei einem ueber der Zeile eingefuegten Wort.
        // Ohne Mindestabstand laegen beide Texte exakt uebereinander.
        val minSeparationPt = fontSizePt * MIN_BASELINE_SEPARATION_FACTOR
        val correctionBaseline = maxOf(
            topPt + heightPt * 2f / 3f,
            transcriptionBaseline + minSeparationPt,
        ).coerceAtMost(geometry.contentBottomPt)

        return LineBand(
            lineId = line.id,
            lineNumber = index + 1,
            topPt = topPt,
            bottomPt = bottomPt,
            lineNumberText = PositionedText(
                text = (index + 1).toString(),
                xPt = geometry.contentLeftPt,
                baselineYPt = transcriptionBaseline,
                fontSizePt = LINE_NUMBER_FONT_PT,
                role = TextRole.LINE_NUMBER,
                baseColor = PrintColor.HELPER,
            ),
            transcription = PositionedText(
                text = transcriptionText,
                xPt = textLeftPt,
                baselineYPt = transcriptionBaseline,
                fontSizePt = fontSizePt,
                role = TextRole.TRANSCRIPTION,
                baseColor = PrintColor.TEXT,
                spans = line.uncertainties.mapNotNull { uncertainty ->
                    val start = uncertainty.start.coerceIn(0, transcriptionText.length)
                    val end = uncertainty.end.coerceIn(start, transcriptionText.length)
                    if (end > start) ColoredSpan(start, end, PrintColor.UNCERTAIN) else null
                },
            ),
            correction = PositionedText(
                text = correctionText,
                xPt = textLeftPt,
                baselineYPt = correctionBaseline,
                fontSizePt = fontSizePt,
                role = TextRole.CORRECTION,
                baseColor = PrintColor.TEXT,
                // Der Unterschied wird lokal berechnet, nicht aus Modellangaben
                // uebernommen (Abschnitt 11 der Spezifikation).
                spans = if (isPlaceholder) {
                    emptyList()
                } else {
                    DiffCalculator.diff(transcriptionText, correctionText).insertedSpans
                        .map { ColoredSpan(it.start, it.end, PrintColor.CORRECTION) }
                },
            ),
            correctionIsPlaceholder = isPlaceholder,
            overflow = overflow,
            overflowMarker = if (overflow) {
                PositionedText(
                    text = OVERFLOW_MARKER,
                    xPt = geometry.contentRightPt - PrintGeometry.OVERFLOW_MARKER_WIDTH_PT,
                    baselineYPt = transcriptionBaseline,
                    fontSizePt = PREFERRED_MIN_FONT_PT,
                    role = TextRole.OVERFLOW_MARKER,
                    baseColor = PrintColor.CORRECTION,
                )
            } else {
                null
            },
        )
    }

    /**
     * Sucht die groesste Schriftgroesse, bei der alle [texts] in die Breite
     * passen und zwei Zeilen in die Bandhoehe.
     *
     * Wird die harte Untergrenze erreicht, ohne dass der Text passt, wird
     * [ABSOLUTE_MIN_FONT_PT] zurueckgegeben — der Text wird **nicht** heimlich
     * umbrochen, sondern das Band als ueberlaufend gekennzeichnet.
     */
    fun fitFontSize(
        texts: List<String>,
        availableWidthPt: Float,
        bandHeightPt: Float,
        measurer: TextWidthMeasurer,
    ): Float {
        // Im Band liegen die Grundlinien ein Drittel der Hoehe auseinander;
        // groesser darf die Schrift nicht werden, sonst ueberlappen die Zeilen.
        // Ein Band ohne Hoehe kann keine zwei Zeilen tragen; dort wird die
        // kleinste zulaessige Schrift verwendet, statt auf die Hoechstgroesse
        // zurueckzufallen und die Nachbarbaender zu ueberschreiben.
        val byHeight = if (bandHeightPt > 0f) bandHeightPt / 3f else ABSOLUTE_MIN_FONT_PT
        var size = minOf(MAX_FONT_PT, byHeight)
        if (size < ABSOLUTE_MIN_FONT_PT) return ABSOLUTE_MIN_FONT_PT

        val longest = texts.filter { it.isNotEmpty() }.maxByOrNull { it.length }
            ?: return size.coerceIn(ABSOLUTE_MIN_FONT_PT, MAX_FONT_PT)

        while (size > ABSOLUTE_MIN_FONT_PT &&
            measurer.widthPt(longest, size) > availableWidthPt
        ) {
            size -= FONT_STEP_PT
        }
        return size.coerceIn(ABSOLUTE_MIN_FONT_PT, MAX_FONT_PT)
    }

    /** `pdfX = linker Druckrand + normalizedX * nutzbare Seitenbreite` */
    fun toPageX(normalizedX: Float, geometry: PrintGeometry): Float =
        geometry.textLeftPt + normalizedX.coerceIn(0f, 1f) * geometry.textWidthPt

    /** `pdfY = oberer Druckrand + normalizedY * nutzbare Seitenhoehe` */
    fun toPageY(normalizedY: Float, geometry: PrintGeometry): Float =
        geometry.contentTopPt + normalizedY.coerceIn(0f, 1f) * geometry.contentHeightPt

    private fun footer(text: String, geometry: PrintGeometry) = PositionedText(
        text = text,
        xPt = geometry.contentLeftPt,
        baselineYPt = geometry.contentBottomPt,
        fontSizePt = FOOTER_FONT_PT,
        role = TextRole.LINE_NUMBER,
        baseColor = PrintColor.HELPER,
    )
}
