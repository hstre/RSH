package de.hstre.korrekturspiegel.data.vision

import kotlinx.serialization.Serializable

/*
 * Datenklassen fuer die REST-Schnittstelle images:annotate der Cloud Vision API.
 *
 * Wichtig: die API ist protobuf-basiert. In der JSON-Darstellung werden Felder
 * mit dem Standardwert **weggelassen** — eine Ecke bei x=0 kommt als `{"y":40}`
 * an, eine Konfidenz von 0.0 gar nicht. Deshalb hat hier jedes Feld einen
 * Standardwert bzw. ist optional. Fehlende Werte duerfen nicht als Fehler
 * gelten (siehe Abschnitt 6.3 der Spezifikation).
 */

// ---------- Anfrage ----------

@Serializable
data class VisionImage(val content: String)

@Serializable
data class VisionFeature(val type: String)

@Serializable
data class VisionImageContext(val languageHints: List<String> = emptyList())

@Serializable
data class VisionAnnotateImageRequest(
    val image: VisionImage,
    val features: List<VisionFeature>,
    val imageContext: VisionImageContext? = null,
)

@Serializable
data class VisionBatchRequest(val requests: List<VisionAnnotateImageRequest>)

// ---------- Antwort ----------

@Serializable
data class VisionVertex(val x: Int = 0, val y: Int = 0)

@Serializable
data class VisionNormalizedVertex(val x: Float = 0f, val y: Float = 0f)

@Serializable
data class VisionBoundingPoly(
    val vertices: List<VisionVertex> = emptyList(),
    val normalizedVertices: List<VisionNormalizedVertex> = emptyList(),
)

@Serializable
data class VisionDetectedBreak(
    val type: String? = null,
    val isPrefix: Boolean = false,
)

@Serializable
data class VisionTextProperty(val detectedBreak: VisionDetectedBreak? = null)

@Serializable
data class VisionSymbol(
    val property: VisionTextProperty? = null,
    val boundingBox: VisionBoundingPoly? = null,
    val text: String = "",
    val confidence: Float? = null,
)

@Serializable
data class VisionWord(
    val property: VisionTextProperty? = null,
    val boundingBox: VisionBoundingPoly? = null,
    val symbols: List<VisionSymbol> = emptyList(),
    val confidence: Float? = null,
)

@Serializable
data class VisionParagraph(
    val boundingBox: VisionBoundingPoly? = null,
    val words: List<VisionWord> = emptyList(),
    val confidence: Float? = null,
)

@Serializable
data class VisionBlock(
    val boundingBox: VisionBoundingPoly? = null,
    val paragraphs: List<VisionParagraph> = emptyList(),
    val blockType: String? = null,
    val confidence: Float? = null,
)

@Serializable
data class VisionPage(
    val width: Int = 0,
    val height: Int = 0,
    val blocks: List<VisionBlock> = emptyList(),
    val confidence: Float? = null,
)

@Serializable
data class VisionTextAnnotation(
    val pages: List<VisionPage> = emptyList(),
    val text: String = "",
)

@Serializable
data class VisionStatus(
    val code: Int = 0,
    val message: String = "",
)

@Serializable
data class VisionAnnotateImageResponse(
    val fullTextAnnotation: VisionTextAnnotation? = null,
    val error: VisionStatus? = null,
)

@Serializable
data class VisionBatchResponse(
    val responses: List<VisionAnnotateImageResponse> = emptyList(),
    /** Fehler auf Ebene des Gesamtaufrufs, etwa bei ungueltigem Schluessel. */
    val error: VisionStatus? = null,
)

/**
 * Umbruchtypen aus `TextAnnotation.DetectedBreak.BreakType`.
 *
 * Sie kommen in JSON als Zeichenkette an. Unbekannte Werte werden bewusst als
 * "kein Umbruch" behandelt, damit eine neue Aufzaehlungskonstante von Google
 * die Erkennung nicht scheitern laesst.
 */
object VisionBreakType {
    const val SPACE = "SPACE"
    const val SURE_SPACE = "SURE_SPACE"
    const val EOL_SURE_SPACE = "EOL_SURE_SPACE"
    const val HYPHEN = "HYPHEN"
    const val LINE_BREAK = "LINE_BREAK"

    /** Nach diesen Typen beginnt eine neue sichtbare Zeile. */
    fun endsLine(type: String?): Boolean =
        type == EOL_SURE_SPACE || type == LINE_BREAK || type == HYPHEN

    /** Nach diesen Typen folgt ein Leerzeichen innerhalb derselben Zeile. */
    fun addsSpace(type: String?): Boolean =
        type == SPACE || type == SURE_SPACE
}
