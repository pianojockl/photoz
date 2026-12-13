package org.pianojockl.photoz

import android.content.Context
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.smb.SmbClientProvider

/** Process-wide dependencies. Replace with proper DI if this ever grows. */
class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val smbClients = SmbClientProvider()
}
