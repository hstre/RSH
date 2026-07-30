package de.hstre.korrekturspiegel.data.vision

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
 * Prueft die HTTP-Schicht gegen einen lokalen Testserver.
 *
 * Es geht **kein** Aufruf an Google: das waere weder reproduzierbar noch
 * kostenlos, und Abschnitt 16 der Spezifikation schliesst echte Aufrufe in
 * automatisierten Tests aus.
 */
class CloudVisionApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: CloudVisionApi

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

    private val request = VisionBatchRequest(
        requests = listOf(
            VisionAnnotateImageRequest(
                image = VisionImage(content = "AAAA"),
                features = listOf(
                    VisionFeature(type = CloudVisionApi.FEATURE_DOCUMENT_TEXT_DETECTION),
                ),
                imageContext = VisionImageContext(languageHints = listOf("de")),
            ),
        ),
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = CloudVisionApi(
            json = json,
            baseUrl = server.url("/v1/images:annotate"),
            client = OkHttpClient.Builder()
                .callTimeout(5, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build(),
        )
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `sendet den Schluessel als Header und nicht in der Adresse`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"responses":[{}]}"""))

        api.annotate(request, "geheimer-schluessel").getOrThrow()

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("geheimer-schluessel", recorded.getHeader("X-Goog-Api-Key"))
        // Ein Schluessel in der URL landet in Protokollen und Ausnahmetexten.
        assertTrue(recorded.path!!, !recorded.path!!.contains("geheimer-schluessel"))
        assertTrue(recorded.path!!, !recorded.path!!.contains("key="))
    }

    @Test
    fun `sendet die erwartete Anfrage`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"responses":[{}]}"""))

        api.annotate(request, "k").getOrThrow()

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("DOCUMENT_TEXT_DETECTION"))
        assertTrue(body, body.contains(""""content":"AAAA""""))
        assertTrue(body, body.contains(""""languageHints":["de"]"""))
    }

    @Test
    fun `wertet eine erfolgreiche Antwort aus`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"responses":[{"fullTextAnnotation":{"text":"Hallo","pages":[]}}]}""",
            ),
        )

        val response = api.annotate(request, "k").getOrThrow()

        assertEquals("Hallo", response.responses.single().fullTextAnnotation?.text)
    }

    @Test
    fun `unbekannte Felder von Google brechen nichts`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"responses":[{"neuesFeld":42,"fullTextAnnotation":{"text":"A"}}],"extra":true}""",
            ),
        )

        val response = api.annotate(request, "k").getOrThrow()

        assertEquals("A", response.responses.single().fullTextAnnotation?.text)
    }

    @Test
    fun `abgelehnter Schluessel ergibt eine verstaendliche Meldung mit Statuscode`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"message":"nope"}}"""))

        val result = api.annotate(request, "falscher-schluessel")

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as CloudVisionHttpException
        assertEquals(403, error.statusCode)
        assertTrue(error.message!!, error.message!!.contains("403"))
        assertTrue(error.message!!, error.message!!.contains("API-Schlüssel"))
    }

    @Test
    fun `der Schluessel steht in keiner Fehlermeldung`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))

        val message = api.annotate(request, "streng-geheim").exceptionOrNull()?.message.orEmpty()

        assertTrue(message, !message.contains("streng-geheim"))
    }

    @Test
    fun `erschoepftes Kontingent nennt das Freikontingent`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))

        val message = api.annotate(request, "k").exceptionOrNull()?.message.orEmpty()

        assertTrue(message, message.contains("429"))
        assertTrue(message, message.contains("1000"))
    }

    @Test
    fun `bei Serverfehlern wird genau einmal wiederholt`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"responses":[{}]}"""))

        val result = api.annotate(request, "k")

        assertTrue(result.isSuccess)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `bei dauerhaftem Serverfehler bleibt es bei zwei Versuchen`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))

        val result = api.annotate(request, "k")

        assertTrue(result.isFailure)
        // Genau ein kontrollierter Wiederholungsversuch, keine Endlosschleife.
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `bei Ablehnung wird nicht wiederholt`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))

        api.annotate(request, "k")

        assertEquals(1, server.requestCount)
    }

    @Test
    fun `der EU-Endpunkt ist fest verdrahtet`() {
        assertTrue(CloudVisionApi.EU_ENDPOINT.startsWith("https://"))
        assertTrue(CloudVisionApi.EU_ENDPOINT.contains("eu-vision.googleapis.com"))
        assertNull(
            "Es darf keine Einstellung fuer einen anderen Endpunkt geben",
            CloudVisionApi::class.java.declaredFields.firstOrNull {
                it.name.contains("globalEndpoint", ignoreCase = true)
            },
        )
    }
}
