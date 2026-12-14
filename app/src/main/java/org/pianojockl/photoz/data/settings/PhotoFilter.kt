package org.pianojockl.photoz.data.settings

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
