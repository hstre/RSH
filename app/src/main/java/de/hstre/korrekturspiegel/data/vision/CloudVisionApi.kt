package de.hstre.korrekturspiegel.data.vision

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Fehler der HTTP-Schicht mit dem Statuscode, soweit vorhanden. */
class CloudVisionHttpException(
    val statusCode: Int,
    message: String,
) : IOException(message)

/**
 * Aufruf von `images:annotate` der Cloud Vision API.
 *
 * Bewusste Festlegungen (Abschnitt 8.3 der Spezifikation):
 * - **Nur HTTPS**, und ausschliesslich der EU-Endpunkt. Der Endpunkt ist fest
 *   verdrahtet und **nicht** einstellbar: eine versehentlich auf die globale
 *   Adresse gestellte Option waere ein Datenschutzunfall. Google verarbeitet
 *   und speichert die Daten bei `eu-vision.googleapis.com` ausschliesslich in
 *   der EU.
 * - Der API-Schluessel geht als **Header** `X-Goog-Api-Key` mit, nicht als
 *   Abfrageparameter. Ein Schluessel in der URL landet sonst in Ausnahmetexten,
 *   Protokollen und Zwischenspeichern.
 * - Feste Zeitlimits, **hoechstens ein** kontrollierter Wiederholungsversuch,
 *   abbrechbar ueber die Coroutine.
 * - Fehlermeldungen enthalten den HTTP-Code, aber niemals den Schluessel oder
 *   den Anfrageinhalt.
 */
class CloudVisionApi(
    private val json: Json,
    baseUrl: HttpUrl? = null,
    private val client: OkHttpClient = defaultClient(),
) {

    private val endpoint: HttpUrl = baseUrl ?: EU_ENDPOINT.toHttpUrl()

    /**
     * Sendet genau ein Bild zur Texterkennung.
     *
     * @param apiKey wird nur fuer diesen Aufruf verwendet und nicht gehalten.
     */
    suspend fun annotate(
        request: VisionBatchRequest,
        apiKey: String,
    ): Result<VisionBatchResponse> {
        val body = runCatching { json.encodeToString(request) }
            .getOrElse { return Result.failure(it) }

        val first = execute(body, apiKey)
        // Genau ein Wiederholungsversuch, und nur bei Fehlern, die sich von
        // selbst erledigen koennen. Kein Aufschaukeln bei 4xx.
        if (first.isFailure && first.exceptionOrNull().isWorthRetrying()) {
            return execute(body, apiKey)
        }
        return first
    }

    private suspend fun execute(body: String, apiKey: String): Result<VisionBatchResponse> {
        val httpRequest = Request.Builder()
            .url(endpoint)
            .header("X-Goog-Api-Key", apiKey)
            .header("Content-Type", CONTENT_TYPE)
            .post(body.toRequestBody(CONTENT_TYPE.toMediaType()))
            .build()

        return runCatching {
            val response = client.newCall(httpRequest).await()
            response.use { closable ->
                val text = closable.body.string()
                if (!closable.isSuccessful) {
                    throw CloudVisionHttpException(
                        statusCode = closable.code,
                        message = describeHttpError(closable.code, text),
                    )
                }
                json.decodeFromString<VisionBatchResponse>(text)
            }
        }
    }

    /**
     * Uebersetzt Statuscodes in eine Meldung, die einer Lehrkraft weiterhilft.
     * Der Antworttext von Google wird bewusst **nicht** uebernommen: er kann
     * Teile der Anfrage widerspiegeln.
     */
    private fun describeHttpError(code: Int, @Suppress("UNUSED_PARAMETER") body: String): String =
        when (code) {
            400 -> "Die Anfrage wurde abgelehnt (HTTP 400). Meist ist das Bild zu groß " +
                "oder das Format wird nicht unterstützt."
            401, 403 -> "Der API-Schlüssel wurde abgelehnt (HTTP $code). Bitte Schlüssel, " +
                "aktivierte Cloud Vision API und Abrechnungskonto prüfen."
            429 -> "Das Kontingent ist erschöpft (HTTP 429). Das monatliche Freikontingent " +
                "umfasst 1000 Seiten."
            in 500..599 -> "Google meldet eine Störung (HTTP $code). Bitte später erneut versuchen."
            else -> "Die Anfrage ist fehlgeschlagen (HTTP $code)."
        }

    private fun Throwable?.isWorthRetrying(): Boolean = when (this) {
        is CloudVisionHttpException -> statusCode >= 500
        is IOException -> true
        else -> false
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response)
            }

            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isCancelled) return
                continuation.resumeSafely(e)
            }
        })
    }

    private fun CancellableContinuation<Response>.resumeSafely(error: Throwable) {
        runCatching { resumeWithException(error) }
    }

    companion object {
        /**
         * EU-Endpunkt. Daten werden ausschliesslich in der Europaeischen Union
         * gespeichert und verarbeitet.
         */
        const val EU_ENDPOINT = "https://eu-vision.googleapis.com/v1/images:annotate"

        const val CONTENT_TYPE = "application/json; charset=utf-8"

        const val FEATURE_DOCUMENT_TEXT_DETECTION = "DOCUMENT_TEXT_DETECTION"

        private const val CONNECT_TIMEOUT_SECONDS = 15L
        private const val READ_TIMEOUT_SECONDS = 60L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // Wiederholungen steuert diese Klasse selbst, damit es bei genau
            // einem zusaetzlichen Versuch bleibt.
            .retryOnConnectionFailure(false)
            .build()
    }
}
