package de.hstre.korrekturspiegel.data.session

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import de.hstre.korrekturspiegel.domain.model.CorrectedLine
import de.hstre.korrekturspiegel.domain.model.ImageSource
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.model.WorkSession
import de.hstre.korrekturspiegel.util.CacheCleaner
import de.hstre.korrekturspiegel.util.ImageUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Haelt genau eine temporaere Arbeitssitzung.
 *
 * Ablageorte laut Spezifikation Abschnitt 13:
 * - Seitenbild in `cacheDir/korrekturspiegel-bilder/`
 * - Sitzungs-JSON im privaten App-Verzeichnis `filesDir/korrekturspiegel-sitzung/`
 *
 * Es werden keine Daten in oeffentlich sichtbare Ordner geschrieben und keine
 * Schuelernamen oder Metadaten erfasst.
 */
class SessionRepository(
    private val context: Context,
    private val json: Json,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val writeMutex = Mutex()
    private val _session = MutableStateFlow<WorkSession?>(null)
    val session: StateFlow<WorkSession?> = _session.asStateFlow()

    private val imageDirectory: File
        get() = File(context.cacheDir, IMAGE_DIR_NAME).apply { mkdirs() }

    private val sessionDirectory: File
        get() = File(context.filesDir, SESSION_DIR_NAME).apply { mkdirs() }

    private val sessionFile: File
        get() = File(sessionDirectory, SESSION_FILE_NAME)

    /** Datei des normalisierten Arbeitsbildes einer Sitzung. */
    fun imageFile(session: WorkSession): File = File(imageDirectory, session.imageFileName)

    /** True, wenn eine gespeicherte Sitzung samt Bild vorliegt. */
    suspend fun hasPersistedSession(): Boolean = withContext(ioDispatcher) {
        val stored = readSessionFile() ?: return@withContext false
        imageFile(stored).isFile
    }

    /**
     * Laedt eine gespeicherte Sitzung in den Speicher. Fehlt das Bild, wird die
     * Sitzung als unbrauchbar verworfen.
     */
    suspend fun restore(): WorkSession? = withContext(ioDispatcher) {
        val stored = readSessionFile()
        if (stored == null || !imageFile(stored).isFile) {
            if (stored != null) clear()
            _session.value = null
            return@withContext null
        }
        _session.value = stored
        stored
    }

    /**
     * Erzeugt eine neue Sitzung aus einem Bild-[uri].
     *
     * Eine bereits vorhandene Sitzung wird vorher vollstaendig geloescht — es
     * gibt bewusst nur eine Sitzung zur Zeit.
     */
    suspend fun startFromUri(uri: Uri, source: ImageSource): Result<WorkSession> =
        withContext(ioDispatcher) {
            runCatching {
                val bitmap = ImageUtils.loadNormalizedBitmap(context, uri)
                    ?: error("Das Bild konnte nicht gelesen werden.")
                try {
                    startFromBitmap(bitmap, source).getOrThrow()
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }

    /** Erzeugt eine neue Sitzung aus einem bereits aufbereiteten Bitmap. */
    suspend fun startFromBitmap(bitmap: Bitmap, source: ImageSource): Result<WorkSession> =
        withContext(ioDispatcher) {
            runCatching {
                writeMutex.withLock {
                    deleteAllLocked()
                    val sessionId = UUID.randomUUID().toString()
                    val fileName = "$sessionId.jpg"
                    val target = File(imageDirectory, fileName)
                    ImageUtils.writeJpeg(bitmap, target)

                    val created = WorkSession(
                        sessionId = sessionId,
                        createdAtEpochMillis = System.currentTimeMillis(),
                        imageFileName = fileName,
                        imageWidth = bitmap.width,
                        imageHeight = bitmap.height,
                        imageSource = source,
                    )
                    persistLocked(created)
                    created
                }
            }
        }

    /** Speichert das Transkriptionsergebnis einer OCR-Engine. */
    suspend fun updatePage(page: OcrPage, ocrEngineId: String): WorkSession? =
        update {
            it.copy(
                page = page,
                ocrEngineId = ocrEngineId,
                transcriptionConfirmed = false,
                corrections = emptyList(),
                correctionModelId = null,
                correctionCostUsd = null,
            )
        }

    /**
     * Speichert eine geaenderte Seite.
     *
     * Vorhandene Korrekturvorschlaege werden dabei verworfen: sie beziehen sich
     * auf den vorherigen Text und waeren nach einer Aenderung falsch zugeordnet.
     */
    suspend fun updatePage(page: OcrPage): WorkSession? =
        update {
            it.copy(
                page = page,
                corrections = emptyList(),
                correctionModelId = null,
                correctionCostUsd = null,
            )
        }

    /** Speichert das Korrekturergebnis. */
    suspend fun updateCorrections(
        corrections: List<CorrectedLine>,
        modelId: String?,
        costUsd: Double?,
    ): WorkSession? = update {
        it.copy(
            corrections = corrections,
            correctionModelId = modelId,
            correctionCostUsd = costUsd,
        )
    }

    /** Verwirft vorhandene Korrekturvorschlaege. */
    suspend fun clearCorrections(): WorkSession? = update {
        it.copy(corrections = emptyList(), correctionModelId = null, correctionCostUsd = null)
    }

    /** Markiert die Transkription als vom Nutzer bestaetigt. */
    suspend fun setTranscriptionConfirmed(confirmed: Boolean): WorkSession? =
        update { it.copy(transcriptionConfirmed = confirmed) }

    private suspend fun update(transform: (WorkSession) -> WorkSession): WorkSession? =
        withContext(ioDispatcher) {
            writeMutex.withLock {
                val current = _session.value ?: return@withLock null
                val updated = transform(current)
                persistLocked(updated)
                updated
            }
        }

    /** Loescht Sitzungs-JSON und Seitenbild. */
    suspend fun clear() = withContext(ioDispatcher) {
        writeMutex.withLock { deleteAllLocked() }
    }

    /**
     * Loescht alle temporaeren Daten der App: Sitzung, Bilder und den gesamten
     * Cache-Bereich der App (dort landen ab Meilenstein 4 auch die verkleinerten
     * Kopien fuer OpenRouter).
     */
    suspend fun clearAllTemporaryData(): Int = withContext(ioDispatcher) {
        writeMutex.withLock {
            deleteAllLocked()
            CacheCleaner.clearDirectories(context.cacheDir, sessionDirectory)
        }
    }

    /** Entfernt beim App-Start liegengebliebene Dateien aelterer Sitzungen. */
    suspend fun removeStaleFiles(maxAgeMillis: Long = CacheCleaner.DEFAULT_MAX_AGE_MILLIS): Int =
        withContext(ioDispatcher) {
            val active = _session.value?.imageFileName
            val directory = imageDirectory
            var deleted = 0
            directory.listFiles()?.forEach { file ->
                val isActive = file.name == active
                val isStale = System.currentTimeMillis() - file.lastModified() > maxAgeMillis
                if (!isActive && isStale && file.delete()) deleted++
            }
            deleted
        }

    private fun deleteAllLocked() {
        _session.value?.let { imageFile(it).delete() }
        readSessionFile()?.let { File(imageDirectory, it.imageFileName).delete() }
        sessionFile.delete()
        _session.value = null
    }

    private fun persistLocked(session: WorkSession) {
        runCatching {
            sessionDirectory.mkdirs()
            sessionFile.writeText(json.encodeToString(session))
        }
        _session.value = session
    }

    private fun readSessionFile(): WorkSession? {
        val file = sessionFile
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<WorkSession>(file.readText()) }.getOrNull()
    }

    private companion object {
        const val IMAGE_DIR_NAME = "korrekturspiegel-bilder"
        const val SESSION_DIR_NAME = "korrekturspiegel-sitzung"
        const val SESSION_FILE_NAME = "sitzung.json"
    }
}
