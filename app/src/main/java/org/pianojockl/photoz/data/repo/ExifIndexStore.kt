package org.pianojockl.photoz.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.photoz.data.db.PhotoExifDao
import org.pianojockl.photoz.data.db.PhotoExifEntity

/** Stores the EXIF index used to group a folder's photos. */
class ExifIndexStore(private val dao: PhotoExifDao) {

    fun observeFolder(shareId: String, folder: String): Flow<Map<String, PhotoExifEntity>> =
        dao.observeFolder(shareId, folder).map { entries ->
            entries.associateBy { it.path }
        }

    suspend fun findFolder(shareId: String, folder: String): Map<String, PhotoExifEntity> =
        dao.findFolder(shareId, folder).associateBy { it.path }

    suspend fun countFolder(shareId: String, folder: String): Int =
        dao.countFolder(shareId, folder)

    suspend fun upsert(entries: List<PhotoExifEntity>) {
        if (entries.isNotEmpty()) dao.upsert(entries)
    }

    suspend fun clearFolder(shareId: String, folder: String) {
        dao.clearFolder(shareId, folder)
    }
}
