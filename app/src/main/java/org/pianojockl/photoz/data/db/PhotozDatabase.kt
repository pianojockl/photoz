package org.pianojockl.photoz.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [PhotoEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PhotozDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
}
