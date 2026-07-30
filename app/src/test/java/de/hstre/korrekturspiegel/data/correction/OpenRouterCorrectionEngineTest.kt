package de.hstre.korrekturspiegel.data.correction

import de.hstre.korrekturspiegel.data.openrouter.OpenRouterApi
import de.hstre.korrekturspiegel.domain.correction.CorrectionRequestLine
import de.hstre.korrekturspiegel.domain.correction.CorrectionValidationException
import de.hstre.korrekturspiegel.domain.model.CorrectionCategory
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Prueft die Korrektur-Engine gegen einen lokalen Testserver.
 *
 * Es geht **kein** Aufruf an OpenRouter: das waere weder reproduzierbar noch
 * kostenlos, und Abschnitt 16 der Spezifikation schliesst es aus.
 */
class OpenRouterCorrectionEngineTest {

    private lateinit var server: MockWebServer
    private lateinit var engine: OpenRouterCorrectionEngine

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

    private val lines = listOf(
        CorrectionRequestLine("uuid-1", "Ich wahr gestern im Kino"),
        CorrectionRequestLine("uuid-2", "und sah ein Film."),
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        engine = OpenRouterCorrectionEngine(
            api = OpenRouterApi(
                json = json,
                baseUrl = server.url("/api/v1/chat/completions"),
                client = OkHttpClient.Builder()
                    .callTimeout(5, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(false)
                    .build(),
            ),
            apiKeyProvider = { "test-schluessel" },
            modelIdProvider = { "anbieter/modell" },
            json = json,
        )
    }

    @After
    fun tearDown() {
        server.close()
    }

    /** Baut eine OpenRouter-Antwort, deren Inhalt das Korrektur-JSON traegt. */
    private fun completion(content: String, cost: Double? = null, model: String = "anbieter/modell"): String {
        val escaped = json.encodeToString(content)
        val usage = cost?.let { ""","usage":{"cost":$it,"total_tokens":42}""" } ?: ""
        return """{"id":"gen-1","model":"$model",
            "choices":[{"message":{"role":"assistant","content":$escaped}}]$usage}"""
    }

    private val gueltigeKorrektur = """
        {"lines":[
          {"line_id":"uuid-1","original":"Ich wahr gestern im Kino",
           "corrected":"Ich war gestern im Kino",
           "changes":[{"category":"SPELLING","original":"wahr","replacement":"war",
                       "explanation":"Verbform von sein"}]},
          {"line_id":"uuid-2","original":"und sah ein Film.",
           "corrected":"und sah ein Film.","changes":[]}
        ]}
    """.trimIndent()

    @Test
    fun `gueltige Antwort wird uebernommen`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur, cost = 0.0012)))

        val result = engine.correct(lines).getOrThrow()

        assertEquals(2, result.lines.size)
        assertEquals("Ich war gestern im Kino", result.lines[0].correctedText)
        assertEquals(CorrectionCategory.SPELLING, result.lines[0].changes.single().category)
        assertEquals("anbieter/modell", result.modelId)
        assertEquals(0.0012, result.costUsd!!, 1e-9)
    }

    @Test
    fun `es wird nur Text gesendet und kein Bild`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        engine.correct(lines).getOrThrow()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("Ich wahr gestern im Kino"))
        // Kein Bildmaterial in der Anfrage.
        assertTrue(body, !body.contains("image_url"))
        assertTrue(body, !body.contains("\"image\""))
        assertTrue(body, !body.contains("base64"))
    }

    @Test
    fun `die Systemanweisung schliesst Stilaenderungen aus`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        engine.correct(lines).getOrThrow()

        val body = server.takeRequest().body.readUtf8()
        listOf(
            "Do not improve style",
            "Do not replace vocabulary",
            "Do not add content",
            "Preserve every supplied line ID",
        ).forEach { satz ->
            assertTrue("Fehlt: $satz", body.contains(satz))
        }
    }

    @Test
    fun `Modell-ID und Schema werden mitgesendet`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        engine.correct(lines).getOrThrow()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("\"model\":\"anbieter/modell\""))
        assertTrue(body, body.contains("json_schema"))
        assertTrue(body, body.contains("line_id"))
    }

    @Test
    fun `der Schluessel geht als Bearer-Header mit`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        engine.correct(lines).getOrThrow()

        val recorded = server.takeRequest()
        assertEquals("Bearer test-schluessel", recorded.getHeader("Authorization"))
        assertTrue(recorded.path!!, !recorded.path!!.contains("test-schluessel"))
    }

    @Test
    fun `in Markdown verpacktes JSON wird trotzdem gelesen`() = runTest {
        val verpackt = "```json\n$gueltigeKorrektur\n```"
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(verpackt)))

        val result = engine.correct(lines).getOrThrow()

        assertEquals("Ich war gestern im Kino", result.lines[0].correctedText)
    }

    @Test
    fun `ungueltige Antwort wird verworfen und genau einmal repariert`() = runTest {
        val fehlendeZeile = """{"lines":[
            {"line_id":"uuid-1","original":"Ich wahr gestern im Kino",
             "corrected":"Ich war gestern im Kino","changes":[]}]}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(fehlendeZeile)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        val result = engine.correct(lines).getOrThrow()

        assertEquals(2, result.lines.size)
        assertEquals(2, server.requestCount)

        // Der zweite Aufruf enthaelt den Reparaturhinweis.
        server.takeRequest()
        val zweite = server.takeRequest().body.readUtf8()
        assertTrue(zweite, zweite.contains("ung") && zweite.contains("ltig"))
    }

    @Test
    fun `nach dem einen Reparaturversuch wird aufgegeben`() = runTest {
        val fehlendeZeile = """{"lines":[
            {"line_id":"uuid-1","original":"Ich wahr gestern im Kino",
             "corrected":"Ich war gestern im Kino","changes":[]}]}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(fehlendeZeile)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(fehlendeZeile)))

        val result = engine.correct(lines)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CorrectionValidationException)
        // Genau zwei Aufrufe: erster Versuch plus ein Reparaturversuch.
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `verrutschte Zuordnung wird nicht angezeigt`() = runTest {
        // Das Modell vertauscht die Zuordnung: uuid-1 bekommt den Text von uuid-2.
        val vertauscht = """{"lines":[
            {"line_id":"uuid-1","original":"und sah ein Film.",
             "corrected":"und sah einen Film.","changes":[]},
            {"line_id":"uuid-2","original":"Ich wahr gestern im Kino",
             "corrected":"Ich war gestern im Kino","changes":[]}]}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(vertauscht)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(vertauscht)))

        val result = engine.correct(lines)

        assertTrue("Eine vertauschte Zuordnung darf nicht durchgehen", result.isFailure)
    }

    @Test
    fun `kein Schluessel wird ohne Netzaufruf gemeldet`() = runTest {
        val ohneSchluessel = OpenRouterCorrectionEngine(
            api = OpenRouterApi(json = json, baseUrl = server.url("/")),
            apiKeyProvider = { null },
            modelIdProvider = { "anbieter/modell" },
            json = json,
        )

        val result = ohneSchluessel.correct(lines)

        assertTrue(result.exceptionOrNull() is MissingCorrectionConfigException)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `keine Modell-ID wird ohne Netzaufruf gemeldet`() = runTest {
        val ohneModell = OpenRouterCorrectionEngine(
            api = OpenRouterApi(json = json, baseUrl = server.url("/")),
            apiKeyProvider = { "schluessel" },
            modelIdProvider = { "   " },
            json = json,
        )

        val result = ohneModell.correct(lines)

        assertTrue(result.exceptionOrNull() is MissingCorrectionConfigException)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `leere Zeilenliste erzeugt keinen Aufruf`() = runTest {
        val result = engine.correct(emptyList()).getOrThrow()

        assertTrue(result.lines.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `abgelehnter Schluessel ergibt eine verstaendliche Meldung ohne Wiederholung`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))

        val result = engine.correct(lines)

        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message, message.contains("401"))
        assertTrue(message, !message.contains("test-schluessel"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `unbekannte Kategorie faellt auf Rechtschreibung zurueck`() = runTest {
        val fremdeKategorie = """{"lines":[
            {"line_id":"uuid-1","original":"Ich wahr gestern im Kino",
             "corrected":"Ich war gestern im Kino",
             "changes":[{"category":"GRAMMAR","original":"wahr","replacement":"war"}]},
            {"line_id":"uuid-2","original":"und sah ein Film.",
             "corrected":"und sah ein Film.","changes":[]}]}"""
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(fremdeKategorie)))

        val result = engine.correct(lines).getOrThrow()

        assertEquals(CorrectionCategory.SPELLING, result.lines[0].changes.single().category)
    }

    @Test
    fun `fehlende Kostenangabe ist kein Fehler`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(completion(gueltigeKorrektur)))

        val result = engine.correct(lines).getOrThrow()

        assertNull(result.costUsd)
    }

    @Test
    fun `ausdrueckliche Nullwerte in der Antwort brechen nichts`() = runTest {
        // Fremde Dienste senden durchaus "error": null oder "usage": null.
        val escaped = json.encodeToString(gueltigeKorrektur)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"gen-1","model":"anbieter/modell","error":null,"usage":null,
                    "choices":[{"message":{"role":"assistant","content":$escaped},
                                "finish_reason":null}]}""",
            ),
        )

        val result = engine.correct(lines).getOrThrow()

        assertEquals(2, result.lines.size)
        assertNull(result.costUsd)
    }

    @Test
    fun `Code-Zaeune werden entfernt`() {
        assertEquals("{\"a\":1}", engine.stripCodeFence("```json\n{\"a\":1}\n```"))
        assertEquals("{\"a\":1}", engine.stripCodeFence("```\n{\"a\":1}\n```"))
        assertEquals("{\"a\":1}", engine.stripCodeFence("  {\"a\":1}  "))
    }
}
