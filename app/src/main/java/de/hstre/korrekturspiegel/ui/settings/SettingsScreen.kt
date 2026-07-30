package de.hstre.korrekturspiegel.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hstre.korrekturspiegel.domain.model.OcrMode
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import kotlin.math.roundToInt

/** Test-Tags fuer UI-Tests. */
const val TAG_CONFIDENCE_SLIDER = "settings_confidence_slider"
const val TAG_CLOUD_KEY_FIELD = "settings_cloud_key_field"
const val TAG_OPENROUTER_KEY_FIELD = "settings_openrouter_key_field"
const val TAG_CORRECTION_MODEL_FIELD = "settings_correction_model_field"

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
            SettingsSection(title = "Erkennungsmodus") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OcrMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.ocrMode == mode,
                            onClick = { viewModel.onOcrModeSelected(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (state.ocrMode) {
                        OcrMode.LOCAL ->
                            "Läuft offline auf diesem Gerät, ohne Konto und ohne " +
                                "Übertragung. Bei verbundener Handschrift oft nur " +
                                "teilweise brauchbar."

                        OcrMode.CLOUD_VISION ->
                            "Überträgt das Seitenbild an Google (Cloud Vision, " +
                                "EU-Endpunkt). Erkennt Handschrift deutlich besser und " +
                                "liefert Sicherheitswerte je Wort. Vor jeder Übertragung " +
                                "wird nachgefragt."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "Cloud Vision") {
                CloudKeyEditor(
                    hasKey = state.hasCloudKey,
                    testing = state.testingConnection,
                    onSave = viewModel::saveCloudKey,
                    onDelete = viewModel::deleteCloudKey,
                    onTest = viewModel::testConnection,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Der Schlüssel wird mit einem Schlüssel aus dem Android Keystore " +
                        "per AES-GCM verschlüsselt und nur verschlüsselt gespeichert. " +
                        "Er steht nicht im Quelltext und wird nicht protokolliert.\n\n" +
                        "Einrichtung: Google-Cloud-Projekt anlegen, Cloud Vision API " +
                        "aktivieren, Abrechnungskonto hinterlegen, API-Schlüssel " +
                        "erzeugen. Der Schlüssel sollte im Cloud-Console auf die Vision " +
                        "API eingeschränkt und mit einem Kontingentlimit versehen " +
                        "werden — ein Schlüssel in einer App lässt sich grundsätzlich " +
                        "auslesen.\n\n" +
                        "Kosten: 1000 Seiten je Monat sind frei, danach 1,50 $ je 1000.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "OpenRouter (Korrektur)") {
                Text(
                    if (state.hasOpenRouterKey) {
                        "Ein Schlüssel ist hinterlegt."
                    } else {
                        "Kein Schlüssel hinterlegt."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                SecretKeyField(
                    label = "OpenRouter API-Schlüssel",
                    tag = TAG_OPENROUTER_KEY_FIELD,
                    hasKey = state.hasOpenRouterKey,
                    onSave = viewModel::saveOpenRouterKey,
                    onDelete = viewModel::deleteOpenRouterKey,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.correctionModelId,
                    onValueChange = viewModel::onCorrectionModelChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(TAG_CORRECTION_MODEL_FIELD),
                    label = { Text("Korrektur-Modell-ID") },
                    placeholder = { Text("z. B. anbieter/modellname") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Die Modell-ID ist frei eintragbar und steht bewusst nicht im " +
                        "Programm. Das Modell muss strukturierte Ausgabe (JSON-Schema) " +
                        "beherrschen. Übertragen wird nur der bestätigte Text, nie das " +
                        "Seitenbild.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = "Unsichere Erkennung") {
                Text(
                    "Schwelle: ${(state.confidenceThreshold * 100).roundToInt()} %",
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
                    "Wörter mit einem Wert unterhalb dieser Schwelle werden blau " +
                        "markiert. Fehlt ein Wert, gilt das nicht als Fehler. Die lokale " +
                        "Erkennung liefert meist keine Werte — dort greift die Schwelle " +
                        "daher kaum; Cloud Vision liefert sie je Wort.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = viewModel::resetThreshold) { Text("Standard (75 %)") }
            }

            SettingsSection(title = "Temporäre Daten") {
                Text(
                    "Scan und erkannter Text liegen ausschließlich im privaten " +
                        "App-Speicher dieses Geräts. Es gibt kein Cloud-Backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = state.deleteAfterPrint,
                        onCheckedChange = viewModel::onDeleteAfterPrintChanged,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Nach dem Speichern des PDF automatisch löschen",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = viewModel::deleteAllTemporaryData,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Alle temporären Daten löschen") }
            }

            SettingsSection(title = "Was das Gerät verlässt") {
                Text(
                    "Im lokalen Modus nichts. Im Cloud-Vision-Modus das Seitenbild, " +
                        "und nur nach ausdrücklicher Bestätigung.\n\n" +
                        "Unabhängig davon übertragen die verwendeten ML-Kit-Bibliotheken " +
                        "von Google eigene Nutzungs- und Leistungsmetriken. Google nennt " +
                        "dafür keinen Abschalter. Betroffen sind Angaben zur Nutzung der " +
                        "Schnittstelle, nicht der erkannte Schülertext.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.message?.let { message ->
                MessageRow(message, isError = false, onDismiss = viewModel::clearMessage)
            }
            state.errorMessage?.let { message ->
                MessageRow(message, isError = true, onDismiss = viewModel::clearMessage)
            }
        }
    }
}

@Composable
private fun CloudKeyEditor(
    hasKey: Boolean,
    testing: Boolean,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
) {
    Text(
        if (hasKey) "Ein Schlüssel ist hinterlegt." else "Kein Schlüssel hinterlegt.",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
    )
    Spacer(Modifier.height(8.dp))
    SecretKeyField(
        label = "API-Schlüssel",
        tag = TAG_CLOUD_KEY_FIELD,
        hasKey = hasKey,
        enabled = !testing,
        onSave = onSave,
        onDelete = onDelete,
        extraButton = {
            OutlinedButton(onClick = onTest, enabled = hasKey && !testing) {
                Text("Verbindung testen")
            }
        },
    )
    if (testing) {
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.height(22.dp))
    }
}

/**
 * Eingabefeld fuer ein Geheimnis.
 *
 * Der eingegebene Wert wird nach dem Speichern sofort aus dem Feld entfernt —
 * er soll nicht laenger als noetig in der Oberflaeche stehen.
 */
@Composable
private fun SecretKeyField(
    label: String,
    tag: String,
    hasKey: Boolean,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean = true,
    extraButton: (@Composable () -> Unit)? = null,
) {
    var input by remember { mutableStateOf("") }

    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                onSave(input)
                input = ""
            },
            enabled = input.isNotBlank() && enabled,
        ) { Text("Speichern") }
        extraButton?.invoke()
        OutlinedButton(onClick = onDelete, enabled = hasKey && enabled) { Text("Löschen") }
    }
}

@Composable
private fun MessageRow(message: String, isError: Boolean, onDismiss: () -> Unit) {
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
