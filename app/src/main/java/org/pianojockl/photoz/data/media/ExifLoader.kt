package org.pianojockl.photoz.data.media

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry

/** Loads EXIF for a photo using a ranged read of the file header. */
class ExifLoader(
    private val clients: SmbClientProvider,
    private val connection: SmbConnection,
) {

    private val cache = LruCache<String, PhotoExif>(CACHE_ENTRIES)

    suspend fun load(entry: SmbEntry): PhotoExif? {
        val key = cacheKey(entry)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            val head = runCatching {
                clients.session(connection).readRange(entry.path, 0, HEAD_BYTES)
            }.getOrNull() ?: return@withContext null

            val exif = ExifReader.read(head) ?: return@withContext null
            cache.put(key, exif)
            exif
        }
    }

    private fun cacheKey(entry: SmbEntry): String =
        "${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}"

    private companion object {
        const val HEAD_BYTES = 160 * 1024
        const val CACHE_ENTRIES = 128
    }
}
