package org.pianojockl.photoz.data.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.repo.CoverStore
import org.pianojockl.photoz.data.repo.PhotoStore
import org.pianojockl.photoz.data.repo.RatingRecord
import org.pianojockl.photoz.data.settings.AppAccent
import org.pianojockl.photoz.data.settings.AppThemeMode
import org.pianojockl.photoz.data.settings.BackupPrefs
import org.pianojockl.photoz.data.settings.GridColumns
import org.pianojockl.photoz.data.settings.GroupBy
import org.pianojockl.photoz.data.settings.PhotoFilter
import org.pianojockl.photoz.data.settings.RecentFolder
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.settings.SortOrder
import org.pianojockl.photoz.data.settings.ThumbnailShape
import org.pianojockl.photoz.data.smb.SmbConnection

/**
 * Exports and restores user configuration as a JSON file through SAF:
 * appearance/preferences, share profiles (without passwords), ratings,
 * folder covers and recent folders. Offline files and cached previews are
 * not part of the backup.
 */
class ConfigBackup(
    private val context: Context,
    private val settings: SettingsRepository,
    private val photos: PhotoStore,
    private val covers: CoverStore,
) {

    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val prefs = settings.exportPrefs()
        val profiles = settings.profiles.first()
        val ratings = photos.allRatings()
        val coverList = covers.all()

        val root = JSONObject().apply {
            put("app", "sift")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("prefs", encodePrefs(prefs))
            put("profiles", JSONArray().apply {
                profiles.forEach { profile ->
                    put(
                        JSONObject().apply {
                            put("id", profile.id)
                            put("label", profile.label)
                            put("host", profile.connection.host)
                            put("share", profile.connection.share)
                            put("username", profile.connection.username)
                            put("domain", profile.connection.domain)
                            put("guest", profile.connection.guest)
                        },
                    )
                }
            })
            put("ratings", JSONArray().apply {
                ratings.forEach { record ->
                    put(
                        JSONObject().apply {
                            put("shareId", record.shareId)
                            put("path", record.path)
                            put("folder", record.folder)
                            put("name", record.name)
                            put("sizeBytes", record.sizeBytes)
                            put("modifiedAt", record.modifiedAt)
                            put("rating", record.rating.name)
                        },
                    )
                }
            })
            put("covers", JSONArray().apply {
                coverList.forEach { cover ->
                    put(
                        JSONObject().apply {
                            put("shareId", cover.shareId)
                            put("folder", cover.folder)
                            put("photoPath", cover.photoPath)
                            put("name", cover.name)
                            put("sizeBytes", cover.sizeBytes)
                            put("modifiedAt", cover.modifiedAt)
                            put("updatedAt", cover.updatedAt)
                        },
                    )
                }
            })
        }

        val resolver = context.contentResolver
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Could not open backup file for writing")
    }

    suspend fun import(uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().decodeToString()
        } ?: error("Could not open backup file")

        val root = JSONObject(text)
        require(root.optString("app") == "sift") { "Not a Sift backup file" }
        require(root.optInt("version", 1) <= 1) { "Unsupported backup version" }

        root.optJSONObject("prefs")?.let { settings.importPrefs(decodePrefs(it)) }

        val existing = settings.profiles.first().associateBy { it.id }
        root.optJSONArray("profiles")?.let { array ->
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val host = obj.optString("host")
                val share = obj.optString("share")
                if (host.isBlank() || share.isBlank()) continue
                // Passwords are never exported; keep an existing one on the same device.
                val password = existing[id]?.connection?.password.orEmpty()
                settings.saveProfile(
                    ShareProfile(
                        id = id,
                        label = obj.optString("label"),
                        connection = SmbConnection(
                            host = host,
                            share = share,
                            username = obj.optString("username"),
                            domain = obj.optString("domain"),
                            guest = obj.optBoolean("guest", false),
                            password = password,
                        ),
                    ),
                )
            }
        }

        val ratings = mutableListOf<RatingRecord>()
        root.optJSONArray("ratings")?.let { array ->
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val shareId = obj.optString("shareId")
                val path = obj.optString("path")
                if (shareId.isBlank() || path.isBlank()) continue
                val rating = runCatching { Rating.valueOf(obj.optString("rating")) }
                    .getOrDefault(Rating.NONE)
                if (rating == Rating.NONE) continue
                ratings += RatingRecord(
                    shareId = shareId,
                    path = path,
                    folder = obj.optString("folder").ifBlank {
                        path.substringBeforeLast('/', "/")
                    },
                    name = obj.optString("name").ifBlank { path.substringAfterLast('/') },
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    modifiedAt = obj.optLong("modifiedAt", 0L),
                    rating = rating,
                )
            }
        }
        photos.restoreRatings(ratings)

        val coverEntries = mutableListOf<FolderCoverEntity>()
        root.optJSONArray("covers")?.let { array ->
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val shareId = obj.optString("shareId")
                val folder = obj.optString("folder")
                val photoPath = obj.optString("photoPath")
                if (shareId.isBlank() || folder.isBlank() || photoPath.isBlank()) continue
                coverEntries += FolderCoverEntity(
                    shareId = shareId,
                    folder = folder,
                    photoPath = photoPath,
                    name = obj.optString("name").ifBlank { photoPath.substringAfterLast('/') },
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    modifiedAt = obj.optLong("modifiedAt", 0L),
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            }
        }
        covers.restore(coverEntries)
    }

    private fun encodePrefs(prefs: BackupPrefs): JSONObject = JSONObject().apply {
        put("themeMode", prefs.themeMode.name)
        put("accent", prefs.accent.name)
        put("sortOrder", prefs.sortOrder.name)
        put("groupBy", prefs.groupBy.name)
        put("photoFilter", prefs.photoFilter.name)
        put("gridColumns", prefs.gridColumns.name)
        put("thumbnailShape", prefs.thumbnailShape.name)
        put("hideArchivedFolders", prefs.hideArchivedFolders)
        put("archivedFolders", JSONArray(prefs.archivedFolders.toList()))
        put("thumbnailLimitMb", prefs.thumbnailLimitMb)
        put("recentFolders", JSONArray().apply {
            prefs.recentFolders.forEach { folder ->
                put(
                    JSONObject().apply {
                        put("shareId", folder.shareId)
                        put("path", folder.path)
                        put("label", folder.label)
                        put("openedAt", folder.openedAt)
                    },
                )
            }
        })
    }

    private fun decodePrefs(obj: JSONObject): BackupPrefs {
        val archived = mutableSetOf<String>()
        obj.optJSONArray("archivedFolders")?.let { array ->
            for (index in 0 until array.length()) {
                array.optString(index)?.takeIf { it.isNotBlank() }?.let(archived::add)
            }
        }
        val recent = mutableListOf<RecentFolder>()
        obj.optJSONArray("recentFolders")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val shareId = item.optString("shareId")
                val path = item.optString("path")
                if (shareId.isBlank() || path.isBlank()) continue
                recent += RecentFolder(
                    shareId = shareId,
                    path = path,
                    label = item.optString("label"),
                    openedAt = item.optLong("openedAt", 0L),
                )
            }
        }
        return BackupPrefs(
            themeMode = AppThemeMode.fromStorage(obj.optString("themeMode")),
            accent = AppAccent.fromStorage(obj.optString("accent")),
            sortOrder = SortOrder.fromStorage(obj.optString("sortOrder")),
            groupBy = GroupBy.fromStorage(obj.optString("groupBy")),
            photoFilter = PhotoFilter.fromStorage(obj.optString("photoFilter")),
            gridColumns = GridColumns.fromStorage(obj.optString("gridColumns")),
            thumbnailShape = ThumbnailShape.fromStorage(obj.optString("thumbnailShape")),
            hideArchivedFolders = obj.optBoolean("hideArchivedFolders", false),
            archivedFolders = archived,
            recentFolders = recent,
            thumbnailLimitMb = obj.optInt("thumbnailLimitMb", 0),
        )
    }
}
