package de.hstre.korrekturspiegel.ui.scan

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.BuildConfig
import de.hstre.korrekturspiegel.data.scanner.DocumentScanner
import de.hstre.korrekturspiegel.domain.model.ImageSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onBack: () -> Unit,
    onOcrFinished: () -> Unit,
    viewModel: ScanViewModel = viewModel(factory = ScanViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val scanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = DocumentScanner.firstPageUri(result.data)
            if (uri != null) {
                viewModel.onImagePicked(uri, ImageSource.DOCUMENT_SCANNER)
            } else {
                viewModel.onScanCancelled()
            }
        } else {
            viewModel.onScanCancelled()
        }
    }

    // Galerieimport ueber das Storage Access Framework.
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onImagePicked(uri, ImageSource.GALLERY)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Seite erfassen") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Schritt 1: Seite scannen oder importieren",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Es wird genau eine Seite verarbeitet. Die Seite sollte anonymisiert sein.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val activity = context as? Activity
                        if (activity == null) {
                            viewModel.onScannerUnavailable(null)
                        } else {
                            scope.launch {
                                DocumentScanner.startScanIntent(activity)
                                    .onSuccess { intentSender ->
                                        scanLauncher.launch(
                                            IntentSenderRequest.Builder(intentSender).build(),
                                        )
                                    }
                                    .onFailure { viewModel.onScannerUnavailable(it) }
                            }
                        }
                    },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f),
                ) { Text("Dokument scannen") }

                OutlinedButton(
                    onClick = { galleryLauncher.launch(arrayOf("image/*")) },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f),
                ) { Text("Aus Galerie") }
            }

            if (BuildConfig.DEBUG) {
                OutlinedButton(
                    onClick = viewModel::createDemoPage,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Demo-Seite erzeugen (nur Debug)") }
            }

            if (state.scannerUnavailable) {
                MessageCard(
                    title = "Dokumentenscanner nicht verfügbar",
                    body = "Bitte den Galerie-Import verwenden. Eine eigene " +
                        "Kameraaufnahme über CameraX ist noch nicht umgesetzt.",
                    isError = true,
                )
            }

            state.errorMessage?.let {
                MessageCard(title = "Fehler", body = it, isError = true, onDismiss = viewModel::clearMessages)
            }
            state.infoMessage?.let {
                MessageCard(title = "Hinweis", body = it, onDismiss = viewModel::clearMessages)
            }

            if (state.loadingImage) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    Text("Bild wird aufbereitet …", style = MaterialTheme.typography.bodyMedium)
                }
            }

            val session = state.session
            val bitmap = state.pageBitmap
            if (session != null && bitmap != null && !bitmap.isRecycled) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "Schritt 2: Scan kontrollieren",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Quelle: ${session.imageSource.label} · " +
                        "${session.imageWidth} × ${session.imageHeight} Pixel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Vorschau der erfassten Seite",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    "Schritt 3: Lokale Texterkennung",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (state.ocrMode.transfersImage) {
                    MessageCard(
                        title = "Modus: ${state.ocrMode.label}",
                        body = "Diese Funktion überträgt das Seitenbild an Google " +
                            "(Cloud Vision, EU-Endpunkt). Sie erkennt Handschrift " +
                            "deutlich besser als die lokale Erkennung und liefert " +
                            "Sicherheitswerte je Wort." +
                            if (state.hasCloudKey) {
                                ""
                            } else {
                                " Es ist noch kein Schlüssel hinterlegt — bitte in den " +
                                    "Einstellungen eintragen."
                            },
                        isError = !state.hasCloudKey,
                    )
                } else {
                    Text(
                        "Modus: ${state.ocrMode.label}. Die Erkennung läuft vollständig " +
                            "auf diesem Gerät, es wird nichts übertragen. Das Modell ist " +
                            "auf gedruckten Text trainiert; verbundene Handschrift wird " +
                            "häufig nur teilweise erkannt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (state.runningOcr) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = viewModel::cancelOcr,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Abbrechen") }
                } else {
                    Button(
                        onClick = { viewModel.startOcr(onOcrFinished) },
                        enabled = !state.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    ) {
                        Text(
                            if (state.ocrMode.transfersImage) {
                                "Texterkennung starten (überträgt das Bild)"
                            } else {
                                "Texterkennung starten"
                            },
                        )
                    }
                }

                if (state.hasExistingTranscription) {
                    OutlinedButton(
                        onClick = onOcrFinished,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Vorhandene Transkription öffnen " +
                                "(${session.page?.lines?.size ?: 0} Zeilen)",
                        )
                    }
                }

                OutlinedButton(
                    onClick = viewModel::discardSession,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Diese Seite verwerfen") }
            }
        }
    }

    if (state.showTransferConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissTransferConfirmation,
            title = { Text("Bild an Google übertragen?") },
            text = {
                Text(
                    "Das gescannte Seitenbild wird zur Texterkennung an die Cloud Vision " +
                        "API von Google gesendet (EU-Endpunkt: Speicherung und " +
                        "Verarbeitung ausschließlich in der EU).\n\n" +
                        "Die Seite sollte anonymisiert sein — kein Name, keine Klasse.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmTransferAndRun(onOcrFinished) },
                ) { Text("Übertragen und erkennen") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissTransferConfirmation) {
                    Text("Abbrechen")
                }
            },
        )
    }
}

@Composable
private fun MessageCard(
    title: String,
    body: String,
    isError: Boolean = false,
    onDismiss: (() -> Unit)? = null,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodySmall)
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text("Schließen") }
            }
        }
    }
}
