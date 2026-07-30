package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineOrderingTest {

    private fun line(
        id: String,
        top: Float,
        left: Float = 0.1f,
        height: Float = 0.04f,
        width: Float = 0.5f,
    ) = OcrLine(
        id = id,
        originalText = id,
        editedText = id,
        boundingBox = NormalizedRect(left, top, left + width, top + height),
    )

    @Test
    fun `sortiert nach vertikaler Position`() {
        val lines = listOf(
            line("dritte", top = 0.50f),
            line("erste", top = 0.10f),
            line("zweite", top = 0.30f),
        )

        val sorted = LineOrdering.sort(lines, verticalTolerance = 0.01f)

        assertEquals(listOf("erste", "zweite", "dritte"), sorted.map { it.id })
    }

    @Test
    fun `sortiert bei nahezu gleicher Hoehe nach linker Kante`() {
        val lines = listOf(
            line("rechts", top = 0.201f, left = 0.60f),
            line("links", top = 0.200f, left = 0.10f),
            line("mitte", top = 0.203f, left = 0.35f),
        )

        val sorted = LineOrdering.sort(lines, verticalTolerance = 0.02f)

        assertEquals(listOf("links", "mitte", "rechts"), sorted.map { it.id })
    }

    @Test
    fun `trennt Zeilen ausserhalb der Toleranz nicht in ein Band`() {
        val lines = listOf(
            line("untenLinks", top = 0.30f, left = 0.10f),
            line("obenRechts", top = 0.20f, left = 0.80f),
        )

        // Toleranz kleiner als der Abstand: die obere Zeile bleibt vorn,
        // obwohl ihre linke Kante weiter rechts liegt.
        val sorted = LineOrdering.sort(lines, verticalTolerance = 0.02f)

        assertEquals(listOf("obenRechts", "untenLinks"), sorted.map { it.id })
    }

    @Test
    fun `Toleranz gilt gegen die erste Zeile des Bandes und summiert sich nicht auf`() {
        // Jede Zeile liegt 0.009 unter der vorherigen. Mit Toleranz 0.01 duerfen
        // sich die Zeilen nicht zu einem einzigen Band aufaddieren.
        val lines = listOf(
            line("a", top = 0.100f, left = 0.9f),
            line("b", top = 0.109f, left = 0.7f),
            line("c", top = 0.118f, left = 0.5f),
            line("d", top = 0.127f, left = 0.3f),
        )

        val sorted = LineOrdering.sort(lines, verticalTolerance = 0.01f)

        // a und b bilden ein Band (b liegt innerhalb der Toleranz von a),
        // danach beginnt mit c ein neues Band.
        assertEquals(listOf("b", "a", "d", "c"), sorted.map { it.id })
    }

    @Test
    fun `leere und einelementige Listen bleiben unveraendert`() {
        assertTrue(LineOrdering.sort(emptyList(), 0.01f).isEmpty())
        val single = listOf(line("nur eine", top = 0.4f))
        assertEquals(single.map { it.id }, LineOrdering.sort(single, 0.01f).map { it.id })
    }

    @Test
    fun `Lesereihenfolge leitet die Toleranz aus der medianen Zeilenhoehe ab`() {
        // Zeilenhoehe 0.04 -> Toleranz 0.02. Der Versatz von 0.01 liegt darunter,
        // die beiden Zeilen gelten also als gleich hoch.
        val lines = listOf(
            line("rechts", top = 0.31f, left = 0.60f, height = 0.04f),
            line("links", top = 0.30f, left = 0.10f, height = 0.04f),
        )

        val sorted = LineOrdering.sortByReadingOrder(lines)

        assertEquals(listOf("links", "rechts"), sorted.map { it.id })
    }

    @Test
    fun `mediane Zeilenhoehe bei gerader Anzahl ist der Mittelwert`() {
        val lines = listOf(
            line("a", top = 0.1f, height = 0.02f),
            line("b", top = 0.2f, height = 0.04f),
            line("c", top = 0.3f, height = 0.06f),
            line("d", top = 0.4f, height = 0.08f),
        )

        assertEquals(0.05f, LineOrdering.medianLineHeight(lines), 1e-5f)
        assertEquals(0f, LineOrdering.medianLineHeight(emptyList()), 1e-6f)
    }

    @Test
    fun `medianer Zeilenabstand`() {
        val lines = listOf(
            line("a", top = 0.10f),
            line("b", top = 0.20f),
            line("c", top = 0.32f),
        )

        assertEquals(0.11f, LineOrdering.medianLineSpacing(lines), 1e-5f)
    }

    @Test
    fun `medianer Zeilenabstand faellt bei einer Zeile auf die Zeilenhoehe zurueck`() {
        val lines = listOf(line("a", top = 0.1f, height = 0.037f))

        assertEquals(0.037f, LineOrdering.medianLineSpacing(lines), 1e-5f)
    }
}
