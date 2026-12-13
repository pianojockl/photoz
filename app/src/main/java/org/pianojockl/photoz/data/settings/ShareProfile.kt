package org.pianojockl.photoz.data.settings

import org.pianojockl.photoz.data.smb.SmbConnection

/** One configured SMB share, with its own credentials. */
data class ShareProfile(
    val id: String,
    val label: String,
    val connection: SmbConnection,
) {
    val displayLabel: String get() = label.ifBlank { connection.share }
}
