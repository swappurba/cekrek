package com.photobooth.photobooth.domain.usecase

import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.Session
import com.photobooth.photobooth.domain.model.UploadStatus

class SaveSessionUseCase(
    private val sessionRepository: SessionRepository
) {
    suspend operator fun invoke(
        mode: CaptureMode,
        templateId: String,
        resultPath: String,
        photoPaths: List<String>,
        companionGifPath: String? = null,
        companionMp4Path: String? = null,
        rawPaths: List<String> = emptyList(),
        autoSavedToGallery: Boolean = false,
        uploadStatus: UploadStatus = UploadStatus.NONE
    ): Long {
        val session = Session(
            createdAt = System.currentTimeMillis(),
            mode = mode,
            templateId = templateId,
            resultPath = resultPath,
            photoPaths = photoPaths,
            companionGifPath = companionGifPath,
            companionMp4Path = companionMp4Path,
            rawPaths = rawPaths,
            autoSavedToGallery = autoSavedToGallery,
            uploadStatus = uploadStatus
        )
        return sessionRepository.saveSession(session)
    }
}
