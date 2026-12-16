package org.pianojockl.photoz.data.settings

/** Number of columns in the thumbnail grid. */
enum class GridColumns(val count: Int) {
    AUTO(0),
    TWO(2),
    THREE(3),
    FOUR(4),
    FIVE(5);

    companion object {
        fun fromStorage(value: String?): GridColumns =
            entries.firstOrNull { it.name == value } ?: AUTO
    }
}

/** Shape of a thumbnail cell. */
enum class ThumbnailShape {
    /** Square cell, photos cropped to fill. */
    SQUARE,

    /** 3:2 cell (landscape), photos cropped to fill. */
    PHOTO,

    /** 3:2 cell with the whole photo fitted inside (letterboxed). */
    FIT,

    /** Each photo keeps its own 3:2 or 2:3 shape (masonry). */
    MIXED;

    companion object {
        fun fromStorage(value: String?): ThumbnailShape =
            entries.firstOrNull { it.name == value } ?: SQUARE
    }
}
