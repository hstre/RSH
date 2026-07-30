package de.hstre.korrekturspiegel.domain.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Zerlegung darf den Text nicht veraendern.
 *
 * Fuer eine App, die eine Schuelerarbeit buchstabengetreu wiedergeben soll,
 * waere ein beim Einfaerben verschlucktes oder verdoppeltes Zeichen ein
 * stiller, im Ausdruck kaum bemerkbarer Fehler.
 */
class TextSegmentationTest {

    private val text = "Ich wahr gestern im Kino"

    private fun joined(segments: List<TextSegment>) = segments.joinToString("") { it.text }

    @Test
    fun `ohne Spannen bleibt ein einziger Abschnitt`() {
        val segments = TextSegmentation.split(text, emptyList(), PrintColor.TEXT)

        assertEquals(1, segments.size)
        assertEquals(text, segments.single().text)
        assertEquals(PrintColor.TEXT, segments.single().color)
    }

    @Test
    fun `eine Spanne teilt in drei Abschnitte`() {
        val segments = TextSegmentation.split(
            text,
            listOf(ColoredSpan(4, 8, PrintColor.UNCERTAIN)),
            PrintColor.TEXT,
        )

        assertEquals(3, segments.size)
        assertEquals("Ich ", segments[0].text)
        assertEquals("wahr", segments[1].text)
        assertEquals(PrintColor.UNCERTAIN, segments[1].color)
        assertEquals(" gestern im Kino", segments[2].text)
        assertEquals(text, joined(segments))
    }

    @Test
    fun `Spanne am Textanfang erzeugt keinen leeren Abschnitt`() {
        val segments = TextSegmentation.split(
            text,
            listOf(ColoredSpan(0, 3, PrintColor.UNCERTAIN)),
            PrintColor.TEXT,
        )

        assertEquals(2, segments.size)
        assertEquals("Ich", segments[0].text)
        assertTrue(segments.none { it.text.isEmpty() })
        assertEquals(text, joined(segments))
    }

    @Test
    fun `Spanne am Textende erzeugt keinen leeren Abschnitt`() {
        val segments = TextSegmentation.split(
            text,
            listOf(ColoredSpan(20, text.length, PrintColor.UNCERTAIN)),
            PrintColor.TEXT,
        )

        assertEquals(2, segments.size)
        assertEquals("Kino", segments.last().text)
        assertEquals(text, joined(segments))
    }

    @Test
    fun `mehrere Spannen bleiben in Reihenfolge und vollstaendig`() {
        val segments = TextSegmentation.split(
            text,
            listOf(
                ColoredSpan(20, 24, PrintColor.CORRECTION),
                ColoredSpan(0, 3, PrintColor.UNCERTAIN),
            ),
            PrintColor.TEXT,
        )

        assertEquals(text, joined(segments))
        assertEquals("Ich", segments.first().text)
        assertEquals(PrintColor.UNCERTAIN, segments.first().color)
        assertEquals("Kino", segments.last().text)
        assertEquals(PrintColor.CORRECTION, segments.last().color)
    }

    @Test
    fun `ueberlappende Spannen verdoppeln keine Zeichen`() {
        val segments = TextSegmentation.split(
            text,
            listOf(
                ColoredSpan(4, 10, PrintColor.UNCERTAIN),
                ColoredSpan(6, 16, PrintColor.CORRECTION),
            ),
            PrintColor.TEXT,
        )

        assertEquals(text, joined(segments))
    }

    @Test
    fun `vollstaendig enthaltene Spannen verdoppeln keine Zeichen`() {
        val segments = TextSegmentation.split(
            text,
            listOf(
                ColoredSpan(0, 20, PrintColor.UNCERTAIN),
                ColoredSpan(4, 8, PrintColor.CORRECTION),
            ),
            PrintColor.TEXT,
        )

        assertEquals(text, joined(segments))
    }

    @Test
    fun `Spannen ausserhalb des Textes werden begrenzt`() {
        val segments = TextSegmentation.split(
            text,
            listOf(
                ColoredSpan(-5, 3, PrintColor.UNCERTAIN),
                ColoredSpan(100, 200, PrintColor.CORRECTION),
            ),
            PrintColor.TEXT,
        )

        assertEquals(text, joined(segments))
        assertEquals("Ich", segments.first().text)
    }

    @Test
    fun `Spannen ohne Breite werden verworfen`() {
        val segments = TextSegmentation.split(
            text,
            listOf(ColoredSpan(5, 5, PrintColor.UNCERTAIN)),
            PrintColor.TEXT,
        )

        assertEquals(1, segments.size)
        assertEquals(text, joined(segments))
    }

    @Test
    fun `leerer Text ergibt keine Abschnitte`() {
        assertTrue(
            TextSegmentation.split("", listOf(ColoredSpan(0, 3, PrintColor.UNCERTAIN)), PrintColor.TEXT)
                .isEmpty(),
        )
    }

    @Test
    fun `Umlaute bleiben unversehrt`() {
        val umlaute = "Der Wächter hieß groß"

        val segments = TextSegmentation.split(
            umlaute,
            listOf(ColoredSpan(4, 11, PrintColor.UNCERTAIN)),
            PrintColor.TEXT,
        )

        assertEquals(umlaute, joined(segments))
        assertEquals("Wächter", segments[1].text)
    }
}
