package com.photobooth.photobooth.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.photobooth.photobooth.domain.model.UploadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeById(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE uploadStatus IN ('PENDING', 'FAILED') ORDER BY createdAt ASC")
    suspend fun getPendingOrFailed(): List<SessionEntity>

    @Query("UPDATE sessions SET printed = 1 WHERE id = :id")
    suspend fun markPrinted(id: Long)

    @Query("UPDATE sessions SET shared = 1 WHERE id = :id")
    suspend fun markShared(id: Long)

    @Query("UPDATE sessions SET uploadStatus = :status WHERE id = :id")
    suspend fun updateUploadStatus(id: Long, status: UploadStatus)

    @Query(
        "UPDATE sessions SET driveFileId = :fileId, driveWebLink = :webLink, uploadStatus = :status WHERE id = :id"
    )
    suspend fun markUploaded(
        id: Long,
        fileId: String,
        webLink: String,
        status: UploadStatus = UploadStatus.UPLOADED
    )
}
