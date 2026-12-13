package org.pianojockl.photoz

import android.content.Context
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection

/** Process-wide dependencies. Replace with proper DI if this ever grows. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val settings = SettingsRepository(appContext)
    val smbClients = SmbClientProvider()

    fun thumbnails(shareId: String, connection: SmbConnection): ThumbnailLoader =
        ThumbnailLoader(appContext, smbClients, connection, shareId)

    fun fullImages(shareId: String, connection: SmbConnection): FullImageLoader =
        FullImageLoader(appContext, smbClients, connection, shareId)
}
