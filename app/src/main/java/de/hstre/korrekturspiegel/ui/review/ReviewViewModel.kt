package de.hstre.korrekturspiegel.ui.review

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.ocr.LineEditor
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class ReviewUiState(
    val page: OcrPage? = null,
    val pageBitmap: Bitmap? = null,
    val transcriptionConfirmed: Boolean = false,
    val loading: Boolean = true,
    val message: String? = null,
) {
    val lineCount: Int get() = page?.lines?.size ?: 0
    val uncertainLineCount: Int
        get() = page?.lines?.count { it.uncertainties.isNotEmpty() } ?: 0
    val editedLineCount: Int
        get() = page?.lines?.count { it.manuallyConfirmed } ?: 0
}

/**
 * Zustand und Bearbeitung der OCR-Pruefansicht.
 *
 * Jede Aenderung wird sofort in die temporaere Sitzung geschrieben, damit ein
 * unerwartetes Beenden der App keine Arbeit vernichtet.
 */
class ReviewViewModel(
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val session = sessionRepository.session.value ?: sessionRepository.restore()
            if (session == null) {
                _uiState.value = ReviewUiState(
                    loading = false,
                    message = "Es liegt keine Sitzung vor. Bitte zuerst eine Seite erfassen.",
                )
                return@launch
            }
            val bitmap = pageImageRepository.load(sessionRepository.imageFile(session))
            _uiState.value = ReviewUiState(
                page = session.page,
                pageBitmap = bitmap,
                transcriptionConfirmed = session.transcriptionConfirmed,
                loading = false,
                message = if (session.page == null) {
                    "Für diese Seite liegt noch keine Transkription vor."
                } else {
                    null
                },
            )
        }
    }

    fun updateLineText(lineId: String, newText: String) =
        applyEdit(confirmedReset = true) { LineEditor.updateText(it, lineId, newText) }

    fun deleteLine(lineId: String) =
        applyEdit(
            confirmedReset = true,
            message = "Zeile gelöscht.",
        ) { LineEditor.delete(it, lineId) }

    fun mergeWithPrevious(lineId: String) =
        applyEdit(confirmedReset = true, message = "Mit Zeile darüber verbunden.") {
            LineEditor.mergeWithPrevious(it, lineId)
        }

    fun mergeWithNext(lineId: String) =
        applyEdit(confirmedReset = true, message = "Mit Zeile darunter verbunden.") {
            LineEditor.mergeWithNext(it, lineId)
        }

    fun splitLine(lineId: String, at: Int) =
        applyEdit(confirmedReset = true, message = "Zeile geteilt.") {
            LineEditor.split(it, lineId, at, UUID.randomUUID().toString())
        }

    fun insertEmptyLineAfter(lineId: String) =
        applyEdit(confirmedReset = true, message = "Leere Zeile eingefügt.") {
            LineEditor.insertEmptyLineAfter(it, lineId, UUID.randomUUID().toString())
        }

    /**
     * Bestaetigt die Transkription. Ab Meilenstein 3 ist das die Voraussetzung
     * fuer die Korrekturanfrage; in Meilenstein 1 wird der Zustand nur
     * gespeichert und angezeigt.
     */
    fun confirmTranscription() {
        viewModelScope.launch {
            sessionRepository.setTranscriptionConfirmed(true)
            _uiState.value = _uiState.value.copy(
                transcriptionConfirmed = true,
                message = "Transkription bestätigt. Der Korrekturschritt folgt in " +
                    "Meilenstein 3.",
            )
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    private fun applyEdit(
        confirmedReset: Boolean = false,
        message: String? = null,
        transform: (OcrPage) -> OcrPage,
    ) {
        val current = _uiState.value.page ?: return
        val updated = transform(current)
        if (updated === current) return

        _uiState.value = _uiState.value.copy(
            page = updated,
            transcriptionConfirmed = if (confirmedReset) false else _uiState.value.transcriptionConfirmed,
            message = message,
        )
        viewModelScope.launch {
            sessionRepository.updatePage(updated)
            // Nach einer Strukturaenderung muss die Bestaetigung neu erfolgen.
            if (confirmedReset) sessionRepository.setTranscriptionConfirmed(false)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                ReviewViewModel(
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                )
            }
        }
    }
}
