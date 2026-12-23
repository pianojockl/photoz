package org.pianojockl.photoz.data.storage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.db.PhotoExifDao
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.ThumbnailLoader
import java.io.File

/** Size and file count of one cache directory. */
data class CacheUsage(
    val bytes: Long = 0L,
    val files: Int = 0,
) {
    val isEmpty: Boolean get() = files == 0
}

/** Everything the app keeps on the device, broken down by cache. */
data class StorageUsage(
    val thumbnails: CacheUsage = CacheUsage(),
    val fullImages: CacheUsage = CacheUsage(),
    val shares: CacheUsage = CacheUsage(),
    val offlineOriginals: CacheUsage = CacheUsage(),
    val exifPhotos: Int = 0,
    val exifFolders: Int = 0,
    val databaseBytes: Long = 0L,
) {
    /** Bytes held by the disposable file caches. */
    val cacheBytes: Long
        get() = thumbnails.bytes + fullImages.bytes + shares.bytes + offlineOriginals.bytes
}

/**
 * Reports and deletes the app's on-device data. Review marks and settings live
 * in the database and are never touched by the cache clears; only the derived
 * EXIF index can be dropped.
 */
class CacheManager(
    private val context: Context,
    private val exifDao: PhotoExifDao,
) {

    suspend fun usage(): StorageUsage = withContext(Dispatchers.IO) {
        StorageUsage(
            thumbnails = sizeOf(File(context.filesDir, "thumbnails")),
            fullImages = sizeOf(File(context.filesDir, "full")),
            shares = sizeOf(File(context.cacheDir, "shares")),
            offlineOriginals = sizeOf(File(context.filesDir, "offline")),
            exifPhotos = exifDao.countAll(),
            exifFolders = exifDao.countFolders(),
            databaseBytes = databaseBytes(),
        )
    }

    suspend fun clearThumbnails() = withContext(Dispatchers.IO) {
        File(context.filesDir, "thumbnails").deleteRecursively()
        ThumbnailLoader.clearMemoryCache()
    }

    /** Evicts the oldest previews until the thumbnail cache fits [maxBytes]. */
    suspend fun trimThumbnails(maxBytes: Long) = withContext(Dispatchers.IO) {
        if (maxBytes <= 0L) return@withContext
        val root = File(context.filesDir, "thumbnails")
        if (!root.isDirectory) return@withContext
        val files = root.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return@withContext
        for (file in files) {
            if (total <= maxBytes) break
            val size = file.length()
            if (file.delete()) {
                total -= size
                file.parentFile?.takeIf { it.listFiles()?.isEmpty() == true }?.delete()
            }
        }
        ThumbnailLoader.clearMemoryCache()
    }

    suspend fun clearFullImages() = withContext(Dispatchers.IO) {
        File(context.filesDir, "full").deleteRecursively()
        FullImageLoader.clearMemoryCache()
    }

    suspend fun clearShares() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "shares").deleteRecursively()
    }

    suspend fun clearOfflineOriginals() = withContext(Dispatchers.IO) {
        File(context.filesDir, "offline").deleteRecursively()
    }

    suspend fun clearExifIndex() = withContext(Dispatchers.IO) {
        exifDao.clearAll()
    }

    private fun sizeOf(root: File): CacheUsage {
        if (!root.exists()) return CacheUsage()
        var bytes = 0L
        var files = 0
        root.walkTopDown().forEach { file ->
            if (file.isFile) {
                bytes += file.length()
                files++
            }
        }
        return CacheUsage(bytes = bytes, files = files)
    }

    private fun databaseBytes(): Long {
        val database = context.getDatabasePath("photoz.db")
        return listOf(database, File("${database.path}-wal"), File("${database.path}-shm"))
            .filter { it.isFile }
            .sumOf { it.length() }
    }
}
