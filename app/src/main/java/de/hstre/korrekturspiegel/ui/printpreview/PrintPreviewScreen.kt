package de.hstre.korrekturspiegel.ui.printpreview

import android.app.Activity
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.data.pdf.KorrekturPrintAdapter
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben

const val TAG_PRINT_BUTTON = "printpreview_print"
const val TAG_SAVE_BUTTON = "printpreview_save"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintPreviewScreen(
    onBack: () -> Unit,
    viewModel: PrintPreviewViewModel = viewModel(factory = PrintPreviewViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) viewModel.savePdf(context, uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Druckvorschau") },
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
            when {
                state.loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                state.page == null -> {
                    Text(
                        state.message ?: "Es liegt keine Transkription vor.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = onBack) { Text("Zurück") }
                }

                else -> {
                    InfoCard(
                        lineCount = state.lineCount,
                        overflowCount = state.overflowCount,
                    )

                    val bitmap = state.previewBitmap
                    if (bitmap != null && !bitmap.isRecycled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White),
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Vorschau der Druckseite im Format A4",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (state.sessionDeleted) {
                        MessageCard(
                            "Die Sitzung wurde nach dem Speichern gelöscht. Drucken ist " +
                                "jetzt nicht mehr möglich; die gespeicherte PDF-Datei " +
                                "bleibt erhalten.",
                            isError = false,
                            onDismiss = viewModel::clearMessages,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { startPrint(context, viewModel, state) },
                            enabled = !state.saving && !state.sessionDeleted,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag(TAG_PRINT_BUTTON),
                        ) { Text("Drucken") }

                        OutlinedButton(
                            onClick = {
                                saveLauncher.launch(PrintPreviewViewModel.SUGGESTED_FILE_NAME)
                            },
                            enabled = !state.saving && !state.sessionDeleted,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag(TAG_SAVE_BUTTON),
                        ) { Text("PDF speichern") }
                    }

                    if (state.saving) CircularProgressIndicator()

                    state.message?.let {
                        MessageCard(it, isError = false, onDismiss = viewModel::clearMessages)
                    }
                    state.errorMessage?.let {
                        MessageCard(it, isError = true, onDismiss = viewModel::clearMessages)
                    }
                }
            }
        }
    }
}

private fun startPrint(
    context: Context,
    viewModel: PrintPreviewViewModel,
    state: PrintPreviewUiState,
) {
    val page = state.page ?: return
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    // Ausdruck, Vorschau und gespeicherte Datei bekommen dieselben Korrekturen
    // und dieselbe Fusszeile.
    val adapter = KorrekturPrintAdapter(
        context = context,
        page = page,
        corrections = state.corrections,
        footerText = state.footerText,
    )
    val attributes = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asPortrait())
        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
        .build()
    printManager.print(
        (context as? Activity)?.title?.toString() ?: KorrekturPrintAdapter.DEFAULT_DOCUMENT_NAME,
        adapter,
        attributes,
    )
    viewModel.clearMessages()
}

@Composable
private fun InfoCard(lineCount: Int, overflowCount: Int) {
    val farben = korrekturFarben
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "A4 hoch · $lineCount Zeilenbänder",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Jede erkannte Zeile bildet ein Band an ihrer ursprünglichen Höhe: oben " +
                    "die Transkription, unten die Korrekturzeile. Der Ausdruck lässt sich " +
                    "damit neben die Originalarbeit legen.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Die untere Zeile ist derzeit nur eine Kopie der Transkription — " +
                    "Korrekturvorschläge folgen in Meilenstein 3.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (overflowCount > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "$overflowCount Zeile(n) passen auch bei kleinster Schrift nicht in " +
                        "die Breite. Sie sind am rechten Rand mit „!“ markiert und werden " +
                        "nicht umbrochen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = farben.korrektur,
                )
            }
        }
    }
}

@Composable
private fun MessageCard(message: String, isError: Boolean, onDismiss: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}
