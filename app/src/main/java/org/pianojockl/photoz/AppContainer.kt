package org.pianojockl.photoz

import android.content.Context
import androidx.room.Room
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pianojockl.photoz.data.backup.ConfigBackup
import org.pianojockl.photoz.data.db.PhotozDatabase
import org.pianojockl.photoz.data.export.PhotoExporter
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.offline.ARG_MODE
import org.pianojockl.photoz.data.offline.ARG_RECURSIVE
import org.pianojockl.photoz.data.offline.ARG_PATH
import org.pianojockl.photoz.data.offline.ARG_SHARE_ID
import org.pianojockl.photoz.data.offline.OfflineFiles
import org.pianojockl.photoz.data.offline.OfflineFolderWorker
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.offlineWorkName
import org.pianojockl.photoz.data.repo.CoverStore
import org.pianojockl.photoz.data.repo.ExifIndexStore
import org.pianojockl.photoz.data.repo.PhotoStore
import org.pianojockl.photoz.data.repo.WorkspaceStore
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.share.ShareRepository
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.storage.CacheManager

/** Process-wide dependencies. Replace with proper DI if this ever grows. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings = SettingsRepository(appContext)
    val smbClients = SmbClientProvider()
    val offlineFiles = OfflineFiles(appContext)
    val shares = ShareRepository(appContext, smbClients, offlineFiles)

    private val database = Room.databaseBuilder(appContext, PhotozDatabase::class.java, "photoz.db")
        .addMigrations(
            PhotozDatabase.MIGRATION_1_2,
            PhotozDatabase.MIGRATION_2_3,
            PhotozDatabase.MIGRATION_3_4,
            PhotozDatabase.MIGRATION_4_5,
            PhotozDatabase.MIGRATION_5_6,
            PhotozDatabase.MIGRATION_6_7,
        )
        .build()

    val photos = PhotoStore(database.photoDao())
    val exifIndex = ExifIndexStore(database.photoExifDao())
    val workspaces = WorkspaceStore(database.workspaceDao(), database.offlineFolderDao(), database.offlineEntryDao())
    val cache = CacheManager(appContext, database.photoExifDao())
    val covers = CoverStore(database.folderCoverDao())
    val exporter = PhotoExporter(appContext, smbClients, offlineFiles)
    val backup = ConfigBackup(appContext, settings, photos, covers)

    init {
        scope.launch {
            shares.cleanup()
            runCatching {
                val limitMb = settings.thumbnailLimitMb.first()
                if (limitMb > 0) cache.trimThumbnails(limitMb * 1024L * 1024L)
            }
        }
    }

    fun thumbnails(shareId: String, connection: SmbConnection): ThumbnailLoader =
        ThumbnailLoader(appContext, smbClients, offlineFiles, connection, shareId)

    fun fullImages(shareId: String, connection: SmbConnection): FullImageLoader =
        FullImageLoader(appContext, smbClients, offlineFiles, connection, shareId)

    fun exif(shareId: String, connection: SmbConnection): ExifLoader =
        ExifLoader(smbClients, offlineFiles, shareId, connection)

    fun enqueueOffline(
        shareId: String,
        path: String,
        mode: OfflineMode,
        recursive: Boolean = false,
    ) {
        val request = OneTimeWorkRequestBuilder<OfflineFolderWorker>()
            .setInputData(
                workDataOf(
                    ARG_SHARE_ID to shareId,
                    ARG_PATH to path,
                    ARG_MODE to mode.name,
                    ARG_RECURSIVE to recursive,
                ),
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            offlineWorkName(shareId, path),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelOffline(shareId: String, path: String) {
        WorkManager.getInstance(appContext).cancelUniqueWork(offlineWorkName(shareId, path))
    }
}
