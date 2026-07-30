package de.hstre.korrekturspiegel.data.session

import android.graphics.Bitmap
import de.hstre.korrekturspiegel.util.ImageUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Haelt das dekodierte Seitenbild der laufenden Sitzung im Speicher.
 *
 * Grund: OCR-Engine, Seitenvorschau und die Zeilenausschnitte der Pruefansicht
 * brauchen alle dasselbe Bild. Wuerde jede Stelle neu dekodieren, waeren die
 * Koordinaten nur zufaellig deckungsgleich und der Speicherbedarf mehrfach so
 * hoch.
 */
class PageImageRepository(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val mutex = Mutex()
    private var cachedPath: String? = null
    private var cachedBitmap: Bitmap? = null

    /** Laedt das Bild aus [file], moeglichst aus dem Zwischenspeicher. */
    suspend fun load(file: File): Bitmap? = withContext(ioDispatcher) {
        mutex.withLock {
            val path = file.absolutePath
            val cached = cachedBitmap
            if (cached != null && !cached.isRecycled && cachedPath == path) {
                return@withLock cached
            }
            releaseLocked()
            val decoded = ImageUtils.decodeWorkingBitmap(file)
            if (decoded != null) {
                cachedPath = path
                cachedBitmap = decoded
            }
            decoded
        }
    }

    /** Gibt das zwischengespeicherte Bild frei. */
    suspend fun release() = withContext(ioDispatcher) {
        mutex.withLock { releaseLocked() }
    }

    /**
     * Loest nur die Referenz; das Bitmap wird bewusst **nicht** per `recycle()`
     * freigegeben. Die Oberflaeche kann dasselbe Bitmap noch in einer laufenden
     * Komposition halten — ein `recycle()` wuerde beim naechsten Zeichnen zum
     * Absturz fuehren. Die Speicherfreigabe uebernimmt der Garbage Collector.
     */
    private fun releaseLocked() {
        cachedBitmap = null
        cachedPath = null
    }
}
