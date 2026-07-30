package de.hstre.korrekturspiegel.data.vision

import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prueft die Umwandlung einer Cloud-Vision-Antwort in das Seitenmodell.
 *
 * Es findet **kein** Netzaufruf statt: die Antworten sind von Hand
 * nachgebildete JSON-Dokumente im Format der Schnittstelle.
 */
class CloudVisionMapperTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun map(
        body: String,
        width: Int = 1000,
        height: Int = 2000,
        threshold: Float = 0.75f,
    ) = CloudVisionMapper.toOcrPage(
        response = json.decodeFromString<VisionBatchResponse>(body),
        submittedWidth = width,
        submittedHeight = height,
        confidenceThreshold = threshold,
        pageId = "seite",
        lineIdFactory = { index -> "zeile-$index" },
    )

    /** Baut ein Wort im Antwortformat. */
    private fun word(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        breakType: String?,
        confidence: Float? = null,
    ): String {
        val symbols = text.mapIndexed { index, char ->
            val isLast = index == text.lastIndex
            val property = if (isLast && breakType != null) {
                ""","property":{"detectedBreak":{"type":"$breakType"}}"""
            } else {
                ""
            }
            """{"text":"$char"$property}"""
        }.joinToString(",")
        val conf = confidence?.let { ""","confidence":$it""" } ?: ""
        return """
            {"boundingBox":{"vertices":[
                {"x":$left,"y":$top},{"x":$right,"y":$top},
                {"x":$right,"y":$bottom},{"x":$left,"y":$bottom}]},
             "symbols":[$symbols]$conf}
        """.trimIndent()
    }

    private fun page(vararg words: String, pageWidth: Int = 1000, pageHeight: Int = 2000) = """
        {"responses":[{"fullTextAnnotation":{"pages":[{
            "width":$pageWidth,"height":$pageHeight,
            "blocks":[{"paragraphs":[{"words":[${words.joinToString(",")}]}]}]
        }]}}]}
    """.trimIndent()

    @Test
    fun `bildet sichtbare Zeilen aus den Umbruchmarken`() {
        val body = page(
            word("Ich", 100, 100, 200, 140, "SPACE"),
            word("wahr", 210, 100, 320, 140, "LINE_BREAK"),
            word("im", 100, 200, 170, 240, "SPACE"),
            word("Kino", 180, 200, 300, 240, "LINE_BREAK"),
        )

        val page = map(body).getOrThrow()

        assertEquals(2, page.lines.size)
        assertEquals("Ich wahr", page.lines[0].editedText)
        assertEquals("im Kino", page.lines[1].editedText)
    }

    @Test
    fun `EOL_SURE_SPACE beendet die Zeile ebenfalls`() {
        val body = page(
            word("erste", 100, 100, 200, 140, "EOL_SURE_SPACE"),
            word("zweite", 100, 200, 220, 240, "LINE_BREAK"),
        )

        val page = map(body).getOrThrow()

        assertEquals(listOf("erste", "zweite"), page.lines.map { it.editedText })
    }

    @Test
    fun `Trennstrich am Zeilenende wird wieder eingefuegt`() {
        // HYPHEN bedeutet laut Schnittstelle: sichtbarer Trennstrich, der im
        // gelieferten Text fehlt. Buchstabengetreu heisst: er gehoert hin.
        val body = page(
            word("Feri", 100, 100, 200, 140, "HYPHEN"),
            word("enerlebnis", 100, 200, 300, 240, "LINE_BREAK"),
        )

        val page = map(body).getOrThrow()

        assertEquals(2, page.lines.size)
        assertEquals("Feri-", page.lines[0].editedText)
        assertEquals("enerlebnis", page.lines[1].editedText)
    }

    @Test
    fun `Absatzende beendet eine offene Zeile auch ohne Umbruchmarke`() {
        val body = page(word("Schluss", 100, 100, 250, 140, null))

        val page = map(body).getOrThrow()

        assertEquals(listOf("Schluss"), page.lines.map { it.editedText })
    }

    @Test
    fun `Wortkonfidenzen erzeugen blaue Markierungen`() {
        val body = page(
            word("Ich", 100, 100, 200, 140, "SPACE", confidence = 0.98f),
            word("wahr", 210, 100, 320, 140, "LINE_BREAK", confidence = 0.55f),
        )

        val page = map(body, threshold = 0.75f).getOrThrow()

        val line = page.lines.single()
        assertEquals("Ich wahr", line.editedText)
        val span = line.uncertainties.single()
        assertEquals("wahr", line.editedText.substring(span.start, span.end))
        assertEquals(UncertaintyDetector.REASON_LOW_CONFIDENCE, span.reason)
        assertEquals(0.55f, span.confidence!!, 1e-5f)
    }

    @Test
    fun `ohne Konfidenzwerte wird nichts markiert`() {
        val body = page(
            word("Ich", 100, 100, 200, 140, "SPACE"),
            word("wahr", 210, 100, 320, 140, "LINE_BREAK"),
        )

        val line = map(body).getOrThrow().lines.single()

        assertTrue(line.uncertainties.isEmpty())
        assertNull(line.confidence)
    }

    @Test
    fun `Zeilenbox umschliesst alle Woerter der Zeile`() {
        val body = page(
            word("Ich", 100, 100, 200, 140, "SPACE"),
            word("wahr", 210, 90, 320, 150, "LINE_BREAK"),
        )

        val box = map(body, width = 1000, height = 2000).getOrThrow().lines.single().boundingBox

        assertEquals(0.100f, box.left, 1e-4f)
        assertEquals(0.045f, box.top, 1e-4f)
        assertEquals(0.320f, box.right, 1e-4f)
        assertEquals(0.075f, box.bottom, 1e-4f)
    }

    @Test
    fun `fehlende Nullkoordinaten werden als Null gelesen`() {
        // Protobuf laesst Standardwerte weg: x=0 kommt gar nicht an.
        val body = """
            {"responses":[{"fullTextAnnotation":{"pages":[{"width":1000,"height":2000,
              "blocks":[{"paragraphs":[{"words":[
                {"boundingBox":{"vertices":[{"y":100},{"x":200,"y":100},
                                            {"x":200,"y":140},{"y":140}]},
                 "symbols":[{"text":"A","property":{"detectedBreak":{"type":"LINE_BREAK"}}}]}
              ]}]}]}]}}]}
        """.trimIndent()

        val box = map(body).getOrThrow().lines.single().boundingBox

        assertEquals(0f, box.left, 1e-6f)
        assertEquals(0.2f, box.right, 1e-4f)
    }

    @Test
    fun `Bildmasse aus der Antwort haben Vorrang`() {
        val body = page(
            word("Text", 100, 100, 200, 140, "LINE_BREAK"),
            pageWidth = 500,
            pageHeight = 1000,
        )

        // Absichtlich abweichende Angaben uebergeben.
        val page = map(body, width = 9999, height = 9999).getOrThrow()

        assertEquals(500, page.imageWidth)
        assertEquals(1000, page.imageHeight)
        assertEquals(0.2f, page.lines.single().boundingBox.left, 1e-4f)
    }

    @Test
    fun `Zeilen kommen in Leserichtung`() {
        val body = page(
            word("unten", 100, 900, 250, 940, "LINE_BREAK"),
            word("oben", 100, 100, 250, 140, "LINE_BREAK"),
            word("mitte", 100, 500, 250, 540, "LINE_BREAK"),
        )

        val page = map(body).getOrThrow()

        assertEquals(listOf("oben", "mitte", "unten"), page.lines.map { it.editedText })
    }

    @Test
    fun `Seite ohne Text ergibt ein leeres Ergebnis und keinen Fehler`() {
        val page = map("""{"responses":[{}]}""").getOrThrow()

        assertTrue(page.lines.isEmpty())
        assertEquals(1000, page.imageWidth)
    }

    @Test
    fun `Fehler in der Antwort werden gemeldet`() {
        val result = map(
            """{"responses":[{"error":{"code":7,"message":"PERMISSION_DENIED"}}]}""",
        )

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()!!.message!!
        assertTrue(message, message.contains("Code 7"))
        assertTrue(message, message.contains("PERMISSION_DENIED"))
    }

    @Test
    fun `Fehler auf Ebene des Gesamtaufrufs wird gemeldet`() {
        val result = map("""{"error":{"code":3,"message":"INVALID_ARGUMENT"}}""")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("INVALID_ARGUMENT"))
    }

    @Test
    fun `leere Antwort ohne Ergebnis wird gemeldet`() {
        val result = map("""{"responses":[]}""")

        assertTrue(result.isFailure)
    }

    @Test
    fun `unbekannte Umbruchtypen brechen die Erkennung nicht ab`() {
        val body = page(
            word("Ein", 100, 100, 200, 140, "IRGENDWAS_NEUES"),
            word("Wort", 210, 100, 320, 140, "LINE_BREAK"),
        )

        val page = map(body).getOrThrow()

        // Unbekannt gilt als "kein Umbruch, kein Leerzeichen".
        assertEquals(listOf("EinWort"), page.lines.map { it.editedText })
    }

    @Test
    fun `Zeilen aus mehreren Absaetzen bleiben getrennt`() {
        val body = """
            {"responses":[{"fullTextAnnotation":{"pages":[{"width":1000,"height":2000,
              "blocks":[
                {"paragraphs":[{"words":[${word("Erster", 100, 100, 250, 140, null)}]}]},
                {"paragraphs":[{"words":[${word("Zweiter", 100, 300, 250, 340, null)}]}]}
              ]}]}}]}
        """.trimIndent()

        val page = map(body).getOrThrow()

        assertEquals(listOf("Erster", "Zweiter"), page.lines.map { it.editedText })
    }

    @Test
    fun `Text wird buchstabengetreu uebernommen`() {
        val body = page(
            word("Ich", 100, 100, 160, 140, "SPACE"),
            word("wahr", 170, 100, 260, 140, "SPACE"),
            word("gestern", 270, 100, 400, 140, "LINE_BREAK"),
        )

        val line = map(body).getOrThrow().lines.single()

        // Der Fehler der Schuelerarbeit bleibt stehen.
        assertEquals("Ich wahr gestern", line.editedText)
        assertEquals(line.originalText, line.editedText)
        assertTrue(!line.manuallyConfirmed)
    }
}
