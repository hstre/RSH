package de.hstre.korrekturspiegel.domain.correction

import de.hstre.korrekturspiegel.domain.model.CorrectedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Pruefung entscheidet, ob eine Antwort ueberhaupt angezeigt wird.
 *
 * Verrutscht eine Zuordnung, steht die Korrektur eines fremden Satzes unter der
 * Schuelerzeile — auf dem Ausdruck faellt das kaum auf. Lieber gar kein
 * Ergebnis als ein falsch zugeordnetes.
 */
class CorrectionValidatorTest {

    private val sent = listOf(
        CorrectionRequestLine("uuid-1", "Ich wahr gestern im Kino"),
        CorrectionRequestLine("uuid-2", "und sah ein Film."),
    )

    private fun line(id: String, original: String, corrected: String) =
        CorrectedLine(lineId = id, originalText = original, correctedText = corrected)

    @Test
    fun `gueltige Antwort wird angenommen`() {
        val received = listOf(
            line("uuid-1", "Ich wahr gestern im Kino", "Ich war gestern im Kino"),
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
        )

        val result = CorrectionValidator.validate(sent, received).getOrThrow()

        assertEquals(2, result.size)
        assertEquals("Ich war gestern im Kino", result[0].correctedText)
    }

    @Test
    fun `Reihenfolge der Anfrage wird wiederhergestellt`() {
        val received = listOf(
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
            line("uuid-1", "Ich wahr gestern im Kino", "Ich war gestern im Kino"),
        )

        val result = CorrectionValidator.validate(sent, received).getOrThrow()

        assertEquals(listOf("uuid-1", "uuid-2"), result.map { it.lineId })
    }

    @Test
    fun `fehlende Zeile wird abgelehnt`() {
        val received = listOf(line("uuid-1", "Ich wahr gestern im Kino", "Ich war gestern im Kino"))

        val result = CorrectionValidator.validate(sent, received)

        assertTrue(result.isFailure)
        val problems = (result.exceptionOrNull() as CorrectionValidationException).problems
        assertTrue(problems.toString(), problems.any { it.contains("fehlen") })
        assertTrue(problems.toString(), problems.any { it.contains("uuid-2") })
    }

    @Test
    fun `unbekannte Zeilen-Id wird abgelehnt`() {
        val received = listOf(
            line("uuid-1", "Ich wahr gestern im Kino", "Ich war gestern im Kino"),
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
            line("uuid-3", "erfunden", "erfunden"),
        )

        val result = CorrectionValidator.validate(sent, received)

        assertTrue(result.isFailure)
        val problems = (result.exceptionOrNull() as CorrectionValidationException).problems
        assertTrue(problems.toString(), problems.any { it.contains("Unbekannte") })
    }

    @Test
    fun `doppelte Zeilen-Id wird abgelehnt`() {
        val received = listOf(
            line("uuid-1", "Ich wahr gestern im Kino", "Ich war gestern im Kino"),
            line("uuid-1", "Ich wahr gestern im Kino", "Etwas anderes"),
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
        )

        val result = CorrectionValidator.validate(sent, received)

        assertTrue(result.isFailure)
        val problems = (result.exceptionOrNull() as CorrectionValidationException).problems
        assertTrue(problems.toString(), problems.any { it.contains("mehrfach") })
    }

    @Test
    fun `abweichendes Feld original wird abgelehnt`() {
        // Das Modell hat den Ausgangstext stillschweigend veraendert - dann
        // stimmt die Zuordnung nicht mehr verlaesslich.
        val received = listOf(
            line("uuid-1", "Ich war gestern im Kino", "Ich war gestern im Kino"),
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
        )

        val result = CorrectionValidator.validate(sent, received)

        assertTrue(result.isFailure)
        val problems = (result.exceptionOrNull() as CorrectionValidationException).problems
        assertTrue(problems.toString(), problems.any { it.contains("original") })
    }

    @Test
    fun `Abweichung nur in Leerzeichen wird ebenfalls abgelehnt`() {
        val received = listOf(
            line("uuid-1", "Ich wahr gestern im  Kino", "Ich war gestern im Kino"),
            line("uuid-2", "und sah ein Film.", "und sah einen Film."),
        )

        assertTrue(CorrectionValidator.validate(sent, received).isFailure)
    }

    @Test
    fun `leere Antwort bei gesendeten Zeilen wird abgelehnt`() {
        val result = CorrectionValidator.validate(sent, emptyList())

        assertTrue(result.isFailure)
    }

    @Test
    fun `keine gesendeten Zeilen ergeben ein leeres gueltiges Ergebnis`() {
        val result = CorrectionValidator.validate(emptyList(), emptyList())

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun `mehrere Probleme werden gesammelt gemeldet`() {
        val received = listOf(
            line("uuid-1", "falscher Ausgangstext", "Ich war gestern im Kino"),
            line("uuid-9", "erfunden", "erfunden"),
        )

        val result = CorrectionValidator.validate(sent, received)

        val problems = (result.exceptionOrNull() as CorrectionValidationException).problems
        assertTrue(problems.size >= 2)
    }

    @Test
    fun `der Reparaturhinweis nennt die Probleme und die Erwartung`() {
        val hint = CorrectionValidator.repairInstruction(
            listOf("Es fehlen 1 Zeile(n): \"uuid-2\".", "Unbekannte Zeilen-Id \"uuid-9\"."),
        )

        assertTrue(hint, hint.contains("uuid-2"))
        assertTrue(hint, hint.contains("uuid-9"))
        assertTrue(hint, hint.contains("line_id"))
        assertTrue(hint, hint.contains("original"))
    }
}
