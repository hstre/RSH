package de.hstre.korrekturspiegel.domain.pdf

/**
 * Bedeutungstragende Farben des Ausdrucks. Sie entsprechen den Farben der
 * Oberflaeche, damit die Lehrkraft nichts umlernen muss.
 */
enum class PrintColor {
    /** Normaler Text: schwarz. */
    TEXT,

    /** Unsichere Erkennung: blau. */
    UNCERTAIN,

    /** Korrekturvorschlag: rot. */
    CORRECTION,

    /** Hilfsangaben wie Zeilennummern: hellgrau. */
    HELPER,
}

/** Ein andersfarbiger Abschnitt innerhalb eines Textes. */
data class ColoredSpan(
    val start: Int,
    val end: Int,
    val color: PrintColor,
)

/** Rolle eines gesetzten Textes im Zeilenband. */
enum class TextRole {
    TRANSCRIPTION,
    CORRECTION,
    LINE_NUMBER,
    OVERFLOW_MARKER,
}

/**
 * Ein fertig positionierter Text. Der Renderer muss nichts mehr entscheiden,
 * er zeichnet nur noch — dadurch ist die gesamte Layout-Entscheidung in
 * JVM-Unit-Tests pruefbar.
 */
data class PositionedText(
    val text: String,
    val xPt: Float,
    val baselineYPt: Float,
    val fontSizePt: Float,
    val role: TextRole,
    val baseColor: PrintColor = PrintColor.TEXT,
    val spans: List<ColoredSpan> = emptyList(),
)

/**
 * Ein Zeilenband: der senkrechte Streifen, der einer handschriftlichen Zeile
 * zugeordnet ist. Oben die bestaetigte Transkription, unten die korrigierte
 * Fassung.
 */
data class LineBand(
    val lineId: String,
    val lineNumber: Int,
    val topPt: Float,
    val bottomPt: Float,
    val lineNumberText: PositionedText,
    val transcription: PositionedText,
    val correction: PositionedText,
    /**
     * True, solange keine echte Korrektur vorliegt und die untere Zeile nur
     * eine Kopie der Transkription ist.
     */
    val correctionIsPlaceholder: Boolean,
    /** Der Text passt selbst bei Mindestschriftgroesse nicht in die Breite. */
    val overflow: Boolean,
    val overflowMarker: PositionedText?,
) {
    val heightPt: Float get() = bottomPt - topPt
}

/** Das vollstaendige Layout einer Druckseite. */
data class PrintPageLayout(
    val geometry: PrintGeometry,
    val bands: List<LineBand>,
    /** Fusszeile, etwa der Hinweis auf noch fehlende Korrekturvorschlaege. */
    val footer: PositionedText?,
) {
    val overflowCount: Int get() = bands.count { it.overflow }
}
