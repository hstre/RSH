package de.hstre.korrekturspiegel.ui.correction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.ui.components.CorrectionText
import de.hstre.korrekturspiegel.ui.components.TranscriptionText
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben

const val TAG_START_CORRECTION = "correction_start"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrectionScreen(
    onBack: () -> Unit,
    onOpenPrintPreview: () -> Unit,
    viewModel: CorrectionViewModel = viewModel(factory = CorrectionViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Korrekturvorschläge") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } },
            )
        },
    ) { padding ->
        if (state.loading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HeaderCard(
                    state = state,
                    onStart = viewModel::requestCorrection,
                    onCancel = viewModel::cancel,
                    onDiscard = viewModel::discardCorrections,
                )
            }

            items(items = state.rows, key = { it.line.id }) { row ->
                CorrectionRowCard(row)
            }

            item {
                Spacer(Modifier.height(6.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "Weiter zum Ausdruck",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (state.hasCorrections) {
                                "Die Korrekturen erscheinen im Ausdruck in der unteren " +
                                    "Zeile jedes Bandes."
                            } else {
                                "Ohne Korrektur enthält der Ausdruck unten eine " +
                                    "gekennzeichnete Kopie der Transkription."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenPrintPreview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) { Text("Druckvorschau öffnen") }
                    }
                }
            }
        }
    }

    if (state.showTransferConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissTransferConfirmation,
            title = { Text("Text an OpenRouter übertragen?") },
            text = {
                Text(
                    "Der bestätigte Text wird zur Korrektur an OpenRouter gesendet. " +
                        "Das Seitenbild wird nicht übertragen.\n\n" +
                        "Modell: ${state.modelId}\n\n" +
                        "Die Arbeit sollte anonymisiert sein — kein Name, keine Klasse.",
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmTransferAndRun) {
                    Text("Übertragen und korrigieren")
                }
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
private fun HeaderCard(
    state: CorrectionUiState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onDiscard: () -> Unit,
) {
    val farben = korrekturFarben
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Schritt B: Korrekturvorschläge",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Korrigiert werden nur Rechtschreibung, Groß- und Kleinschreibung und " +
                    "Interpunktion. Kein Stil, keine andere Wortwahl, keine Bewertung, " +
                    "keine Note.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Rot markierte Stellen sind Vorschläge und müssen geprüft werden.",
                style = MaterialTheme.typography.bodySmall,
                color = farben.korrektur,
            )

            if (!state.transcriptionConfirmed) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Die Transkription ist noch nicht bestätigt. Die Korrektur bleibt " +
                        "bis dahin gesperrt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (state.hasCorrections) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    "${state.changedLineCount} von ${state.rows.size} Zeilen mit Vorschlägen",
                    style = MaterialTheme.typography.bodySmall,
                )
                val details = buildList {
                    state.usedModelId?.let { add("Modell: $it") }
                    state.costUsd?.let { add("Kosten: %.4f $".format(it)) }
                }
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            if (state.running) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                    Text("Abbrechen")
                }
            } else {
                Button(
                    onClick = onStart,
                    enabled = state.canStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag(TAG_START_CORRECTION),
                ) {
                    Text(
                        if (state.hasCorrections) {
                            "Korrektur erneut anfordern (überträgt den Text)"
                        } else {
                            "Korrektur anfordern (überträgt den Text)"
                        },
                    )
                }
                if (state.hasCorrections) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
                        Text("Vorschläge verwerfen")
                    }
                }
            }

            state.message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            state.errorMessage?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun CorrectionRowCard(row: CorrectionRow) {
    val farben = korrekturFarben
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Zeile ${row.lineNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (row.hasChanges) {
                    Text(
                        "${row.corrected?.changes?.size ?: 0} Vorschlag/Vorschläge",
                        style = MaterialTheme.typography.labelSmall,
                        color = farben.korrektur,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Oben: die Schülerfassung, unverändert.
            TranscriptionText(
                text = row.line.editedText,
                uncertainties = row.line.uncertainties,
                style = MaterialTheme.typography.bodyLarge,
            )

            val diff = row.diff
            if (diff != null) {
                Spacer(Modifier.height(4.dp))
                // Unten: die korrigierte Fassung, Änderungen rot.
                CorrectionText(
                    text = diff.correctedText,
                    insertedSpans = diff.insertedSpans,
                    style = MaterialTheme.typography.bodyLarge,
                )

                row.corrected?.changes
                    ?.mapNotNull { change ->
                        change.explanation?.let {
                            "${change.original} → ${change.replacement}: $it"
                        }
                    }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { explanations ->
                        Spacer(Modifier.height(4.dp))
                        explanations.forEach { explanation ->
                            Text(
                                explanation,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
            }
        }
    }
}
