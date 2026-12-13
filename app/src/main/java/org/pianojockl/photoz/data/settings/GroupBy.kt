package org.pianojockl.photoz.data.settings

/** EXIF field used to group the photos of a folder. */
enum class GroupBy {
    NONE,
    ISO,
    APERTURE,
    SHUTTER,
    FOCAL_LENGTH,
    LENS,
    DATE;

    companion object {
        fun fromStorage(value: String?): GroupBy =
            entries.firstOrNull { it.name == value } ?: NONE
    }
}
