package com.photobooth.photobooth.ui.result

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.photobooth.photobooth.R
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.usecase.SaveToGalleryUseCase
import com.photobooth.photobooth.print.PhotoboothPrintHelper
import com.photobooth.photobooth.util.QrCodeGenerator
import com.photobooth.photobooth.util.QrDownloadServer
import com.photobooth.photobooth.util.SessionStorageHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface QrDialogState {
    data object Loading : QrDialogState
    data class Ready(
        val qrBitmap: Bitmap,
        val url: String,
        val isGoogleDriveLink: Boolean
    ) : QrDialogState
    data object NoNetwork : QrDialogState
}

data class ResultUiState(
    val resultFilePath: String,
    val customThankYouText: String = "",
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val idleRemainingSeconds: Int = 30,
    @StringRes val statusMessageRes: Int? = null,
    val isStatusError: Boolean = false,
    val showPrintErrorDialog: Boolean = false,
    val qrDialogState: QrDialogState? = null
)

sealed interface ResultEvent {
    data object IdleTimeout : ResultEvent
}

class ResultViewModel(
    private val sessionId: Long,
    private val resultFilePath: String,
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val saveToGalleryUseCase: SaveToGalleryUseCase,
    private val printHelper: PhotoboothPrintHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(ResultUiState(resultFilePath = resultFilePath))
    val uiState: StateFlow<ResultUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ResultEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ResultEvent> = _events.asSharedFlow()

    private var currentSettings = PhotoboothSettings()
    private var idleTimerJob: Job? = null
    private val qrDownloadServer = QrDownloadServer()

    @Volatile
    private var latestDriveWebLink: String? = null

    private var hasAutoPrinted = false

    init {
        viewModelScope.launch {
            val loaded = settingsRepository.settings.first()
            currentSettings = loaded
            _uiState.update {
                it.copy(
                    customThankYouText = loaded.thankYouText,
                    idleRemainingSeconds = loaded.idleTimeoutSeconds
                )
            }
            restartIdleTimer()
            if (loaded.autoPrintEnabled && !hasAutoPrinted) {
                hasAutoPrinted = true
                printPhoto()
            }
        }

        if (sessionId > 0L) {
            viewModelScope.launch {
                sessionRepository.observeSession(sessionId).collect { session ->
                    if (session != null && session.autoSavedToGallery && !_uiState.value.isSaved) {
                        val savedMsgRes = if (session.companionGifPath != null) {
                            R.string.result_auto_saved_bundle_message
                        } else {
                            R.string.result_auto_saved_raw_template_message
                        }
                        _uiState.update {
                            it.copy(
                                isSaved = true,
                                statusMessageRes = savedMsgRes,
                                isStatusError = false
                            )
                        }
                    }

                    val link = currentSettings.resolvePreferredDriveUrl(session?.driveWebLink)
                    latestDriveWebLink = session?.driveWebLink?.takeIf { it.isNotBlank() }

                    // If the guest already opened QR Download on local/offline mode and Drive
                    // finishes uploading in the background, upgrade the QR seamlessly.
                    val openState = _uiState.value.qrDialogState
                    if (link != null &&
                        (openState is QrDialogState.NoNetwork ||
                            (openState is QrDialogState.Ready && !openState.isGoogleDriveLink))
                    ) {
                        qrDownloadServer.stop()
                        val bitmap = QrCodeGenerator.generateQrBitmap(link, sizePx = 512)
                        _uiState.update {
                            it.copy(
                                qrDialogState = QrDialogState.Ready(
                                    qrBitmap = bitmap,
                                    url = link,
                                    isGoogleDriveLink = true
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun onUserInteraction() {
        restartIdleTimer()
    }

    private fun pauseIdleTimer() {
        idleTimerJob?.cancel()
    }

    private fun restartIdleTimer() {
        idleTimerJob?.cancel()
        val timeout = currentSettings.idleTimeoutSeconds
        idleTimerJob = viewModelScope.launch {
            for (remaining in timeout downTo 1) {
                _uiState.update { it.copy(idleRemainingSeconds = remaining) }
                delay(1000)
            }
            _uiState.update { it.copy(idleRemainingSeconds = 0) }
            _events.emit(ResultEvent.IdleTimeout)
        }
    }

    fun saveToGallery() {
        onUserInteraction()
        val current = _uiState.value
        if (current.isSaving || current.isSaved) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    statusMessageRes = null,
                    isStatusError = false
                )
            }
            val session = if (sessionId > 0L) sessionRepository.getSession(sessionId) else null
            val bundleFiles = if (session != null) {
                buildList {
                    add(File(resultFilePath))
                    session.companionGifPath?.let { add(File(it)) }
                    session.companionMp4Path?.let { add(File(it)) }
                    session.rawPaths.forEach { add(File(it)) }
                }.filter { it.exists() }.distinctBy { it.absolutePath }
            } else {
                listOf(File(resultFilePath))
            }
            val sessionSubfolder = SessionStorageHelper.resolveSessionSubfolder(
                resultFile = File(resultFilePath),
                fallbackTimestampMs = session?.createdAt ?: System.currentTimeMillis()
            )
            val result = if (bundleFiles.size > 1) {
                saveToGalleryUseCase.saveBundle(
                    sourceFiles = bundleFiles,
                    saveFolder = currentSettings.saveFolder,
                    subFolder = sessionSubfolder
                ).map { Unit }
            } else {
                saveToGalleryUseCase.save(
                    sourceFile = File(resultFilePath),
                    saveFolder = currentSettings.saveFolder,
                    preserveFileName = true,
                    subFolder = sessionSubfolder
                ).map { Unit }
            }
            result.fold(
                onSuccess = {
                    val msgRes = when {
                        session?.companionGifPath != null -> R.string.result_auto_saved_bundle_message
                        bundleFiles.size > 1 -> R.string.result_auto_saved_raw_template_message
                        else -> R.string.result_saved_message
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isSaved = true,
                            statusMessageRes = msgRes,
                            isStatusError = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            statusMessageRes = R.string.result_save_error_message,
                            isStatusError = true
                        )
                    }
                }
            )
        }
    }

    fun printPhoto() {
        onUserInteraction()
        viewModelScope.launch {
            _uiState.update { it.copy(showPrintErrorDialog = false) }
            val result = printHelper.printPhoto(
                file = File(resultFilePath),
                printerNameHint = currentSettings.printerName
            )
            result.fold(
                onSuccess = {
                    if (sessionId > 0L) {
                        sessionRepository.markPrinted(sessionId)
                    }
                    _uiState.update {
                        it.copy(
                            statusMessageRes = R.string.result_print_started,
                            isStatusError = false
                        )
                    }
                },
                onFailure = {
                    pauseIdleTimer()
                    _uiState.update { it.copy(showPrintErrorDialog = true) }
                }
            )
        }
    }

    fun dismissPrintErrorDialog() {
        _uiState.update { it.copy(showPrintErrorDialog = false) }
        restartIdleTimer()
    }

    fun openQrDownload(pageTitle: String, downloadButtonLabel: String) {
        pauseIdleTimer()
        _uiState.update { it.copy(qrDialogState = QrDialogState.Loading) }
        viewModelScope.launch {
            val freshSettings = settingsRepository.settings.first()
            currentSettings = freshSettings
            val sessionDriveLink = latestDriveWebLink
                ?: if (sessionId > 0L) {
                    sessionRepository.getSession(sessionId)?.driveWebLink
                } else {
                    null
                }
            val driveLink = freshSettings.resolvePreferredDriveUrl(sessionDriveLink)

            if (driveLink != null) {
                val bitmap = QrCodeGenerator.generateQrBitmap(driveLink, sizePx = 512)
                _uiState.update {
                    it.copy(
                        qrDialogState = QrDialogState.Ready(
                            qrBitmap = bitmap,
                            url = driveLink,
                            isGoogleDriveLink = true
                        )
                    )
                }
                return@launch
            }

            // Fallback to local Wi-Fi HTTP server when offline or Drive upload is still pending.
            val localUrl = qrDownloadServer.start(
                file = File(resultFilePath),
                scope = viewModelScope,
                pageTitle = pageTitle,
                downloadButtonLabel = downloadButtonLabel
            )
            if (localUrl == null) {
                _uiState.update { it.copy(qrDialogState = QrDialogState.NoNetwork) }
            } else {
                val bitmap = QrCodeGenerator.generateQrBitmap(localUrl, sizePx = 512)
                _uiState.update {
                    it.copy(
                        qrDialogState = QrDialogState.Ready(
                            qrBitmap = bitmap,
                            url = localUrl,
                            isGoogleDriveLink = false
                        )
                    )
                }
            }
        }
    }

    fun closeQrDownload() {
        qrDownloadServer.stop()
        _uiState.update { it.copy(qrDialogState = null) }
        restartIdleTimer()
    }

    fun markShared() {
        onUserInteraction()
        if (sessionId > 0L) {
            viewModelScope.launch {
                sessionRepository.markShared(sessionId)
            }
        }
    }

    fun showShareError() {
        onUserInteraction()
        _uiState.update {
            it.copy(
                statusMessageRes = R.string.result_share_error_message,
                isStatusError = true
            )
        }
    }

    override fun onCleared() {
        idleTimerJob?.cancel()
        qrDownloadServer.stop()
        super.onCleared()
    }

    class Factory(
        private val sessionId: Long,
        private val resultFilePath: String,
        private val settingsRepository: SettingsRepository,
        private val sessionRepository: SessionRepository,
        private val saveToGalleryUseCase: SaveToGalleryUseCase,
        private val printHelper: PhotoboothPrintHelper
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ResultViewModel(
                sessionId = sessionId,
                resultFilePath = resultFilePath,
                settingsRepository = settingsRepository,
                sessionRepository = sessionRepository,
                saveToGalleryUseCase = saveToGalleryUseCase,
                printHelper = printHelper
            ) as T
        }
    }
}
