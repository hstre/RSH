package de.hstre.korrekturspiegel.ui.review

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.ui.components.LineCropImage
import de.hstre.korrekturspiegel.ui.components.TranscriptionText
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben

/** Test-Tags der Zeilenkarte, damit UI-Tests gezielt zugreifen koennen. */
object LineReviewTags {
    const val TEXT_FIELD = "zeile_textfeld"
    const val EDIT_BUTTON = "zeile_bearbeiten"
    const val APPLY_BUTTON = "zeile_uebernehmen"
    const val CANCEL_BUTTON = "zeile_abbrechen"
    const val SPLIT_BUTTON = "zeile_teilen"
    const val ACTIONS_TOGGLE = "zeile_aktionen"
    const val MERGE_UP_BUTTON = "zeile_verbinden_oben"
    const val MERGE_DOWN_BUTTON = "zeile_verbinden_unten"
    const val INSERT_EMPTY_BUTTON = "zeile_leere_einfuegen"
    const val DELETE_BUTTON = "zeile_loeschen"
}

/**
 * Karte einer erkannten Zeile in der Pruefansicht.
 *
 * Aufbau laut Spezifikation Abschnitt 6.4:
 * 1. kleiner Bildausschnitt der handschriftlichen Zeile,
 * 2. erkannter Text,
 * 3. blaue Markierung unsicherer Stellen,
 * 4. Schaltflaeche "Bearbeiten",
 * 5. Zeilenoperationen (verbinden, teilen, loeschen, leere Zeile einfuegen).
 */
@Composable
internal fun LineReviewCard(
    line: OcrLine,
    lineNumber: Int,
    isFirst: Boolean,
    isLast: Boolean,
    pageBitmap: Bitmap?,
    onTextChanged: (String) -> Unit,
    onMergeUp: () -> Unit,
    onMergeDown: () -> Unit,
    onSplit: (Int) -> Unit,
    onDelete: () -> Unit,
    onInsertEmpty: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember(line.id) { mutableStateOf(false) }
    var showActions by remember(line.id) { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Zeile $lineNumber",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                when {
                    line.manuallyConfirmed -> Text(
                        text = "geprüft",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    line.uncertainties.isNotEmpty() -> Text(
                        text = "unsicher",
                        style = MaterialTheme.typography.labelSmall,
                        color = korrekturFarben.unsicher,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            LineCropImage(
                pageBitmap = pageBitmap,
                boundingBox = line.boundingBox,
                lineNumber = lineNumber,
            )

            Spacer(Modifier.height(8.dp))

            if (editing) {
                LineTextEditor(
                    initialText = line.editedText,
                    onCancel = { editing = false },
                    onApply = { newText ->
                        editing = false
                        if (newText != line.editedText) onTextChanged(newText)
                    },
                    onSplitAt = { at ->
                        editing = false
                        onSplit(at)
                    },
                )
            } else {
                if (line.editedText.isEmpty()) {
                    Text(
                        text = "(leere Zeile)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    TranscriptionText(
                        text = line.editedText,
                        uncertainties = line.uncertainties,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }

                if (line.isEdited) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Erkennung: ${line.originalText.ifEmpty { "(leer)" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val alternatives = line.uncertainties
                    .filter { it.alternatives.size > 1 }
                    .flatMap { it.alternatives }
                    .distinct()
                if (alternatives.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Mögliche Lesarten: ${alternatives.joinToString(" | ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = korrekturFarben.unsicher,
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { editing = true },
                        modifier = Modifier.testTag(LineReviewTags.EDIT_BUTTON),
                    ) { Text("Bearbeiten") }
                    OutlinedButton(
                        onClick = { showActions = !showActions },
                        modifier = Modifier.testTag(LineReviewTags.ACTIONS_TOGGLE),
                    ) { Text(if (showActions) "Weniger" else "Zeile ändern") }
                }
            }

            if (showActions && !editing) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = onMergeUp,
                        enabled = !isFirst,
                        modifier = Modifier.testTag(LineReviewTags.MERGE_UP_BUTTON),
                    ) { Text("Mit Zeile darüber verbinden") }
                    OutlinedButton(
                        onClick = onMergeDown,
                        enabled = !isLast,
                        modifier = Modifier.testTag(LineReviewTags.MERGE_DOWN_BUTTON),
                    ) { Text("Mit Zeile darunter verbinden") }
                    OutlinedButton(
                        onClick = onInsertEmpty,
                        modifier = Modifier.testTag(LineReviewTags.INSERT_EMPTY_BUTTON),
                    ) { Text("Leere Zeile einfügen") }
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag(LineReviewTags.DELETE_BUTTON),
                    ) { Text("Zeile löschen") }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Zum Teilen einer Zeile: „Bearbeiten“ öffnen, den Cursor an die " +
                        "Trennstelle setzen und „Hier teilen“ wählen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Eingabefeld fuer eine Transkriptionszeile.
 *
 * Wichtig: die automatische Rechtschreibkorrektur der Tastatur ist
 * abgeschaltet (`autoCorrectEnabled = false`, keine automatische
 * Grossschreibung). Die Tastatur darf Vorschlaege anzeigen, die App uebernimmt
 * sie aber nicht selbstaendig — der Text der Schuelerarbeit darf sich nicht
 * unbemerkt aendern.
 */
@Composable
private fun LineTextEditor(
    initialText: String,
    onCancel: () -> Unit,
    onApply: (String) -> Unit,
    onSplitAt: (Int) -> Unit,
) {
    var value by remember {
        mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length)))
    }

    Column {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(LineReviewTags.TEXT_FIELD),
            label = { Text("Erkannter Text") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            textStyle = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Automatische Rechtschreibkorrektur ist abgeschaltet.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = { onApply(value.text) },
                modifier = Modifier.testTag(LineReviewTags.APPLY_BUTTON),
            ) { Text("Übernehmen") }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.testTag(LineReviewTags.CANCEL_BUTTON),
            ) { Text("Abbrechen") }
            val cursor = value.selection.start
            OutlinedButton(
                onClick = { onSplitAt(cursor) },
                enabled = cursor > 0 && cursor < value.text.length,
                modifier = Modifier.testTag(LineReviewTags.SPLIT_BUTTON),
            ) { Text("Hier teilen") }
        }
    }
}
