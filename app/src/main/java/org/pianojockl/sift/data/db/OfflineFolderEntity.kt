package org.pianojockl.sift.data.db

import androidx.room.Entity
import org.pianojockl.sift.data.offline.OfflineMode
import org.pianojockl.sift.data.offline.OfflineState

/** Progress and mode of an offline folder download. */
@Entity(tableName = "offline_folders", primaryKeys = ["shareId", "path"])
data class OfflineFolderEntity(
    val shareId: String,
    val path: String,
    val mode: OfflineMode,
    val state: OfflineState,
    val total: Int = 0,
    val done: Int = 0,
    val bytes: Long = 0L,
    val error: String? = null,
    val updatedAt: Long = 0L,
    val recursive: Boolean = false,
)
