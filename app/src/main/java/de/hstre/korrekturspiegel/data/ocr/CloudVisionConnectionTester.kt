package de.hstre.korrekturspiegel.data.ocr

import de.hstre.korrekturspiegel.data.vision.CloudVisionApi
import de.hstre.korrekturspiegel.data.vision.VisionAnnotateImageRequest
import de.hstre.korrekturspiegel.data.vision.VisionBatchRequest
import de.hstre.korrekturspiegel.data.vision.VisionFeature
import de.hstre.korrekturspiegel.data.vision.VisionImage

/**
 * Prueft, ob Schluessel, aktivierte Schnittstelle und Abrechnungskonto stimmen.
 *
 * Es wird ein winziges, fest eingebautes JPEG gesendet — ausdruecklich **kein**
 * Schuelermaterial. Der Aufruf verbraucht eine Einheit des monatlichen
 * Freikontingents (1000 Einheiten je Feature und Monat).
 */
class CloudVisionConnectionTester(private val api: CloudVisionApi) {

    suspend fun test(apiKey: String): Result<Unit> {
        val request = VisionBatchRequest(
            requests = listOf(
                VisionAnnotateImageRequest(
                    image = VisionImage(content = TINY_JPEG_BASE64),
                    features = listOf(
                        VisionFeature(type = CloudVisionApi.FEATURE_DOCUMENT_TEXT_DETECTION),
                    ),
                ),
            ),
        )
        return api.annotate(request, apiKey).mapCatching { response ->
            // Ein leeres Ergebnis ist hier der Normalfall: das Testbild
            // enthaelt keinen Text. Nur ein gemeldeter Fehler zaehlt.
            val reported = response.error ?: response.responses.firstOrNull()?.error
            if (reported != null) {
                error("Cloud Vision meldet Code ${reported.code}: ${reported.message}")
            }
        }
    }

    private companion object {
        /** 8x8 Pixel, einfarbig. Kleinstmoegliche gueltige Anfrage. */
        const val TINY_JPEG_BASE64 =
            "/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0a" +
                "HBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAAIAAgBAREA/8QAHwAAAQUBAQEB" +
                "AQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1Fh" +
                "ByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZ" +
                "WmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXG" +
                "x8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/9oACAEBAAA/APn+iiiiiiiiiiiiiiii" +
                "iiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiv/Z"
    }
}
