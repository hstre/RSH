package de.hstre.korrekturspiegel.domain.correction

import de.hstre.korrekturspiegel.domain.model.CorrectedLine

/** Eine zur Korrektur uebergebene Zeile. */
data class CorrectionRequestLine(
    val lineId: String,
    val text: String,
)

/**
 * Ergebnis einer Korrekturanfrage.
 *
 * [modelId] und [costUsd] werden angezeigt, soweit die Antwort sie hergibt
 * (Abschnitt 8.3 der Spezifikation).
 */
data class CorrectionResult(
    val lines: List<CorrectedLine>,
    val modelId: String? = null,
    val costUsd: Double? = null,
)

/**
 * Korrektur-Engine (Schritt B der Verarbeitung).
 *
 * Erlaubt sind ausschliesslich Rechtschreibung, Gross-/Kleinschreibung und
 * Interpunktion. Nicht erlaubt sind Stilverbesserung, andere Wortwahl,
 * Umformulierung, Vereinfachung, inhaltliche Ergaenzung, Grammatikueberarbeitung,
 * Bewertung, Note und paedagogischer Kommentar.
 *
 * Die Engine darf erst aufgerufen werden, wenn der Nutzer die Transkription
 * bestaetigt hat.
 */
interface CorrectionEngine {
    val id: String
    val displayName: String
    val requiresNetwork: Boolean

    suspend fun correct(
        lines: List<CorrectionRequestLine>,
        language: String = DEFAULT_LANGUAGE,
    ): Result<CorrectionResult>

    companion object {
        const val DEFAULT_LANGUAGE = "de-DE"
    }
}
