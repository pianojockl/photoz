package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** User-chosen cover photo for a folder. */
@Entity(tableName = "folder_covers", primaryKeys = ["shareId", "folder"])
data class FolderCoverEntity(
    val shareId: String,
    val folder: String,
    val photoPath: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val updatedAt: Long,
)

@Dao
interface FolderCoverDao {

    @Query("SELECT * FROM folder_covers ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<FolderCoverEntity>>

    @Query("SELECT * FROM folder_covers ORDER BY updatedAt DESC")
    suspend fun findAll(): List<FolderCoverEntity>

    @Query("SELECT * FROM folder_covers WHERE shareId = :shareId ORDER BY updatedAt DESC")
    fun observeShare(shareId: String): Flow<List<FolderCoverEntity>>

    @Upsert
    suspend fun upsert(entry: FolderCoverEntity)

    @Upsert
    suspend fun upsertAll(entries: List<FolderCoverEntity>)

    @Query("DELETE FROM folder_covers WHERE shareId = :shareId AND folder = :folder")
    suspend fun delete(shareId: String, folder: String)

    @Query("DELETE FROM folder_covers WHERE shareId = :shareId")
    suspend fun deleteShare(shareId: String)
}
