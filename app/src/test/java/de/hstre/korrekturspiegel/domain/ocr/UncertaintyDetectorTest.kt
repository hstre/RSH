package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UncertaintyDetectorTest {

    private val text = "Ich wahr gestern im Kino"

    private fun spans(vararg pairs: Pair<String, Float?>) =
        OcrElementSpans.locate(
            lineText = text,
            elements = pairs.map { it.first },
            confidences = pairs.map { it.second },
        )

    @Test
    fun `markiert Woerter unterhalb des Schwellenwerts`() {
        val result = UncertaintyDetector.detect(
            lineText = text,
            elements = spans(
                "Ich" to 0.95f,
                "wahr" to 0.62f,
                "gestern" to 0.91f,
                "im" to 0.88f,
                "Kino" to 0.93f,
            ),
            confidenceThreshold = 0.75f,
        )

        assertEquals(1, result.size)
        val span = result.single()
        assertEquals("wahr", text.substring(span.start, span.end))
        assertEquals(UncertaintyDetector.REASON_LOW_CONFIDENCE, span.reason)
        assertEquals(0.62f, span.confidence!!, 1e-6f)
    }

    @Test
    fun `fehlende Konfidenzwerte gelten nicht als Fehler`() {
        val result = UncertaintyDetector.detect(
            lineText = text,
            elements = spans(
                "Ich" to null,
                "wahr" to null,
                "gestern" to null,
                "im" to null,
                "Kino" to null,
            ),
            confidenceThreshold = 0.75f,
        )

        assertTrue("Ohne Konfidenzwerte darf nichts markiert werden: $result", result.isEmpty())
    }

    @Test
    fun `Schwellenwert wird beachtet`() {
        val elements = spans("Ich" to 0.80f, "wahr" to 0.62f)

        val strict = UncertaintyDetector.detect(text, elements, confidenceThreshold = 0.85f)
        val lenient = UncertaintyDetector.detect(text, elements, confidenceThreshold = 0.50f)

        assertEquals(2, strict.size)
        assertTrue(lenient.isEmpty())
    }

    @Test
    fun `leere Zeile gilt vollstaendig als unsicher`() {
        val result = UncertaintyDetector.detect(lineText = "   ", elements = emptyList())

        assertEquals(1, result.size)
        assertEquals(0, result.single().start)
        assertEquals(3, result.single().end)
        assertEquals(UncertaintyDetector.REASON_NO_TEXT, result.single().reason)
    }

    @Test
    fun `Ersatzzeichen werden markiert`() {
        val withReplacement = "Der Film hie� sehr gut"

        val result = UncertaintyDetector.detect(
            lineText = withReplacement,
            elements = emptyList(),
        )

        assertEquals(1, result.size)
        assertEquals("�", withReplacement.substring(result.single().start, result.single().end))
        assertEquals(UncertaintyDetector.REASON_UNUSUAL_CHARACTER, result.single().reason)
    }

    @Test
    fun `mehrere aufeinanderfolgende Ersatzzeichen werden zu einer Spanne`() {
        val line = "Wort ��� Ende"

        val result = UncertaintyDetector.detect(line, elements = emptyList())

        assertEquals(1, result.size)
        assertEquals(5, result.single().start)
        assertEquals(8, result.single().end)
    }

    @Test
    fun `deutsche Umlaute und Satzzeichen gelten als erwartbar`() {
        val line = "Es hieß „Der treue Wächter“ – sehr spannend!"

        val result = UncertaintyDetector.detect(line, elements = emptyList())

        assertTrue("Unerwartet markiert: $result", result.isEmpty())
    }

    @Test
    fun `ueberlappende Spannen werden zusammengefasst`() {
        val merged = UncertaintyDetector.merge(
            listOf(
                OcrUncertainty(4, 8, confidence = 0.6f),
                OcrUncertainty(6, 12, confidence = 0.4f),
                OcrUncertainty(20, 24),
            ),
        )

        assertEquals(2, merged.size)
        assertEquals(4, merged[0].start)
        assertEquals(12, merged[0].end)
        assertEquals(0.4f, merged[0].confidence!!, 1e-6f)
        assertEquals(20, merged[1].start)
    }

    @Test
    fun `direkt benachbarte Spannen werden zusammengefasst`() {
        val merged = UncertaintyDetector.merge(
            listOf(
                OcrUncertainty(0, 3),
                OcrUncertainty(3, 7),
            ),
        )

        assertEquals(1, merged.size)
        assertEquals(0, merged.single().start)
        assertEquals(7, merged.single().end)
    }

    @Test
    fun `Spannen ohne Breite werden verworfen`() {
        val merged = UncertaintyDetector.merge(
            listOf(
                OcrUncertainty(5, 5),
                OcrUncertainty(2, 4),
            ),
        )

        assertEquals(1, merged.size)
        assertEquals(2, merged.single().start)
    }

    @Test
    fun `Zeilenkonfidenz markiert die Zeile wenn keine Elemente vorliegen`() {
        val result = UncertaintyDetector.detect(
            lineText = text,
            elements = emptyList(),
            confidenceThreshold = 0.75f,
            lineConfidence = 0.4f,
        )

        assertEquals(1, result.size)
        assertEquals(0, result.single().start)
        assertEquals(text.length, result.single().end)
    }

    @Test
    fun `Schwellenwert wird auf den gueltigen Bereich begrenzt`() {
        assertEquals(0f, UncertaintyDetector.sanitizeThreshold(-3f), 1e-6f)
        assertEquals(1f, UncertaintyDetector.sanitizeThreshold(4.2f), 1e-6f)
        assertEquals(0.5f, UncertaintyDetector.sanitizeThreshold(0.5f), 1e-6f)
        assertEquals(
            UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
            UncertaintyDetector.sanitizeThreshold(Float.NaN),
            1e-6f,
        )
    }

    @Test
    fun `Element ohne Text wird gemeldet`() {
        // Ein leeres Element liegt zwischen zwei Woertern; die Spanne hat keine
        // Breite und wird daher nicht als faerbbare Markierung geliefert.
        val result = UncertaintyDetector.detect(
            lineText = text,
            elements = listOf(OcrElementSpan(text = "", start = 4, end = 4, confidence = null)),
        )

        assertTrue(result.isEmpty())
        assertNull(result.firstOrNull())
    }
}
