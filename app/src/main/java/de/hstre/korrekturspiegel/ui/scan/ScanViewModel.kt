package de.hstre.korrekturspiegel.ui.scan

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.hstre.korrekturspiegel.AppContainer
import de.hstre.korrekturspiegel.data.ocr.DemoPageRenderer
import de.hstre.korrekturspiegel.data.security.ApiKeyStore
import de.hstre.korrekturspiegel.data.session.PageImageRepository
import de.hstre.korrekturspiegel.data.session.SessionRepository
import de.hstre.korrekturspiegel.data.settings.SettingsRepository
import de.hstre.korrekturspiegel.domain.model.ImageSource
import de.hstre.korrekturspiegel.domain.model.OcrMode
import de.hstre.korrekturspiegel.domain.model.WorkSession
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
    /** Eingestellter Erkennungsmodus. */
    val ocrMode: OcrMode = OcrMode.LOCAL,
    /** True, wenn fuer den Cloud-Modus ein Schluessel hinterlegt ist. */
    val hasCloudKey: Boolean = false,
    /** Steuert die Rueckfrage vor einer Uebertragung an Google. */
    val showTransferConfirmation: Boolean = false,
) {
    val hasImage: Boolean get() = session != null && pageBitmap != null
    val busy: Boolean get() = loadingImage || runningOcr
    val hasExistingTranscription: Boolean get() = session?.page?.lines?.isNotEmpty() == true

    /** Der gewaehlte Modus ist einsatzbereit. */
    val ocrReady: Boolean get() = !ocrMode.transfersImage || hasCloudKey
}

class ScanViewModel(
    private val container: AppContainer,
    private val sessionRepository: SessionRepository,
    private val pageImageRepository: PageImageRepository,
    private val settingsRepository: SettingsRepository,
    private val apiKeyStore: ApiKeyStore,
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
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(ocrMode = settings.ocrMode)
            }
        }
        viewModelScope.launch {
            apiKeyStore.hasKey(ApiKeyStore.CLOUD_VISION).collect { present ->
                _uiState.value = _uiState.value.copy(hasCloudKey = present)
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

    /**
     * Startet die Erkennung im eingestellten Modus.
     *
     * Ueberträgt der Modus das Bild (Cloud Vision), wird zuerst ausdruecklich
     * rueckgefragt — Abschnitt 13 verlangt, dass eine Uebertragung in der
     * Oberflaeche eindeutig erkennbar ist. [onFinished] laeuft nur bei Erfolg.
     */
    fun startOcr(onFinished: () -> Unit) {
        val state = _uiState.value
        if (state.session == null || ocrJob?.isActive == true) return

        if (state.ocrMode.transfersImage) {
            if (!state.hasCloudKey) {
                _uiState.value = state.copy(
                    errorMessage = "Für die Cloud-Vision-Erkennung ist kein Schlüssel " +
                        "hinterlegt. Bitte in den Einstellungen eintragen oder auf die " +
                        "lokale Erkennung wechseln.",
                )
                return
            }
            _uiState.value = state.copy(showTransferConfirmation = true, errorMessage = null)
            return
        }
        runOcr(onFinished)
    }

    /** Der Nutzer hat der Uebertragung an Google zugestimmt. */
    fun confirmTransferAndRun(onFinished: () -> Unit) {
        _uiState.value = _uiState.value.copy(showTransferConfirmation = false)
        runOcr(onFinished)
    }

    fun dismissTransferConfirmation() {
        _uiState.value = _uiState.value.copy(showTransferConfirmation = false)
    }

    private fun runOcr(onFinished: () -> Unit) {
        val state = _uiState.value
        val session = state.session ?: return
        val engine = container.engineFor(state.ocrMode)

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
            engine.recognize(input)
                .onSuccess { page ->
                    sessionRepository.updatePage(page, engine.id)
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
            // Nur die sitzungsbezogenen Felder zuruecksetzen: Modus und
            // Schluesselstatus stammen aus Sammlern, die nicht erneut senden,
            // nur weil hier ein neuer Zustand gesetzt wird.
            _uiState.value = _uiState.value.copy(
                session = null,
                pageBitmap = null,
                loadingImage = false,
                runningOcr = false,
                errorMessage = null,
                infoMessage = "Die Sitzung wurde gelöscht.",
                showTransferConfirmation = false,
            )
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
                    container = container,
                    sessionRepository = container.sessionRepository,
                    pageImageRepository = container.pageImageRepository,
                    settingsRepository = container.settingsRepository,
                    apiKeyStore = container.apiKeyStore,
                )
            }
        }
    }
}
