package org.pianojockl.photoz.data.offline

import android.content.Context
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.File
import java.security.MessageDigest

/**
 * Original JPEGs kept for offline use:
 * `files/offline/<shareId>/<folderHash>/<original name>`.
 */
class OfflineFiles(private val context: Context) {

    fun original(shareId: String, entry: SmbEntry): File? {
        val folder = entry.path.parent()?.value ?: "/"
        val file = File(directory(shareId, folder), entry.name)
        return file.takeIf { it.isFile && it.length() == entry.sizeBytes }
    }

    fun save(shareId: String, entry: SmbEntry, bytes: ByteArray): File {
        val folder = entry.path.parent()?.value ?: "/"
        val target = File(directory(shareId, folder), entry.name)
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return target
    }

    fun deleteFolder(shareId: String, folder: String) {
        directory(shareId, folder).deleteRecursively()
    }

    private fun directory(shareId: String, folder: String): File =
        File(File(File(context.filesDir, "offline"), shareId), folderKey(folder))

    private fun folderKey(folder: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(folder.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
            .substring(0, 16)
    }
}
