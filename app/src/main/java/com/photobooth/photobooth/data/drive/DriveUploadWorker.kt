package com.photobooth.photobooth.data.drive

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.photobooth.photobooth.data.db.PhotoboothDatabase
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.UploadStatus
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * WorkManager worker that drains all PENDING/FAILED photobooth sessions and uploads
 * their composed JPEG/GIF and optional RAW/companion files to Google Drive.
 */
class DriveUploadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val database = PhotoboothDatabase.getInstance(applicationContext)
        val sessionRepository = SessionRepository(database.sessionDao())
        val settingsRepository = SettingsRepository(applicationContext)
        val authManager = GoogleDriveAuthManager(applicationContext)
        val driveClient = GoogleDriveClient()

        val settings = settingsRepository.settings.first()
        val forceManual = inputData.getBoolean(KEY_FORCE_MANUAL, false)
        if (!forceManual && !settings.driveAutoUploadEnabled) {
            return Result.success()
        }

        val pendingSessions = sessionRepository.getPendingOrFailedSessions()
        if (pendingSessions.isEmpty()) {
            return Result.success()
        }

        var accessToken = when (val tokenRes = authManager.getAccessToken()) {
            is DriveTokenResult.Success -> tokenRes.token
            is DriveTokenResult.TransientError -> return Result.retry()
            DriveTokenResult.AuthRequired -> {
                pendingSessions.forEach {
                    sessionRepository.updateUploadStatus(it.id, UploadStatus.FAILED)
                }
                return Result.failure()
            }
        }

        suspend fun refreshToken(): String? {
            authManager.invalidateToken(accessToken)
            return when (val next = authManager.getAccessToken()) {
                is DriveTokenResult.Success -> next.token
                else -> null
            }
        }

        suspend fun <T> withTokenRetry(block: suspend (String) -> DriveApiResult<T>): DriveApiResult<T> {
            val firstTry = block(accessToken)
            if (firstTry is DriveApiResult.Unauthorized) {
                val refreshed = refreshToken() ?: return DriveApiResult.Unauthorized
                accessToken = refreshed
                return block(accessToken)
            }
            return firstTry
        }

        val folderId = when (
            val folderRes = withTokenRetry { tok ->
                driveClient.findOrCreateFolder(tok, settings.driveFolderName)
            }
        ) {
            is DriveApiResult.Success -> folderRes.value
            DriveApiResult.Unauthorized -> {
                pendingSessions.forEach {
                    sessionRepository.updateUploadStatus(it.id, UploadStatus.FAILED)
                }
                return Result.failure()
            }
            is DriveApiResult.RetryableError -> return Result.retry()
            is DriveApiResult.PermanentError -> {
                Log.e(TAG, "Folder error ${folderRes.code}: ${folderRes.message}")
                return Result.failure()
            }
        }

        if (!settings.driveFolderWebLink.contains(folderId)) {
            val folderWebLink = driveClient.ensurePublicFolderLink(accessToken, folderId)
            settingsRepository.updateDriveFolderWebLink(folderWebLink)
        }

        var shouldRetry = false
        val stampFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

        for (session in pendingSessions) {
            val bundleFiles = buildList {
                add(File(session.resultPath))
                session.companionGifPath?.let { add(File(it)) }
                session.companionMp4Path?.let { add(File(it)) }
                session.rawPaths.forEach { add(File(it)) }
            }.filter { it.exists() }.distinctBy { it.absolutePath }

            if (bundleFiles.isEmpty()) {
                sessionRepository.updateUploadStatus(session.id, UploadStatus.FAILED)
                continue
            }

            if (bundleFiles.size == 1) {
                val single = bundleFiles.first()
                val mimeType = mimeTypeFor(single)
                when (val uploadRes = withTokenRetry { tok -> driveClient.uploadFile(tok, folderId, single, mimeType) }) {
                    is DriveApiResult.Success -> {
                        sessionRepository.markUploaded(
                            id = session.id,
                            fileId = uploadRes.value.fileId,
                            webLink = uploadRes.value.webLink
                        )
                    }
                    is DriveApiResult.RetryableError -> {
                        sessionRepository.updateUploadStatus(session.id, UploadStatus.PENDING)
                        shouldRetry = true
                    }
                    DriveApiResult.Unauthorized,
                    is DriveApiResult.PermanentError -> {
                        sessionRepository.updateUploadStatus(session.id, UploadStatus.FAILED)
                    }
                }
            } else {
                val sessionFolderName = "Sesi_${stampFmt.format(Date(session.createdAt))}"
                val sessionFolderRes = withTokenRetry { tok ->
                    driveClient.createPublicSessionFolder(tok, folderId, sessionFolderName)
                }
                when (sessionFolderRes) {
                    is DriveApiResult.Success -> {
                        val sessionFolder = sessionFolderRes.value
                        var allUploaded = true
                        var retryableFail = false
                        for (file in bundleFiles) {
                            val res = withTokenRetry { tok ->
                                driveClient.uploadFile(tok, sessionFolder.fileId, file, mimeTypeFor(file))
                            }
                            when (res) {
                                is DriveApiResult.Success -> Unit
                                is DriveApiResult.RetryableError -> {
                                    allUploaded = false
                                    retryableFail = true
                                    break
                                }
                                DriveApiResult.Unauthorized,
                                is DriveApiResult.PermanentError -> {
                                    allUploaded = false
                                    break
                                }
                            }
                        }
                        if (allUploaded) {
                            sessionRepository.markUploaded(
                                id = session.id,
                                fileId = sessionFolder.fileId,
                                webLink = sessionFolder.webLink
                            )
                        } else if (retryableFail) {
                            sessionRepository.updateUploadStatus(session.id, UploadStatus.PENDING)
                            shouldRetry = true
                        } else {
                            sessionRepository.updateUploadStatus(session.id, UploadStatus.FAILED)
                        }
                    }
                    is DriveApiResult.RetryableError -> {
                        sessionRepository.updateUploadStatus(session.id, UploadStatus.PENDING)
                        shouldRetry = true
                    }
                    DriveApiResult.Unauthorized,
                    is DriveApiResult.PermanentError -> {
                        sessionRepository.updateUploadStatus(session.id, UploadStatus.FAILED)
                    }
                }
            }
        }

        return if (shouldRetry) Result.retry() else Result.success()
    }

    private fun mimeTypeFor(file: File): String {
        return when (file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
    }

    companion object {
        private const val TAG = "DriveUploadWorker"
        const val UNIQUE_WORK_NAME = "drive_upload_queue"
        const val KEY_FORCE_MANUAL = "force_manual"
    }
}
