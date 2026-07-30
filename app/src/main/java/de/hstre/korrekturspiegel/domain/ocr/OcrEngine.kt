package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.OcrPage
import java.io.File

/**
 * Eingabebild fuer eine OCR-Engine.
 *
 * [imageFile] zeigt auf das bereits normalisierte Arbeitsbild (EXIF-Drehung
 * angewandt, als JPEG gespeichert). [width] und [height] sind die Pixelmasse
 * genau dieses Bildes — alle von einer Engine gelieferten Koordinaten muessen
 * sich darauf beziehen, damit Zeilenausschnitte und spaetere PDF-Positionen
 * zusammenpassen.
 *
 * Bewusst kein `android.graphics.Bitmap` im Domain-Modell: so bleiben die
 * Engine-Schnittstelle und ihre Attrappen ohne Android-Framework testbar.
 */
data class OcrInputImage(
    val imageFile: File,
    val width: Int,
    val height: Int,
)

/**
 * Eine Transkriptions-Engine (Schritt A).
 *
 * Eine Engine darf den erkannten Text **nicht** korrigieren: keine
 * Rechtschreibung, keine Gross-/Kleinschreibung, keine Satzzeichen, keine
 * Grammatik, keine Wortwahl, keine Zeilenumbrueche.
 */
interface OcrEngine {
    val id: String
    val displayName: String
    val requiresNetwork: Boolean

    suspend fun recognize(image: OcrInputImage): Result<OcrPage>
}
