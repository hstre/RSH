package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LineEditorTest {

    private fun line(
        id: String,
        text: String,
        top: Float,
        height: Float = 0.04f,
        uncertainties: List<OcrUncertainty> = emptyList(),
        confidence: Float? = null,
    ) = OcrLine(
        id = id,
        originalText = text,
        editedText = text,
        boundingBox = NormalizedRect(0.1f, top, 0.9f, top + height),
        uncertainties = uncertainties,
        confidence = confidence,
    )

    private fun page(vararg lines: OcrLine) = OcrPage(
        pageId = "p",
        imageWidth = 1000,
        imageHeight = 2000,
        lines = lines.toList(),
    )

    @Test
    fun `Textaenderung setzt bestaetigt und entfernt Unsicherheiten`() {
        val start = page(
            line("a", "Ich wahr da", top = 0.1f, uncertainties = listOf(OcrUncertainty(4, 8))),
        )

        val result = LineEditor.updateText(start, "a", "Ich war da")

        val line = result.lines.single()
        assertEquals("Ich war da", line.editedText)
        // Der Erkennungstext bleibt zur Nachvollziehbarkeit erhalten.
        assertEquals("Ich wahr da", line.originalText)
        assertTrue(line.manuallyConfirmed)
        assertTrue(line.uncertainties.isEmpty())
        assertTrue(line.isEdited)
    }

    @Test
    fun `unbekannte Zeilen-Id laesst die Seite unveraendert`() {
        val start = page(line("a", "Text", top = 0.1f))

        assertSame(start, LineEditor.updateText(start, "unbekannt", "Neu"))
        assertSame(start, LineEditor.delete(start, "unbekannt"))
        assertSame(start, LineEditor.mergeWithNext(start, "unbekannt"))
        assertSame(start, LineEditor.mergeWithPrevious(start, "unbekannt"))
        assertSame(start, LineEditor.split(start, "unbekannt", 2, "neu"))
        assertSame(start, LineEditor.insertEmptyLineAfter(start, "unbekannt", "neu"))
    }

    @Test
    fun `Loeschen entfernt genau eine Zeile`() {
        val start = page(
            line("a", "eins", top = 0.1f),
            line("b", "zwei", top = 0.2f),
            line("c", "drei", top = 0.3f),
        )

        val result = LineEditor.delete(start, "b")

        assertEquals(listOf("a", "c"), result.lines.map { it.id })
    }

    @Test
    fun `Verbinden mit der Zeile darunter fuegt ein Leerzeichen ein`() {
        val start = page(
            line("a", "Ich wahr gestern", top = 0.10f),
            line("b", "im Kino", top = 0.20f),
        )

        val result = LineEditor.mergeWithNext(start, "a")

        assertEquals(1, result.lines.size)
        val merged = result.lines.single()
        assertEquals("a", merged.id)
        assertEquals("Ich wahr gestern im Kino", merged.editedText)
        assertEquals("Ich wahr gestern im Kino", merged.originalText)
        assertTrue(merged.manuallyConfirmed)
        // Die Box umschliesst beide Zeilen.
        assertEquals(0.10f, merged.boundingBox.top, 1e-6f)
        assertEquals(0.24f, merged.boundingBox.bottom, 1e-6f)
    }

    @Test
    fun `Verbinden mit der Zeile darueber liefert dasselbe Ergebnis`() {
        val start = page(
            line("a", "Ich wahr gestern", top = 0.10f),
            line("b", "im Kino", top = 0.20f),
        )

        val viaNext = LineEditor.mergeWithNext(start, "a")
        val viaPrevious = LineEditor.mergeWithPrevious(start, "b")

        assertEquals(
            viaNext.lines.map { it.editedText },
            viaPrevious.lines.map { it.editedText },
        )
        assertEquals(viaNext.lines.map { it.id }, viaPrevious.lines.map { it.id })
    }

    @Test
    fun `Verbinden verschiebt die Unsicherheiten der unteren Zeile`() {
        val start = page(
            line("a", "Ich wahr", top = 0.1f, uncertainties = listOf(OcrUncertainty(4, 8))),
            line("b", "hies gut", top = 0.2f, uncertainties = listOf(OcrUncertainty(0, 4))),
        )

        val result = LineEditor.mergeWithNext(start, "a")
        val merged = result.lines.single()

        assertEquals("Ich wahr hies gut", merged.editedText)
        assertEquals(2, merged.uncertainties.size)
        assertEquals("wahr", merged.editedText.substring(4, 8))
        val second = merged.uncertainties[1]
        assertEquals("hies", merged.editedText.substring(second.start, second.end))
    }

    @Test
    fun `Verbinden an den Raendern ist wirkungslos`() {
        val start = page(
            line("a", "eins", top = 0.1f),
            line("b", "zwei", top = 0.2f),
        )

        assertSame(start, LineEditor.mergeWithPrevious(start, "a"))
        assertSame(start, LineEditor.mergeWithNext(start, "b"))
    }

    @Test
    fun `Verbinden nimmt die kleinere Konfidenz`() {
        val start = page(
            line("a", "eins", top = 0.1f, confidence = 0.9f),
            line("b", "zwei", top = 0.2f, confidence = 0.4f),
        )

        val merged = LineEditor.mergeWithNext(start, "a").lines.single()

        assertEquals(0.4f, merged.confidence!!, 1e-6f)
    }

    @Test
    fun `Teilen erzeugt zwei Zeilen und teilt die Box waagerecht`() {
        val start = page(line("a", "Ich wahr im Kino", top = 0.10f, height = 0.04f))

        val result = LineEditor.split(start, "a", at = 8, newLineId = "neu")

        assertEquals(2, result.lines.size)
        assertEquals("Ich wahr", result.lines[0].editedText)
        assertEquals(" im Kino", result.lines[1].editedText)
        assertEquals("neu", result.lines[1].id)

        assertEquals(0.10f, result.lines[0].boundingBox.top, 1e-6f)
        assertEquals(0.12f, result.lines[0].boundingBox.bottom, 1e-6f)
        assertEquals(0.12f, result.lines[1].boundingBox.top, 1e-6f)
        assertEquals(0.14f, result.lines[1].boundingBox.bottom, 1e-6f)
    }

    @Test
    fun `Teilen verteilt die Unsicherheiten auf beide Haelften`() {
        val start = page(
            line(
                "a",
                "Ich wahr hies gut",
                top = 0.1f,
                uncertainties = listOf(OcrUncertainty(4, 8), OcrUncertainty(9, 13)),
            ),
        )

        val result = LineEditor.split(start, "a", at = 8, newLineId = "neu")

        val upper = result.lines[0]
        val lower = result.lines[1]
        assertEquals(1, upper.uncertainties.size)
        assertEquals("wahr", upper.editedText.substring(4, 8))
        assertEquals(1, lower.uncertainties.size)
        val span = lower.uncertainties.single()
        assertEquals("hies", lower.editedText.substring(span.start, span.end))
    }

    @Test
    fun `Teilen an den Raendern ist wirkungslos`() {
        val start = page(line("a", "Text", top = 0.1f))

        assertSame(start, LineEditor.split(start, "a", at = 0, newLineId = "neu"))
        assertSame(start, LineEditor.split(start, "a", at = 4, newLineId = "neu"))
        assertSame(start, LineEditor.split(start, "a", at = 99, newLineId = "neu"))
        assertSame(start, LineEditor.split(start, "a", at = -1, newLineId = "neu"))
    }

    @Test
    fun `leere Zeile wird in den Zwischenraum eingefuegt`() {
        val start = page(
            line("a", "eins", top = 0.10f, height = 0.04f),
            line("b", "zwei", top = 0.20f, height = 0.04f),
        )

        val result = LineEditor.insertEmptyLineAfter(start, "a", "neu")

        assertEquals(listOf("a", "neu", "b"), result.lines.map { it.id })
        val inserted = result.lines[1]
        assertEquals("", inserted.editedText)
        assertTrue(inserted.manuallyConfirmed)
        assertEquals(0.14f, inserted.boundingBox.top, 1e-6f)
        assertEquals(0.20f, inserted.boundingBox.bottom, 1e-6f)
    }

    @Test
    fun `leere Zeile nach der letzten Zeile nutzt die Zeilenhoehe`() {
        val start = page(line("a", "eins", top = 0.10f, height = 0.04f))

        val result = LineEditor.insertEmptyLineAfter(start, "a", "neu")

        val inserted = result.lines[1]
        assertEquals(0.14f, inserted.boundingBox.top, 1e-6f)
        assertEquals(0.18f, inserted.boundingBox.bottom, 1e-6f)
    }

    @Test
    fun `confirm aendert den Text nicht`() {
        val start = page(line("a", "Ich wahr", top = 0.1f))

        val result = LineEditor.confirm(start, "a")

        val line = result.lines.single()
        assertTrue(line.manuallyConfirmed)
        assertEquals("Ich wahr", line.editedText)
        assertFalse(line.isEdited)
    }
}
