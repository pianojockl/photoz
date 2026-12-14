package org.pianojockl.photoz.data.settings

import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.db.ReviewStatus

/** Which photos the grid shows. */
enum class PhotoFilter {
    ALL,
    UNSEEN,
    SEEN,
    KEEPERS,
    REJECTS;

    companion object {
        fun fromStorage(value: String?): PhotoFilter =
            entries.firstOrNull { it.name == value } ?: ALL
    }
}

/** Whether a photo that has a review record is visible under this filter. */
fun PhotoFilter.matches(review: PhotoState?): Boolean {
    val status = review?.status ?: ReviewStatus.NEW
    val rating = review?.rating ?: Rating.NONE
    return when (this) {
        PhotoFilter.ALL -> true
        PhotoFilter.UNSEEN -> status == ReviewStatus.NEW
        PhotoFilter.SEEN -> status != ReviewStatus.NEW
        PhotoFilter.KEEPERS -> rating == Rating.KEEPER
        PhotoFilter.REJECTS -> rating == Rating.REJECT
    }
}
