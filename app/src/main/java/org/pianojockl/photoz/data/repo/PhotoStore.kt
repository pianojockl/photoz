package org.pianojockl.photoz.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.photoz.data.db.PhotoDao
import org.pianojockl.photoz.data.db.PhotoEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.db.ReviewStatus
import org.pianojockl.photoz.data.smb.SmbEntry

/**
 * Persists review state. Rows are created lazily the first time a photo is
 * opened, rated or shared, so browsing a large folder does not write anything.
 */
class PhotoStore(private val dao: PhotoDao) {

    fun observeFolder(shareId: String, folder: String): Flow<Map<String, PhotoState>> =
        dao.observeFolder(shareId, folder).map { photos ->
            photos.associate { photo -> photo.path to PhotoState(photo.status, photo.rating) }
        }

    suspend fun markViewed(shareId: String, entry: SmbEntry) = update(shareId, entry) { photo ->
        if (photo.status == ReviewStatus.NEW) photo.copy(status = ReviewStatus.VIEWED) else photo
    }

    suspend fun markShared(shareId: String, entry: SmbEntry) = update(shareId, entry) { photo ->
        if (photo.status == ReviewStatus.DONE) photo else photo.copy(status = ReviewStatus.SHARED)
    }

    /** Puts a photo back into the "unseen" queue without touching its rating. */
    suspend fun markUnseen(shareId: String, entry: SmbEntry) = update(shareId, entry) { photo ->
        photo.copy(status = ReviewStatus.NEW)
    }

    suspend fun setRating(shareId: String, entry: SmbEntry, rating: Rating) =
        update(shareId, entry) { photo ->
            photo.copy(rating = rating, indexedAt = System.currentTimeMillis())
        }

    private suspend fun update(
        shareId: String,
        entry: SmbEntry,
        transform: (PhotoEntity) -> PhotoEntity,
    ) {
        val existing = dao.find(shareId, entry.path.value)
        val base = existing ?: entry.toEntity(shareId)
        dao.upsert(transform(base))
    }

    private fun SmbEntry.toEntity(shareId: String) = PhotoEntity(
        shareId = shareId,
        path = path.value,
        folder = path.parent()?.value ?: "/",
        name = name,
        sizeBytes = sizeBytes,
        modifiedAt = modifiedAt,
        indexedAt = System.currentTimeMillis(),
    )
}
