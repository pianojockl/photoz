package org.pianojockl.photoz.data.settings

/** How folders (and later photos) are ordered inside a directory. */
enum class SortOrder {
    NAME_ASC,
    NAME_DESC,
    DATE_NEWEST,
    DATE_OLDEST;

    companion object {
        fun fromStorage(value: String?): SortOrder =
            entries.firstOrNull { it.name == value } ?: NAME_ASC
    }
}
