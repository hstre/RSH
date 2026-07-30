package de.hstre.korrekturspiegel.ui.scan

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.data.ocr.DemoPageRenderer
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.domain.model.ImageSource
import de.hstre.korrekturspiegel.domain.model.WorkSession
import de.hstre.korrekturspiegel.domain.ocr.OcrEngine
import de.hstre.korrekturspiegel.domain.ocr.OcrInputImage
import de.hstre.korrekturspiegel.ui.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ScanUiState(
    val session: WorkSession? = null,
    val pageBitmap: Bitmap? = null,
    val loadingImage: Boolean = false,
    val runningOcr: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    /** True, wenn der Dokumentenscanner auf diesem Geraet nicht startbar war. */
    val scannerUnavailable: Boolean = false,
) {
    val hasImage: Boolean get() = session != null && pageBitmap != null
    val busy: Boolean get() = loadingImage || runningOcr
    val hasExistingTranscription: Boolean get() = session?.page?.lines?.isNotEmpty() == true
}

class ScanViewModel(
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
    private val ocrEngine: OcrEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var ocrJob: Job? = null

    init {
        viewModelScope.launch {
            val restored = sessionRepository.restore()
            if (restored != null) {
                _uiState.value = _uiState.value.copy(session = restored)
                loadBitmap(restored)
            }
        }
    }

    /** Ergebnis des Dokumentenscanners oder des Galerie-Imports. */
    fun onImagePicked(uri: Uri, source: ImageSource) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                loadingImage = true,
                errorMessage = null,
                infoMessage = null,
            )
            pageImageRepository.release()
            sessionRepository.startFromUri(uri, source)
                .onSuccess { session ->
                    _uiState.value = _uiState.value.copy(
                        session = session,
                        loadingImage = false,
                        scannerUnavailable = false,
                    )
                    loadBitmap(session)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        loadingImage = false,
                        errorMessage = "Das Bild konnte nicht übernommen werden: " +
                            (error.message ?: "unbekannter Fehler"),
                    )
                }
        }
    }

    /** Der Dokumentenscanner liess sich nicht starten. */
    fun onScannerUnavailable(error: Throwable?) {
        _uiState.value = _uiState.value.copy(
            scannerUnavailable = true,
            errorMessage = "Der Dokumentenscanner ist auf diesem Gerät nicht verfügbar " +
                "(benötigt aktuelle Google Play services)." +
                (error?.message?.let { " Meldung: $it" } ?: "") +
                " Bitte den Galerie-Import verwenden.",
        )
    }

    fun onScanCancelled() {
        _uiState.value = _uiState.value.copy(infoMessage = "Der Scan wurde abgebrochen.")
    }

    /**
     * Erzeugt eine kuenstliche Demo-Seite als Bild. Auf dieses Bild wird
     * anschliessend die echte lokale OCR angewandt — es werden keine
     * Erkennungsergebnisse vorgetaeuscht. Nur im Debug-Build erreichbar.
     */
    fun createDemoPage() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadingImage = true, errorMessage = null)
            pageImageRepository.release()
            val bitmap = DemoPageRenderer.render()
            sessionRepository.startFromBitmap(bitmap, ImageSource.DEMO)
                .onSuccess { session ->
                    _uiState.value = _uiState.value.copy(
                        session = session,
                        loadingImage = false,
                        infoMessage = "Künstliche Demo-Seite erzeugt (gedruckter Text, " +
                            "keine Handschrift).",
                    )
                    loadBitmap(session)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        loadingImage = false,
                        errorMessage = "Die Demo-Seite konnte nicht erzeugt werden: " +
                            (error.message ?: "unbekannter Fehler"),
                    )
                }
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** Startet die lokale Texterkennung. [onFinished] laeuft nur bei Erfolg. */
    fun startOcr(onFinished: () -> Unit) {
        val session = _uiState.value.session ?: return
        if (ocrJob?.isActive == true) return

        ocrJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                runningOcr = true,
                errorMessage = null,
                infoMessage = null,
            )
            val input = OcrInputImage(
                imageFile = sessionRepository.imageFile(session),
                width = session.imageWidth,
                height = session.imageHeight,
            )
            ocrEngine.recognize(input)
                .onSuccess { page ->
                    sessionRepository.updatePage(page, ocrEngine.id)
                    _uiState.value = _uiState.value.copy(
                        session = sessionRepository.session.value,
                        runningOcr = false,
                        infoMessage = if (page.lines.isEmpty()) {
                            "Es wurde keine Textzeile gefunden. Bitte den Scan prüfen " +
                                "(Beleuchtung, Ausrichtung, Zuschnitt)."
                        } else {
                            null
                        },
                    )
                    if (page.lines.isNotEmpty()) onFinished()
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        runningOcr = false,
                        errorMessage = "Die Texterkennung ist fehlgeschlagen: " +
                            (error.message ?: "unbekannter Fehler"),
                    )
                }
        }
    }

    fun cancelOcr() {
        ocrJob?.cancel()
        ocrJob = null
        _uiState.value = _uiState.value.copy(
            runningOcr = false,
            infoMessage = "Die Texterkennung wurde abgebrochen.",
        )
    }

    fun discardSession() {
        viewModelScope.launch {
            pageImageRepository.release()
            sessionRepository.clear()
            _uiState.value = ScanUiState(infoMessage = "Die Sitzung wurde gelöscht.")
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    private suspend fun loadBitmap(session: WorkSession) {
        val bitmap = pageImageRepository.load(sessionRepository.imageFile(session))
        _uiState.value = _uiState.value.copy(
            pageBitmap = bitmap,
            loadingImage = false,
            errorMessage = if (bitmap == null) {
                "Das gespeicherte Seitenbild konnte nicht geladen werden."
            } else {
                _uiState.value.errorMessage
            },
        )
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer
                ScanViewModel(
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                    ocrEngine = container.localOcrEngine,
                )
            }
        }
    }
}
