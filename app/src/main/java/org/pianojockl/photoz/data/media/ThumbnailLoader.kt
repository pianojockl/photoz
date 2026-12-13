package org.pianojockl.photoz.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Produces and caches small previews for photos on an SMB share.
 *
 * For camera JPEGs the 640x424 MPF preview is extracted with two ranged reads
 * (~360 KB total instead of the full 5-10 MB file). Other files fall back to
 * the EXIF thumbnail, and finally to a full download.
 */
class ThumbnailLoader(
    context: Context,
    private val clients: SmbClientProvider,
    private val connection: SmbConnection,
    private val shareId: String,
) {

    private val baseDir = File(context.filesDir, "thumbnails/$shareId")
    private val memory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val permits = Semaphore(MAX_PARALLEL_LOADS)

    suspend fun load(entry: SmbEntry): Bitmap? {
        if (!entry.isPhoto) return null
        val key = cacheKey(entry)
        memory.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            permits.withPermit {
                memory.get(key)?.let { return@withPermit it }
                val file = cacheFile(key)
                val bitmap = if (file.isFile) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    generate(entry, file)
                }
                if (bitmap != null) memory.put(key, bitmap)
                bitmap
            }
        }
    }

    private suspend fun generate(entry: SmbEntry, file: File): Bitmap? {
        val session = clients.session(connection)
        val head = runCatching { session.readRange(entry.path, 0, HEAD_BYTES) }.getOrNull()
        val orientation = orientationOf(head)

        if (head != null) {
            val preview = MpfPreview.find(head, entry.sizeBytes)
            if (preview != null) {
                runCatching { session.readRange(entry.path, preview.offset, preview.length) }
                    .getOrNull()
                    ?.let { bytes ->
                        decodeScaled(bytes)?.let { return save(file, applyOrientation(it, orientation)) }
                    }
            }

            runCatching { ExifInterface(ByteArrayInputStream(head)).thumbnailBytes }
                .getOrNull()
                ?.let { bytes ->
                    decodeScaled(bytes)?.let { return save(file, applyOrientation(it, orientation)) }
                }
        }

        val full = runCatching { session.readAll(entry.path, MAX_FULL_BYTES) }.getOrNull() ?: return null
        val fullOrientation = if (head == null) orientationOf(full) else orientation
        return decodeScaled(full)?.let { save(file, applyOrientation(it, fullOrientation)) }
    }

    /**
     * Applies the EXIF orientation. Cameras store portrait shots as landscape
     * pixels plus a rotation flag, which BitmapFactory does not honour.
     */
    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun orientationOf(bytes: ByteArray?): Int {
        if (bytes == null) return ExifInterface.ORIENTATION_NORMAL
        return runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= MAX_EDGE) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        val longest = max(decoded.width, decoded.height)
        if (longest <= MAX_EDGE) return decoded

        val scale = MAX_EDGE.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).roundToInt().coerceAtLeast(1),
            (decoded.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun save(file: File, bitmap: Bitmap): Bitmap {
        file.parentFile?.mkdirs()
        runCatching {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, out)
            }
        }
        return bitmap
    }

    private fun cacheKey(entry: SmbEntry): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val material = "$shareId|${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}|v1"
        return digest.digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    private fun cacheFile(key: String): File =
        File(File(baseDir, key.substring(0, 2)), "$key.webp")

    private companion object {
        const val HEAD_BYTES = 160 * 1024
        const val MAX_EDGE = 512
        const val WEBP_QUALITY = 82
        const val MEMORY_BYTES = 32 * 1024 * 1024
        const val MAX_PARALLEL_LOADS = 4
        const val MAX_FULL_BYTES = 64L * 1024 * 1024
    }
}
