package org.pianojockl.photoz

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.pianojockl.photoz.data.db.PhotozDatabase
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.repo.ExifIndexStore
import org.pianojockl.photoz.data.repo.PhotoStore
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.share.ShareRepository
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection

/** Process-wide dependencies. Replace with proper DI if this ever grows. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings = SettingsRepository(appContext)
    val smbClients = SmbClientProvider()
    val shares = ShareRepository(appContext, smbClients)

    private val database = Room.databaseBuilder(appContext, PhotozDatabase::class.java, "photoz.db")
        .addMigrations(PhotozDatabase.MIGRATION_1_2)
        .build()
    val photos = PhotoStore(database.photoDao())
    val exifIndex = ExifIndexStore(database.photoExifDao())

    init {
        scope.launch { shares.cleanup() }
    }

    fun thumbnails(shareId: String, connection: SmbConnection): ThumbnailLoader =
        ThumbnailLoader(appContext, smbClients, connection, shareId)

    fun fullImages(shareId: String, connection: SmbConnection): FullImageLoader =
        FullImageLoader(appContext, smbClients, connection, shareId)

    fun exif(connection: SmbConnection): ExifLoader = ExifLoader(smbClients, connection)
}
