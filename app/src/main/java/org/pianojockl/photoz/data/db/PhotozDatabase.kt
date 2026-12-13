package org.pianojockl.photoz.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PhotoEntity::class, PhotoExifEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class PhotozDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
    abstract fun photoExifDao(): PhotoExifDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_exif` (" +
                        "`shareId` TEXT NOT NULL, " +
                        "`path` TEXT NOT NULL, " +
                        "`folder` TEXT NOT NULL, " +
                        "`sizeBytes` INTEGER NOT NULL, " +
                        "`modifiedAt` INTEGER NOT NULL, " +
                        "`iso` INTEGER, " +
                        "`aperture` REAL, " +
                        "`shutter` REAL, " +
                        "`focalLength` REAL, " +
                        "`lens` TEXT, " +
                        "`takenAt` TEXT, " +
                        "`camera` TEXT, " +
                        "`afType` TEXT, " +
                        "`gps` INTEGER NOT NULL, " +
                        "`indexedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`shareId`, `path`))",
                )
            }
        }
    }
}
