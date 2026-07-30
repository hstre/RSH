package de.hstre.korrekturspiegel.ui.correction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.security.ApiKeyStore
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
import de.hstre.korrekturspiegel.domain.correction.CorrectionEngine
import de.hstre.korrekturspiegel.domain.correction.CorrectionRequestLine
import de.hstre.korrekturspiegel.domain.model.CorrectedLine
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.ui.appContainer
import de.hstre.korrekturspiegel.util.DiffCalculator
import de.hstre.korrekturspiegel.util.LineDiff
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Eine Zeile mit ihrer Korrektur und dem lokal berechneten Unterschied. */
data class CorrectionRow(
    val line: OcrLine,
    val lineNumber: Int,
    val corrected: CorrectedLine?,
    val diff: LineDiff?,
) {
    val hasChanges: Boolean get() = diff?.hasChanges == true
}

data class CorrectionUiState(
    val rows: List<CorrectionRow> = emptyList(),
    val transcriptionConfirmed: Boolean = false,
    val hasApiKey: Boolean = false,
    val modelId: String = "",
    val running: Boolean = false,
    val loading: Boolean = true,
    val hasCorrections: Boolean = false,
    val usedModelId: String? = null,
    val costUsd: Double? = null,
    val showTransferConfirmation: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
) {
    val changedLineCount: Int get() = rows.count { it.hasChanges }

    /** Die Korrektur darf erst nach Bestaetigung der Transkription starten. */
    val canStart: Boolean
        get() = transcriptionConfirmed && hasApiKey && modelId.isNotBlank() && !running
}

/**
 * Steuert Schritt B: Korrekturvorschlaege.
 *
 * Zwei Sperren, beide aus der Spezifikation:
 * - die Korrektur startet erst, wenn der Nutzer die Transkription bestaetigt
 *   hat (Abschnitt 10),
 * - vor der Uebertragung wird ausdruecklich nachgefragt (Abschnitt 13).
 *
 * Der sichtbare Unterschied wird **lokal** aus Transkription und Korrektur
 * berechnet, nicht aus den Angaben des Modells (Abschnitt 11).
 */
class CorrectionViewModel(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val apiKeyStore: ApiKeyStore,
    private val correctionEngine: CorrectionEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CorrectionUiState())
    val uiState: StateFlow<CorrectionUiState> = _uiState.asStateFlow()

    private var correctionJob: Job? = null

    init {
        viewModelScope.launch {
            sessionRepository.session.collect { session ->
                val lines = session?.page?.lines.orEmpty()
                val correctionsById = session?.corrections.orEmpty().associateBy { it.lineId }
                _uiState.value = _uiState.value.copy(
                    rows = lines.mapIndexed { index, line ->
                        val corrected = correctionsById[line.id]
                        CorrectionRow(
                            line = line,
                            lineNumber = index + 1,
                            corrected = corrected,
                            diff = corrected?.let {
                                DiffCalculator.diff(line.editedText, it.correctedText)
                            },
                        )
                    },
                    transcriptionConfirmed = session?.transcriptionConfirmed == true,
                    hasCorrections = session?.hasCorrections == true,
                    usedModelId = session?.correctionModelId,
                    costUsd = session?.correctionCostUsd,
                    loading = false,
                )
            }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(modelId = settings.correctionModelId)
            }
        }
        viewModelScope.launch {
            apiKeyStore.hasKey(ApiKeyStore.OPEN_ROUTER).collect { present ->
                _uiState.value = _uiState.value.copy(hasApiKey = present)
            }
        }
        viewModelScope.launch { sessionRepository.restore() }
    }

    fun requestCorrection() {
        val state = _uiState.value
        when {
            !state.transcriptionConfirmed -> _uiState.value = state.copy(
                errorMessage = "Bitte zuerst die Transkription bestätigen. Erst danach " +
                    "darf eine Korrektur angefordert werden.",
            )

            !state.hasApiKey -> _uiState.value = state.copy(
                errorMessage = "Es ist kein OpenRouter-Schlüssel hinterlegt. Bitte in den " +
                    "Einstellungen eintragen.",
            )

            state.modelId.isBlank() -> _uiState.value = state.copy(
                errorMessage = "Es ist keine Korrektur-Modell-ID hinterlegt. Bitte in den " +
                    "Einstellungen eintragen.",
            )

            else -> _uiState.value = state.copy(
                showTransferConfirmation = true,
                errorMessage = null,
                message = null,
            )
        }
    }

    fun dismissTransferConfirmation() {
        _uiState.value = _uiState.value.copy(showTransferConfirmation = false)
    }

    fun confirmTransferAndRun() {
        _uiState.value = _uiState.value.copy(showTransferConfirmation = false)
        if (correctionJob?.isActive == true) return

        val requestLines = _uiState.value.rows
            .filter { it.line.editedText.isNotBlank() }
            .map { CorrectionRequestLine(lineId = it.line.id, text = it.line.editedText) }
        if (requestLines.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Es gibt keinen Text, der korrigiert werden könnte.",
            )
            return
        }

        correctionJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                running = true,
                errorMessage = null,
                message = null,
            )
            correctionEngine.correct(requestLines)
                .onSuccess { result ->
                    sessionRepository.updateCorrections(
                        corrections = result.lines,
                        modelId = result.modelId,
                        costUsd = result.costUsd,
                    )
                    _uiState.value = _uiState.value.copy(
                        running = false,
                        message = "Korrekturvorschläge erhalten. Bitte prüfen — die App " +
                            "bewertet nicht und vergibt keine Note.",
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        running = false,
                        errorMessage = "Die Korrektur ist fehlgeschlagen: " +
                            (error.message ?: "unbekannter Fehler"),
                    )
                }
        }
    }

    fun cancel() {
        correctionJob?.cancel()
        correctionJob = null
        _uiState.value = _uiState.value.copy(
            running = false,
            message = "Die Korrektur wurde abgebrochen.",
        )
    }

    fun discardCorrections() {
        viewModelScope.launch {
            sessionRepository.clearCorrections()
            _uiState.value = _uiState.value.copy(
                message = "Die Korrekturvorschläge wurden verworfen.",
            )
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(message = null, errorMessage = null)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                CorrectionViewModel(
                    sessionRepository = container.sessionRepository,
                    settingsRepository = container.settingsRepository,
                    apiKeyStore = container.apiKeyStore,
                    correctionEngine = container.correctionEngine,
                )
            }
        }
    }
}
