package de.hstre.korrekturspiegel.domain.model

import kotlinx.serialization.Serializable

/**
 * Datenmodell der Korrekturschicht (Schritt B der Verarbeitung).
 *
 * Diese Typen sind Teil des in der Spezifikation festgelegten Datenmodells und
 * bereits hier definiert, damit die Sitzungsdaten spaeter ohne Migration
 * erweitert werden koennen. Es existiert in Meilenstein 1 **keine**
 * Korrektur-Engine: weder lokal noch ueber OpenRouter. Die Typen werden von
 * der App noch nicht befuellt.
 */
@Serializable
enum class CorrectionCategory {
    SPELLING,
    CAPITALIZATION,
    PUNCTUATION,
}

@Serializable
data class CorrectionChange(
    val category: CorrectionCategory,
    val original: String,
    val replacement: String,
    val explanation: String? = null,
    val confidence: Float? = null,
)

@Serializable
data class CorrectedLine(
    val lineId: String,
    val originalText: String,
    val correctedText: String,
    val changes: List<CorrectionChange> = emptyList(),
)
