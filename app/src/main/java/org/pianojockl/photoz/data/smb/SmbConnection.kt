package org.pianojockl.photoz.data.smb

/**
 * Connection details for one SMB share.
 *
 * The password is only ever held in memory and stored encrypted at rest; it is
 * never written to logs.
 */
data class SmbConnection(
    val host: String,
    val share: String,
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val guest: Boolean = false,
) {
    val isValid: Boolean get() = host.isNotBlank() && share.isNotBlank()

    /** e.g. `nas/pictures`, for display only. */
    val displayName: String get() = "${host.trim().trimEnd('/')}/${share.trim().trim('/')}"

    companion object {
        /**
         * Accepts pasted values like `smb://nas`, `nas:1445` or `//nas/share`.
         */
        fun normalizeHost(raw: String): String =
            raw.trim()
                .removePrefix("smb://")
                .removePrefix("//")
                .trimEnd('/')
                .substringBefore('/')

        fun normalizeShare(raw: String): String = raw.trim().trim('/')
    }
}
