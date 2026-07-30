package de.hstre.korrekturspiegel.data.openrouter

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * Datenklassen fuer die OpenAI-kompatible Schnittstelle von OpenRouter
 * (`/api/v1/chat/completions`). Alle Antwortfelder sind optional: welche
 * Angaben zurueckkommen, haengt vom jeweiligen Modell und Anbieter ab.
 */

// ---------- Anfrage ----------

@Serializable
data class OpenRouterMessage(
    val role: String,
    val content: String,
)

@Serializable
data class OpenRouterJsonSchema(
    val name: String,
    val strict: Boolean = true,
    val schema: JsonObject,
)

@Serializable
data class OpenRouterResponseFormat(
    val type: String = "json_schema",
    @SerialName("json_schema") val jsonSchema: OpenRouterJsonSchema,
)

@Serializable
data class OpenRouterUsageOption(val include: Boolean = true)

@Serializable
data class OpenRouterChatRequest(
    val model: String,
    val messages: List<OpenRouterMessage>,
    /** 0, damit dieselbe Eingabe moeglichst dasselbe Ergebnis liefert. */
    val temperature: Double = 0.0,
    @SerialName("response_format") val responseFormat: OpenRouterResponseFormat? = null,
    val usage: OpenRouterUsageOption? = null,
)

// ---------- Antwort ----------

@Serializable
data class OpenRouterResponseMessage(
    val role: String? = null,
    val content: String? = null,
)

@Serializable
data class OpenRouterChoice(
    val message: OpenRouterResponseMessage? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class OpenRouterUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
    @SerialName("total_tokens") val totalTokens: Int? = null,
    /** Kosten dieses Aufrufs in US-Dollar, sofern der Anbieter sie meldet. */
    val cost: Double? = null,
)

@Serializable
data class OpenRouterError(
    val code: Int? = null,
    val message: String? = null,
)

@Serializable
data class OpenRouterChatResponse(
    val id: String? = null,
    /** Tatsaechlich verwendetes Modell — kann von der Anfrage abweichen. */
    val model: String? = null,
    val choices: List<OpenRouterChoice> = emptyList(),
    val usage: OpenRouterUsage? = null,
    val error: OpenRouterError = OpenRouterError(),
) {
    val text: String? get() = choices.firstOrNull()?.message?.content
}

// ---------- Nutzlast der Korrektur ----------

@Serializable
data class CorrectionRequestPayloadLine(
    @SerialName("line_id") val lineId: String,
    val text: String,
)

@Serializable
data class CorrectionRequestPayload(
    val language: String,
    val lines: List<CorrectionRequestPayloadLine>,
)

@Serializable
data class CorrectionChangePayload(
    val category: String = "",
    val original: String = "",
    val replacement: String = "",
    val explanation: String? = null,
    val confidence: Float? = null,
)

@Serializable
data class CorrectionResponsePayloadLine(
    @SerialName("line_id") val lineId: String = "",
    val original: String = "",
    val corrected: String = "",
    val changes: List<CorrectionChangePayload> = emptyList(),
)

@Serializable
data class CorrectionResponsePayload(
    val lines: List<CorrectionResponsePayloadLine> = emptyList(),
)
