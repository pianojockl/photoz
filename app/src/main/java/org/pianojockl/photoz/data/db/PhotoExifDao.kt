package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoExifDao {

    @Query("SELECT * FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    fun observeFolder(shareId: String, folder: String): Flow<List<PhotoExifEntity>>

    @Query("SELECT * FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun findFolder(shareId: String, folder: String): List<PhotoExifEntity>

    @Query("SELECT COUNT(*) FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun countFolder(shareId: String, folder: String): Int

    @Upsert
    suspend fun upsert(entries: List<PhotoExifEntity>)

    @Query("DELETE FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun clearFolder(shareId: String, folder: String)
}
