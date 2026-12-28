package com.photobooth.photobooth.domain.model

enum class UploadStatus {
    NONE,
    PENDING,
    UPLOADED,
    FAILED
}

data class Session(
    val id: Long = 0L,
    val createdAt: Long,
    val mode: CaptureMode,
    val templateId: String,
    val resultPath: String,
    val photoPaths: List<String>,
    val companionGifPath: String? = null,
    val companionMp4Path: String? = null,
    val rawPaths: List<String> = emptyList(),
    val autoSavedToGallery: Boolean = false,
    val printed: Boolean = false,
    val shared: Boolean = false,
    val driveFileId: String? = null,
    val driveWebLink: String? = null,
    val uploadStatus: UploadStatus = UploadStatus.NONE
)
