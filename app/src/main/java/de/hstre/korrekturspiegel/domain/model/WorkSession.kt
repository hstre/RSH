package de.hstre.korrekturspiegel.domain.model

import kotlinx.serialization.Serializable

/** Woher das Seitenbild stammt. Wird in der Oberflaeche angezeigt. */
@Serializable
enum class ImageSource {
    DOCUMENT_SCANNER,
    GALLERY,
    DEMO,
    ;

    val label: String
        get() = when (this) {
            DOCUMENT_SCANNER -> "Dokumentenscanner"
            GALLERY -> "Galerie-Import"
            DEMO -> "Demo-Seite (Debug)"
        }
}

/**
 * Temporaere Arbeitssitzung fuer genau eine Seite.
 *
 * Die Sitzung ist bewusst kurzlebig: Das Bild liegt im `cacheDir`, die
 * JSON-Daten im privaten App-Verzeichnis. Es werden keine Schuelernamen und
 * keine Metadaten ueber die Arbeit erfasst.
 */
@Serializable
data class WorkSession(
    val sessionId: String,
    val createdAtEpochMillis: Long,
    /** Dateiname (ohne Pfad) des normalisierten Arbeitsbildes im Cache-Verzeichnis. */
    val imageFileName: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val imageSource: ImageSource,
    /** Ergebnis der Transkription. `null`, solange keine OCR gelaufen ist. */
    val page: OcrPage? = null,
    /** Id der OCR-Engine, die [page] erzeugt hat. */
    val ocrEngineId: String? = null,
    /**
     * True, sobald der Nutzer die Transkription bestaetigt hat. Erst danach
     * darf ab Meilenstein 3 eine Korrektur angefordert werden.
     */
    val transcriptionConfirmed: Boolean = false,
    /** Korrekturvorschlaege je Zeile. Leer, solange keine Korrektur lief. */
    val corrections: List<CorrectedLine> = emptyList(),
    /** Tatsaechlich verwendetes Korrekturmodell, fuer die Ergebnisanzeige. */
    val correctionModelId: String? = null,
    /** Kosten des Korrekturaufrufs in US-Dollar, sofern gemeldet. */
    val correctionCostUsd: Double? = null,
) {
    val hasCorrections: Boolean get() = corrections.isNotEmpty()

    /** Korrigierte Texte je Zeilen-Id — die Form, die das Drucklayout braucht. */
    fun correctionsByLineId(): Map<String, String> =
        corrections.associate { it.lineId to it.correctedText }
}
