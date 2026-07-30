package de.hstre.korrekturspiegel.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffCalculatorTest {

    /** Liefert die markierten Stellen als Text, das liest sich in Fehlern besser. */
    private fun marked(text: String, spans: List<DiffSpan>): List<String> =
        spans.map { text.substring(it.start, it.end) }

    // ---------- Tokenisierung ----------

    @Test
    fun `Woerter Leerraum und Satzzeichen sind eigene Tokens`() {
        val tokens = DiffCalculator.tokenize("Ich war, ja!")

        assertEquals(
            listOf("Ich", " ", "war", ",", " ", "ja", "!"),
            tokens.map { it.text },
        )
        // Die Tokens decken den Text luecken- und ueberschneidungsfrei ab.
        assertEquals("Ich war, ja!", tokens.joinToString("") { it.text })
        tokens.zipWithNext { a, b -> assertEquals(a.end, b.start) }
    }

    @Test
    fun `Umlaute gehoeren zum Wort`() {
        val tokens = DiffCalculator.tokenize("Wächter hieß groß")

        assertEquals(listOf("Wächter", " ", "hieß", " ", "groß"), tokens.map { it.text })
    }

    @Test
    fun `leerer Text ergibt keine Tokens`() {
        assertTrue(DiffCalculator.tokenize("").isEmpty())
    }

    // ---------- Gleichheit ----------

    @Test
    fun `gleiche Zeilen ergeben keine Markierung`() {
        val diff = DiffCalculator.diff("Ich war gestern im Kino", "Ich war gestern im Kino")

        assertFalse(diff.hasChanges)
        assertTrue(diff.insertedSpans.isEmpty())
        assertTrue(diff.deletedSpans.isEmpty())
    }

    // ---------- Rechtschreibung ----------

    @Test
    fun `bei wahr zu war wird nur das geaenderte Zeichen markiert`() {
        val diff = DiffCalculator.diff("Ich wahr gestern im Kino", "Ich war gestern im Kino")

        // Zeichenweise: nur das ueberzaehlige h faellt weg.
        assertEquals(listOf("h"), marked(diff.originalText, diff.deletedSpans))
        assertTrue("Unerwartet eingefuegt: ${marked(diff.correctedText, diff.insertedSpans)}",
            diff.insertedSpans.isEmpty())
    }

    @Test
    fun `bei hies zu hiess wird nur das neue Zeichen markiert`() {
        val diff = DiffCalculator.diff("Der Film hies gut", "Der Film hieß gut")

        assertEquals(listOf("s"), marked(diff.originalText, diff.deletedSpans))
        assertEquals(listOf("ß"), marked(diff.correctedText, diff.insertedSpans))
    }

    // ---------- Gross- und Kleinschreibung ----------

    @Test
    fun `Grossschreibung markiert nur den geaenderten Buchstaben`() {
        val diff = DiffCalculator.diff("Meine Schwester hatte angst", "Meine Schwester hatte Angst")

        assertEquals(listOf("a"), marked(diff.originalText, diff.deletedSpans))
        assertEquals(listOf("A"), marked(diff.correctedText, diff.insertedSpans))
    }

    // ---------- Interpunktion ----------

    @Test
    fun `eingefuegtes Komma wird markiert`() {
        val diff = DiffCalculator.diff(
            "ein Film über einen Hund der ein",
            "ein Film über einen Hund, der ein",
        )

        assertEquals(listOf(","), marked(diff.correctedText, diff.insertedSpans))
        assertTrue(diff.deletedSpans.isEmpty())
    }

    @Test
    fun `angehaengter Punkt am Zeilenende wird markiert`() {
        val diff = DiffCalculator.diff("wurde es ganz still im Saal", "wurde es ganz still im Saal.")

        assertEquals(listOf("."), marked(diff.correctedText, diff.insertedSpans))
    }

    @Test
    fun `entferntes Satzzeichen wird in der Originalzeile markiert`() {
        val diff = DiffCalculator.diff("Er kam, und ging.", "Er kam und ging.")

        assertEquals(listOf(","), marked(diff.originalText, diff.deletedSpans))
        assertTrue(diff.insertedSpans.isEmpty())
    }

    // ---------- Woerter ----------

    @Test
    fun `ersetztes Wort wird vollstaendig markiert wenn es nichts gemeinsam hat`() {
        val diff = DiffCalculator.diff("wir noch ein eis essen", "wir noch ein Eis essen")

        assertEquals(listOf("e"), marked(diff.originalText, diff.deletedSpans))
        assertEquals(listOf("E"), marked(diff.correctedText, diff.insertedSpans))
    }

    @Test
    fun `eingefuegtes Wort wird markiert`() {
        val diff = DiffCalculator.diff("Ich ins Kino", "Ich ging ins Kino")

        val text = marked(diff.correctedText, diff.insertedSpans).joinToString("")
        assertTrue(text, text.contains("ging"))
        assertTrue(diff.deletedSpans.isEmpty())
    }

    @Test
    fun `mehrere Aenderungen in einer Zeile werden alle gefunden`() {
        val diff = DiffCalculator.diff(
            "ich wahr gestern im kino",
            "Ich war gestern im Kino.",
        )

        val eingefuegt = marked(diff.correctedText, diff.insertedSpans).joinToString("|")
        assertTrue(eingefuegt, eingefuegt.contains("I"))
        assertTrue(eingefuegt, eingefuegt.contains("K"))
        assertTrue(eingefuegt, eingefuegt.contains("."))
    }

    // ---------- Eigenschaften, die immer gelten muessen ----------

    @Test
    fun `Markierungen liegen immer innerhalb des jeweiligen Textes`() {
        val paare = listOf(
            "Ich wahr gestern im Kino" to "Ich war gestern im Kino",
            "" to "Neu",
            "Alt" to "",
            "abc" to "xyz",
            "Der treue Wächter" to "Der treue Wächter!",
            "a b c d e" to "a c e",
        )

        paare.forEach { (original, corrected) ->
            val diff = DiffCalculator.diff(original, corrected)
            diff.deletedSpans.forEach {
                assertTrue("$original: $it", it.start >= 0 && it.end <= original.length)
                assertTrue("$original: $it", it.end > it.start)
            }
            diff.insertedSpans.forEach {
                assertTrue("$corrected: $it", it.start >= 0 && it.end <= corrected.length)
                assertTrue("$corrected: $it", it.end > it.start)
            }
        }
    }

    @Test
    fun `Markierungen ueberschneiden sich nicht und sind sortiert`() {
        val diff = DiffCalculator.diff(
            "ich wahr gestern im kino und sah ein film",
            "Ich war gestern im Kino und sah einen Film.",
        )

        listOf(diff.insertedSpans, diff.deletedSpans).forEach { spans ->
            spans.zipWithNext { a, b ->
                assertTrue("$a und $b ueberschneiden sich", a.end <= b.start)
            }
        }
    }

    @Test
    fun `der Diff erzeugt keine Zeilenumbrueche`() {
        val diff = DiffCalculator.diff("Ich wahr gestern", "Ich war gestern")

        assertFalse(diff.originalText.contains("\n"))
        assertFalse(diff.correctedText.contains("\n"))
    }

    @Test
    fun `leerer Ausgangstext markiert die gesamte Korrektur`() {
        val diff = DiffCalculator.diff("", "Neuer Text")

        assertEquals(listOf("Neuer Text"), marked(diff.correctedText, diff.insertedSpans))
    }

    @Test
    fun `leere Korrektur markiert den gesamten Ausgangstext`() {
        val diff = DiffCalculator.diff("Alter Text", "")

        assertEquals(listOf("Alter Text"), marked(diff.originalText, diff.deletedSpans))
    }

    // ---------- Zeichenvergleich einzeln ----------

    @Test
    fun `Zeichenvergleich findet die kleinste Aenderung`() {
        val (deleted, inserted) = DiffCalculator.characterDiff("wahr", "war")

        assertEquals(listOf("h"), marked("wahr", deleted))
        assertTrue(inserted.isEmpty())
    }

    @Test
    fun `Zeichenvergleich fasst benachbarte Aenderungen zusammen`() {
        val (deleted, inserted) = DiffCalculator.characterDiff("Kino", "Kaufhaus")

        // Zusammengefasste, nicht zersplitterte Bereiche.
        assertTrue(deleted.size <= 2)
        assertTrue(inserted.size <= 2)
    }

    @Test
    fun `Bereiche werden zusammengefasst`() {
        val merged = DiffCalculator.merge(
            listOf(DiffSpan(0, 3), DiffSpan(3, 5), DiffSpan(10, 12), DiffSpan(4, 6)),
        )

        assertEquals(listOf(DiffSpan(0, 6), DiffSpan(10, 12)), merged)
    }
}
