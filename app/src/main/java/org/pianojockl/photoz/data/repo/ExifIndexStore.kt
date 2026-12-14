package org.pianojockl.photoz.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.photoz.data.db.PhotoExifDao
import org.pianojockl.photoz.data.db.PhotoExifEntity
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.smb.SmbEntry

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

    /** Photo counts per indexed folder for one share. */
    fun observeFolderCounts(shareId: String): Flow<Map<String, Int>> =
        dao.observeFolderCounts(shareId).map { rows ->
            rows.associate { it.folder to it.photoCount }
        }

    suspend fun countAll(): Int = dao.countAll()

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun upsert(entries: List<PhotoExifEntity>) {
        if (entries.isNotEmpty()) dao.upsert(entries)
    }

    suspend fun clearFolder(shareId: String, folder: String) {
        dao.clearFolder(shareId, folder)
    }
}

fun SmbEntry.toExifEntity(shareId: String, exif: PhotoExif?): PhotoExifEntity = PhotoExifEntity(
    shareId = shareId,
    path = path.value,
    folder = path.parent()?.value ?: "/",
    sizeBytes = sizeBytes,
    modifiedAt = modifiedAt,
    iso = exif?.isoValue,
    aperture = exif?.apertureValue,
    shutter = exif?.shutterSeconds,
    focalLength = exif?.focalLengthMm,
    lens = exif?.lens?.takeIf { it.isNotBlank() },
    takenAt = exif?.takenAt,
    camera = exif?.model ?: exif?.make,
    afType = exif?.afType,
    gps = exif?.hasGps == true,
    width = exif?.width,
    height = exif?.height,
    orientation = exif?.orientation,
    indexedAt = System.currentTimeMillis(),
)
