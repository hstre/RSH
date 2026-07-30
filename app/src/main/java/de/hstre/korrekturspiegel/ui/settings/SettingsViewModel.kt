package de.hstre.korrekturspiegel.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.ocr.CloudVisionConnectionTester
import de.hstre.korrekturspiegel.data.security.ApiKeyStore
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
import de.hstre.korrekturspiegel.domain.model.OcrMode
import de.hstre.korrekturspiegel.domain.ocr.UncertaintyDetector
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val confidenceThreshold: Float = UncertaintyDetector.DEFAULT_CONFIDENCE_THRESHOLD,
    val ocrMode: OcrMode = OcrMode.LOCAL,
    val hasCloudKey: Boolean = false,
    val hasOpenRouterKey: Boolean = false,
    val correctionModelId: String = "",
    val deleteAfterPrint: Boolean = false,
    val testingConnection: Boolean = false,
    val loaded: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
    private val apiKeyStore: ApiKeyStore,
    private val connectionTester: CloudVisionConnectionTester,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    confidenceThreshold = settings.ocrConfidenceThreshold,
                    ocrMode = settings.ocrMode,
                    correctionModelId = settings.correctionModelId,
                    deleteAfterPrint = settings.deleteAfterPrint,
                    loaded = true,
                )
            }
        }
        viewModelScope.launch {
            apiKeyStore.hasKey(ApiKeyStore.CLOUD_VISION).collect { present ->
                _uiState.value = _uiState.value.copy(hasCloudKey = present)
            }
        }
        viewModelScope.launch {
            apiKeyStore.hasKey(ApiKeyStore.OPEN_ROUTER).collect { present ->
                _uiState.value = _uiState.value.copy(hasOpenRouterKey = present)
            }
        }
    }

    fun onThresholdChanged(value: Float) {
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

    fun onOcrModeSelected(mode: OcrMode) {
        viewModelScope.launch {
            settingsRepository.setOcrMode(mode)
            if (mode.transfersImage && !_uiState.value.hasCloudKey) {
                _uiState.value = _uiState.value.copy(
                    message = "Für diesen Modus fehlt noch der API-Schlüssel.",
                )
            }
        }
    }

    fun onCorrectionModelChanged(value: String) {
        viewModelScope.launch { settingsRepository.setCorrectionModelId(value) }
    }

    fun onDeleteAfterPrintChanged(value: Boolean) {
        viewModelScope.launch { settingsRepository.setDeleteAfterPrint(value) }
    }

    /** Speichert den OpenRouter-Schluessel verschluesselt. */
    fun saveOpenRouterKey(value: String) {
        viewModelScope.launch {
            apiKeyStore.writeKey(ApiKeyStore.OPEN_ROUTER, value)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        message = "OpenRouter-Schlüssel verschlüsselt gespeichert.",
                        errorMessage = null,
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Der Schlüssel konnte nicht " +
                            "gespeichert werden.",
                    )
                }
        }
    }

    fun deleteOpenRouterKey() {
        viewModelScope.launch {
            apiKeyStore.deleteKey(ApiKeyStore.OPEN_ROUTER)
            _uiState.value = _uiState.value.copy(
                message = "OpenRouter-Schlüssel gelöscht.",
                errorMessage = null,
            )
        }
    }

    /** Speichert den Schluessel verschluesselt. Der Klartext wird nicht gehalten. */
    fun saveCloudKey(value: String) {
        viewModelScope.launch {
            apiKeyStore.writeKey(ApiKeyStore.CLOUD_VISION, value)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        message = "Schlüssel verschlüsselt gespeichert.",
                        errorMessage = null,
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Der Schlüssel konnte nicht " +
                            "gespeichert werden.",
                    )
                }
        }
    }

    fun deleteCloudKey() {
        viewModelScope.launch {
            apiKeyStore.deleteKey(ApiKeyStore.CLOUD_VISION)
            _uiState.value = _uiState.value.copy(
                message = "Schlüssel gelöscht.",
                errorMessage = null,
            )
        }
    }

    /**
     * Prüft die Verbindung mit einem winzigen Testbild.
     *
     * Das kostet eine Einheit des monatlichen Freikontingents und überträgt
     * ausdrücklich **kein** Schülermaterial.
     */
    fun testConnection() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                testingConnection = true,
                message = null,
                errorMessage = null,
            )
            val key = apiKeyStore.readKey(ApiKeyStore.CLOUD_VISION)
            if (key.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    testingConnection = false,
                    errorMessage = "Es ist kein Schlüssel hinterlegt.",
                )
                return@launch
            }
            connectionTester.test(key)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        testingConnection = false,
                        message = "Verbindung erfolgreich. Der Schlüssel ist gültig.",
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        testingConnection = false,
                        errorMessage = error.message ?: "Die Verbindung ist fehlgeschlagen.",
                    )
                }
        }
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
        _uiState.value = _uiState.value.copy(message = null, errorMessage = null)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                    apiKeyStore = container.apiKeyStore,
                    connectionTester = container.cloudVisionConnectionTester,
                )
            }
        }
    }
}
