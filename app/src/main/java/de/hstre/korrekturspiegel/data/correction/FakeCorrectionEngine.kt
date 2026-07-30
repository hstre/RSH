package de.hstre.korrekturspiegel.data.correction

import de.hstre.korrekturspiegel.domain.correction.CorrectionEngine
import de.hstre.korrekturspiegel.domain.correction.CorrectionRequestLine
import de.hstre.korrekturspiegel.domain.correction.CorrectionResult
import de.hstre.korrekturspiegel.domain.model.CorrectedLine
import de.hstre.korrekturspiegel.domain.model.CorrectionCategory
import de.hstre.korrekturspiegel.domain.model.CorrectionChange

/**
 * Attrappe einer Korrektur-Engine.
 *
 * Ausdruecklich **keine** Korrektur: sie wendet eine kurze, fest eingebaute
 * Ersetzungsliste an. Sie dient Tests und Vorschauen und wird in der App nicht
 * als Korrekturmodus angeboten.
 */
class FakeCorrectionEngine(
    override val id: String = ENGINE_ID,
    override val displayName: String = "Test-Korrektur (Attrappe, kein Modell)",
    private val replacements: Map<String, String> = DEFAULT_REPLACEMENTS,
    private val result: ((List<CorrectionRequestLine>) -> Result<CorrectionResult>)? = null,
) : CorrectionEngine {

    override val requiresNetwork: Boolean = false

    override suspend fun correct(
        lines: List<CorrectionRequestLine>,
        language: String,
    ): Result<CorrectionResult> {
        result?.let { return it(lines) }

        val corrected = lines.map { line ->
            val changes = mutableListOf<CorrectionChange>()
            var text = line.text
            replacements.forEach { (from, to) ->
                val pattern = Regex("\\b" + Regex.escape(from) + "\\b")
                if (pattern.containsMatchIn(text)) {
                    text = pattern.replace(text, to)
                    changes += CorrectionChange(
                        category = categoryFor(from, to),
                        original = from,
                        replacement = to,
                        explanation = "Feste Ersetzung der Attrappe",
                        confidence = 0.99f,
                    )
                }
            }
            CorrectedLine(
                lineId = line.lineId,
                originalText = line.text,
                correctedText = text,
                changes = changes,
            )
        }
        return Result.success(
            CorrectionResult(lines = corrected, modelId = ENGINE_ID, costUsd = 0.0),
        )
    }

    private fun categoryFor(from: String, to: String): CorrectionCategory = when {
        from.equals(to, ignoreCase = true) -> CorrectionCategory.CAPITALIZATION
        else -> CorrectionCategory.SPELLING
    }

    companion object {
        const val ENGINE_ID = "fake-correction-engine"

        /** Passt zu den Beispielzeilen aus `SampleStudentText`. */
        val DEFAULT_REPLACEMENTS = mapOf(
            "wahr" to "war",
            "hies" to "hieß",
            "angst" to "Angst",
            "eis" to "Eis",
        )
    }
}
