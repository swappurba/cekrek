package com.photobooth.photobooth.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SessionEntity::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PhotoboothDatabase : RoomDatabase() {

    abstract fun sessionDao(): SessionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN driveFileId TEXT")
                db.execSQL("ALTER TABLE sessions ADD COLUMN driveWebLink TEXT")
                db.execSQL(
                    "ALTER TABLE sessions ADD COLUMN uploadStatus TEXT NOT NULL DEFAULT 'NONE'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN companionGifPath TEXT")
                db.execSQL("ALTER TABLE sessions ADD COLUMN rawPaths TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    "ALTER TABLE sessions ADD COLUMN autoSavedToGallery INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN companionMp4Path TEXT")
            }
        }

        @Volatile
        private var instance: PhotoboothDatabase? = null

        fun getInstance(context: Context): PhotoboothDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhotoboothDatabase::class.java,
                    "photobooth.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
