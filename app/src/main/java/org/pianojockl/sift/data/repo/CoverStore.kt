package org.pianojockl.sift.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.sift.data.db.FolderCoverDao
import org.pianojockl.sift.data.db.FolderCoverEntity
import org.pianojockl.sift.data.smb.SmbEntry
import org.pianojockl.sift.data.smb.SmbPath

/** Remembers which photo the user chose as a folder's cover. */
class CoverStore(private val dao: FolderCoverDao) {

    fun observeAll(): Flow<List<FolderCoverEntity>> = dao.observeAll()

    fun observeShare(shareId: String): Flow<Map<String, FolderCoverEntity>> =
        dao.observeShare(shareId).map { list -> list.associateBy { it.folder } }

    suspend fun set(shareId: String, entry: SmbEntry) {
        val folder = entry.path.parent()?.value ?: "/"
        dao.upsert(
            FolderCoverEntity(
                shareId = shareId,
                folder = folder,
                photoPath = entry.path.value,
                name = entry.name,
                sizeBytes = entry.sizeBytes,
                modifiedAt = entry.modifiedAt,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clear(shareId: String, folder: String) {
        dao.delete(shareId, folder)
    }

    suspend fun clearShare(shareId: String) {
        dao.deleteShare(shareId)
    }

    suspend fun all(): List<FolderCoverEntity> = dao.findAll()

    suspend fun restore(entries: List<FolderCoverEntity>) {
        if (entries.isNotEmpty()) dao.upsertAll(entries)
    }
}

fun FolderCoverEntity.asEntry(): SmbEntry = SmbEntry(
    path = SmbPath.parse(photoPath),
    name = name,
    isDirectory = false,
    sizeBytes = sizeBytes,
    modifiedAt = modifiedAt,
)
