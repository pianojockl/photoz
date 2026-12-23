package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert

/** One photo belonging to an offline folder, so it can be listed without SMB. */
@Entity(tableName = "offline_entries", primaryKeys = ["shareId", "path"])
data class OfflineEntryEntity(
    val shareId: String,
    val folder: String,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val isDirectory: Boolean = false,
)

@Dao
interface OfflineEntryDao {

    @Query("SELECT * FROM offline_entries WHERE shareId = :shareId AND folder = :folder ORDER BY name")
    suspend fun findFolder(shareId: String, folder: String): List<OfflineEntryEntity>

    @Upsert
    suspend fun upsert(entries: List<OfflineEntryEntity>)

    @Query("DELETE FROM offline_entries WHERE shareId = :shareId AND folder = :folder")
    suspend fun clearFolder(shareId: String, folder: String)

    @Query(
        "DELETE FROM offline_entries WHERE shareId = :shareId AND " +
            "(path = :folder OR path LIKE :prefix)",
    )
    suspend fun clearFolderTree(shareId: String, folder: String, prefix: String)
}
