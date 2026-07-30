package de.hstre.korrekturspiegel.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsSection(title = "Texterkennung") {
                Text(
                    "Schwelle für unsichere Erkennung: " +
                        "${(state.confidenceThreshold * 100).roundToInt()} %",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = state.confidenceThreshold,
                    onValueChange = viewModel::onThresholdChanged,
                    onValueChangeFinished = {
                        viewModel.onThresholdCommitted(state.confidenceThreshold)
                    },
                    valueRange = UncertaintyDetector.MIN_CONFIDENCE_THRESHOLD..
                        UncertaintyDetector.MAX_CONFIDENCE_THRESHOLD,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TAG_CONFIDENCE_SLIDER),
                )
                Text(
                    "Liefert die Erkennung für ein Wort einen Wert unterhalb dieser " +
                        "Schwelle, wird das Wort blau markiert. Fehlt ein Wert, gilt das " +
                        "nicht als Fehler — dann greifen nur die übrigen Prüfungen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::resetThreshold) {
                        Text("Standard (75 %)")
                    }
                }
            }

            SettingsSection(title = "Erkennungsmodus") {
                Text(
                    "Lokale Erkennung (ML Kit) — läuft offline auf diesem Gerät.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Weitere Modi sind noch nicht vorhanden. Die Erkennung über ein " +
                        "Vision-Modell bei OpenRouter ist für Meilenstein 4 vorgesehen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "OpenRouter") {
                Text(
                    "Noch nicht umgesetzt.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "API-Key, Modell-IDs für Korrektur und OCR sowie der Verbindungstest " +
                        "folgen in Meilenstein 3. Bis dahin sendet diese App weder " +
                        "Schülertext noch Scan an einen Server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "Was das Gerät verlässt") {
                Text(
                    "Scan und erkannter Text bleiben auf diesem Gerät. Der Programmcode " +
                        "dieser App stellt keine Netzverbindung her.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Einschränkung, die nicht in der Hand dieser App liegt: die " +
                        "verwendeten ML-Kit-Bibliotheken von Google übertragen eigene " +
                        "Nutzungs- und Leistungsmetriken an Google. Deshalb enthält die " +
                        "App die Berechtigungen INTERNET und ACCESS_NETWORK_STATE. Google " +
                        "nennt für diese Metriken keinen Abschalter. Betroffen sind " +
                        "Angaben zur Nutzung der Schnittstelle, nicht der erkannte " +
                        "Schülertext.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "Temporäre Daten") {
                Text(
                    "Scan und Transkription liegen ausschließlich im privaten " +
                        "App-Speicher dieses Geräts. Es gibt kein Cloud-Backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = viewModel::deleteAllTemporaryData,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Alle temporären Daten löschen") }
                state.message?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = viewModel::clearMessage) { Text("OK") }
                }
            }
        }
    }
}

/** Test-Tag des Schwellenwert-Reglers fuer UI-Tests. */
const val TAG_CONFIDENCE_SLIDER = "settings_confidence_slider"

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
