package de.hstre.korrekturspiegel.util

import de.hstre.korrekturspiegel.domain.model.NormalizedRect

/** Rechteck in ganzzahligen Bildpixeln. `right`/`bottom` sind exklusiv. */
data class PixelRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Rechnet zwischen Pixelkoordinaten eines Bildes und normalisierten
 * Koordinaten (0.0 .. 1.0) um.
 *
 * Bewusst frei von Android-Typen (kein `android.graphics.Rect`), damit die
 * Umrechnung als reine Funktion in JVM-Unit-Tests geprueft werden kann.
 */
object CoordinateMapper {

    /**
     * Normalisiert ein Pixelrechteck auf 0.0 .. 1.0.
     *
     * Ungueltige Bildmasse (0 oder negativ) ergeben [NormalizedRect.EMPTY],
     * statt eine Division durch Null zu erzeugen. Vertauschte Kanten werden
     * korrigiert, Werte ausserhalb des Bildes werden auf den Rand begrenzt.
     */
    fun normalize(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        imageWidth: Int,
        imageHeight: Int,
    ): NormalizedRect {
        if (imageWidth <= 0 || imageHeight <= 0) return NormalizedRect.EMPTY
        val l = minOf(left, right).toFloat() / imageWidth
        val r = maxOf(left, right).toFloat() / imageWidth
        val t = minOf(top, bottom).toFloat() / imageHeight
        val b = maxOf(top, bottom).toFloat() / imageHeight
        return NormalizedRect(
            left = l.coerceIn(0f, 1f),
            top = t.coerceIn(0f, 1f),
            right = r.coerceIn(0f, 1f),
            bottom = b.coerceIn(0f, 1f),
        )
    }

    /** Rechnet ein normalisiertes Rechteck zurueck in Bildpixel. */
    fun toPixels(rect: NormalizedRect, imageWidth: Int, imageHeight: Int): PixelRect {
        if (imageWidth <= 0 || imageHeight <= 0) return PixelRect(0, 0, 0, 0)
        val left = (rect.left * imageWidth).toInt().coerceIn(0, imageWidth)
        val top = (rect.top * imageHeight).toInt().coerceIn(0, imageHeight)
        // Aufrunden, damit ein sehr flaches Rechteck nicht zu 0 Pixeln kollabiert.
        val right = kotlin.math.ceil(rect.right * imageWidth).toInt().coerceIn(left, imageWidth)
        val bottom = kotlin.math.ceil(rect.bottom * imageHeight).toInt().coerceIn(top, imageHeight)
        return PixelRect(left, top, right, bottom)
    }

    /**
     * Vergroessert ein normalisiertes Rechteck um einen Anteil seiner eigenen
     * Groesse und begrenzt es auf das Bild. Wird fuer die Zeilenausschnitte in
     * der Pruefansicht benutzt, damit Ober- und Unterlaengen sichtbar bleiben.
     */
    fun expand(
        rect: NormalizedRect,
        horizontalFraction: Float,
        verticalFraction: Float,
    ): NormalizedRect {
        val padX = rect.width * horizontalFraction
        val padY = rect.height * verticalFraction
        return NormalizedRect(
            left = (rect.left - padX).coerceIn(0f, 1f),
            top = (rect.top - padY).coerceIn(0f, 1f),
            right = (rect.right + padX).coerceIn(0f, 1f),
            bottom = (rect.bottom + padY).coerceIn(0f, 1f),
        )
    }
}
