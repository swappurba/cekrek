package com.photobooth.photobooth.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.Session
import com.photobooth.photobooth.domain.model.UploadStatus

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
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
) {
    fun toDomain(): Session = Session(
        id = id,
        createdAt = createdAt,
        mode = mode,
        templateId = templateId,
        resultPath = resultPath,
        photoPaths = photoPaths,
        companionGifPath = companionGifPath,
        companionMp4Path = companionMp4Path,
        rawPaths = rawPaths,
        autoSavedToGallery = autoSavedToGallery,
        printed = printed,
        shared = shared,
        driveFileId = driveFileId,
        driveWebLink = driveWebLink,
        uploadStatus = uploadStatus
    )
}

fun Session.toEntity(): SessionEntity = SessionEntity(
    id = id,
    createdAt = createdAt,
    mode = mode,
    templateId = templateId,
    resultPath = resultPath,
    photoPaths = photoPaths,
    companionGifPath = companionGifPath,
    companionMp4Path = companionMp4Path,
    rawPaths = rawPaths,
    autoSavedToGallery = autoSavedToGallery,
    printed = printed,
    shared = shared,
    driveFileId = driveFileId,
    driveWebLink = driveWebLink,
    uploadStatus = uploadStatus
)
