package de.hstre.korrekturspiegel.data.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import de.hstre.korrekturspiegel.domain.pdf.PositionedText
import de.hstre.korrekturspiegel.domain.pdf.PrintColor
import de.hstre.korrekturspiegel.domain.pdf.PrintPageLayout
import de.hstre.korrekturspiegel.domain.pdf.TextSegmentation
import de.hstre.korrekturspiegel.domain.pdf.TextWidthMeasurer

/**
 * Farben des Ausdrucks als ARGB-Werte.
 *
 * Gleiche Bedeutung wie in der Oberflaeche: schwarz = normaler Text,
 * blau = unsichere Erkennung, rot = Korrektur, hellgrau = Hilfsangaben.
 * Bewusst als einfache Int-Werte, damit die Druckschicht ohne Compose auskommt.
 */
object PrintColors {
    const val TEXT = 0xFF000000.toInt()
    const val UNCERTAIN = 0xFF1257A6.toInt()
    const val CORRECTION = 0xFFC62828.toInt()
    const val HELPER = 0xFFB0B6BF.toInt()

    fun argb(color: PrintColor): Int = when (color) {
        PrintColor.TEXT -> TEXT
        PrintColor.UNCERTAIN -> UNCERTAIN
        PrintColor.CORRECTION -> CORRECTION
        PrintColor.HELPER -> HELPER
    }
}

/** Misst Textbreiten mit `Paint` — das Gegenstueck zum Ersatzmass in den Tests. */
class PaintTextWidthMeasurer(
    private val typeface: Typeface = Typeface.SANS_SERIF,
) : TextWidthMeasurer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = this@PaintTextWidthMeasurer.typeface }

    override fun widthPt(text: String, fontSizePt: Float): Float {
        paint.textSize = fontSizePt
        return paint.measureText(text)
    }
}

/**
 * Zeichnet ein fertig berechnetes [PrintPageLayout].
 *
 * Hier wird nichts mehr entschieden: Positionen, Schriftgroessen und Farben
 * stehen im Layout. Dadurch bleibt die gesamte Layout-Logik ohne Android
 * pruefbar und diese Klasse trivial.
 */
class PdfPageRenderer(private val typeface: Typeface = Typeface.SANS_SERIF) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@PdfPageRenderer.typeface
        isSubpixelText = true
    }

    fun draw(canvas: Canvas, layout: PrintPageLayout, drawBackground: Boolean = true) {
        if (drawBackground) canvas.drawColor(Color.WHITE)

        for (band in layout.bands) {
            drawText(canvas, band.lineNumberText)
            drawText(canvas, band.transcription)
            drawText(canvas, band.correction)
            band.overflowMarker?.let { drawText(canvas, it) }
        }
        layout.footer?.let { drawText(canvas, it) }
    }

    /**
     * Zeichnet einen Text und faerbt die angegebenen Abschnitte ein.
     *
     * Der Text wird abschnittweise gezeichnet und die Position jeweils um die
     * gemessene Breite weitergeschoben. Es wird nichts umbrochen und nichts
     * gekuerzt — eine zu lange Zeile laeuft sichtbar weiter und ist im Layout
     * bereits als ueberlaufend gekennzeichnet.
     */
    private fun drawText(canvas: Canvas, positioned: PositionedText) {
        if (positioned.text.isEmpty()) return
        paint.textSize = positioned.fontSizePt

        val segments = TextSegmentation.split(
            text = positioned.text,
            spans = positioned.spans,
            baseColor = positioned.baseColor,
        )
        var x = positioned.xPt
        for (segment in segments) {
            paint.color = PrintColors.argb(segment.color)
            canvas.drawText(segment.text, x, positioned.baselineYPt, paint)
            x += paint.measureText(segment.text)
        }
    }
}
