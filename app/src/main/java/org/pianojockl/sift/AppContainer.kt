package org.pianojockl.sift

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
import org.pianojockl.sift.data.backup.ConfigBackup
import org.pianojockl.sift.data.db.SiftDatabase
import org.pianojockl.sift.data.export.PhotoExporter
import org.pianojockl.sift.data.media.ExifLoader
import org.pianojockl.sift.data.media.FullImageLoader
import org.pianojockl.sift.data.media.ThumbnailLoader
import org.pianojockl.sift.data.offline.ARG_MODE
import org.pianojockl.sift.data.offline.ARG_RECURSIVE
import org.pianojockl.sift.data.offline.ARG_PATH
import org.pianojockl.sift.data.offline.ARG_SHARE_ID
import org.pianojockl.sift.data.offline.OfflineFiles
import org.pianojockl.sift.data.offline.OfflineFolderWorker
import org.pianojockl.sift.data.offline.OfflineMode
import org.pianojockl.sift.data.offline.offlineWorkName
import org.pianojockl.sift.data.repo.CoverStore
import org.pianojockl.sift.data.repo.ExifIndexStore
import org.pianojockl.sift.data.repo.PhotoStore
import org.pianojockl.sift.data.repo.WorkspaceStore
import org.pianojockl.sift.data.settings.SettingsRepository
import org.pianojockl.sift.data.share.ShareRepository
import org.pianojockl.sift.data.smb.SmbClientProvider
import org.pianojockl.sift.data.smb.SmbConnection
import org.pianojockl.sift.data.storage.CacheManager

/** Process-wide dependencies. Replace with proper DI if this ever grows. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings = SettingsRepository(appContext)
    val smbClients = SmbClientProvider()
    val offlineFiles = OfflineFiles(appContext)
    val shares = ShareRepository(appContext, smbClients, offlineFiles)

    private val database = Room.databaseBuilder(appContext, SiftDatabase::class.java, "sift.db")
        .addMigrations(
            SiftDatabase.MIGRATION_1_2,
            SiftDatabase.MIGRATION_2_3,
            SiftDatabase.MIGRATION_3_4,
            SiftDatabase.MIGRATION_4_5,
            SiftDatabase.MIGRATION_5_6,
            SiftDatabase.MIGRATION_6_7,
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
