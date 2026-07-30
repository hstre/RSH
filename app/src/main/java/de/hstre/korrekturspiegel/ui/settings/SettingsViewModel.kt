package de.hstre.korrekturspiegel.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val confidenceThreshold: Float = UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
    val loaded: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    confidenceThreshold = settings.ocrConfidenceThreshold,
                    loaded = true,
                )
            }
        }
    }

    fun onThresholdChanged(value: Float) {
        // Sofortige Anzeige, Persistenz danach.
        _uiState.value = _uiState.value.copy(
            confidenceThreshold = UncertaintyDetector.sanitizeThreshold(value),
        )
    }

    fun onThresholdCommitted(value: Float) {
        viewModelScope.launch { settingsRepository.setOcrConfidenceThreshold(value) }
    }

    fun resetThreshold() {
        onThresholdChanged(UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD)
        onThresholdCommitted(UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD)
    }

    fun deleteAllTemporaryData() {
        viewModelScope.launch {
            pageImageRepository.release()
            val deleted = sessionRepository.clearAllTemporaryData()
            _uiState.value = _uiState.value.copy(
                message = if (deleted > 0) {
                    "$deleted temporäre Dateien gelöscht."
                } else {
                    "Es waren keine temporären Daten vorhanden."
                },
            )
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                )
            }
        }
    }
}
