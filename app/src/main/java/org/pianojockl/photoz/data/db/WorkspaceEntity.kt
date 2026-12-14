package org.pianojockl.photoz.data.db

import androidx.room.Entity

/** A folder pinned as a workspace shortcut. */
@Entity(tableName = "workspaces", primaryKeys = ["shareId", "path"])
data class WorkspaceEntity(
    val shareId: String,
    val path: String,
    val label: String,
    val pinnedAt: Long,
    val lastOpenedAt: Long = 0L,
)
