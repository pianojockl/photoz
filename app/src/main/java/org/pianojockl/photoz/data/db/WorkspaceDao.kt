package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState

@Dao
interface WorkspaceDao {

    @Query("SELECT * FROM workspaces ORDER BY pinnedAt ASC")
    fun observeAll(): Flow<List<WorkspaceEntity>>

    @Query("SELECT * FROM workspaces ORDER BY pinnedAt ASC")
    suspend fun findAll(): List<WorkspaceEntity>

    @Query("SELECT COUNT(*) FROM workspaces")
    suspend fun count(): Int

    @Query("SELECT * FROM workspaces WHERE shareId = :shareId AND path = :path")
    suspend fun find(shareId: String, path: String): WorkspaceEntity?

    @Upsert
    suspend fun upsert(entry: WorkspaceEntity)

    @Query("DELETE FROM workspaces WHERE shareId = :shareId AND path = :path")
    suspend fun delete(shareId: String, path: String)
}

@Dao
interface OfflineFolderDao {

    @Query("SELECT * FROM offline_folders ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<OfflineFolderEntity>>

    @Query("SELECT * FROM offline_folders ORDER BY updatedAt DESC")
    suspend fun findAll(): List<OfflineFolderEntity>

    @Query("SELECT * FROM offline_folders WHERE shareId = :shareId AND path = :path")
    fun observe(shareId: String, path: String): Flow<OfflineFolderEntity?>

    @Query("SELECT * FROM offline_folders WHERE shareId = :shareId AND path = :path")
    suspend fun find(shareId: String, path: String): OfflineFolderEntity?

    @Upsert
    suspend fun upsert(entry: OfflineFolderEntity)

    @Query("UPDATE offline_folders SET state = :state, updatedAt = :updatedAt WHERE mode = :mode")
    suspend fun setStateForMode(mode: OfflineMode, state: OfflineState, updatedAt: Long)

    @Query("DELETE FROM offline_folders WHERE shareId = :shareId AND path = :path")
    suspend fun delete(shareId: String, path: String)
}
