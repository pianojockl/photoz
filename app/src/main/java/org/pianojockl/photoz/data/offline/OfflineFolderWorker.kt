package org.pianojockl.photoz.data.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.pianojockl.photoz.PhotozApp
import org.pianojockl.photoz.data.repo.toExifEntity
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.SmbSession

/**
 * Downloads thumbnails (and optionally originals) for one folder, indexes its
 * EXIF so grouping works offline, and writes the offline manifests that make
 * the folder (optionally including subfolders) browsable without SMB.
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
        val recursive = inputData.getBoolean(ARG_RECURSIVE, false)

        val container = (applicationContext as PhotozApp).container
        val profile = container.settings.profile(shareId) ?: return Result.failure()
        OfflineNotifications.notifyProgress(applicationContext, shareId, path, 0, 0)
        val store = container.workspaces
        val smbPath = SmbPath.parse(path)

        try {
            store.markOffline(
                shareId = shareId,
                path = path,
                mode = mode,
                state = OfflineState.RUNNING,
                recursive = recursive,
            )

            val session: SmbSession = container.smbClients.session(profile.connection)
            val folders = discoverFolders(session, smbPath, recursive)
            val total = folders.sumOf { (_, entries) -> entries.count { it.isPhoto } }
            store.markOffline(
                shareId = shareId,
                path = path,
                mode = mode,
                state = OfflineState.RUNNING,
                total = total,
                recursive = recursive,
            )

            val thumbnails = container.thumbnails(shareId, profile.connection)
            val exifLoader = container.exif(shareId, profile.connection)

            var done = 0
            var bytes = 0L

            for ((folderPath, entries) in folders) {
                for (entry in entries) {
                    if (!entry.isPhoto) continue
                    if (isStopped) {
                        store.markCancelled(shareId, path)
                        OfflineNotifications.cancel(applicationContext, shareId, path)
                        return Result.failure()
                    }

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
                    if (done % PROGRESS_STEP == 0 || done == total) {
                        store.markOffline(
                            shareId = shareId,
                            path = path,
                            mode = mode,
                            state = OfflineState.RUNNING,
                            total = total,
                            done = done,
                            bytes = bytes,
                            recursive = recursive,
                        )
                        OfflineNotifications.notifyProgress(
                            applicationContext,
                            shareId,
                            path,
                            done,
                            total,
                        )
                    }
                }
                store.replaceOfflineEntries(shareId, folderPath.value, entries)
            }

            if (folders.isEmpty()) {
                store.replaceOfflineEntries(shareId, path, emptyList())
            }
            store.markOffline(
                shareId = shareId,
                path = path,
                mode = mode,
                state = OfflineState.DONE,
                total = total,
                done = total,
                bytes = bytes,
                recursive = recursive,
            )
            OfflineNotifications.notifyDone(applicationContext, shareId, path, recursive)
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
                recursive = recursive,
            )
            OfflineNotifications.notifyFailed(applicationContext, shareId, path)
            return Result.failure()
        }
    }

    /**
     * Breadth-first discovery of the folder (and subfolders when [recursive]).
     * Each returned manifest contains the folder's photos plus the immediate
     * subfolders that are part of the offline copy.
     */
    private suspend fun discoverFolders(
        session: SmbSession,
        root: SmbPath,
        recursive: Boolean,
    ): List<Pair<SmbPath, List<SmbEntry>>> {
        val queue = ArrayDeque<Pair<SmbPath, Int>>()
        queue.add(root to 0)
        val result = mutableListOf<Pair<SmbPath, List<SmbEntry>>>()
        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            val listing = session.list(dir)
            val photos = listing.filter { it.isPhoto }
            val subdirs = if (recursive && depth < MAX_DEPTH) {
                listing.filter { it.isDirectory }.sortedBy { it.name.lowercase() }
            } else {
                emptyList()
            }
            if (photos.isNotEmpty() || subdirs.isNotEmpty()) {
                result += dir to (photos + subdirs)
            }
            subdirs.forEach { subdir -> queue.add(subdir.path to depth + 1) }
        }
        return result
    }

    private companion object {
        const val PROGRESS_STEP = 2
        const val MAX_BYTES = 256L * 1024 * 1024
        const val MAX_DEPTH = 8
    }
}
