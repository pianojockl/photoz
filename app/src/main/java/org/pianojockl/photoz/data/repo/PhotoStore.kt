package org.pianojockl.photoz.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.photoz.data.db.PhotoDao
import org.pianojockl.photoz.data.db.PhotoEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.RatingCount
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.smb.SmbEntry

data class RatingRecord(
    val shareId: String,
    val path: String,
    val folder: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val rating: Rating,
)

/**
 * Persists review state. Rows are created lazily the first time a photo is
 * rated or shared, so browsing a large folder does not write anything.
 */
class PhotoStore(private val dao: PhotoDao) {

    fun observeFolder(shareId: String, folder: String): Flow<Map<String, PhotoState>> =
        dao.observeFolder(shareId, folder).map { photos ->
            photos.associate { photo -> photo.path to PhotoState(photo.status, photo.rating) }
        }

    fun observeRatingCounts(): Flow<List<RatingCount>> = dao.observeRatingCounts()

    fun observeByRating(shareId: String, rating: Rating): Flow<List<PhotoEntity>> =
        dao.observeByRating(shareId, rating)

    suspend fun setRating(shareId: String, entry: SmbEntry, rating: Rating) =
        update(shareId, entry) { photo ->
            photo.copy(rating = rating, indexedAt = System.currentTimeMillis())
        }

    suspend fun allRatings(): List<RatingRecord> =
        dao.findAll()
            .filter { it.rating != Rating.NONE }
            .map {
                RatingRecord(
                    shareId = it.shareId,
                    path = it.path,
                    folder = it.folder,
                    name = it.name,
                    sizeBytes = it.sizeBytes,
                    modifiedAt = it.modifiedAt,
                    rating = it.rating,
                )
            }

    suspend fun restoreRatings(records: List<RatingRecord>) {
        records.forEach { record ->
            val existing = dao.find(record.shareId, record.path)
            val base = existing ?: PhotoEntity(
                shareId = record.shareId,
                path = record.path,
                folder = record.folder,
                name = record.name,
                sizeBytes = record.sizeBytes,
                modifiedAt = record.modifiedAt,
                indexedAt = System.currentTimeMillis(),
            )
            dao.upsert(
                base.copy(
                    rating = record.rating,
                    indexedAt = System.currentTimeMillis(),
                ),
            )
        }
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
