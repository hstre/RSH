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
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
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
    val corrections: Map<String, String> = emptyMap(),
    val previewBitmap: Bitmap? = null,
    val lineCount: Int = 0,
    val overflowCount: Int = 0,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
    /** True, wenn die Sitzung nach dem Speichern automatisch geloescht wurde. */
    val sessionDeleted: Boolean = false,
    /**
     * Fusszeile des Ausdrucks. Liegt im Zustand, damit Vorschau, gespeicherte
     * Datei und Ausdruck garantiert dieselbe verwenden.
     */
    val footerText: String = KorrekturPdfWriter.PLACEHOLDER_FOOTER,
)

/**
 * Erzeugt die Druckvorschau und speichert das PDF.
 *
 * Vorschau, Ausdruck und gespeicherte Datei entstehen aus demselben Layout —
 * es gibt keine zweite, abweichende Zeichenlogik.
 */
class PrintPreviewViewModel(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val pageImageRepository: PageImageRepository,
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
            renderPreview(page, session.correctionsByLineId())
        }
    }

    private suspend fun renderPreview(page: OcrPage, corrections: Map<String, String>) {
        val result = withContext(Dispatchers.Default) {
            runCatching {
                val layout = pdfWriter.layout(
                    page = page,
                    corrections = corrections,
                    footerText = footerFor(corrections),
                )
                layout to pdfWriter.renderPreview(layout)
            }
        }
        result
            .onSuccess { (layout, bitmap) ->
                _uiState.value = PrintPreviewUiState(
                    page = page,
                    corrections = corrections,
                    previewBitmap = bitmap,
                    lineCount = layout.bands.size,
                    overflowCount = layout.overflowCount,
                    loading = false,
                    footerText = footerFor(corrections),
                )
            }
            .onFailure { error ->
                _uiState.value = PrintPreviewUiState(
                    page = page,
                    corrections = corrections,
                    loading = false,
                    footerText = footerFor(corrections),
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
                        corrections = _uiState.value.corrections,
                        footerText = _uiState.value.footerText,
                    )
                    context.contentResolver.openOutputStream(target)?.use { stream ->
                        pdfWriter.writePdf(layout, stream)
                    } ?: error("Die Zieldatei konnte nicht geöffnet werden.")
                }
            }
            _uiState.value = result.fold(
                onSuccess = {
                    // Optionales automatisches Aufraeumen (Abschnitt 13).
                    val autoDelete = settingsRepository.currentSettings().deleteAfterPrint
                    if (autoDelete) {
                        pageImageRepository.release()
                        sessionRepository.clearAllTemporaryData()
                    }
                    _uiState.value.copy(
                        saving = false,
                        message = if (autoDelete) {
                            "PDF gespeichert. Die temporären Sitzungsdaten wurden " +
                                "anschließend gelöscht."
                        } else {
                            "PDF gespeichert."
                        },
                        sessionDeleted = autoDelete,
                    )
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

    /**
     * Ohne Korrekturen muss auf dem Papier stehen, dass die untere Zeile nur
     * eine Kopie ist — sonst wirkt der Ausdruck wie eine geprüfte Korrektur.
     */
    private fun footerFor(corrections: Map<String, String>): String =
        if (corrections.isEmpty()) {
            KorrekturPdfWriter.PLACEHOLDER_FOOTER
        } else {
            KorrekturPdfWriter.CORRECTION_FOOTER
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
                    settingsRepository = container.settingsRepository,
                    pageImageRepository = container.pageImageRepository,
                    pdfWriter = container.pdfWriter,
                )
            }
        }
    }
}
