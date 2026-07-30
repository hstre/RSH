package de.hstre.korrekturspiegel.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val hasSession: Boolean = false,
    val sessionLineCount: Int? = null,
    val statusMessage: String? = null,
    val busy: Boolean = false,
)

class HomeViewModel(
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Die Sitzung wird beobachtet, damit "Letzte Sitzung fortsetzen" auch
        // nach einer Rueckkehr aus dem Scan-Bildschirm den echten Zustand zeigt.
        viewModelScope.launch {
            sessionRepository.session.collect { session ->
                _uiState.value = _uiState.value.copy(
                    hasSession = session != null,
                    sessionLineCount = session?.page?.lines?.size,
                )
            }
        }
        // Einmalig von der Platte laden, falls die App gerade gestartet wurde.
        viewModelScope.launch { sessionRepository.restore() }
    }

    fun deleteAllTemporaryData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, statusMessage = null)
            pageImageRepository.release()
            val deleted = sessionRepository.clearAllTemporaryData()
            _uiState.value = _uiState.value.copy(
                statusMessage = if (deleted > 0) {
                    "$deleted temporäre Dateien gelöscht."
                } else {
                    "Es waren keine temporären Daten vorhanden."
                },
                busy = false,
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                HomeViewModel(
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                )
            }
        }
    }
}
