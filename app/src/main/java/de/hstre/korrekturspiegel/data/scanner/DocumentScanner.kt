package de.hstre.korrekturspiegel.data.scanner

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.tasks.await

/**
 * Duenne Huelle um die ML Kit Document Scanner API.
 *
 * Der Scanner laeuft als eigene Activity in Google Play services. Diese App
 * braucht deshalb keine CAMERA-Berechtigung; sie erhaelt nur die URI des
 * fertig zugeschnittenen Ergebnisbildes.
 *
 * Meilenstein 1 verarbeitet genau eine Seite. Es wird ausdruecklich nur JPEG
 * angefordert — die PDF-Ausgabe des Scanners wird nicht gebraucht.
 */
object DocumentScanner {

    /**
     * Fordert den Start-Intent des Scanners an.
     *
     * @return [Result] mit dem [IntentSender], der ueber
     *   `StartIntentSenderForResult` gestartet wird. Ein Fehler bedeutet in der
     *   Regel, dass der Scanner auf diesem Geraet nicht verfuegbar ist (fehlende
     *   oder zu alte Google Play services) — dann greift der Galerie-Import.
     */
    suspend fun startScanIntent(activity: Activity): Result<IntentSender> = runCatching {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            // FULL: automatische Seitenerkennung, Ausrichtung, manueller
            // Zuschnitt und optionale Filter.
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity).await()
    }

    /**
     * Liest die Bild-URI der ersten Seite aus dem Ergebnis-Intent.
     *
     * @return die URI oder `null`, wenn der Nutzer abgebrochen hat bzw. kein
     *   Bild geliefert wurde.
     */
    fun firstPageUri(data: Intent?): Uri? {
        val result = data?.let { GmsDocumentScanningResult.fromActivityResultIntent(it) }
        return result?.pages?.firstOrNull()?.imageUri
    }
}
