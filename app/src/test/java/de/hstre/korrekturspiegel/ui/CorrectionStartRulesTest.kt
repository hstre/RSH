package de.hstre.korrekturspiegel.ui

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.ui.correction.CorrectionRow
import de.hstre.korrekturspiegel.ui.correction.CorrectionUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Startbedingungen der Korrektur.
 *
 * Abschnitt 16 der Spezifikation verlangt ausdruecklich die Zusicherung
 * "Korrektur kann ohne API-Key nicht gestartet werden", Abschnitt 10 zusaetzlich
 * "erst nach Bestaetigung der Transkription". Beides ist reine Zustandslogik
 * und laesst sich damit ohne Geraet pruefen — belastbarer als ein UI-Test, der
 * nur nachsieht, ob eine Schaltflaeche existiert.
 */
class CorrectionStartRulesTest {

    private val zeile = CorrectionRow(
        line = OcrLine(
            id = "a",
            originalText = "Ich wahr da",
            editedText = "Ich wahr da",
            boundingBox = NormalizedRect(0.1f, 0.1f, 0.9f, 0.14f),
        ),
        lineNumber = 1,
        corrected = null,
        diff = null,
    )

    private val bereit = CorrectionUiState(
        rows = listOf(zeile),
        transcriptionConfirmed = true,
        hasApiKey = true,
        modelId = "anbieter/modell",
        loading = false,
    )

    @Test
    fun `mit Bestaetigung Schluessel und Modell ist der Start moeglich`() {
        assertTrue(bereit.canStart)
    }

    @Test
    fun `ohne API-Schluessel ist der Start gesperrt`() {
        assertFalse(bereit.copy(hasApiKey = false).canStart)
    }

    @Test
    fun `ohne bestaetigte Transkription ist der Start gesperrt`() {
        assertFalse(bereit.copy(transcriptionConfirmed = false).canStart)
    }

    @Test
    fun `ohne Modell-ID ist der Start gesperrt`() {
        assertFalse(bereit.copy(modelId = "").canStart)
        assertFalse(bereit.copy(modelId = "   ").canStart)
    }

    @Test
    fun `waehrend eines laufenden Aufrufs ist der Start gesperrt`() {
        assertFalse(bereit.copy(running = true).canStart)
    }

    @Test
    fun `im Ausgangszustand ist der Start gesperrt`() {
        assertFalse(CorrectionUiState().canStart)
    }

    @Test
    fun `geaenderte Zeilen werden gezaehlt`() {
        val ohne = bereit
        assertTrue(ohne.changedLineCount == 0)
    }
}
