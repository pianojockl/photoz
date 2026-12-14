package org.pianojockl.photoz.data.media

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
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
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads a screen-sized version of a photo on demand.
 *
 * The original JPEG is downloaded once, decoded to at most [MAX_EDGE] pixels
 * (long edge) with the EXIF orientation applied, and cached as a JPEG on disk.
 * That is plenty for a phone screen while keeping the cache small.
 */
class FullImageLoader(
    context: Context,
    private val clients: SmbClientProvider,
    private val offlineFiles: OfflineFiles,
    private val connection: SmbConnection,
    private val shareId: String,
) {

    private val baseDir = File(context.filesDir, "full/$shareId")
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
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath)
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
        offlineFiles.original(shareId, entry)?.let { offline ->
            val bitmap = BitmapTools.decodeFileScaled(offline, MAX_EDGE)
            if (bitmap != null) {
                save(file, bitmap)
                return bitmap
            }
        }

        val session = clients.session(connection)
        val bytes = runCatching { session.readAll(entry.path, MAX_BYTES) }.getOrNull() ?: return null
        val orientation = BitmapTools.orientationOf(bytes)
        val bitmap = BitmapTools.decodeScaled(bytes, MAX_EDGE, orientation) ?: return null
        save(file, bitmap)
        return bitmap
    }

    private fun save(file: File, bitmap: Bitmap) {
        file.parentFile?.mkdirs()
        runCatching {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        }
    }

    private fun cacheKey(entry: SmbEntry): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val material = "$shareId|${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}|full-v1"
        return digest.digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    private fun cacheFile(key: String): File =
        File(File(baseDir, key.substring(0, 2)), "$key.jpg")

    companion object {
        private const val MAX_EDGE = 2048
        private const val JPEG_QUALITY = 90
        private const val MEMORY_BYTES = 48 * 1024 * 1024
        private const val MAX_PARALLEL_LOADS = 2
        private const val MAX_BYTES = 64L * 1024 * 1024

        /** Shared across share loaders; keys already contain the share id. */
        private val memoryCache = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }

        /** Drops decoded images after the on-disk full-size cache is cleared. */
        fun clearMemoryCache() {
            memoryCache.evictAll()
        }
    }
}
