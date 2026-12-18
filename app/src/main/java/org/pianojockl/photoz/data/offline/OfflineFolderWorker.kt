package org.pianojockl.photoz.data.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.pianojockl.photoz.PhotozApp
import org.pianojockl.photoz.data.repo.toExifEntity
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.SmbSession

/**
 * Downloads thumbnails (and optionally originals) for one folder, and indexes
 * its EXIF so grouping works offline too.
 */
class OfflineFolderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val shareId = inputData.getString(ARG_SHARE_ID) ?: return Result.failure()
        val path = inputData.getString(ARG_PATH) ?: return Result.failure()
        val mode = runCatching {
            OfflineMode.valueOf(inputData.getString(ARG_MODE).orEmpty())
        }.getOrDefault(OfflineMode.PREVIEWS)

        val container = (applicationContext as PhotozApp).container
        val profile = container.settings.profile(shareId) ?: return Result.failure()
        val store = container.workspaces
        val smbPath = SmbPath.parse(path)

        try {
            store.markOffline(shareId, path, mode, OfflineState.RUNNING)

            val session: SmbSession = container.smbClients.session(profile.connection)
            val photos = session.list(smbPath).filter { it.isPhoto }
            store.markOffline(shareId, path, mode, OfflineState.RUNNING, total = photos.size)

            val thumbnails = container.thumbnails(shareId, profile.connection)
            val exifLoader = container.exif(shareId, profile.connection)

            var done = 0
            var bytes = 0L

            for (entry in photos) {
                if (isStopped) return Result.failure()

                thumbnails.load(entry)
                val exif = exifLoader.load(entry)
                container.exifIndex.upsert(listOf(entry.toExifEntity(shareId, exif)))

                if (mode == OfflineMode.ORIGINALS) {
                    val existing = container.offlineFiles.original(shareId, entry)
                    if (existing != null) {
                        bytes += existing.length()
                    } else {
                        val data = session.readAll(entry.path, MAX_BYTES)
                        if (data.isNotEmpty()) {
                            container.offlineFiles.save(shareId, entry, data)
                            bytes += data.size
                        }
                    }
                }

                done++
                if (done % PROGRESS_STEP == 0 || done == photos.size) {
                    store.markOffline(
                        shareId = shareId,
                        path = path,
                        mode = mode,
                        state = OfflineState.RUNNING,
                        total = photos.size,
                        done = done,
                        bytes = bytes,
                    )
                }
            }

            store.replaceOfflineEntries(shareId, path, photos)
            store.markOffline(
                shareId = shareId,
                path = path,
                mode = mode,
                state = OfflineState.DONE,
                total = photos.size,
                done = photos.size,
                bytes = bytes,
            )
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.markOffline(
                shareId = shareId,
                path = path,
                mode = mode,
                state = OfflineState.FAILED,
                error = e.message ?: "Download failed",
            )
            return Result.failure()
        }
    }

    private companion object {
        const val PROGRESS_STEP = 2
        const val MAX_BYTES = 256L * 1024 * 1024
    }
}
