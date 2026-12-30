package com.photobooth.photobooth.ui.capture

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.photobooth.photobooth.R
import com.photobooth.photobooth.camera.CameraBindState
import com.photobooth.photobooth.camera.CameraController
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.util.BoothSoundPlayer
import com.photobooth.photobooth.util.SessionStorageHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

enum class CapturePhase {
    PREPARING_CAMERA,
    COUNTDOWN,
    FLASHING,
    CAPTURING,
    BETWEEN_SHOTS,
    ERROR
}

data class CaptureUiState(
    val phase: CapturePhase = CapturePhase.PREPARING_CAMERA,
    val isSettingsLoaded: Boolean = false,
    val countdownValue: Int? = null,
    val currentPhotoIndex: Int = 1,
    val totalPhotos: Int = 1,
    val displayPhotoNumber: Int = 1,
    val displayTotalPhotos: Int = 1,
    val isFlashing: Boolean = false,
    val settings: PhotoboothSettings = PhotoboothSettings(),
    @StringRes val errorTitleRes: Int? = null,
    @StringRes val errorMessageRes: Int? = null,
    val errorDetail: String? = null
)

sealed interface CaptureEvent {
    data class PhotosCaptured(val photoPaths: List<String>) : CaptureEvent
}

class CaptureViewModel(
    private val totalShotsToCapture: Int,
    private val displayStartNumber: Int,
    private val displayTotalCount: Int,
    private val interShotDelayMs: Long,
    private val countdownEveryShot: Boolean,
    private val cameraController: CameraController,
    private val settingsRepository: SettingsRepository,
    private val storageHelper: SessionStorageHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CaptureUiState(
            totalPhotos = totalShotsToCapture,
            displayPhotoNumber = displayStartNumber,
            displayTotalPhotos = displayTotalCount
        )
    )
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<CaptureEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<CaptureEvent> = _events.asSharedFlow()

    private var sequenceJob: Job? = null
    private var hasStartedForCurrentBind = false
    private val capturedFiles = mutableListOf<File>()
    private val soundPlayer = BoothSoundPlayer()

    init {
        viewModelScope.launch {
            val loadedSettings = settingsRepository.settings.first()
            _uiState.update {
                it.copy(
                    settings = loadedSettings,
                    isSettingsLoaded = true
                )
            }
        }

        viewModelScope.launch {
            cameraController.bindState.collect { bindState ->
                when (bindState) {
                    CameraBindState.Idle,
                    CameraBindState.Binding -> {
                        resetToPreparingState()
                    }

                    CameraBindState.Ready -> {
                        if (!hasStartedForCurrentBind) {
                            hasStartedForCurrentBind = true
                            startCaptureSequence()
                        }
                    }

                    is CameraBindState.Error -> {
                        sequenceJob?.cancel()
                        hasStartedForCurrentBind = false
                        _uiState.update {
                            it.copy(
                                phase = CapturePhase.ERROR,
                                countdownValue = null,
                                isFlashing = false,
                                errorTitleRes = R.string.capture_camera_error_title,
                                errorMessageRes = if (bindState.isExternalCameraError) {
                                    R.string.capture_external_camera_error_message
                                } else {
                                    R.string.capture_camera_error_message
                                },
                                errorDetail = bindState.cause.localizedMessage ?: bindState.cause.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun prepareForReconnect() {
        resetToPreparingState()
    }

    fun retrySequence() {
        hasStartedForCurrentBind = false
        if (cameraController.bindState.value == CameraBindState.Ready) {
            hasStartedForCurrentBind = true
            startCaptureSequence()
        }
    }

    private fun resetToPreparingState() {
        sequenceJob?.cancel()
        sequenceJob = null
        hasStartedForCurrentBind = false
        _uiState.update {
            it.copy(
                phase = CapturePhase.PREPARING_CAMERA,
                countdownValue = null,
                isFlashing = false,
                errorTitleRes = null,
                errorMessageRes = null,
                errorDetail = null
            )
        }
    }

    private fun startCaptureSequence() {
        sequenceJob?.cancel()
        capturedFiles.forEach { it.delete() }
        capturedFiles.clear()

        sequenceJob = viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            _uiState.update { it.copy(settings = currentSettings) }

            // Brief pause so live preview is visible before the first countdown begins.
            delay(350)

            for (shotIndex in 1..totalShotsToCapture) {
                val displayNum = if (totalShotsToCapture == 1) {
                    displayStartNumber
                } else {
                    shotIndex
                }

                _uiState.update {
                    it.copy(
                        currentPhotoIndex = shotIndex,
                        displayPhotoNumber = displayNum,
                        errorTitleRes = null,
                        errorMessageRes = null
                    )
                }

                // GIF bursts run the full countdown only before the first frame, then capture rapidly.
                if (shotIndex == 1 || countdownEveryShot) {
                    for (sec in currentSettings.countdownSeconds downTo 1) {
                        _uiState.update {
                            it.copy(
                                phase = CapturePhase.COUNTDOWN,
                                countdownValue = sec
                            )
                        }
                        if (currentSettings.soundEffectsEnabled) {
                            soundPlayer.playCountdownTick(isFinalSecond = sec == 1)
                        }
                        // Pre-focus external DSLR/mirrorless cameras during the last second of countdown.
                        if (sec == 1) {
                            launch { cameraController.prepareShot() }
                        }
                        delay(1000)
                    }
                }

                val tempCaptureFile = storageHelper.createTempCaptureFile()
                val captureStartedAtMs = System.currentTimeMillis()
                // Fire camera capture immediately alongside flash + shutter sound so DSLR shutter matches countdown 0.
                val captureResult = coroutineScope {
                    val captureDeferred = async { cameraController.takePhoto(tempCaptureFile) }
                    _uiState.update {
                        it.copy(
                            phase = CapturePhase.FLASHING,
                            countdownValue = null,
                            isFlashing = true
                        )
                    }
                    if (currentSettings.soundEffectsEnabled) {
                        soundPlayer.playShutter()
                    }
                    delay(FLASH_DURATION_MS)
                    _uiState.update {
                        it.copy(
                            phase = CapturePhase.CAPTURING,
                            isFlashing = false
                        )
                    }
                    captureDeferred.await()
                }
                val captureElapsedMs = System.currentTimeMillis() - captureStartedAtMs
                val capturedFile = captureResult.getOrElse { err ->
                    tempCaptureFile.delete()
                    capturedFiles.forEach { file -> file.delete() }
                    capturedFiles.clear()
                    _uiState.update {
                        it.copy(
                            phase = CapturePhase.ERROR,
                            errorTitleRes = R.string.capture_camera_error_title,
                            errorMessageRes = R.string.capture_capture_error_message,
                            errorDetail = err.localizedMessage ?: err.message
                        )
                    }
                    return@launch
                }
                capturedFiles.add(capturedFile)

                if (shotIndex < totalShotsToCapture) {
                    _uiState.update { it.copy(phase = CapturePhase.BETWEEN_SHOTS) }
                    // Subtract DSLR download time from the inter-shot pause so multi-shot flow stays snappy.
                    val remainingGapMs = (interShotDelayMs - captureElapsedMs).coerceAtLeast(300L)
                    delay(remainingGapMs)
                }
            }

            _events.emit(
                CaptureEvent.PhotosCaptured(capturedFiles.map { it.absolutePath })
            )
        }
    }

    override fun onCleared() {
        sequenceJob?.cancel()
        soundPlayer.release()
        super.onCleared()
    }

    class Factory(
        private val totalShotsToCapture: Int,
        private val displayStartNumber: Int,
        private val displayTotalCount: Int,
        private val interShotDelayMs: Long,
        private val countdownEveryShot: Boolean,
        private val cameraController: CameraController,
        private val settingsRepository: SettingsRepository,
        private val storageHelper: SessionStorageHelper
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CaptureViewModel(
                totalShotsToCapture = totalShotsToCapture,
                displayStartNumber = displayStartNumber,
                displayTotalCount = displayTotalCount,
                interShotDelayMs = interShotDelayMs,
                countdownEveryShot = countdownEveryShot,
                cameraController = cameraController,
                settingsRepository = settingsRepository,
                storageHelper = storageHelper
            ) as T
        }
    }

    private companion object {
        const val FLASH_DURATION_MS = 150L
    }
}
