package de.hstre.korrekturspiegel.data.openrouter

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
class OpenRouterHttpException(
    val statusCode: Int,
    message: String,
) : IOException(message)

/**
 * Aufruf von `/api/v1/chat/completions` bei OpenRouter.
 *
 * Festlegungen aus Abschnitt 8.3 der Spezifikation:
 * - nur HTTPS, feste Zeitlimits,
 * - hoechstens **ein** kontrollierter Wiederholungsversuch, und nur bei
 *   Fehlern, die sich von selbst erledigen koennen,
 * - abbrechbar ueber die Coroutine,
 * - Fehlermeldungen nennen den HTTP-Code, aber niemals den Schluessel oder den
 *   gesendeten Schuelertext.
 */
class OpenRouterApi(
    private val json: Json,
    baseUrl: HttpUrl? = null,
    private val client: OkHttpClient = defaultClient(),
) {

    private val endpoint: HttpUrl = baseUrl ?: CHAT_COMPLETIONS_URL.toHttpUrl()

    suspend fun chat(
        request: OpenRouterChatRequest,
        apiKey: String,
    ): Result<OpenRouterChatResponse> {
        val body = runCatching { json.encodeToString(request) }
            .getOrElse { return Result.failure(it) }

        val first = execute(body, apiKey)
        if (first.isFailure && first.exceptionOrNull().isWorthRetrying()) {
            return execute(body, apiKey)
        }
        return first
    }

    private suspend fun execute(body: String, apiKey: String): Result<OpenRouterChatResponse> {
        val httpRequest = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", CONTENT_TYPE)
            // OpenRouter nutzt diese Angaben fuer die Anbieterstatistik. Sie
            // enthalten bewusst keine Nutzer- oder Geraetedaten.
            .header("X-Title", APP_TITLE)
            .post(body.toRequestBody(CONTENT_TYPE.toMediaType()))
            .build()

        return runCatching {
            client.newCall(httpRequest).await().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    throw OpenRouterHttpException(
                        statusCode = response.code,
                        message = describeHttpError(response.code),
                    )
                }
                json.decodeFromString<OpenRouterChatResponse>(text)
            }
        }
    }

    /**
     * Statuscodes in eine Meldung uebersetzen, die einer Lehrkraft weiterhilft.
     * Der Antworttext des Anbieters wird nicht uebernommen — er kann Teile der
     * Anfrage und damit Schuelertext enthalten.
     */
    private fun describeHttpError(code: Int): String = when (code) {
        400 -> "Die Anfrage wurde abgelehnt (HTTP 400). Häufigste Ursache: die " +
            "Modell-ID ist unbekannt oder das Modell unterstützt keine strukturierte " +
            "Ausgabe."
        401 -> "Der API-Schlüssel wurde abgelehnt (HTTP 401). Bitte den Schlüssel in " +
            "den Einstellungen prüfen."
        402 -> "Das Guthaben reicht nicht aus (HTTP 402)."
        403 -> "Der Zugriff wurde verweigert (HTTP 403). Möglicherweise ist das " +
            "gewählte Modell für dieses Konto nicht freigegeben."
        408 -> "Zeitüberschreitung (HTTP 408). Bitte erneut versuchen."
        429 -> "Zu viele Anfragen (HTTP 429). Bitte kurz warten."
        502, 503 -> "Der Anbieter ist gerade nicht erreichbar (HTTP $code)."
        in 500..599 -> "OpenRouter meldet eine Störung (HTTP $code)."
        else -> "Die Anfrage ist fehlgeschlagen (HTTP $code)."
    }

    private fun Throwable?.isWorthRetrying(): Boolean = when (this) {
        is OpenRouterHttpException -> statusCode >= 500 || statusCode == 408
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
                runCatching { continuation.resumeWithException(e) }
            }
        })
    }

    companion object {
        const val CHAT_COMPLETIONS_URL = "https://openrouter.ai/api/v1/chat/completions"
        const val CONTENT_TYPE = "application/json; charset=utf-8"
        const val APP_TITLE = "Korrekturspiegel"

        private const val CONNECT_TIMEOUT_SECONDS = 15L
        private const val READ_TIMEOUT_SECONDS = 120L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
