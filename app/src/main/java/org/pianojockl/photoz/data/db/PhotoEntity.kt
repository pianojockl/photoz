package org.pianojockl.photoz.data.db

import androidx.room.Entity
import androidx.room.Index

enum class ReviewStatus { NEW, VIEWED, SHARED, DONE }

enum class Rating { NONE, KEEPER, REJECT }

enum class PreviewState { UNKNOWN, READY, UNAVAILABLE }

@Entity(
    tableName = "photos",
    primaryKeys = ["shareId", "path"],
    indices = [Index("folder"), Index("status"), Index("rating")],
)
data class PhotoEntity(
    val shareId: String,
    val path: String,
    val folder: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val width: Int? = null,
    val height: Int? = null,
    /** EXIF DateTimeOriginal in epoch milliseconds, if known. */
    val takenAt: Long? = null,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val status: ReviewStatus = ReviewStatus.NEW,
    val rating: Rating = Rating.NONE,
    val previewState: PreviewState = PreviewState.UNKNOWN,
    val indexedAt: Long = 0L,
)
