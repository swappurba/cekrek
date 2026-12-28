package com.photobooth.photobooth.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.UploadStatus
import com.photobooth.photobooth.domain.usecase.SaveSessionUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionDatabaseTest {

    private lateinit var database: PhotoboothDatabase
    private lateinit var sessionRepository: SessionRepository
    private lateinit var saveSessionUseCase: SaveSessionUseCase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PhotoboothDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionRepository = SessionRepository(database.sessionDao())
        saveSessionUseCase = SaveSessionUseCase(sessionRepository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `saveSessionUseCase persists strip session and photoPaths list in Room`() = runTest {
        val photoPaths = listOf("/tmp/p1.jpg", "/tmp/p2.jpg", "/tmp/p3.jpg")
        val rawPaths = listOf("/files/raw/r1.jpg", "/files/raw/r2.jpg", "/files/raw/r3.jpg")

        val id = saveSessionUseCase(
            mode = CaptureMode.STRIP,
            templateId = "strip-classic",
            resultPath = "/files/results/strip_out.jpg",
            photoPaths = photoPaths,
            companionGifPath = "/files/results/strip_out.gif",
            companionMp4Path = "/files/results/strip_out.mp4",
            rawPaths = rawPaths,
            autoSavedToGallery = true
        )

        val stored = sessionRepository.getSession(id)
        assertNotNull(stored)
        assertEquals(CaptureMode.STRIP, stored!!.mode)
        assertEquals("strip-classic", stored.templateId)
        assertEquals("/files/results/strip_out.jpg", stored.resultPath)
        assertEquals("/files/results/strip_out.gif", stored.companionGifPath)
        assertEquals("/files/results/strip_out.mp4", stored.companionMp4Path)
        assertEquals(rawPaths, stored.rawPaths)
        assertTrue(stored.autoSavedToGallery)
        assertEquals(photoPaths, stored.photoPaths)
        assertFalse(stored.printed)
        assertFalse(stored.shared)

        val all = sessionRepository.observeSessions().first()
        assertEquals(1, all.size)

        sessionRepository.markPrinted(id)
        sessionRepository.markShared(id)
        val updated = sessionRepository.getSession(id)!!
        assertTrue(updated.printed)
        assertTrue(updated.shared)

        val stats = sessionRepository.observeStats().first()
        assertEquals(1, stats.totalSessions)
        assertEquals(3, stats.totalPhotos)
        assertEquals(1, stats.totalPrints)
        assertEquals(1, stats.totalShares)

        sessionRepository.updateUploadStatus(id, UploadStatus.PENDING)
        assertEquals(1, sessionRepository.getPendingOrFailedSessions().size)

        sessionRepository.markUploaded(
            id = id,
            fileId = "drive-123",
            webLink = "https://drive.google.com/file/d/drive-123/view"
        )
        assertEquals(0, sessionRepository.getPendingOrFailedSessions().size)
        val uploaded = sessionRepository.getSession(id)!!
        assertEquals(UploadStatus.UPLOADED, uploaded.uploadStatus)
        assertEquals("drive-123", uploaded.driveFileId)
        assertEquals("https://drive.google.com/file/d/drive-123/view", uploaded.driveWebLink)
    }

    @Test
    fun `migration 3 to 4 adds companionMp4Path column cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE sessions (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            createdAt INTEGER NOT NULL,
                            mode TEXT NOT NULL,
                            templateId TEXT NOT NULL,
                            resultPath TEXT NOT NULL,
                            photoPaths TEXT NOT NULL,
                            companionGifPath TEXT,
                            rawPaths TEXT NOT NULL DEFAULT '[]',
                            autoSavedToGallery INTEGER NOT NULL DEFAULT 0,
                            printed INTEGER NOT NULL,
                            shared INTEGER NOT NULL,
                            driveFileId TEXT,
                            driveWebLink TEXT,
                            uploadStatus TEXT NOT NULL DEFAULT 'NONE'
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO sessions (createdAt, mode, templateId, resultPath, photoPaths, printed, shared) " +
                            "VALUES (1000, 'SINGLE', 'classic', '/tmp/a.jpg', '[\"/tmp/a.jpg\"]', 0, 0)"
                    )
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase
            PhotoboothDatabase.MIGRATION_3_4.migrate(db)
            db.execSQL("UPDATE sessions SET companionMp4Path = '/tmp/b.mp4'")
            db.query("SELECT companionMp4Path FROM sessions").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("/tmp/b.mp4", cursor.getString(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
