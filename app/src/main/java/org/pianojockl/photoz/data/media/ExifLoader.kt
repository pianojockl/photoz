package org.pianojockl.photoz.data.media

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.offline.OfflineFiles
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Loads EXIF for a photo using a ranged read of the file header. */
class ExifLoader(
    private val clients: SmbClientProvider,
    private val offlineFiles: OfflineFiles,
    private val shareId: String,
    private val connection: SmbConnection,
) {

    private val cache = LruCache<String, PhotoExif>(CACHE_ENTRIES)

    suspend fun load(entry: SmbEntry): PhotoExif? {
        val key = cacheKey(entry)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            val head = readHead(entry) ?: return@withContext null
            val exif = ExifReader.read(head) ?: return@withContext null
            cache.put(key, exif)
            exif
        }
    }

    private suspend fun readHead(entry: SmbEntry): ByteArray? {
        val offline = offlineFiles.original(shareId, entry)
        if (offline != null) {
            return runCatching {
                offline.inputStream().use { it.readAtMost(HEAD_BYTES) }
            }.getOrNull()
        }
        return runCatching {
            clients.session(connection).readRange(entry.path, 0, HEAD_BYTES)
        }.getOrNull()
    }

    private fun InputStream.readAtMost(max: Int): ByteArray {
        val output = ByteArrayOutputStream(minOf(max, 64 * 1024))
        val buffer = ByteArray(8192)
        var total = 0
        while (total < max) {
            val read = read(buffer, 0, minOf(buffer.size, max - total))
            if (read < 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return output.toByteArray()
    }

    private fun cacheKey(entry: SmbEntry): String =
        "${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}"

    private companion object {
        const val HEAD_BYTES = 160 * 1024
        const val CACHE_ENTRIES = 128
    }
}
