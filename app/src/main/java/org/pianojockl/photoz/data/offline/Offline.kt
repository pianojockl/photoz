package org.pianojockl.photoz.data.offline

/** What an offline folder download keeps on the device. */
enum class OfflineMode {
    /** Thumbnails only: browsing works offline, full-size does not. */
    PREVIEWS,

    /** Thumbnails and the original JPEGs. */
    ORIGINALS,
}

enum class OfflineState {
    QUEUED,
    RUNNING,
    DONE,
    FAILED,
    CANCELLED,
}
