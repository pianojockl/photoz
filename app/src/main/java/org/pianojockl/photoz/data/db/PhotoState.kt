package org.pianojockl.photoz.data.db

/** Review state of one photo, as shown in the UI. */
data class PhotoState(
    val status: ReviewStatus = ReviewStatus.NEW,
    val rating: Rating = Rating.NONE,
)
