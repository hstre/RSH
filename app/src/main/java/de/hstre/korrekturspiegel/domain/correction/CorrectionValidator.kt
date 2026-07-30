package de.hstre.korrekturspiegel.domain.correction

import de.hstre.korrekturspiegel.domain.model.CorrectedLine

/**
 * Eine Antwort hat die Pruefung nicht bestanden.
 *
 * [problems] ist in einfacher Sprache gehalten: die Meldungen erscheinen in der
 * Oberflaeche und werden zugleich als Reparaturhinweis an das Modell
 * zurueckgegeben.
 */
class CorrectionValidationException(val problems: List<String>) : Exception(
    problems.joinToString(" "),
)

/**
 * Prueft eine Korrekturantwort, **bevor** sie angezeigt wird.
 *
 * Abschnitt 10 der Spezifikation verlangt:
 * - alle gesendeten Zeilen-Ids sind vorhanden,
 * - keine unbekannten Zeilen-Ids,
 * - `original` stimmt exakt mit dem gesendeten Text ueberein,
 * - keine Zeile fehlt, keine ist zusaetzlich da.
 *
 * Das ist kein Formalismus: verrutscht eine Zuordnung, steht die Korrektur
 * eines fremden Satzes unter der Schuelerzeile. Lieber gar kein Ergebnis als
 * ein falsch zugeordnetes.
 */
object CorrectionValidator {

    /**
     * @return die Zeilen in der Reihenfolge von [sent], oder ein Fehler mit
     *   allen gefundenen Problemen.
     */
    fun validate(
        sent: List<CorrectionRequestLine>,
        received: List<CorrectedLine>,
    ): Result<List<CorrectedLine>> {
        val problems = mutableListOf<String>()

        val sentById = sent.associateBy { it.lineId }
        val receivedById = mutableMapOf<String, CorrectedLine>()

        for (line in received) {
            when {
                line.lineId !in sentById ->
                    problems += "Unbekannte Zeilen-Id \"${line.lineId}\"."

                line.lineId in receivedById ->
                    problems += "Zeilen-Id \"${line.lineId}\" kommt mehrfach vor."

                else -> receivedById[line.lineId] = line
            }
        }

        val missing = sent.filter { it.lineId !in receivedById }
        if (missing.isNotEmpty()) {
            problems += "Es fehlen ${missing.size} Zeile(n): " +
                missing.joinToString(", ") { "\"${it.lineId}\"" } + "."
        }

        for (request in sent) {
            val line = receivedById[request.lineId] ?: continue
            if (line.originalText != request.text) {
                problems += "Bei Zeile \"${request.lineId}\" weicht das Feld \"original\" " +
                    "vom gesendeten Text ab."
            }
        }

        if (problems.isNotEmpty()) {
            return Result.failure(CorrectionValidationException(problems))
        }

        // In der Reihenfolge der Anfrage zurueckgeben, nicht in der der Antwort.
        return Result.success(sent.mapNotNull { receivedById[it.lineId] })
    }

    /**
     * Baut aus den Problemen einen kurzen Reparaturhinweis fuer den einen
     * erlaubten zweiten Versuch.
     */
    fun repairInstruction(problems: List<String>): String = buildString {
        append("Deine vorherige Antwort war ungültig:")
        problems.take(MAX_REPORTED_PROBLEMS).forEach { append("\n- ").append(it) }
        append(
            "\nAntworte erneut. Gib für jede gesendete line_id genau ein Element zurück, " +
                "übernimm das Feld \"original\" wortwörtlich aus der Eingabe und füge " +
                "keine weiteren Zeilen hinzu.",
        )
    }

    private const val MAX_REPORTED_PROBLEMS = 8
}
