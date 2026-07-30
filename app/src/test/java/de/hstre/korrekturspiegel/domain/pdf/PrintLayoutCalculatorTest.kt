package de.hstre.korrekturspiegel.domain.pdf

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import de.hstre.korrekturspiegel.domain.ocr.LineEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintLayoutCalculatorTest {

    /**
     * Ersatzmass statt `Paint`: jedes Zeichen ist halb so breit wie die
     * Schriftgroesse. Damit sind Breitenrechnungen im Test exakt vorhersagbar.
     */
    private val measurer = TextWidthMeasurer { text, size -> text.length * size * 0.5f }

    private val geometry = PrintGeometry.a4()

    private fun line(
        id: String,
        text: String,
        top: Float,
        left: Float = 0.1f,
        height: Float = 0.03f,
        right: Float = 0.9f,
        uncertainties: List<OcrUncertainty> = emptyList(),
    ) = OcrLine(
        id = id,
        originalText = text,
        editedText = text,
        boundingBox = NormalizedRect(left, top, right, top + height),
        uncertainties = uncertainties,
    )

    private fun page(vararg lines: OcrLine) =
        OcrPage(pageId = "p", imageWidth = 1240, imageHeight = 1754, lines = lines.toList())

    @Test
    fun `A4 hat die erwarteten Masse und Raender`() {
        assertEquals(595f, geometry.pageWidthPt, 0.5f)
        assertEquals(842f, geometry.pageHeightPt, 0.5f)
        assertEquals(36f, geometry.contentLeftPt, 0.001f)
        assertEquals(559f, geometry.contentRightPt, 0.5f)
        assertEquals(523f, geometry.contentWidthPt, 0.5f)
        assertEquals(770f, geometry.contentHeightPt, 0.5f)
    }

    @Test
    fun `Bandoberkante entspricht der Position der Schuelerzeile`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "erste", top = 0.10f),
                line("b", "zweite", top = 0.20f),
            ),
            geometry,
            measurer,
        )

        // contentTop 36 + 0.10 * 770 = 113
        assertEquals(113f, layout.bands[0].topPt, 0.5f)
        // contentTop 36 + 0.20 * 770 = 190
        assertEquals(190f, layout.bands[1].topPt, 0.5f)
    }

    @Test
    fun `Bandunterkante ist die Oberkante der naechsten Zeile`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "erste", top = 0.10f),
                line("b", "zweite", top = 0.20f),
            ),
            geometry,
            measurer,
        )

        assertEquals(layout.bands[1].topPt, layout.bands[0].bottomPt, 0.001f)
    }

    @Test
    fun `letztes Band nutzt Unterkante plus medianen Zeilenabstand`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "erste", top = 0.10f, height = 0.03f),
                line("b", "zweite", top = 0.20f, height = 0.03f),
            ),
            geometry,
            measurer,
        )

        // Median-Abstand 0.10; letzte Zeile: bottom 0.23 + 0.10 = 0.33
        // -> 36 + 0.33 * 770 = 290.1
        assertEquals(290.1f, layout.bands[1].bottomPt, 0.5f)
    }

    @Test
    fun `Baender ueberlappen sich nicht und folgen aufeinander`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "eins", top = 0.10f),
                line("b", "zwei", top = 0.25f),
                line("c", "drei", top = 0.40f),
            ),
            geometry,
            measurer,
        )

        layout.bands.zipWithNext { current, next ->
            assertTrue(
                "Band ${current.lineNumber} ragt in Band ${next.lineNumber}",
                current.bottomPt <= next.topPt + 0.001f,
            )
        }
    }

    @Test
    fun `die Seitenhoehe verdoppelt sich nicht`() {
        // Zehn Zeilen ueber die ganze Seite: das letzte Band darf den
        // bedruckbaren Bereich nicht verlassen.
        val lines = (0 until 10).map { index ->
            line("z$index", "Zeile $index", top = 0.05f + index * 0.09f)
        }

        val layout = PrintLayoutCalculator.calculate(page(*lines.toTypedArray()), geometry, measurer)

        assertTrue(layout.bands.last().bottomPt <= geometry.contentBottomPt + 0.001f)
        layout.bands.forEach { band ->
            assertTrue(band.topPt >= geometry.contentTopPt - 0.001f)
            assertTrue(band.correction.baselineYPt <= geometry.contentBottomPt + 0.001f)
        }
    }

    @Test
    fun `Transkription steht im oberen und Korrektur im unteren Drittel`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "erste", top = 0.10f),
                line("b", "zweite", top = 0.20f),
            ),
            geometry,
            measurer,
        )

        val band = layout.bands[0]
        val height = band.heightPt
        assertEquals(band.topPt + height / 3f, band.transcription.baselineYPt, 0.001f)
        assertEquals(band.topPt + height * 2f / 3f, band.correction.baselineYPt, 0.001f)
        assertTrue(band.transcription.baselineYPt < band.correction.baselineYPt)
    }

    @Test
    fun `waagerechte Position folgt der Zeile im Bild`() {
        val layout = PrintLayoutCalculator.calculate(
            page(line("a", "eingerueckt", top = 0.10f, left = 0.25f)),
            geometry,
            measurer,
        )

        // textLeft 56 + 0.25 * (559 - 56) = 56 + 125.75 = 181.75
        assertEquals(181.75f, layout.bands[0].transcription.xPt, 0.5f)
        assertEquals(
            layout.bands[0].transcription.xPt,
            layout.bands[0].correction.xPt,
            0.001f,
        )
    }

    @Test
    fun `Zeilennummer steht links ausserhalb des Textbereichs`() {
        val layout = PrintLayoutCalculator.calculate(
            page(line("a", "Text", top = 0.10f, left = 0.0f)),
            geometry,
            measurer,
        )

        val band = layout.bands.single()
        assertEquals("1", band.lineNumberText.text)
        assertEquals(geometry.contentLeftPt, band.lineNumberText.xPt, 0.001f)
        assertTrue(band.lineNumberText.xPt < band.transcription.xPt)
        assertEquals(PrintColor.HELPER, band.lineNumberText.baseColor)
    }

    @Test
    fun `Schriftgroesse bleibt im vorgesehenen Bereich`() {
        val lines = (0 until 12).map { index ->
            line("z$index", "Eine ziemlich lange Beispielzeile", top = 0.04f + index * 0.075f)
        }

        val layout = PrintLayoutCalculator.calculate(page(*lines.toTypedArray()), geometry, measurer)

        layout.bands.forEach { band ->
            assertTrue(
                "zu gross: ${band.transcription.fontSizePt}",
                band.transcription.fontSizePt <= PrintLayoutCalculator.MAX_FONT_PT,
            )
            assertTrue(
                "zu klein: ${band.transcription.fontSizePt}",
                band.transcription.fontSizePt >= PrintLayoutCalculator.ABSOLUTE_MIN_FONT_PT,
            )
            // Beide Zeilen eines Bandes sind gleich gross.
            assertEquals(band.transcription.fontSizePt, band.correction.fontSizePt, 0.001f)
        }
    }

    @Test
    fun `zu lange Zeilen werden markiert statt heimlich umbrochen`() {
        val sehrLang = "W".repeat(400)

        val layout = PrintLayoutCalculator.calculate(
            page(line("a", sehrLang, top = 0.10f), line("b", "kurz", top = 0.20f)),
            geometry,
            measurer,
        )

        val band = layout.bands[0]
        assertTrue(band.overflow)
        assertNotNull(band.overflowMarker)
        // Der Text bleibt vollstaendig erhalten, es wird nichts abgeschnitten.
        assertEquals(sehrLang, band.transcription.text)
        assertFalse(band.transcription.text.contains("\n"))
        assertEquals(1, layout.overflowCount)
        // Das Warnzeichen steht am rechten Rand.
        assertTrue(band.overflowMarker!!.xPt > band.transcription.xPt)
        assertEquals(PrintColor.CORRECTION, band.overflowMarker!!.baseColor)
    }

    @Test
    fun `passende Zeilen bekommen kein Warnzeichen`() {
        val layout = PrintLayoutCalculator.calculate(
            page(line("a", "kurz", top = 0.10f), line("b", "auch kurz", top = 0.20f)),
            geometry,
            measurer,
        )

        assertFalse(layout.bands[0].overflow)
        assertNull(layout.bands[0].overflowMarker)
        assertEquals(0, layout.overflowCount)
    }

    @Test
    fun `unsichere Stellen werden blau gesetzt`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line(
                    "a",
                    "Ich wahr da",
                    top = 0.10f,
                    uncertainties = listOf(OcrUncertainty(4, 8)),
                ),
                line("b", "zweite", top = 0.20f),
            ),
            geometry,
            measurer,
        )

        val span = layout.bands[0].transcription.spans.single()
        assertEquals(4, span.start)
        assertEquals(8, span.end)
        assertEquals(PrintColor.UNCERTAIN, span.color)
    }

    @Test
    fun `unsichere Spannen ausserhalb des Textes werden begrenzt`() {
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "kurz", top = 0.10f, uncertainties = listOf(OcrUncertainty(2, 999))),
                line("b", "x", top = 0.20f),
            ),
            geometry,
            measurer,
        )

        val span = layout.bands[0].transcription.spans.single()
        assertEquals(2, span.start)
        assertEquals(4, span.end)
    }

    @Test
    fun `ohne Korrektur ist die untere Zeile eine gekennzeichnete Kopie`() {
        val layout = PrintLayoutCalculator.calculate(
            page(line("a", "Ich wahr da", top = 0.10f), line("b", "x", top = 0.20f)),
            geometry,
            measurer,
        )

        val band = layout.bands[0]
        assertTrue(band.correctionIsPlaceholder)
        assertEquals(band.transcription.text, band.correction.text)
        assertTrue(band.correction.spans.isEmpty())
    }

    @Test
    fun `vorhandene Korrektur wird uebernommen`() {
        val layout = PrintLayoutCalculator.calculate(
            page = page(line("a", "Ich wahr da", top = 0.10f), line("b", "x", top = 0.20f)),
            geometry = geometry,
            measurer = measurer,
            corrections = mapOf("a" to "Ich war da"),
        )

        val band = layout.bands[0]
        assertFalse(band.correctionIsPlaceholder)
        assertEquals("Ich wahr da", band.transcription.text)
        assertEquals("Ich war da", band.correction.text)
    }

    @Test
    fun `die Reihenfolge der Seite wird unveraendert uebernommen`() {
        // Massgeblich ist die Reihenfolge der Seite, nicht die Position. Nur so
        // stimmen die gedruckten Zeilennummern mit der Pruefansicht ueberein,
        // die die Liste ebenfalls unveraendert anzeigt.
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "oben", top = 0.10f),
                line("b", "mitte", top = 0.30f),
                line("c", "unten", top = 0.50f),
            ),
            geometry,
            measurer,
        )

        assertEquals(listOf("oben", "mitte", "unten"), layout.bands.map { it.transcription.text })
        assertEquals(listOf(1, 2, 3), layout.bands.map { it.lineNumber })
        assertEquals(listOf("a", "b", "c"), layout.bands.map { it.lineId })
    }

    @Test
    fun `eine von Hand eingefuegte Zeile behaelt ihren Platz im Ausdruck`() {
        // Zwei sich leicht ueberlappende Zeilen - bei Handschrift haeufig.
        val ausgangsseite = page(
            line("a", "erste", top = 0.10f, height = 0.06f),
            line("b", "zweite", top = 0.14f, height = 0.06f),
        )
        val bearbeitet = LineEditor.insertEmptyLineAfter(ausgangsseite, "a", "neu")

        val ausdruck = PrintLayoutCalculator
            .calculate(bearbeitet, geometry, measurer)
            .bands.map { it.lineId }

        assertEquals(bearbeitet.lines.map { it.id }, ausdruck)
        assertEquals(listOf("a", "neu", "b"), ausdruck)
    }

    @Test
    fun `leere Seite ergibt ein leeres Layout ohne Absturz`() {
        val layout = PrintLayoutCalculator.calculate(page(), geometry, measurer)

        assertTrue(layout.bands.isEmpty())
        assertEquals(0, layout.overflowCount)
    }

    @Test
    fun `Fusszeile wird gesetzt wenn vorhanden`() {
        val layout = PrintLayoutCalculator.calculate(
            page = page(line("a", "Text", top = 0.1f)),
            geometry = geometry,
            measurer = measurer,
            footerText = "Hinweis",
        )

        assertNotNull(layout.footer)
        assertEquals("Hinweis", layout.footer!!.text)
        assertEquals(PrintColor.HELPER, layout.footer!!.baseColor)
        assertEquals(geometry.contentBottomPt, layout.footer!!.baselineYPt, 0.001f)
    }

    @Test
    fun `Schriftgroesse wird durch die Bandhoehe begrenzt`() {
        // Bandhoehe 15 pt -> hoechstens 5 pt Schrift.
        val size = PrintLayoutCalculator.fitFontSize(
            texts = listOf("kurz"),
            availableWidthPt = 1000f,
            bandHeightPt = 15f,
            measurer = measurer,
        )

        assertEquals(5f, size, 0.001f)
    }

    @Test
    fun `Schriftgroesse wird durch die Breite begrenzt`() {
        // 40 Zeichen, 100 pt Breite: 9 pt waeren 180 pt breit, 5 pt sind 100 pt.
        val size = PrintLayoutCalculator.fitFontSize(
            texts = listOf("W".repeat(40)),
            availableWidthPt = 100f,
            bandHeightPt = 100f,
            measurer = measurer,
        )

        assertEquals(5f, size, 0.001f)
        assertTrue(measurer.widthPt("W".repeat(40), size) <= 100f)
    }

    @Test
    fun `kurze Zeilen bekommen die volle Schriftgroesse`() {
        val size = PrintLayoutCalculator.fitFontSize(
            texts = listOf("kurz"),
            availableWidthPt = 500f,
            bandHeightPt = 60f,
            measurer = measurer,
        )

        assertEquals(PrintLayoutCalculator.MAX_FONT_PT, size, 0.001f)
    }

    @Test
    fun `leere Texte fuehren nicht zu einer Endlosschleife`() {
        val size = PrintLayoutCalculator.fitFontSize(
            texts = listOf("", ""),
            availableWidthPt = 0.5f,
            bandHeightPt = 30f,
            measurer = measurer,
        )

        assertTrue(size >= PrintLayoutCalculator.ABSOLUTE_MIN_FONT_PT)
    }

    @Test
    fun `Zeilen mit gleicher Oberkante ueberlagern sich nicht`() {
        // Kommt in der Praxis vor: ein ueber der Zeile eingefuegtes Wort wird
        // als eigene Zeile mit derselben Oberkante erkannt. Das Band hat dann
        // die Hoehe 0.
        val layout = PrintLayoutCalculator.calculate(
            page(
                line("a", "Wort", top = 0.20f, left = 0.10f, right = 0.30f),
                line("b", "Zeile", top = 0.20f, left = 0.40f, right = 0.80f),
                line("c", "danach", top = 0.30f),
            ),
            geometry,
            measurer,
        )

        val flach = layout.bands[0]
        assertEquals(0f, flach.heightPt, 0.001f)
        assertTrue(
            "Grundlinien liegen uebereinander",
            flach.correction.baselineYPt > flach.transcription.baselineYPt,
        )
        // Bei entartetem Band wird die kleinste Schrift verwendet.
        assertEquals(
            PrintLayoutCalculator.ABSOLUTE_MIN_FONT_PT,
            flach.transcription.fontSizePt,
            0.001f,
        )
    }

    @Test
    fun `Grundlinien bleiben im bedruckbaren Bereich`() {
        val layout = PrintLayoutCalculator.calculate(
            page(line("a", "ganz unten", top = 0.99f, height = 0.005f)),
            geometry,
            measurer,
        )

        val band = layout.bands.single()
        assertTrue(band.transcription.baselineYPt <= geometry.contentBottomPt + 0.001f)
        assertTrue(band.correction.baselineYPt <= geometry.contentBottomPt + 0.001f)
    }

    @Test
    fun `Band ohne Hoehe bekommt die kleinste Schrift statt der groessten`() {
        val size = PrintLayoutCalculator.fitFontSize(
            texts = listOf("kurz"),
            availableWidthPt = 1000f,
            bandHeightPt = 0f,
            measurer = measurer,
        )

        assertEquals(PrintLayoutCalculator.ABSOLUTE_MIN_FONT_PT, size, 0.001f)
    }

    @Test
    fun `Koordinatenabbildung folgt der Formel der Spezifikation`() {
        // pdfY = oberer Rand + normalizedY * nutzbare Hoehe
        assertEquals(36f, PrintLayoutCalculator.toPageY(0f, geometry), 0.001f)
        assertEquals(806f, PrintLayoutCalculator.toPageY(1f, geometry), 0.5f)
        assertEquals(421f, PrintLayoutCalculator.toPageY(0.5f, geometry), 0.5f)

        // pdfX = linker Textrand + normalizedX * nutzbare Breite
        assertEquals(geometry.textLeftPt, PrintLayoutCalculator.toPageX(0f, geometry), 0.001f)
        assertEquals(geometry.contentRightPt, PrintLayoutCalculator.toPageX(1f, geometry), 0.5f)
    }

    @Test
    fun `Werte ausserhalb von 0 bis 1 werden begrenzt`() {
        assertEquals(36f, PrintLayoutCalculator.toPageY(-0.5f, geometry), 0.001f)
        assertEquals(806f, PrintLayoutCalculator.toPageY(2f, geometry), 0.5f)
    }
}
