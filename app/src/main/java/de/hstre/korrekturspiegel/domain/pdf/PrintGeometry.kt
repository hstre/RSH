package de.hstre.korrekturspiegel.domain.pdf

/**
 * Seitenmasse in PostScript-Punkten (1/72 Zoll) — der Einheit, in der
 * `android.graphics.pdf.PdfDocument` arbeitet.
 *
 * [contentLeft] .. [contentBottom] beschreiben den bedruckbaren Bereich nach
 * Abzug der Seitenraender. Beim Drucken liefert das Android-Druckgeruest diese
 * Werte selbst; fuer "PDF speichern" gelten die Standardraender aus
 * [DEFAULT_MARGIN_PT].
 */
data class PrintGeometry(
    val pageWidthPt: Float,
    val pageHeightPt: Float,
    val contentLeftPt: Float,
    val contentTopPt: Float,
    val contentRightPt: Float,
    val contentBottomPt: Float,
) {
    val contentWidthPt: Float get() = contentRightPt - contentLeftPt
    val contentHeightPt: Float get() = contentBottomPt - contentTopPt

    /**
     * Linker Streifen innerhalb des Inhaltsbereichs, in dem die kleinen
     * Zeilennummern stehen. Der eigentliche Text beginnt erst danach, damit die
     * Hilfsangaben ausserhalb des Textbereichs bleiben.
     */
    val textLeftPt: Float get() = contentLeftPt + LINE_NUMBER_GUTTER_PT

    val textWidthPt: Float get() = contentRightPt - textLeftPt

    companion object {
        /** A4 hoch: 210 x 297 mm bei 72 dpi. */
        const val A4_WIDTH_PT = 595f
        const val A4_HEIGHT_PT = 842f

        /** Standardrand: ein halber Zoll. */
        const val DEFAULT_MARGIN_PT = 36f

        /** Breite des Streifens fuer die Zeilennummern. */
        const val LINE_NUMBER_GUTTER_PT = 20f

        /** Platz am rechten Rand fuer das Warnzeichen bei zu langen Zeilen. */
        const val OVERFLOW_MARKER_WIDTH_PT = 10f

        fun a4(margin: Float = DEFAULT_MARGIN_PT): PrintGeometry = PrintGeometry(
            pageWidthPt = A4_WIDTH_PT,
            pageHeightPt = A4_HEIGHT_PT,
            contentLeftPt = margin,
            contentTopPt = margin,
            contentRightPt = A4_WIDTH_PT - margin,
            contentBottomPt = A4_HEIGHT_PT - margin,
        )
    }
}
