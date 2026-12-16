package org.pianojockl.photoz.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.offline.OfflineFiles
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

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
    private val offlineFiles: OfflineFiles,
    private val connection: SmbConnection,
    private val shareId: String,
) {

    private val baseDir = File(context.filesDir, "thumbnails/$shareId")
    private val memory = memoryCache
    private val permits = Semaphore(MAX_PARALLEL_LOADS)
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun load(entry: SmbEntry): Bitmap? {
        if (!entry.isPhoto) return null
        val key = cacheKey(entry)
        memory.get(key)?.let { return it }

        return locks.getOrPut(key) { Mutex() }.withLock {
            memory.get(key)?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                permits.withPermit {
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
    }

    private suspend fun generate(entry: SmbEntry, file: File): Bitmap? {
        // An offline original is the cheapest source of a preview.
        offlineFiles.original(shareId, entry)?.let { offline ->
            BitmapTools.decodeFileScaled(offline, MAX_EDGE)?.let { return save(file, it) }
        }

        val session = clients.session(connection)
        val head = runCatching { session.readRange(entry.path, 0, HEAD_BYTES) }.getOrNull()
        val orientation = BitmapTools.orientationOf(head)

        if (head != null) {
            val preview = MpfPreview.find(head, entry.sizeBytes)
            if (preview != null) {
                runCatching { session.readRange(entry.path, preview.offset, preview.length) }
                    .getOrNull()
                    ?.let { bytes ->
                        BitmapTools.decodeScaled(bytes, MAX_EDGE, orientation)?.let { return save(file, it) }
                    }
            }

            runCatching { ExifInterface(ByteArrayInputStream(head)).thumbnailBytes }
                .getOrNull()
                ?.let { bytes ->
                    BitmapTools.decodeScaled(bytes, MAX_EDGE, orientation)?.let { return save(file, it) }
                }
        }

        val full = runCatching { session.readAll(entry.path, MAX_FULL_BYTES) }.getOrNull() ?: return null
        val fullOrientation = if (head == null) BitmapTools.orientationOf(full) else orientation
        return BitmapTools.decodeScaled(full, MAX_EDGE, fullOrientation)?.let { save(file, it) }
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

    private fun cacheKey(entry: SmbEntry): String = cacheKeyFor(shareId, entry)

    private fun cacheFile(key: String): File =
        File(File(baseDir, key.substring(0, 2)), "$key.webp")

    companion object {
        private const val HEAD_BYTES = 160 * 1024
        private const val MAX_EDGE = 512
        private const val WEBP_QUALITY = 82
        private const val MEMORY_BYTES = 32 * 1024 * 1024
        private const val MAX_PARALLEL_LOADS = 4
        private const val MAX_FULL_BYTES = 64L * 1024 * 1024

        /** Shared across share loaders; keys already contain the share id. */
        private val memoryCache = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }

        /** Drops decoded previews after the on-disk thumbnail cache is cleared. */
        fun clearMemoryCache() {
            memoryCache.evictAll()
        }

        private fun cacheKeyFor(shareId: String, entry: SmbEntry): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val material = "$shareId|${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}|v2"
            return digest.digest(material.toByteArray(Charsets.UTF_8))
                .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        }

        /**
         * Loads a preview only if it is already cached on disk or in memory.
         * Used for folder covers on screens without an SMB connection (home).
         */
        fun cachedThumbnail(context: Context, shareId: String, entry: SmbEntry): Bitmap? {
            val key = cacheKeyFor(shareId, entry)
            memoryCache.get(key)?.let { return it }
            val file = File(
                File(File(context.filesDir, "thumbnails/$shareId"), key.substring(0, 2)),
                "$key.webp",
            )
            if (!file.isFile) return null
            return runCatching { BitmapFactory.decodeFile(file.absolutePath) }
                .getOrNull()
                ?.also { memoryCache.put(key, it) }
        }
    }
}
