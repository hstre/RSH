package de.hstre.korrekturspiegel.data.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.pdf.PrintGeometry
import de.hstre.korrekturspiegel.domain.pdf.PrintLayoutCalculator
import de.hstre.korrekturspiegel.domain.pdf.PrintPageLayout
import java.io.OutputStream

/**
 * Erzeugt das A4-PDF und die Vorschau.
 *
 * Vorschau und Ausdruck entstehen aus **demselben** Layout und **demselben**
 * Renderer. Was die Vorschau zeigt, ist damit nicht bloss aehnlich, sondern
 * dasselbe wie auf dem Papier.
 */
class KorrekturPdfWriter(
    private val renderer: PdfPageRenderer = PdfPageRenderer(),
    private val measurer: PaintTextWidthMeasurer = PaintTextWidthMeasurer(),
) {

    /** Berechnet das Layout einer Seite. */
    fun layout(
        page: OcrPage,
        geometry: PrintGeometry = PrintGeometry.a4(),
        corrections: Map<String, String> = emptyMap(),
        footerText: String? = null,
    ): PrintPageLayout = PrintLayoutCalculator.calculate(
        page = page,
        geometry = geometry,
        measurer = measurer,
        corrections = corrections,
        footerText = footerText,
    )

    /** Schreibt das Layout als einseitiges PDF nach [output]. */
    fun writePdf(layout: PrintPageLayout, output: OutputStream) {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(
                layout.geometry.pageWidthPt.toInt(),
                layout.geometry.pageHeightPt.toInt(),
                1,
            ).create()
            val pdfPage = document.startPage(pageInfo)
            renderer.draw(pdfPage.canvas, layout)
            document.finishPage(pdfPage)
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    /**
     * Rendert die Seite als Bitmap fuer die Bildschirmvorschau.
     *
     * @param scale Vergroesserungsfaktor gegenueber den Druckpunkten; 2 ergibt
     *   bei A4 rund 1190 x 1684 Pixel und damit eine lesbare Vorschau.
     */
    fun renderPreview(layout: PrintPageLayout, scale: Float = PREVIEW_SCALE): Bitmap {
        val width = (layout.geometry.pageWidthPt * scale).toInt().coerceAtLeast(1)
        val height = (layout.geometry.pageHeightPt * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        renderer.draw(canvas, layout)
        return bitmap
    }

    companion object {
        const val PREVIEW_SCALE = 2f

        /**
         * Hinweis am Seitenfuss, solange es keine Korrektur-Engine gibt. Die
         * untere Zeile jedes Bandes ist dann nur eine Kopie der Transkription —
         * das muss auf dem Papier stehen, sonst wirkt der Ausdruck wie eine
         * geprueften Korrektur.
         */
        const val PLACEHOLDER_FOOTER =
            "Korrekturspiegel · untere Zeile noch ohne Korrekturvorschläge " +
                "(folgt in Meilenstein 3) · keine Bewertung, keine Note"

        /** Fusszeile, wenn Korrekturvorschlaege vorliegen. */
        const val CORRECTION_FOOTER =
            "Korrekturspiegel · untere Zeile: Vorschläge für Rechtschreibung, " +
                "Groß-/Kleinschreibung und Interpunktion · keine Bewertung, keine Note"
    }
}
