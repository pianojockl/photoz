package org.pianojockl.photoz.data.media

/** The EXIF fields shown in the viewer's info sheet. */
data class PhotoExif(
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val takenAt: String? = null,
    val iso: String? = null,
    val aperture: String? = null,
    val shutter: String? = null,
    val exposureBias: String? = null,
    val focalLength: String? = null,
    val focalLength35: String? = null,
    val exposureProgram: String? = null,
    val exposureMode: String? = null,
    val meteringMode: String? = null,
    val whiteBalance: String? = null,
    val flash: String? = null,
    val afType: String? = null,
    val isoValue: Int? = null,
    val apertureValue: Double? = null,
    val shutterSeconds: Double? = null,
    val focalLengthMm: Double? = null,
    val width: Int? = null,
    val height: Int? = null,
    /** EXIF orientation, 1–8. 5–8 are quarter turns (portrait). */
    val orientation: Int? = null,
    val gps: Gps? = null,
) {
    data class Gps(
        val latitude: Double,
        val longitude: Double,
        val altitude: String? = null,
    )

    val hasGps: Boolean get() = gps != null
}
