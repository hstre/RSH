package de.hstre.korrekturspiegel.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.BuildConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNewWork: () -> Unit,
    onContinueSession: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Korrekturspiegel") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Korrekturhilfe für handschriftliche Arbeiten",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Die App überträgt eine gescannte Seite zeilenweise in Text. " +
                    "Sie bewertet nicht und vergibt keine Note.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.height(4.dp))

            LargeActionButton(
                text = "Neue Arbeit",
                onClick = onNewWork,
                enabled = !state.busy,
            )

            // Nur anzeigen, wenn tatsaechlich eine temporaere Sitzung existiert.
            if (state.hasSession) {
                LargeActionButton(
                    text = buildString {
                        append("Letzte Sitzung fortsetzen")
                        state.sessionLineCount?.let { append(" ($it Zeilen)") }
                    },
                    onClick = onContinueSession,
                    enabled = !state.busy,
                    filled = false,
                )
            }

            LargeActionButton(
                text = "Einstellungen",
                onClick = onOpenSettings,
                enabled = !state.busy,
                filled = false,
            )

            LargeActionButton(
                text = "Alle temporären Daten löschen",
                onClick = { showDeleteDialog = true },
                enabled = !state.busy,
                filled = false,
                destructive = true,
            )

            if (state.busy) {
                CircularProgressIndicator(modifier = Modifier.padding(top = 8.dp))
            }

            state.statusMessage?.let { message ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = viewModel::clearStatusMessage) { Text("OK") }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Stand: Meilenstein 1",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Scan, lokale Texterkennung und zeilenweise Nachbearbeitung sind " +
                            "vorhanden. PDF-Ausgabe, Druck und Korrekturvorschläge über " +
                            "OpenRouter sind noch nicht umgesetzt.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (BuildConfig.DEBUG) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Debug-Build: im Scan-Bildschirm lässt sich eine künstliche " +
                                "Demo-Seite erzeugen, um den Ablauf ohne Kamera zu prüfen.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Text(
                text = "Scan und erkannter Text bleiben auf diesem Gerät. Es werden keine " +
                    "Schülernamen erfasst und keine eigenen Nutzungsdaten erhoben. " +
                    "Hinweis: die verwendeten ML-Kit-Bibliotheken senden eigene " +
                    "Nutzungsmetriken an Google — Details unter Einstellungen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Alle temporären Daten löschen?") },
            text = {
                Text(
                    "Der gespeicherte Scan und die Transkription werden endgültig " +
                        "gelöscht. Das lässt sich nicht rückgängig machen.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteAllTemporaryData()
                    },
                ) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Abbrechen") }
            },
        )
    }
}

@Composable
private fun LargeActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    filled: Boolean = true,
    destructive: Boolean = false,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .height(60.dp)
    if (filled) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier) {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            colors = if (destructive) {
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                ButtonDefaults.outlinedButtonColors()
            },
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}
