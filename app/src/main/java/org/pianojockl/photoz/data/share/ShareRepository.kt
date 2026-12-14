package org.pianojockl.photoz.data.share

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.offline.OfflineFiles
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.File
import java.security.MessageDigest

/**
 * Copies the *original* bytes of a photo into the app cache so they can be
 * served through FileProvider. No decoding or re-encoding happens here: that
 * is what keeps EXIF/GPS intact when sharing to Snapseed.
 */
class ShareRepository(
    private val context: Context,
    private val clients: SmbClientProvider,
    private val offlineFiles: OfflineFiles,
) {

    suspend fun prepare(
        connection: SmbConnection,
        shareId: String,
        entry: SmbEntry,
    ): File? = withContext(Dispatchers.IO) {
        val directory = File(File(context.cacheDir, "shares"), cacheKey(shareId, entry)).apply { mkdirs() }
        val file = File(directory, entry.name.ifBlank { "photo.jpg" })
        if (file.isFile && file.length() == entry.sizeBytes) return@withContext file

        val offline = offlineFiles.original(shareId, entry)
        val bytes = if (offline != null) {
            runCatching { offline.readBytes() }.getOrNull()
        } else {
            runCatching { clients.session(connection).readAll(entry.path, MAX_BYTES) }.getOrNull()
        } ?: return@withContext null
        if (bytes.isEmpty()) return@withContext null

        file.writeBytes(bytes)
        file
    }

    /** Removes share copies older than [maxAgeMillis] to keep the cache bounded. */
    suspend fun cleanup(maxAgeMillis: Long = DAY_MILLIS) = withContext(Dispatchers.IO) {
        val root = File(context.cacheDir, "shares")
        if (!root.isDirectory) return@withContext
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        root.listFiles()?.forEach { child ->
            if (child.lastModified() < cutoff) child.deleteRecursively()
        }
    }

    private fun cacheKey(shareId: String, entry: SmbEntry): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val material = "$shareId|${entry.path.value}|${entry.sizeBytes}|${entry.modifiedAt}"
        return digest.digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
            .substring(0, 32)
    }

    private companion object {
        const val MAX_BYTES = 128L * 1024 * 1024
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}
