package de.hstre.korrekturspiegel.data.correction

import de.hstre.korrekturspiegel.domain.correction.CorrectionRequestLine
import de.hstre.korrekturspiegel.domain.correction.CorrectionValidator
import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.pdf.PrintColor
import de.hstre.korrekturspiegel.domain.pdf.PrintGeometry
import de.hstre.korrekturspiegel.domain.pdf.PrintLayoutCalculator
import de.hstre.korrekturspiegel.domain.pdf.TextWidthMeasurer
import de.hstre.korrekturspiegel.util.DiffCalculator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prueft die Attrappe und damit zugleich den Weg von der Korrektur bis in das
 * Drucklayout — ohne Netz, ohne Modell.
 */
class FakeCorrectionEngineTest {

    private val engine = FakeCorrectionEngine()

    private val lines = listOf(
        CorrectionRequestLine("uuid-1", "Ich wahr gestern im Kino und sah"),
        CorrectionRequestLine("uuid-2", "Meine Schwester hatte angst"),
        CorrectionRequestLine("uuid-3", "wurde es ganz still im Saal."),
    )

    @Test
    fun `Attrappe korrigiert die bekannten Faelle`() = runTest {
        val result = engine.correct(lines).getOrThrow()

        assertEquals("Ich war gestern im Kino und sah", result.lines[0].correctedText)
        assertEquals("Meine Schwester hatte Angst", result.lines[1].correctedText)
        // Zeile ohne Fehler bleibt unveraendert.
        assertEquals("wurde es ganz still im Saal.", result.lines[2].correctedText)
        assertTrue(result.lines[2].changes.isEmpty())
        assertFalse(engine.requiresNetwork)
    }

    @Test
    fun `die Antwort der Attrappe besteht die Pruefung`() = runTest {
        val result = engine.correct(lines).getOrThrow()

        val validated = CorrectionValidator.validate(lines, result.lines)

        assertTrue(validated.isSuccess)
        assertEquals(3, validated.getOrThrow().size)
    }

    @Test
    fun `das Feld original bleibt woertlich erhalten`() = runTest {
        val result = engine.correct(lines).getOrThrow()

        result.lines.forEachIndexed { index, line ->
            assertEquals(lines[index].text, line.originalText)
        }
    }

    @Test
    fun `Attrappe kann einen Fehlschlag liefern`() = runTest {
        val fehlerhaft = FakeCorrectionEngine(
            result = { Result.failure(IllegalStateException("Testfehler")) },
        )

        val result = fehlerhaft.correct(lines)

        assertTrue(result.isFailure)
        assertEquals("Testfehler", result.exceptionOrNull()?.message)
    }

    @Test
    fun `Korrekturen erscheinen im Drucklayout rot`() = runTest {
        val result = engine.correct(lines).getOrThrow()
        val corrections = result.lines.associate { it.lineId to it.correctedText }

        val page = OcrPage(
            pageId = "p",
            imageWidth = 1240,
            imageHeight = 1754,
            lines = lines.mapIndexed { index, request ->
                OcrLine(
                    id = request.lineId,
                    originalText = request.text,
                    editedText = request.text,
                    boundingBox = NormalizedRect(0.1f, 0.1f + index * 0.1f, 0.9f, 0.14f + index * 0.1f),
                )
            },
        )

        val layout = PrintLayoutCalculator.calculate(
            page = page,
            geometry = PrintGeometry.a4(),
            measurer = TextWidthMeasurer { text, size -> text.length * size * 0.5f },
            corrections = corrections,
        )

        val erstesBand = layout.bands[0]
        assertFalse(erstesBand.correctionIsPlaceholder)
        assertEquals("Ich war gestern im Kino und sah", erstesBand.correction.text)

        // Rot markiert ist nur die tatsaechliche Aenderung, nicht das ganze Wort.
        val roteStellen = erstesBand.correction.spans
            .filter { it.color == PrintColor.CORRECTION }
            .map { erstesBand.correction.text.substring(it.start, it.end) }
        assertTrue(roteStellen.toString(), roteStellen.isEmpty() || roteStellen.all { it.length <= 2 })

        // Die dritte Zeile ist unveraendert und bekommt keine rote Markierung.
        assertTrue(layout.bands[2].correction.spans.isEmpty())
    }

    @Test
    fun `der Diff der Attrappe markiert nur das geaenderte Zeichen`() = runTest {
        val result = engine.correct(lines).getOrThrow()

        val diff = DiffCalculator.diff(
            result.lines[1].originalText,
            result.lines[1].correctedText,
        )

        assertEquals(
            listOf("A"),
            diff.insertedSpans.map { diff.correctedText.substring(it.start, it.end) },
        )
        assertEquals(
            listOf("a"),
            diff.deletedSpans.map { diff.originalText.substring(it.start, it.end) },
        )
    }
}
