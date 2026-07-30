package de.hstre.korrekturspiegel.data.correction

import de.hstre.korrekturspiegel.data.openrouter.CorrectionRequestPayload
import de.hstre.korrekturspiegel.data.openrouter.CorrectionRequestPayloadLine
import de.hstre.korrekturspiegel.data.openrouter.CorrectionResponsePayload
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterApi
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterChatRequest
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterJsonSchema
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterMessage
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterResponseFormat
import de.hstre.korrekturspiegel.data.openrouter.OpenRouterUsageOption
import de.hstre.korrekturspiegel.domain.correction.CorrectionEngine
import de.hstre.korrekturspiegel.domain.correction.CorrectionRequestLine
import de.hstre.korrekturspiegel.domain.correction.CorrectionResult
import de.hstre.korrekturspiegel.domain.correction.CorrectionValidationException
import de.hstre.korrekturspiegel.domain.correction.CorrectionValidator
import de.hstre.korrekturspiegel.domain.model.CorrectedLine
import de.hstre.korrekturspiegel.domain.model.CorrectionCategory
import de.hstre.korrekturspiegel.domain.model.CorrectionChange
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Wird gemeldet, wenn kein OpenRouter-Schluessel oder keine Modell-ID vorliegt. */
class MissingCorrectionConfigException(message: String) : Exception(message)

/**
 * Korrekturvorschlaege ueber OpenRouter.
 *
 * **Es wird ausschliesslich der bestaetigte Text gesendet, nie das Bild.**
 *
 * Der Auftrag an das Modell ist eng gefasst: nur Rechtschreibung,
 * Gross-/Kleinschreibung und Interpunktion. Die Antwort wird vor der Anzeige
 * geprueft (siehe [CorrectionValidator]); bei einem Verstoss wird sie
 * verworfen und hoechstens **einmal** mit einem Reparaturhinweis erneut
 * angefragt.
 */
