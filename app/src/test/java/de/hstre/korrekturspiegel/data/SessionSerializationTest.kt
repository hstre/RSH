package de.hstre.korrekturspiegel.data

import de.hstre.korrekturspiegel.data.ocr.SampleOcrPages
import de.hstre.korrekturspiegel.domain.model.ImageSource
import de.hstre.korrekturspiegel.domain.model.WorkSession
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Die Sitzung muss sich verlustfrei speichern und wieder lesen lassen — sonst
 * funktioniert "Letzte Sitzung fortsetzen" nicht.
 */
class SessionSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val session = WorkSession(
        sessionId = "abc-123",
        createdAtEpochMillis = 1_700_000_000_000,
        imageFileName = "abc-123.jpg",
        imageWidth = 1240,
        imageHeight = 1754,
        imageSource = ImageSource.DOCUMENT_SCANNER,
        page = SampleOcrPages.studentPage(1240, 1754),
        ocrEngineId = "local-mlkit-text-v2",
        transcriptionConfirmed = false,
    )

    @Test
    fun `Sitzung uebersteht das Speichern und Lesen unveraendert`() {
        val encoded = json.encodeToString(session)
        val decoded = json.decodeFromString<WorkSession>(encoded)

        assertEquals(session, decoded)
    }

    @Test
    fun `Zeilentexte und Unsicherheiten bleiben erhalten`() {
        val decoded = json.decodeFromString<WorkSession>(json.encodeToString(session))
        assertNotNull(decoded.page)
        val page = decoded.page!!

        assertEquals(session.page!!.lines.size, page.lines.size)
        assertEquals("Ich wahr gestern im Kino und sah", page.lines[1].editedText)

        val uncertainty = page.lines[1].uncertainties.single()
        assertEquals("wahr", page.lines[1].editedText.substring(uncertainty.start, uncertainty.end))
        assertEquals(listOf("wahr", "war"), uncertainty.alternatives)
    }

    @Test
    fun `Sitzung ohne Transkription bleibt lesbar`() {
        val withoutPage = session.copy(page = null, ocrEngineId = null)

        val decoded = json.decodeFromString<WorkSession>(json.encodeToString(withoutPage))

        assertNull(decoded.page)
        assertNull(decoded.ocrEngineId)
        assertFalse(decoded.transcriptionConfirmed)
    }

    @Test
    fun `unbekannte Felder aus einer neueren Fassung brechen das Lesen nicht`() {
        val encoded = json.encodeToString(session)
        val withExtraField = encoded.dropLast(1) + ",\"zukuenftigesFeld\":42}"

        val decoded = json.decodeFromString<WorkSession>(withExtraField)

        assertEquals(session.sessionId, decoded.sessionId)
    }
}
