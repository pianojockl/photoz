package org.pianojockl.sift.data.smb

/** One entry in an SMB directory listing. */
data class SmbEntry(
    val path: SmbPath,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedAt: Long,
) {
    val isPhoto: Boolean
        get() = !isDirectory && PHOTO_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }

    private companion object {
        val PHOTO_EXTENSIONS = listOf(".jpg", ".jpeg")
    }
}
