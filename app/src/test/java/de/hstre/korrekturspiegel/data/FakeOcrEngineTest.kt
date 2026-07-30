package de.hstre.korrekturspiegel.data

import de.hstre.korrekturspiegel.data.ocr.FakeOcrEngine
import de.hstre.korrekturspiegel.data.ocr.SampleOcrPages
import de.hstre.korrekturspiegel.data.ocr.SampleStudentText
import de.hstre.korrekturspiegel.domain.ocr.LineOrdering
import de.hstre.korrekturspiegel.domain.ocr.OcrInputImage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FakeOcrEngineTest {

    private val input = OcrInputImage(
        imageFile = File("nicht-vorhanden.jpg"),
        width = 1240,
        height = 1754,
    )

    @Test
    fun `Attrappe liefert die Beispielseite`() = runTest {
        val engine = FakeOcrEngine()

        val page = engine.recognize(input).getOrThrow()

        assertEquals(SampleStudentText.LINES.size, page.lines.size)
        assertEquals(1240, page.imageWidth)
        assertEquals(1754, page.imageHeight)
        assertFalse(engine.requiresNetwork)
    }

    @Test
    fun `Attrappe uebertraegt den Text buchstabengetreu`() = runTest {
        val page = FakeOcrEngine().recognize(input).getOrThrow()

        // Die Fehler der Schuelerarbeit bleiben erhalten.
        assertEquals("Ich wahr gestern im Kino und sah", page.lines[1].editedText)
        assertEquals("ein Film über einen Hund der ein", page.lines[2].editedText)
        assertEquals("wir noch ein eis essen.", page.lines.last().editedText)
        page.lines.forEach { line ->
            assertEquals(line.originalText, line.editedText)
            assertFalse(line.manuallyConfirmed)
        }
    }

    @Test
    fun `Beispielseite ist nach Leserichtung sortiert`() = runTest {
        val page = FakeOcrEngine().recognize(input).getOrThrow()

        val tops = page.lines.map { it.boundingBox.top }
        assertEquals(tops.sorted(), tops)
        assertEquals(
            page.lines.map { it.id },
            LineOrdering.sortByReadingOrder(page.lines).map { it.id },
        )
    }

    @Test
    fun `Beispielseite enthaelt unsichere Stellen mit Alternativen`() {
        val page = SampleOcrPages.studentPage()

        val uncertainLines = page.lines.filter { it.uncertainties.isNotEmpty() }
        assertEquals(SampleStudentText.UNCERTAIN_SPANS.size, uncertainLines.size)

        uncertainLines.forEach { line ->
            val span = line.uncertainties.single()
            assertTrue(span.end > span.start)
            assertTrue(span.end <= line.editedText.length)
            assertTrue(span.alternatives.size > 1)
            assertTrue(span.confidence!! < 0.75f)
        }
    }

    @Test
    fun `Begrenzungsboxen liegen im Bild`() {
        val page = SampleOcrPages.studentPage()

        page.lines.forEach { line ->
            val box = line.boundingBox
            assertTrue("left=${box.left}", box.left in 0f..1f)
            assertTrue("top=${box.top}", box.top in 0f..1f)
            assertTrue("right=${box.right}", box.right in 0f..1f)
            assertTrue("bottom=${box.bottom}", box.bottom in 0f..1f)
            assertTrue("Breite=${box.width}", box.width > 0f)
            assertTrue("Hoehe=${box.height}", box.height > 0f)
        }
    }

    @Test
    fun `Attrappe kann einen Fehlschlag liefern`() = runTest {
        val engine = FakeOcrEngine(result = { Result.failure(IllegalStateException("Testfehler")) })

        val result = engine.recognize(input)

        assertTrue(result.isFailure)
        assertEquals("Testfehler", result.exceptionOrNull()?.message)
    }
}
