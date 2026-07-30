package de.hstre.korrekturspiegel.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben

/** Test-Tag der Schaltflaeche zur Druckvorschau. */
const val TAG_OPEN_PRINT_PREVIEW = "review_open_print_preview"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    onFinished: () -> Unit,
    onOpenCorrection: () -> Unit,
    onOpenPrintPreview: () -> Unit,
    viewModel: ReviewViewModel = viewModel(factory = ReviewViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transkription prüfen") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } },
            )
        },
    ) { padding ->
        val page = state.page
        when {
            state.loading -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }

            page == null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    state.message ?: "Es liegt keine Transkription vor.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = onBack) { Text("Zurück zum Scan") }
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    ReviewHeader(
                        lineCount = state.lineCount,
                        uncertainLineCount = state.uncertainLineCount,
                        editedLineCount = state.editedLineCount,
                        message = state.message,
                        onDismissMessage = viewModel::clearMessage,
                    )
                }

                itemsIndexed(items = page.lines, key = { _, line -> line.id }) { index, line ->
                    LineReviewCard(
                        line = line,
                        lineNumber = index + 1,
                        isFirst = index == 0,
                        isLast = index == page.lines.lastIndex,
                        pageBitmap = state.pageBitmap,
                        onTextChanged = { viewModel.updateLineText(line.id, it) },
                        onMergeUp = { viewModel.mergeWithPrevious(line.id) },
                        onMergeDown = { viewModel.mergeWithNext(line.id) },
                        onSplit = { at -> viewModel.splitLine(line.id, at) },
                        onDelete = { viewModel.deleteLine(line.id) },
                        onInsertEmpty = { viewModel.insertEmptyLineAfter(line.id) },
                    )
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    ConfirmSection(
                        confirmed = state.transcriptionConfirmed,
                        onConfirm = viewModel::confirmTranscription,
                        onFinished = onFinished,
                        onOpenCorrection = onOpenCorrection,
                        onOpenPrintPreview = onOpenPrintPreview,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewHeader(
    lineCount: Int,
    uncertainLineCount: Int,
    editedLineCount: Int,
    message: String?,
    onDismissMessage: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Schritt A: buchstabengetreue Übertragung",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Fehler der Schülerarbeit bleiben stehen. Es wird hier nichts korrigiert.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "$lineCount Zeilen · $uncertainLineCount mit unsicherer Erkennung · " +
                    "$editedLineCount geprüft",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Blau markierte Stellen sind unsicher erkannt und sollten geprüft werden.",
                style = MaterialTheme.typography.bodySmall,
                color = korrekturFarben.unsicher,
            )
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onDismissMessage) { Text("Schließen") }
            }
        }
    }
}

@Composable
private fun ConfirmSection(
    confirmed: Boolean,
    onConfirm: () -> Unit,
    onFinished: () -> Unit,
    onOpenCorrection: () -> Unit,
    onOpenPrintPreview: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Transkription abschließen",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (confirmed) {
                    "Die Transkription ist bestätigt. Jetzt können Korrekturvorschläge " +
                        "angefordert oder der Ausdruck erzeugt werden."
                } else {
                    "Nach der Prüfung die Transkription bestätigen. Erst danach darf " +
                        "später ein Korrekturvorschlag angefordert werden."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onConfirm,
                enabled = !confirmed,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) { Text(if (confirmed) "Bestätigt" else "Transkription bestätigen") }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenCorrection,
                enabled = confirmed,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) { Text("Korrekturvorschläge") }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenPrintPreview,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag(TAG_OPEN_PRINT_PREVIEW),
            ) { Text("Druckvorschau öffnen") }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onFinished, modifier = Modifier.fillMaxWidth()) {
                Text("Zum Startbildschirm")
            }
        }
    }
}
