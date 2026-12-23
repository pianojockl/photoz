package org.pianojockl.photoz.data.repo

import kotlinx.coroutines.flow.Flow
import org.pianojockl.photoz.data.db.OfflineEntryDao
import org.pianojockl.photoz.data.db.OfflineEntryEntity
import org.pianojockl.photoz.data.db.OfflineFolderDao
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.db.WorkspaceDao
import org.pianojockl.photoz.data.db.WorkspaceEntity
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath

/** Pinned workspace folders and offline download state. */
class WorkspaceStore(
    private val workspaces: WorkspaceDao,
    private val offlineFolders: OfflineFolderDao,
    private val offlineEntries: OfflineEntryDao,
) {

    fun observePinned(): Flow<List<WorkspaceEntity>> = workspaces.observeAll()

    suspend fun isPinned(shareId: String, path: String): Boolean =
        workspaces.find(shareId, path) != null

    suspend fun pinnedCount(): Int = workspaces.count()

    suspend fun pin(shareId: String, path: String, label: String) {
        workspaces.upsert(
            WorkspaceEntity(
                shareId = shareId,
                path = path,
                label = label,
                pinnedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun unpin(shareId: String, path: String) {
        workspaces.delete(shareId, path)
    }

    fun observeOffline(shareId: String, path: String): Flow<OfflineFolderEntity?> =
        offlineFolders.observe(shareId, path)

    /** Every offline folder on the device, across shares. */
    fun observeOfflineAll(): Flow<List<OfflineFolderEntity>> = offlineFolders.observeAll()

    suspend fun allOffline(): List<OfflineFolderEntity> = offlineFolders.findAll()

    suspend fun offline(shareId: String, path: String): OfflineFolderEntity? =
        offlineFolders.find(shareId, path)

    suspend fun markOffline(
        shareId: String,
        path: String,
        mode: OfflineMode,
        state: OfflineState,
        total: Int = 0,
        done: Int = 0,
        bytes: Long = 0L,
        error: String? = null,
        recursive: Boolean = false,
    ) {
        offlineFolders.upsert(
            OfflineFolderEntity(
                shareId = shareId,
                path = path,
                mode = mode,
                state = state,
                total = total,
                done = done,
                bytes = bytes,
                error = error,
                updatedAt = System.currentTimeMillis(),
                recursive = recursive,
            ),
        )
    }

    /** Deepest completed offline folder that covers [folder] (itself or a recursive ancestor). */
    suspend fun coveringOffline(shareId: String, folder: String): OfflineFolderEntity? =
        offlineFolders.findAll()
            .filter { it.shareId == shareId && it.state == OfflineState.DONE }
            .filter { it.path == folder || (it.recursive && isUnder(folder, it.path)) }
            .maxByOrNull { it.path.length }

    private fun isUnder(folder: String, parent: String): Boolean {
        if (parent == "/") return folder.startsWith("/") && folder != "/"
        val prefix = parent.trimEnd('/') + "/"
        return folder.startsWith(prefix)
    }

    suspend fun deleteOffline(shareId: String, path: String) {
        offlineFolders.delete(shareId, path)
        offlineEntries.clearFolderTree(shareId, path, treePrefix(path))
    }

    private fun treePrefix(folder: String): String =
        if (folder == "/") "/%" else folder.trimEnd('/') + "/%"

    suspend fun markCancelled(shareId: String, path: String) {
        val current = offlineFolders.find(shareId, path) ?: return
        offlineFolders.upsert(
            current.copy(state = OfflineState.CANCELLED, updatedAt = System.currentTimeMillis()),
        )
    }



    /** Replaces the offline manifest for one folder (photos and subfolders). */
    suspend fun replaceOfflineEntries(shareId: String, folder: String, entries: List<SmbEntry>) {
        offlineEntries.clearFolder(shareId, folder)
        if (entries.isNotEmpty()) {
            offlineEntries.upsert(
                entries.map {
                    OfflineEntryEntity(
                        shareId = shareId,
                        folder = folder,
                        path = it.path.value,
                        name = it.name,
                        sizeBytes = it.sizeBytes,
                        modifiedAt = it.modifiedAt,
                        isDirectory = it.isDirectory,
                    )
                },
            )
        }
    }

    /** Entries stored in the offline manifest for a folder. */
    suspend fun offlineEntries(shareId: String, folder: String): List<SmbEntry> =
        offlineEntries.findFolder(shareId, folder).map {
            SmbEntry(
                path = SmbPath.parse(it.path),
                name = it.name,
                isDirectory = it.isDirectory,
                sizeBytes = it.sizeBytes,
                modifiedAt = it.modifiedAt,
            )
        }

    /**
     * Invalidates previews-only offline folders after the thumbnail cache has
     * been cleared: their previews no longer exist on disk. Folders that also
     * kept originals stay usable because previews regenerate from them.
     */
    suspend fun markPreviewsCleared() {
        offlineFolders.setStateForMode(
            mode = OfflineMode.PREVIEWS,
            state = OfflineState.CANCELLED,
            updatedAt = System.currentTimeMillis(),
        )
    }
}
