package org.pianojockl.photoz.data.db

import androidx.room.Entity

/**
 * EXIF values used for grouping a folder's photos. A row exists for every
 * photo once the folder has been indexed; values are null when the file has
 * no EXIF at all.
 */
@Entity(tableName = "photo_exif", primaryKeys = ["shareId", "path"])
data class PhotoExifEntity(
    val shareId: String,
    val path: String,
    val folder: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val iso: Int? = null,
    val aperture: Double? = null,
    val shutter: Double? = null,
    val focalLength: Double? = null,
    val lens: String? = null,
    val takenAt: String? = null,
    val camera: String? = null,
    val afType: String? = null,
    val gps: Boolean = false,
    val width: Int? = null,
    val height: Int? = null,
    val orientation: Int? = null,
    val indexedAt: Long = 0L,
)
