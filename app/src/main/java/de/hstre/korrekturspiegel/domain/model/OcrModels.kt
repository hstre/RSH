package de.hstre.korrekturspiegel.domain.model

import kotlinx.serialization.Serializable

/**
 * Rechteck in normalisierten Bildkoordinaten.
 *
 * Alle Werte liegen zwischen 0.0 und 1.0:
 * `x = Pixelkoordinate / Bildbreite`, `y = Pixelkoordinate / Bildhoehe`.
 *
 * Normalisiert gespeichert, damit die Zeilenpositionen unabhaengig von der
 * konkreten Bildauflösung auf eine PDF-Seite abgebildet werden koennen
 * (Meilenstein 2).
 */
@Serializable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f

    /** Kleinstes Rechteck, das dieses und [other] umschliesst. */
    fun union(other: NormalizedRect): NormalizedRect = NormalizedRect(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom),
    )

    companion object {
        val EMPTY = NormalizedRect(0f, 0f, 0f, 0f)
    }
}

/**
 * Eine als unsicher eingeschaetzte Textstelle innerhalb einer Zeile.
 *
 * [start] und [end] sind Kotlin-String-Indizes (UTF-16 Code Units) in den
 * Text der Zeile; `end` ist exklusiv.
 */
@Serializable
data class OcrUncertainty(
    val start: Int,
    val end: Int,
    val alternatives: List<String> = emptyList(),
    val confidence: Float? = null,
    val reason: String? = null,
)

/**
 * Eine erkannte handschriftliche Zeile.
 *
 * [originalText] ist die unveraenderte Ausgabe der OCR-Engine (Schritt A der
 * Verarbeitung: buchstabengetreue Transkription). [editedText] ist die
 * Fassung, die der Nutzer bestaetigt bzw. korrigiert hat. Nur [editedText]
 * wird spaeter zur Korrektur weitergegeben.
 */
@Serializable
data class OcrLine(
    val id: String,
    val originalText: String,
    val editedText: String,
    val boundingBox: NormalizedRect,
    val uncertainties: List<OcrUncertainty> = emptyList(),
    val confidence: Float? = null,
    val manuallyConfirmed: Boolean = false,
) {
    /** True, wenn der Nutzer den Text gegenueber der OCR-Ausgabe geaendert hat. */
    val isEdited: Boolean get() = originalText != editedText
}

/** Eine erkannte Seite. Meilenstein 1 verarbeitet genau eine Seite. */
@Serializable
data class OcrPage(
    val pageId: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val lines: List<OcrLine> = emptyList(),
)
