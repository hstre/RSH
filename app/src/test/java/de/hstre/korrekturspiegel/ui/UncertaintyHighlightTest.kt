package de.hstre.korrekturspiegel.ui

import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import de.hstre.korrekturspiegel.ui.components.annotateUncertainties
import de.hstre.korrekturspiegel.ui.theme.KorrekturFarben
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prueft, dass unsichere Stellen blau eingefaerbt werden und dass fehlerhafte
 * Indizes nicht zu einer Ausnahme fuehren.
 *
 * `buildAnnotatedString` ist reines Kotlin und laeuft ohne Android-Laufzeit,
 * deshalb genuegt hier ein JVM-Unit-Test.
 */
class UncertaintyHighlightTest {

    private val farben = KorrekturFarben.Druck
    private val text = "Ich wahr gestern im Kino"

    @Test
    fun `Text bleibt unveraendert und die unsichere Stelle wird blau`() {
        val annotated = annotateUncertainties(
            text = text,
            uncertainties = listOf(OcrUncertainty(4, 8)),
            farben = farben,
        )

        assertEquals(text, annotated.text)
        val styles = annotated.spanStyles
        assertEquals(1, styles.size)
        assertEquals(4, styles[0].start)
        assertEquals(8, styles[0].end)
        assertEquals(farben.unsicher, styles[0].item.color)
    }

    @Test
    fun `ohne Unsicherheiten gibt es keine Einfaerbung`() {
        val annotated = annotateUncertainties(text, emptyList(), farben)

        assertTrue(annotated.spanStyles.isEmpty())
        assertEquals(text, annotated.text)
    }

    @Test
    fun `mehrere Stellen werden einzeln eingefaerbt`() {
        val annotated = annotateUncertainties(
            text = text,
            uncertainties = listOf(OcrUncertainty(0, 3), OcrUncertainty(20, 24)),
            farben = farben,
        )

        assertEquals(2, annotated.spanStyles.size)
        assertEquals(0, annotated.spanStyles[0].start)
        assertEquals(20, annotated.spanStyles[1].start)
    }

    @Test
    fun `Indizes ausserhalb des Textes werden begrenzt statt zu einem Absturz zu fuehren`() {
        val annotated = annotateUncertainties(
            text = text,
            uncertainties = listOf(
                OcrUncertainty(-5, 3),
                OcrUncertainty(20, 999),
                // Vollstaendig ausserhalb: wird verworfen.
                OcrUncertainty(500, 600),
                // Ohne Breite: wird verworfen.
                OcrUncertainty(10, 10),
            ),
            farben = farben,
        )

        assertEquals(2, annotated.spanStyles.size)
        assertEquals(0, annotated.spanStyles[0].start)
        assertEquals(3, annotated.spanStyles[0].end)
        assertEquals(20, annotated.spanStyles[1].start)
        assertEquals(text.length, annotated.spanStyles[1].end)
    }

    @Test
    fun `vertauschte Indizes fuehren nicht zu einer Einfaerbung`() {
        val annotated = annotateUncertainties(
            text = text,
            uncertainties = listOf(OcrUncertainty(start = 12, end = 4)),
            farben = farben,
        )

        assertTrue(annotated.spanStyles.isEmpty())
    }
}
