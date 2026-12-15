package com.photobooth.photobooth.data.repository

import com.photobooth.photobooth.data.db.SessionDao
import com.photobooth.photobooth.data.db.toEntity
import com.photobooth.photobooth.domain.model.Session
import com.photobooth.photobooth.domain.model.UploadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class SessionStats(
    val totalSessions: Int = 0,
    val totalPhotos: Int = 0,
    val totalPrints: Int = 0,
    val totalShares: Int = 0
)

class SessionRepository(private val sessionDao: SessionDao) {

    fun observeSessions(): Flow<List<Session>> {
        return sessionDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    fun observeSession(id: Long): Flow<Session?> {
        return sessionDao.observeById(id).map { it?.toDomain() }
    }

    fun observeStats(): Flow<SessionStats> {
        return observeSessions().map { sessions ->
            SessionStats(
                totalSessions = sessions.size,
                totalPhotos = sessions.sumOf { it.photoPaths.size },
                totalPrints = sessions.count { it.printed },
                totalShares = sessions.count { it.shared }
            )
        }
    }

    suspend fun saveSession(session: Session): Long = withContext(Dispatchers.IO) {
        sessionDao.insert(session.toEntity())
    }

    suspend fun getSession(id: Long): Session? = withContext(Dispatchers.IO) {
        sessionDao.getById(id)?.toDomain()
    }

    suspend fun getPendingOrFailedSessions(): List<Session> = withContext(Dispatchers.IO) {
        sessionDao.getPendingOrFailed().map { it.toDomain() }
    }

    suspend fun markPrinted(id: Long) = withContext(Dispatchers.IO) {
        sessionDao.markPrinted(id)
    }

    suspend fun markShared(id: Long) = withContext(Dispatchers.IO) {
        sessionDao.markShared(id)
    }

    suspend fun updateUploadStatus(id: Long, status: UploadStatus) = withContext(Dispatchers.IO) {
        sessionDao.updateUploadStatus(id, status)
    }

    suspend fun markUploaded(
        id: Long,
        fileId: String,
        webLink: String
    ) = withContext(Dispatchers.IO) {
        sessionDao.markUploaded(id, fileId, webLink, UploadStatus.UPLOADED)
    }
}
