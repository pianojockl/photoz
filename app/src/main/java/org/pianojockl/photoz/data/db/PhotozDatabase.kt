package org.pianojockl.photoz.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoEntity::class,
        PhotoExifEntity::class,
        WorkspaceEntity::class,
        OfflineFolderEntity::class,
        FolderCoverEntity::class,
        OfflineEntryEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class PhotozDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
    abstract fun photoExifDao(): PhotoExifDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun offlineFolderDao(): OfflineFolderDao
    abstract fun folderCoverDao(): FolderCoverDao
    abstract fun offlineEntryDao(): OfflineEntryDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `workspaces` (" +
                        "`shareId` TEXT NOT NULL, " +
                        "`path` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`pinnedAt` INTEGER NOT NULL, " +
                        "`lastOpenedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`shareId`, `path`))",
                )
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `offline_folders` (" +
                        "`shareId` TEXT NOT NULL, " +
                        "`path` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`state` TEXT NOT NULL, " +
                        "`total` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL, " +
                        "`bytes` INTEGER NOT NULL, " +
                        "`error` TEXT, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`shareId`, `path`))",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `photo_exif` ADD COLUMN `width` INTEGER")
                database.execSQL("ALTER TABLE `photo_exif` ADD COLUMN `height` INTEGER")
                database.execSQL("ALTER TABLE `photo_exif` ADD COLUMN `orientation` INTEGER")
                // Existing rows have no dimensions, which mixed layout needs.
                // Drop the derived index; it is rebuilt on demand from ranged
                // EXIF header reads and no user data lives here.
                database.execSQL("DELETE FROM `photo_exif`")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `folder_covers` (" +
                        "`shareId` TEXT NOT NULL, " +
                        "`folder` TEXT NOT NULL, " +
                        "`photoPath` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`sizeBytes` INTEGER NOT NULL, " +
                        "`modifiedAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`shareId`, `folder`))",
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `offline_entries` (" +
                        "`shareId` TEXT NOT NULL, " +
                        "`folder` TEXT NOT NULL, " +
                        "`path` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`sizeBytes` INTEGER NOT NULL, " +
                        "`modifiedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`shareId`, `path`))",
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `offline_folders` ADD COLUMN `recursive` INTEGER NOT NULL DEFAULT 0",
                )
                database.execSQL(
                    "ALTER TABLE `offline_entries` ADD COLUMN `isDirectory` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }
    }
}
