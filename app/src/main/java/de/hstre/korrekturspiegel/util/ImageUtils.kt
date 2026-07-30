package de.hstre.korrekturspiegel.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Base64

/**
 * Bildaufbereitung fuer Scan, OCR und Zeilenausschnitte.
 *
 * Wichtig fuer die Positionstreue: das *eine* normalisierte Arbeitsbild ist die
 * gemeinsame Bezugsgroesse. OCR-Koordinaten, Zeilenausschnitte und spaeter die
 * PDF-Positionen beziehen sich alle auf genau dieses Bild.
 */
object ImageUtils {

    /**
     * Obergrenze der langen Bildkante. Die Auflösung bleibt bewusst hoch, damit
     * Satzzeichen und Zeilenausschnitte lesbar bleiben; die Grenze verhindert
     * nur, dass sehr grosse Kameraaufnahmen den Speicher sprengen.
     */
    const val MAX_WORKING_EDGE_PX = 4096

    /** Bewusst hohe JPEG-Qualitaet: Kompression darf keine Satzzeichen zerstoeren. */
    const val WORKING_JPEG_QUALITY = 95

    /**
     * Laedt ein Bild aus [uri], wendet die EXIF-Drehung an und begrenzt die
     * lange Kante auf [MAX_WORKING_EDGE_PX].
     *
     * @return das aufbereitete Bitmap oder `null`, wenn sich [uri] nicht
     *   dekodieren liess.
     */
    fun loadNormalizedBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.openStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_WORKING_EDGE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.openStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val orientation = context.openStream(uri)?.use { stream ->
            runCatching { ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            ) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        return applyExifOrientation(decoded, orientation)
    }

    /** Kleinste Zweierpotenz, mit der beide Kanten unter [maxEdge] liegen. */
    fun sampleSizeFor(width: Int, height: Int, maxEdge: Int): Int {
        if (maxEdge <= 0) return 1
        var sampleSize = 1
        var w = width
        var h = height
        while (w > maxEdge || h > maxEdge) {
            sampleSize *= 2
            w /= 2
            h /= 2
        }
        return sampleSize
    }

    /**
     * Dreht bzw. spiegelt [bitmap] entsprechend dem EXIF-Wert [orientation].
     * Das Ergebnis hat immer die Orientierung "normal", die EXIF-Angabe des
     * gespeicherten Arbeitsbildes ist danach bedeutungslos.
     */
    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    /** Schreibt [bitmap] als JPEG nach [target]. */
    fun writeJpeg(bitmap: Bitmap, target: File, quality: Int = WORKING_JPEG_QUALITY) {
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.flush()
        }
    }

    /**
     * Lange Kante der Kopie, die an Cloud Vision gesendet wird.
     *
     * Bei A4 entspricht das rund 260 dpi — genug, damit Kommata und
     * Oberlaengen erhalten bleiben, und weit unter der Groessenbegrenzung der
     * Schnittstelle. Das Original bleibt unangetastet; die verkleinerte Kopie
     * entsteht nur im Arbeitsspeicher und wird nicht auf die Platte
     * geschrieben, es gibt also auch nichts nachzuraeumen.
     */
    const val MAX_UPLOAD_EDGE_PX = 3000

    const val UPLOAD_JPEG_QUALITY = 90

    /** Ergebnis von [encodeForUpload]: Base64-JPEG samt tatsaechlich gesendeter Masse. */
    data class UploadImage(
        val base64: String,
        val width: Int,
        val height: Int,
    )

    /**
     * Erzeugt eine verkleinerte JPEG-Kopie als Base64.
     *
     * Die zurueckgegebenen Masse sind massgeblich fuer die Auswertung der
     * Antwort: Cloud Vision liefert Pixelkoordinaten des **gesendeten** Bildes,
     * nicht des Originals.
     */
    fun encodeForUpload(
        source: Bitmap,
        maxEdge: Int = MAX_UPLOAD_EDGE_PX,
        quality: Int = UPLOAD_JPEG_QUALITY,
    ): UploadImage {
        val longestEdge = maxOf(source.width, source.height)
        val scaled = if (longestEdge <= maxEdge) {
            source
        } else {
            val factor = maxEdge.toFloat() / longestEdge
            Bitmap.createScaledBitmap(
                source,
                (source.width * factor).toInt().coerceAtLeast(1),
                (source.height * factor).toInt().coerceAtLeast(1),
                true,
            )
        }

        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        val encoded = Base64.getEncoder().encodeToString(stream.toByteArray())
        val result = UploadImage(base64 = encoded, width = scaled.width, height = scaled.height)

        if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        return result
    }

    /** Dekodiert das gespeicherte Arbeitsbild ohne weitere Skalierung. */
    fun decodeWorkingBitmap(file: File): Bitmap? {
        if (!file.isFile) return null
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    /**
     * Schneidet den Bereich [rect] aus [source] aus.
     *
     * @param maxWidth optionale Breitenbegrenzung des Ergebnisses; der
     *   Ausschnitt wird bei Bedarf proportional verkleinert, damit die
     *   Vorschaukarten nicht unnoetig viel Speicher belegen.
     * @return der Ausschnitt oder `null`, wenn er kein Pixel umfasst.
     */
    fun crop(source: Bitmap, rect: NormalizedRect, maxWidth: Int = 0): Bitmap? {
        val pixels = CoordinateMapper.toPixels(rect, source.width, source.height)
        val width = pixels.width
        val height = pixels.height
        if (width <= 0 || height <= 0) return null

        val cropped = Bitmap.createBitmap(source, pixels.left, pixels.top, width, height)
        if (maxWidth <= 0 || cropped.width <= maxWidth) return cropped

        val scale = maxWidth.toFloat() / cropped.width
        val scaledHeight = (cropped.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, maxWidth, scaledHeight, true)
        // `createBitmap` gibt bei einem unveraenderlichen Quellbild und einem
        // Ausschnitt ueber das gesamte Bild die **Quelle selbst** zurueck. Die
        // gehoert dem Aufrufer (dem gemeinsamen Seitenbild) und darf niemals
        // freigegeben werden — sonst zeichnet die Oberflaeche anschliessend auf
        // ein freigegebenes Bitmap.
        if (scaled !== cropped && cropped !== source) cropped.recycle()
        return scaled
    }

    private fun Context.openStream(uri: Uri): InputStream? =
        runCatching { contentResolver.openInputStream(uri) }.getOrNull()
}
