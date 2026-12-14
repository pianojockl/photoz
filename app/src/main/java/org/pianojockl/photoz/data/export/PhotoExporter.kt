package org.pianojockl.photoz.data.export

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.offline.OfflineFiles
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.IOException

data class ExportResult(
    val exported: Int,
    val failed: Int,
)

/**
 * Copies original JPEG bytes into a folder chosen through the Storage Access
 * Framework. No decoding or re-encoding happens, so EXIF/GPS are preserved.
 * Existing files are never overwritten; duplicates get a " (1)" suffix.
 */
class PhotoExporter(
    private val context: Context,
    private val clients: SmbClientProvider,
    private val offlineFiles: OfflineFiles,
) {

    suspend fun export(
        connection: SmbConnection,
        shareId: String,
        treeUri: Uri,
        entries: List<SmbEntry>,
    ): ExportResult = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) return@withContext ExportResult(0, 0)

        val resolver = context.contentResolver
        val parent = runCatching {
            DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
        }.getOrNull() ?: return@withContext ExportResult(0, entries.size)
        val taken = existingNames(resolver, treeUri)
        val session = runCatching { clients.session(connection) }.getOrNull()

        var exported = 0
        var failed = 0
        for (entry in entries) {
            val ok = runCatching {
                val offline = offlineFiles.original(shareId, entry)
                val bytes = offline?.readBytes()
                    ?: session?.readAll(entry.path, MAX_BYTES)
                    ?: throw IOException("No source for ${entry.path.value}")
                if (bytes.isEmpty()) throw IOException("Empty file ${entry.path.value}")

                val name = uniqueName(entry.name.ifBlank { "photo.jpg" }, taken)
                val document = DocumentsContract.createDocument(
                    resolver,
                    parent,
                    mimeType(name),
                    name,
                ) ?: throw IOException("Could not create $name")
                resolver.openOutputStream(document, "w")?.use { out ->
                    out.write(bytes)
                } ?: throw IOException("Could not write $name")
                taken += name
            }.isSuccess

            if (ok) exported++ else failed++
        }
        ExportResult(exported = exported, failed = failed)
    }

    private fun existingNames(resolver: ContentResolver, treeUri: Uri): MutableSet<String> {
        val names = mutableSetOf<String>()
        val children = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
        }.getOrNull() ?: return names
        runCatching {
            resolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val column = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (column >= 0) {
                    while (cursor.moveToNext()) {
                        cursor.getString(column)?.let(names::add)
                    }
                }
            }
        }
        return names
    }

    private fun uniqueName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while ("$base ($index)$extension" in taken) index++
        return "$base ($index)$extension"
    }

    private fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> "application/octet-stream"
    }

    private companion object {
        const val MAX_BYTES = 128L * 1024 * 1024
    }
}
