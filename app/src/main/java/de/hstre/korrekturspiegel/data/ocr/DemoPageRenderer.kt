package de.hstre.korrekturspiegel.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Zeichnet eine kuenstliche Seite mit den Beispielzeilen aus
 * [SampleStudentText] in ein Bitmap.
 *
 * Zweck: die App laesst sich ohne Kamera und ohne echte Schuelerarbeit
 * vollstaendig durchspielen. Das Ergebnis ist ein *echtes Bild*, auf das die
 * *echte* lokale OCR angewandt wird — es werden keine Erkennungsergebnisse
 * vorgetaeuscht.
 *
 * Bewusste Einschraenkung: die Zeilen sind gedruckt, nicht handschriftlich.
 * Die Demo zeigt daher den Ablauf und die Positionstreue, nicht die
 * Erkennungsqualitaet bei Handschrift.
 *
 * Nur im Debug-Build erreichbar.
 */
object DemoPageRenderer {

    /** Seitenverhaeltnis A4 bei 150 dpi. */
    const val DEFAULT_WIDTH_PX = 1240
    const val DEFAULT_HEIGHT_PX = 1754

    private const val PAPER_COLOR = 0xFFFBF8F1.toInt()
    private const val RULE_COLOR = 0xFFD8DEE8.toInt()
    private const val INK_COLOR = 0xFF1A2333.toInt()

    fun render(
        widthPx: Int = DEFAULT_WIDTH_PX,
        heightPx: Int = DEFAULT_HEIGHT_PX,
        lines: List<String> = SampleStudentText.LINES,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAPER_COLOR)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_COLOR
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            textSize = heightPx * 0.0265f
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RULE_COLOR
            strokeWidth = maxOf(1f, heightPx * 0.0009f)
        }
        val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 200, 40, 40)
            strokeWidth = maxOf(1f, heightPx * 0.0009f)
        }

        val left = widthPx * SampleOcrPages.TEXT_LEFT
        val spacing = heightPx * SampleOcrPages.LINE_SPACING
        val firstBaseline = heightPx * (SampleOcrPages.FIRST_LINE_TOP + SampleOcrPages.LINE_HEIGHT)

        // Linker Korrekturrand, wie auf Schulpapier.
        canvas.drawLine(left * 0.72f, 0f, left * 0.72f, heightPx.toFloat(), marginPaint)

        lines.forEachIndexed { index, text ->
            val baseline = firstBaseline + index * spacing
            canvas.drawLine(
                left * 0.72f,
                baseline + heightPx * 0.006f,
                widthPx * 0.95f,
                baseline + heightPx * 0.006f,
                rulePaint,
            )
            canvas.drawText(text, left, baseline, textPaint)
        }

        return bitmap
    }
}
