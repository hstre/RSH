package de.hstre.korrekturspiegel.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrElementSpansTest {

    @Test
    fun `findet die Zeichenpositionen aller Woerter`() {
        val line = "Ich wahr gestern im Kino"

        val spans = OcrElementSpans.locate(
            lineText = line,
            elements = listOf("Ich", "wahr", "gestern", "im", "Kino"),
        )

        assertEquals(5, spans.size)
        assertEquals(listOf(0, 4, 9, 17, 20), spans.map { it.start })
        assertEquals(listOf(3, 8, 16, 19, 24), spans.map { it.end })
        spans.forEach { span ->
            assertEquals(span.text, line.substring(span.start, span.end))
        }
    }

    @Test
    fun `wiederholte Woerter erhalten unterschiedliche Positionen`() {
        val line = "und dann und dann Schluss"

        val spans = OcrElementSpans.locate(
            lineText = line,
            elements = listOf("und", "dann", "und", "dann", "Schluss"),
        )

        assertEquals(listOf(0, 4, 9, 13, 18), spans.map { it.start })
    }

    @Test
    fun `Konfidenzwerte werden den Woertern zugeordnet`() {
        val spans = OcrElementSpans.locate(
            lineText = "Ich wahr",
            elements = listOf("Ich", "wahr"),
            confidences = listOf(0.9f, 0.5f),
        )

        assertEquals(0.9f, spans[0].confidence!!, 1e-6f)
        assertEquals(0.5f, spans[1].confidence!!, 1e-6f)
    }

    @Test
    fun `fehlende Konfidenzliste ergibt null Werte`() {
        val spans = OcrElementSpans.locate(
            lineText = "Ich wahr",
            elements = listOf("Ich", "wahr"),
            confidences = listOf(0.9f),
        )

        assertEquals(0.9f, spans[0].confidence!!, 1e-6f)
        assertEquals(null, spans[1].confidence)
    }

    @Test
    fun `nicht auffindbare Woerter werden uebersprungen statt falsch positioniert`() {
        val spans = OcrElementSpans.locate(
            lineText = "Ich wahr im Kino",
            elements = listOf("Ich", "gestern", "im"),
        )

        assertEquals(listOf("Ich", "im"), spans.map { it.text })
        assertEquals(listOf(0, 9), spans.map { it.start })
    }

    @Test
    fun `leerer Zeilentext ergibt keine Positionen`() {
        val spans = OcrElementSpans.locate(lineText = "", elements = listOf("Ich"))

        assertTrue(spans.isEmpty())
    }

    @Test
    fun `Umlaute werden korrekt positioniert`() {
        val line = "Der Wächter hieß gut"

        val spans = OcrElementSpans.locate(
            lineText = line,
            elements = listOf("Der", "Wächter", "hieß", "gut"),
        )

        spans.forEach { span ->
            assertEquals(span.text, line.substring(span.start, span.end))
        }
    }
}
