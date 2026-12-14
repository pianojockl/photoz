package org.pianojockl.photoz.data.media

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.Directory
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.exif.GpsDirectory
import com.drew.metadata.exif.makernotes.NikonType2MakernoteDirectory
import java.io.ByteArrayInputStream

/**
 * Reads the EXIF block from the first part of a JPEG. The head of the file is
 * enough: APP1 (including the Nikon maker note) comes before the image data.
 */
object ExifReader {

    fun read(head: ByteArray): PhotoExif? = runCatching {
        val metadata = ImageMetadataReader.readMetadata(ByteArrayInputStream(head))
        val ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory::class.java)
        val sub = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
        val nikon = metadata.getFirstDirectoryOfType(NikonType2MakernoteDirectory::class.java)
        val gpsDirectory = metadata.getFirstDirectoryOfType(GpsDirectory::class.java)

        val lens = sub.desc(ExifDirectoryBase.TAG_LENS_MODEL)
            ?.takeIf { it.isNotBlank() }
            ?: nikon.desc(NikonType2MakernoteDirectory.TAG_LENS)

        val location = gpsDirectory?.geoLocation

        PhotoExif(
            make = ifd0.desc(ExifDirectoryBase.TAG_MAKE),
            model = ifd0.desc(ExifDirectoryBase.TAG_MODEL),
            lens = lens,
            takenAt = sub.desc(ExifDirectoryBase.TAG_DATETIME_ORIGINAL)
                ?: ifd0.desc(ExifDirectoryBase.TAG_DATETIME),
            iso = sub.desc(ExifDirectoryBase.TAG_ISO_EQUIVALENT)
                ?: sub.desc(ExifDirectoryBase.TAG_ISO_SPEED),
            aperture = sub.desc(ExifDirectoryBase.TAG_FNUMBER),
            shutter = sub.desc(ExifDirectoryBase.TAG_EXPOSURE_TIME),
            exposureBias = sub.desc(ExifDirectoryBase.TAG_EXPOSURE_BIAS),
            focalLength = sub.desc(ExifDirectoryBase.TAG_FOCAL_LENGTH),
            focalLength35 = sub.desc(ExifDirectoryBase.TAG_35MM_FILM_EQUIV_FOCAL_LENGTH),
            exposureProgram = sub.desc(ExifDirectoryBase.TAG_EXPOSURE_PROGRAM),
            exposureMode = sub.desc(ExifDirectoryBase.TAG_EXPOSURE_MODE),
            meteringMode = sub.desc(ExifDirectoryBase.TAG_METERING_MODE),
            whiteBalance = sub.desc(ExifDirectoryBase.TAG_WHITE_BALANCE_MODE),
            flash = sub.desc(ExifDirectoryBase.TAG_FLASH),
            afType = nikon.desc(NikonType2MakernoteDirectory.TAG_AF_TYPE),
            isoValue = sub.intOrNull(ExifDirectoryBase.TAG_ISO_EQUIVALENT)
                ?: sub.intOrNull(ExifDirectoryBase.TAG_ISO_SPEED),
            apertureValue = sub.doubleOrNull(ExifDirectoryBase.TAG_FNUMBER),
            shutterSeconds = sub.doubleOrNull(ExifDirectoryBase.TAG_EXPOSURE_TIME),
            focalLengthMm = sub.doubleOrNull(ExifDirectoryBase.TAG_FOCAL_LENGTH),
            width = sub.intOrNull(ExifDirectoryBase.TAG_EXIF_IMAGE_WIDTH)
                ?: ifd0.intOrNull(ExifDirectoryBase.TAG_IMAGE_WIDTH),
            height = sub.intOrNull(ExifDirectoryBase.TAG_EXIF_IMAGE_HEIGHT)
                ?: ifd0.intOrNull(ExifDirectoryBase.TAG_IMAGE_HEIGHT),
            orientation = ifd0.intOrNull(ExifDirectoryBase.TAG_ORIENTATION),
            gps = location?.let {
                PhotoExif.Gps(
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitude = gpsDirectory.desc(GpsDirectory.TAG_ALTITUDE),
                )
            },
        )
    }.getOrNull()

    private fun Directory?.desc(tag: Int): String? = this?.let { directory ->
        runCatching { directory.getDescription(tag) }.getOrNull()
            ?: runCatching { directory.getString(tag) }.getOrNull()
    }?.trim()?.takeIf { it.isNotEmpty() }

    private fun Directory?.intOrNull(tag: Int): Int? = this?.let { directory ->
        runCatching { directory.getInt(tag) }.getOrNull()
    }?.takeIf { it > 0 }

    private fun Directory?.doubleOrNull(tag: Int): Double? = this?.let { directory ->
        runCatching { directory.getDouble(tag) }.getOrNull()
    }?.takeIf { it > 0 && it.isFinite() }
}
