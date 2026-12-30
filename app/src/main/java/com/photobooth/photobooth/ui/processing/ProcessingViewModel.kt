package com.photobooth.photobooth.ui.processing

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.photobooth.photobooth.R
import com.photobooth.photobooth.data.repository.LutRepository
import com.photobooth.photobooth.data.repository.StickerRepository
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.data.settings.CameraFacing
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.UploadStatus
import com.photobooth.photobooth.domain.usecase.ComposeGifUseCase
import com.photobooth.photobooth.domain.usecase.ComposeMp4UseCase
import com.photobooth.photobooth.domain.usecase.ComposePhotoUseCase
import com.photobooth.photobooth.domain.usecase.EnqueueDriveUploadUseCase
import com.photobooth.photobooth.domain.usecase.SaveSessionUseCase
import com.photobooth.photobooth.domain.usecase.SaveToGalleryUseCase
import com.photobooth.photobooth.util.SessionStorageHelper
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
import java.io.InputStream

data class ProcessingUiState(
    val isProcessing: Boolean = true,
    @StringRes val errorMessageRes: Int? = null
)

sealed interface ProcessingEvent {
    data class Completed(val resultFilePath: String, val sessionId: Long) : ProcessingEvent
}

class ProcessingViewModel(
    private val mode: CaptureMode,
    private val template: Template,
    private val photoPaths: List<String>,
    private val filter: PhotoFilter,
    private val selectedLutId: String?,
    private val lutIntensity: Float,
    private val brightnessOffset: Float,
    private val stickers: List<PlacedSticker>,
    private val settingsRepository: SettingsRepository,
    private val templateRepository: TemplateRepository,
    private val lutRepository: LutRepository,
    private val stickerRepository: StickerRepository,
    private val stickerStreamProvider: (StickerAsset) -> InputStream,
    private val composePhotoUseCase: ComposePhotoUseCase,
    private val composeGifUseCase: ComposeGifUseCase,
    private val composeMp4UseCase: ComposeMp4UseCase,
    private val saveSessionUseCase: SaveSessionUseCase,
    private val saveToGalleryUseCase: SaveToGalleryUseCase,
    private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
    private val storageHelper: SessionStorageHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProcessingUiState())
    val uiState: StateFlow<ProcessingUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ProcessingEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ProcessingEvent> = _events.asSharedFlow()

    init {
        processSession()
    }

    fun retry() {
        processSession()
    }

    private fun processSession() {
        viewModelScope.launch {
            _uiState.update { ProcessingUiState(isProcessing = true, errorMessageRes = null) }

            val settings = settingsRepository.settings.first()
            val effectiveLutId = settings.lockedLutId.takeIf { it.isNotBlank() } ?: selectedLutId
            val effectiveFilter = if (effectiveLutId != null) PhotoFilter.NONE else filter
            val selectedLut = lutRepository.loadLut3D(effectiveLutId)
            val mirrorOutput =
                settings.cameraFacing == CameraFacing.FRONT && settings.mirrorPreview
            val isGifMode = mode == CaptureMode.GIF
            val bundleEnabled = settings.saveBundleEnabled
            val sessionStamp = storageHelper.createSessionStamp()
            val sessionSubfolder = storageHelper.sessionSubfolderName(sessionStamp)

            val primaryFileName = if (bundleEnabled) {
                val suffix = if (isGifMode) "GIF.gif" else "Template.jpg"
                "Cekrek_${sessionStamp}_$suffix"
            } else {
                null
            }
            val resultFile = storageHelper.createResultFile(
                isGif = isGifMode,
                fileName = primaryFileName,
                sessionStamp = sessionStamp
            )
            val inputFiles = photoPaths.map { File(it) }
            val customStickerProvider: (String) -> InputStream = { uri ->
                stickerRepository.openStickerStream(uri)
            }

            val composedResult = if (isGifMode) {
                composeGifUseCase.compose(
                    photoFiles = inputFiles,
                    template = template,
                    overlayStreamProvider = { templateRepository.openOverlayStream(template) },
                    outputFile = resultFile,
                    mirrorHorizontally = mirrorOutput,
                    filter = effectiveFilter,
                    lut = selectedLut,
                    lutIntensity = lutIntensity,
                    brightnessOffset = brightnessOffset,
                    eventFooterText = settings.eventFooterText,
                    stickers = stickers,
                    stickerStreamProvider = stickerStreamProvider,
                    customStickerStreamProvider = customStickerProvider
                )
            } else {
                composePhotoUseCase.compose(
                    photoFiles = inputFiles,
                    template = template,
                    overlayStreamProvider = { templateRepository.openOverlayStream(template) },
                    outputFile = resultFile,
                    mirrorHorizontally = mirrorOutput,
                    filter = effectiveFilter,
                    lut = selectedLut,
                    lutIntensity = lutIntensity,
                    brightnessOffset = brightnessOffset,
                    eventFooterText = settings.eventFooterText,
                    stickers = stickers,
                    stickerStreamProvider = stickerStreamProvider,
                    customStickerStreamProvider = customStickerProvider
                )
            }

            composedResult.fold(
                onSuccess = { outputFile ->
                    val rawFiles = if (bundleEnabled) {
                        storageHelper.saveRawCopies(sessionStamp, inputFiles)
                    } else {
                        emptyList()
                    }

                    // For Strip mode (multi-pose), create a companion GIF when bundle is enabled.
                    val companionGifFile = if (bundleEnabled && mode == CaptureMode.STRIP && inputFiles.size >= 2) {
                        val gifDest = storageHelper.createResultFile(
                            isGif = true,
                            fileName = "Cekrek_${sessionStamp}_GIF.gif",
                            sessionStamp = sessionStamp
                        )
                        composeGifUseCase.composeCompanionGif(
                            photoFiles = inputFiles,
                            orientation = template.orientation,
                            outputFile = gifDest,
                            mirrorHorizontally = mirrorOutput,
                            filter = effectiveFilter,
                            lut = selectedLut,
                            lutIntensity = lutIntensity,
                            brightnessOffset = brightnessOffset,
                            eventFooterText = settings.eventFooterText,
                            stickers = stickers,
                            stickerStreamProvider = stickerStreamProvider,
                            customStickerStreamProvider = customStickerProvider
                        ).getOrNull()?.takeIf { it.exists() }
                    } else {
                        null
                    }

                    // Export MP4 Boomerang loop for multi-frame sessions (Strip or GIF) when enabled.
                    val companionMp4File = if (settings.exportMp4Enabled && inputFiles.size >= 2) {
                        val mp4Dest = storageHelper.createResultFile(
                            isGif = false,
                            fileName = "Cekrek_${sessionStamp}_Boomerang.mp4",
                            sessionStamp = sessionStamp
                        )
                        composeMp4UseCase.composeBoomerang(
                            photoFiles = inputFiles,
                            orientation = template.orientation,
                            outputFile = mp4Dest,
                            mirrorHorizontally = mirrorOutput,
                            filter = effectiveFilter,
                            lut = selectedLut,
                            lutIntensity = lutIntensity,
                            brightnessOffset = brightnessOffset,
                            eventFooterText = settings.eventFooterText,
                            stickers = stickers,
                            stickerStreamProvider = stickerStreamProvider,
                            customStickerStreamProvider = customStickerProvider
                        ).getOrNull()?.takeIf { it.exists() }
                    } else {
                        null
                    }

                    val autoSavedToGallery = if (bundleEnabled) {
                        val allFiles = buildList {
                            add(outputFile)
                            if (companionGifFile != null) add(companionGifFile)
                            if (companionMp4File != null) add(companionMp4File)
                            addAll(rawFiles)
                        }
                        saveToGalleryUseCase.saveBundle(
                            sourceFiles = allFiles,
                            saveFolder = settings.saveFolder,
                            subFolder = sessionSubfolder
                        ).isSuccess
                    } else {
                        false
                    }

                    val shouldAutoUpload =
                        settings.driveAutoUploadEnabled && settings.driveAccountEmail.isNotBlank()
                    val sessionId = saveSessionUseCase(
                        mode = mode,
                        templateId = template.id,
                        resultPath = outputFile.absolutePath,
                        photoPaths = if (rawFiles.isNotEmpty()) {
                            rawFiles.map { it.absolutePath }
                        } else {
                            photoPaths
                        },
                        companionGifPath = companionGifFile?.absolutePath,
                        companionMp4Path = companionMp4File?.absolutePath,
                        rawPaths = rawFiles.map { it.absolutePath },
                        autoSavedToGallery = autoSavedToGallery,
                        uploadStatus = if (shouldAutoUpload) {
                            UploadStatus.PENDING
                        } else {
                            UploadStatus.NONE
                        }
                    )
                    if (shouldAutoUpload) {
                        enqueueDriveUploadUseCase()
                    }
                    storageHelper.cleanupActiveSession()
                    _events.emit(ProcessingEvent.Completed(outputFile.absolutePath, sessionId))
                },
                onFailure = {
                    resultFile.delete()
                    _uiState.update {
                        ProcessingUiState(
                            isProcessing = false,
                            errorMessageRes = R.string.capture_compose_error_message
                        )
                    }
                }
            )
        }
    }

    class Factory(
        private val mode: CaptureMode,
        private val template: Template,
        private val photoPaths: List<String>,
        private val filter: PhotoFilter,
        private val selectedLutId: String?,
        private val lutIntensity: Float,
        private val brightnessOffset: Float,
        private val stickers: List<PlacedSticker>,
        private val settingsRepository: SettingsRepository,
        private val templateRepository: TemplateRepository,
        private val lutRepository: LutRepository,
        private val stickerRepository: StickerRepository,
        private val stickerStreamProvider: (StickerAsset) -> InputStream,
        private val composePhotoUseCase: ComposePhotoUseCase,
        private val composeGifUseCase: ComposeGifUseCase,
        private val composeMp4UseCase: ComposeMp4UseCase,
        private val saveSessionUseCase: SaveSessionUseCase,
        private val saveToGalleryUseCase: SaveToGalleryUseCase,
        private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
        private val storageHelper: SessionStorageHelper
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProcessingViewModel(
                mode = mode,
                template = template,
                photoPaths = photoPaths,
                filter = filter,
                selectedLutId = selectedLutId,
                lutIntensity = lutIntensity,
                brightnessOffset = brightnessOffset,
                stickers = stickers,
                settingsRepository = settingsRepository,
                templateRepository = templateRepository,
                lutRepository = lutRepository,
                stickerRepository = stickerRepository,
                stickerStreamProvider = stickerStreamProvider,
                composePhotoUseCase = composePhotoUseCase,
                composeGifUseCase = composeGifUseCase,
                composeMp4UseCase = composeMp4UseCase,
                saveSessionUseCase = saveSessionUseCase,
                saveToGalleryUseCase = saveToGalleryUseCase,
                enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                storageHelper = storageHelper
            ) as T
        }
    }
}
