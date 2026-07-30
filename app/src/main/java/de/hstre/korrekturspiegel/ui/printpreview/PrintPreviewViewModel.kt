package de.hstre.korrekturspiegel.ui.printpreview

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.pdf.KorrekturPdfWriter
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PrintPreviewUiState(
    val page: OcrPage? = null,
    val previewBitmap: Bitmap? = null,
    val lineCount: Int = 0,
    val overflowCount: Int = 0,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

/**
 * Erzeugt die Druckvorschau und speichert das PDF.
 *
 * Vorschau, Ausdruck und gespeicherte Datei entstehen aus demselben Layout —
 * es gibt keine zweite, abweichende Zeichenlogik.
 */
class PrintPreviewViewModel(
    private val sessionRepository: SessionRepository,
    private val pdfWriter: KorrekturPdfWriter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrintPreviewUiState())
    val uiState: StateFlow<PrintPreviewUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val session = sessionRepository.session.value ?: sessionRepository.restore()
            val page = session?.page
            if (page == null || page.lines.isEmpty()) {
                _uiState.value = PrintPreviewUiState(
                    loading = false,
                    message = "Es liegt keine Transkription vor. Bitte zuerst eine Seite " +
                        "erfassen und erkennen lassen.",
                )
                return@launch
            }
            renderPreview(page)
        }
    }

    private suspend fun renderPreview(page: OcrPage) {
        val result = withContext(Dispatchers.Default) {
            runCatching {
                val layout = pdfWriter.layout(
                    page = page,
                    footerText = KorrekturPdfWriter.PLACEHOLDER_FOOTER,
                )
                layout to pdfWriter.renderPreview(layout)
            }
        }
        result
            .onSuccess { (layout, bitmap) ->
                _uiState.value = PrintPreviewUiState(
                    page = page,
                    previewBitmap = bitmap,
                    lineCount = layout.bands.size,
                    overflowCount = layout.overflowCount,
                    loading = false,
                )
            }
            .onFailure { error ->
                _uiState.value = PrintPreviewUiState(
                    page = page,
                    loading = false,
                    errorMessage = "Die Vorschau konnte nicht erzeugt werden: " +
                        (error.message ?: "unbekannter Fehler"),
                )
            }
    }

    /** Schreibt das PDF in das vom Nutzer gewaehlte Ziel (ACTION_CREATE_DOCUMENT). */
    fun savePdf(context: Context, target: Uri) {
        val page = _uiState.value.page ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(saving = true, errorMessage = null, message = null)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val layout = pdfWriter.layout(
                        page = page,
                        footerText = KorrekturPdfWriter.PLACEHOLDER_FOOTER,
                    )
                    context.contentResolver.openOutputStream(target)?.use { stream ->
                        pdfWriter.writePdf(layout, stream)
                    } ?: error("Die Zieldatei konnte nicht geöffnet werden.")
                }
            }
            _uiState.value = result.fold(
                onSuccess = {
                    _uiState.value.copy(saving = false, message = "PDF gespeichert.")
                },
                onFailure = { error ->
                    _uiState.value.copy(
                        saving = false,
                        errorMessage = "Das PDF konnte nicht gespeichert werden: " +
                            (error.message ?: "unbekannter Fehler"),
                    )
                },
            )
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(message = null, errorMessage = null)
    }

    companion object {
        /** Vorgeschlagener Dateiname beim Speichern. */
        const val SUGGESTED_FILE_NAME = "Korrekturspiegel.pdf"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                PrintPreviewViewModel(
                    sessionRepository = container.sessionRepository,
                    pdfWriter = container.pdfWriter,
                )
            }
        }
    }
}