class OpenRouterCorrectionEngine(
    private val api: OpenRouterApi,
    private val apiKeyProvider: suspend () -> String?,
    private val modelIdProvider: suspend () -> String?,
    private val json: Json,
) : CorrectionEngine {

    override val id: String = ENGINE_ID
    override val displayName: String = "OpenRouter (überträgt den Text)"
    override val requiresNetwork: Boolean = true

    override suspend fun correct(
        lines: List<CorrectionRequestLine>,
        language: String,
    ): Result<CorrectionResult> {
        if (lines.isEmpty()) return Result.success(CorrectionResult(emptyList()))

        val apiKey = apiKeyProvider()
        if (apiKey.isNullOrBlank()) {
            return Result.failure(
                MissingCorrectionConfigException(
                    "Es ist kein OpenRouter-Schlüssel hinterlegt. Bitte in den " +
                        "Einstellungen eintragen.",
                ),
            )
        }
        val modelId = modelIdProvider()?.trim()
        if (modelId.isNullOrEmpty()) {
            return Result.failure(
                MissingCorrectionConfigException(
                    "Es ist keine Korrektur-Modell-ID hinterlegt. Bitte in den " +
                        "Einstellungen eintragen.",
                ),
            )
        }

        val payload = CorrectionRequestPayload(
            language = language,
            lines = lines.map { CorrectionRequestPayloadLine(it.lineId, it.text) },
        )
        val userContent = json.encodeToString(payload)

        val firstAttempt = requestAndValidate(
            lines = lines,
            messages = listOf(
                OpenRouterMessage(role = "system", content = SYSTEM_PROMPT),
                OpenRouterMessage(role = "user", content = userContent),
            ),
            modelId = modelId,
            apiKey = apiKey,
        )
        if (firstAttempt.isSuccess) return firstAttempt

        // Genau ein Reparaturversuch, und nur bei einer inhaltlich ungueltigen
        // Antwort. Netz- und Schluesselfehler werden nicht wiederholt.
        val error = firstAttempt.exceptionOrNull()
        if (error !is CorrectionValidationException) return firstAttempt

        return requestAndValidate(
            lines = lines,
            messages = listOf(
                OpenRouterMessage(role = "system", content = SYSTEM_PROMPT),
                OpenRouterMessage(role = "user", content = userContent),
                OpenRouterMessage(
                    role = "user",
                    content = CorrectionValidator.repairInstruction(error.problems),
                ),
            ),
            modelId = modelId,
            apiKey = apiKey,
        )
    }

    private suspend fun requestAndValidate(
        lines: List<CorrectionRequestLine>,
        messages: List<OpenRouterMessage>,
        modelId: String,
        apiKey: String,
    ): Result<CorrectionResult> {
        val request = OpenRouterChatRequest(
            model = modelId,
            messages = messages,
            responseFormat = OpenRouterResponseFormat(
                jsonSchema = OpenRouterJsonSchema(
                    name = "korrektur",
                    strict = true,
                    schema = responseSchema(),
                ),
            ),
            usage = OpenRouterUsageOption(include = true),
        )

        return api.chat(request, apiKey).mapCatching { response ->
            response.error?.message?.let { message -> error("OpenRouter meldet: $message") }
            val content = response.text
                ?: error("Die Antwort enthielt keinen Text.")
            val payload = runCatching {
                json.decodeFromString<CorrectionResponsePayload>(stripCodeFence(content))
            }.getOrElse {
                throw CorrectionValidationException(
                    listOf("Die Antwort war kein gültiges JSON im vereinbarten Format."),
                )
            }

            val received = payload.lines.map { it.toDomain() }
            val validated = CorrectionValidator.validate(lines, received).getOrThrow()

            CorrectionResult(
                lines = validated,
                modelId = response.model ?: modelId,
                costUsd = response.usage?.cost,
            )
        }
    }

    private fun de.hstre.korrekturspiegel.data.openrouter.CorrectionResponsePayloadLine.toDomain() =
        CorrectedLine(
            lineId = lineId,
            originalText = original,
            correctedText = corrected,
            changes = changes.map { change ->
                CorrectionChange(
                    category = parseCategory(change.category),
                    original = change.original,
                    replacement = change.replacement,
                    explanation = change.explanation?.takeIf { it.isNotBlank() },
                    confidence = change.confidence,
                )
            },
        )

    private fun parseCategory(raw: String): CorrectionCategory =
        CorrectionCategory.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: CorrectionCategory.SPELLING

    /**
     * Entfernt Code-Zaeune, falls das Modell die JSON-Ausgabe trotz
     * Schema-Vorgabe in Markdown verpackt.
     */
    fun stripCodeFence(content: String): String {
        val trimmed = content.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun responseSchema(): JsonObject = json.decodeFromString(RESPONSE_SCHEMA)

    companion object {
        const val ENGINE_ID = "openrouter-correction"

        /**
         * Systemanweisung wortgleich zu Abschnitt 10 der Spezifikation. Der
         * Wortlaut ist bewusst nicht "verbessert": jede Zeile schliesst eine
         * konkrete unerwuenschte Veraenderung aus.
         */
        const val SYSTEM_PROMPT = """You are assisting a German teacher with proofreading a student's text.
Correct only:
1. spelling,
2. capitalization,
3. punctuation.
Do not improve style.
Do not replace vocabulary.
Do not simplify sentences.
Do not add content.
Do not change the student's meaning.
Do not move words between line IDs.
Preserve every supplied line ID and line boundary.
If no correction is necessary, return the line unchanged."""

        /** JSON-Schema fuer die strukturierte Ausgabe. */
        const val RESPONSE_SCHEMA = """
        {
          "type": "object",
          "additionalProperties": false,
          "required": ["lines"],
          "properties": {
            "lines": {
              "type": "array",
              "items": {
                "type": "object",
                "additionalProperties": false,
                "required": ["line_id", "original", "corrected", "changes"],
                "properties": {
                  "line_id": { "type": "string" },
                  "original": { "type": "string" },
                  "corrected": { "type": "string" },
                  "changes": {
                    "type": "array",
                    "items": {
                      "type": "object",
                      "additionalProperties": false,
                      "required": ["category", "original", "replacement", "explanation"],
                      "properties": {
                        "category": {
                          "type": "string",
                          "enum": ["SPELLING", "CAPITALIZATION", "PUNCTUATION"]
                        },
                        "original": { "type": "string" },
                        "replacement": { "type": "string" },
                        "explanation": { "type": "string" }
                      }
                    }
                  }
                }
              }
            }
          }
        }
        """
    }
}
