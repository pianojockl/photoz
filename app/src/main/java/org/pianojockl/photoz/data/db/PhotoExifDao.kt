package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Result row for the per-folder EXIF index counts. */
data class FolderExifCount(
    val folder: String,
    val photoCount: Int,
)

@Dao
interface PhotoExifDao {

    @Query("SELECT * FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    fun observeFolder(shareId: String, folder: String): Flow<List<PhotoExifEntity>>

    @Query("SELECT * FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun findFolder(shareId: String, folder: String): List<PhotoExifEntity>

    @Query("SELECT COUNT(*) FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun countFolder(shareId: String, folder: String): Int

    @Query(
        "SELECT folder, COUNT(*) AS photoCount FROM photo_exif " +
            "WHERE shareId = :shareId GROUP BY folder",
    )
    fun observeFolderCounts(shareId: String): Flow<List<FolderExifCount>>

    @Query("SELECT COUNT(*) FROM photo_exif")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(DISTINCT shareId || '/' || folder) FROM photo_exif")
    suspend fun countFolders(): Int

    @Upsert
    suspend fun upsert(entries: List<PhotoExifEntity>)

    @Query("DELETE FROM photo_exif WHERE shareId = :shareId AND folder = :folder")
    suspend fun clearFolder(shareId: String, folder: String)

    @Query("DELETE FROM photo_exif")
    suspend fun clearAll()
}
