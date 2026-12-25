package org.pianojockl.sift.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import org.pianojockl.sift.data.smb.SmbConnection

private val Context.settingsDataStore by preferencesDataStore(name = "sift.settings")

/** Per-folder view choices remembered when returning to a folder. */
data class FolderViewPrefs(
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val groupBy: GroupBy = GroupBy.NONE,
    val gridColumns: GridColumns = GridColumns.AUTO,
    val thumbnailShape: ThumbnailShape = ThumbnailShape.SQUARE,
)

/** Portable user preferences included in config backups. */
data class BackupPrefs(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accent: AppAccent = AppAccent.MAUVE,
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val groupBy: GroupBy = GroupBy.NONE,
    val photoFilter: PhotoFilter = PhotoFilter.ALL,
    val gridColumns: GridColumns = GridColumns.AUTO,
    val thumbnailShape: ThumbnailShape = ThumbnailShape.SQUARE,
    val hideArchivedFolders: Boolean = false,
    val archivedFolders: Set<String> = emptySet(),
    val recentFolders: List<RecentFolder> = emptyList(),
    val thumbnailLimitMb: Int = 0,
    val folderViewPrefs: Map<String, FolderViewPrefs> = emptyMap(),
    val rethinkEnabled: Boolean = false,
    val rethinkWgIds: String = "",
)

/** A folder opened recently, shown on the home screen. */
data class RecentFolder(
    val shareId: String,
    val path: String,
    val label: String,
    val openedAt: Long = 0L,
)

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsDataStore
    private val writeMutex = Mutex()

    val profiles: Flow<List<ShareProfile>> = store.data.map(::readProfiles)

    val sortOrder: Flow<SortOrder> = store.data.map { prefs ->
        SortOrder.fromStorage(prefs[KEY_SORT_ORDER])
    }

    val groupBy: Flow<GroupBy> = store.data.map { prefs ->
        GroupBy.fromStorage(prefs[KEY_GROUP_BY])
    }

    val photoFilter: Flow<PhotoFilter> = store.data.map { prefs ->
        PhotoFilter.fromStorage(prefs[KEY_PHOTO_FILTER])
    }

    val gridColumns: Flow<GridColumns> = store.data.map { prefs ->
        GridColumns.fromStorage(prefs[KEY_GRID_COLUMNS])
    }

    val thumbnailShape: Flow<ThumbnailShape> = store.data.map { prefs ->
        ThumbnailShape.fromStorage(prefs[KEY_THUMBNAIL_SHAPE])
    }

    /** Archived folders as "shareId|path" keys, across all shares. */
    val archivedFolders: Flow<Set<String>> = store.data.map { prefs ->
        prefs[KEY_ARCHIVED_FOLDERS] ?: emptySet()
    }

    val hideArchivedFolders: Flow<Boolean> = store.data.map { prefs ->
        prefs[KEY_HIDE_ARCHIVED] ?: false
    }

    val thumbnailLimitMb: Flow<Int> = store.data.map { prefs ->
        prefs[KEY_THUMBNAIL_LIMIT_MB] ?: 0
    }

    val folderViewPrefs: Flow<Map<String, FolderViewPrefs>> = store.data.map { prefs ->
        decodeFolderViews(prefs[KEY_FOLDER_VIEWS])
    }

    val rethinkEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[KEY_RETHINK_ENABLED] ?: false
    }

    val rethinkWgIds: Flow<String> = store.data.map { prefs ->
        prefs[KEY_RETHINK_WG_IDS] ?: ""
    }

    /** Last WireGuard state requested by Sift for RethinkDNS; local-only. */
    val rethinkActive: Flow<Boolean> = store.data.map { prefs ->
        prefs[KEY_RETHINK_ACTIVE] ?: false
    }

    val themeMode: Flow<AppThemeMode> = store.data.map { prefs ->
        AppThemeMode.fromStorage(prefs[KEY_THEME_MODE])
    }

    val accent: Flow<AppAccent> = store.data.map { prefs ->
        AppAccent.fromStorage(prefs[KEY_ACCENT])
    }

    val recentFolders: Flow<List<RecentFolder>> = store.data.map { prefs ->
        decodeRecent(prefs[KEY_RECENT_FOLDERS])
    }

    suspend fun profile(id: String): ShareProfile? =
        profiles.first().firstOrNull { it.id == id }

    suspend fun saveProfile(profile: ShareProfile) {
        writeMutex.withLock {
            val current = profiles.first()
            writeProfiles(current.filterNot { it.id == profile.id } + profile)
        }
    }

    suspend fun deleteProfile(id: String) {
        writeMutex.withLock {
            writeProfiles(profiles.first().filterNot { it.id == id })
        }
    }

    suspend fun setSortOrder(order: SortOrder) {
        store.edit { prefs ->
            prefs[KEY_SORT_ORDER] = order.name
        }
    }

    suspend fun setGroupBy(groupBy: GroupBy) {
        store.edit { prefs ->
            prefs[KEY_GROUP_BY] = groupBy.name
        }
    }

    suspend fun setPhotoFilter(filter: PhotoFilter) {
        store.edit { prefs ->
            prefs[KEY_PHOTO_FILTER] = filter.name
        }
    }

    suspend fun setGridColumns(columns: GridColumns) {
        store.edit { prefs ->
            prefs[KEY_GRID_COLUMNS] = columns.name
        }
    }

    suspend fun setThumbnailShape(shape: ThumbnailShape) {
        store.edit { prefs ->
            prefs[KEY_THUMBNAIL_SHAPE] = shape.name
        }
    }

    suspend fun setFolderArchived(shareId: String, path: String, archived: Boolean) {
        setFoldersArchived(shareId, listOf(path), archived)
    }

    suspend fun setFoldersArchived(
        shareId: String,
        paths: Collection<String>,
        archived: Boolean,
    ) {
        if (paths.isEmpty()) return
        store.edit { prefs ->
            val current = prefs[KEY_ARCHIVED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            paths.forEach { path ->
                val key = archiveKey(shareId, path)
                if (archived) current.add(key) else current.remove(key)
            }
            prefs[KEY_ARCHIVED_FOLDERS] = current
        }
    }

    suspend fun setHideArchivedFolders(hide: Boolean) {
        store.edit { prefs ->
            prefs[KEY_HIDE_ARCHIVED] = hide
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        store.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setAccent(accent: AppAccent) {
        store.edit { prefs ->
            prefs[KEY_ACCENT] = accent.name
        }
    }

    /** Remembers a folder as most recently opened, keeping at most 8 entries. */
    suspend fun recordRecent(shareId: String, path: String, label: String) {
        writeMutex.withLock {
            val current = decodeRecent(store.data.first()[KEY_RECENT_FOLDERS])
            val updated = (listOf(
                RecentFolder(
                    shareId = shareId,
                    path = path,
                    label = label,
                    openedAt = System.currentTimeMillis(),
                ),
            ) + current.filterNot { it.shareId == shareId && it.path == path }).take(MAX_RECENT)
            val encoded = encodeRecent(updated)
            store.edit { prefs ->
                prefs[KEY_RECENT_FOLDERS] = encoded
            }
        }
    }

    suspend fun exportPrefs(): BackupPrefs {
        val prefs = store.data.first()
        return BackupPrefs(
            themeMode = AppThemeMode.fromStorage(prefs[KEY_THEME_MODE]),
            accent = AppAccent.fromStorage(prefs[KEY_ACCENT]),
            sortOrder = SortOrder.fromStorage(prefs[KEY_SORT_ORDER]),
            groupBy = GroupBy.fromStorage(prefs[KEY_GROUP_BY]),
            photoFilter = PhotoFilter.fromStorage(prefs[KEY_PHOTO_FILTER]),
            gridColumns = GridColumns.fromStorage(prefs[KEY_GRID_COLUMNS]),
            thumbnailShape = ThumbnailShape.fromStorage(prefs[KEY_THUMBNAIL_SHAPE]),
            hideArchivedFolders = prefs[KEY_HIDE_ARCHIVED] ?: false,
            archivedFolders = prefs[KEY_ARCHIVED_FOLDERS] ?: emptySet(),
            recentFolders = decodeRecent(prefs[KEY_RECENT_FOLDERS]),
            thumbnailLimitMb = prefs[KEY_THUMBNAIL_LIMIT_MB] ?: 0,
            folderViewPrefs = decodeFolderViews(prefs[KEY_FOLDER_VIEWS]),
            rethinkEnabled = prefs[KEY_RETHINK_ENABLED] ?: false,
            rethinkWgIds = prefs[KEY_RETHINK_WG_IDS] ?: "",
        )
    }

    suspend fun importPrefs(prefs: BackupPrefs) {
        val encodedRecent = encodeRecent(prefs.recentFolders)
        store.edit { data ->
            data[KEY_THEME_MODE] = prefs.themeMode.name
            data[KEY_ACCENT] = prefs.accent.name
            data[KEY_SORT_ORDER] = prefs.sortOrder.name
            data[KEY_GROUP_BY] = prefs.groupBy.name
            data[KEY_PHOTO_FILTER] = prefs.photoFilter.name
            data[KEY_GRID_COLUMNS] = prefs.gridColumns.name
            data[KEY_THUMBNAIL_SHAPE] = prefs.thumbnailShape.name
            data[KEY_HIDE_ARCHIVED] = prefs.hideArchivedFolders
            data[KEY_ARCHIVED_FOLDERS] = prefs.archivedFolders
            data[KEY_RECENT_FOLDERS] = encodedRecent
            data[KEY_THUMBNAIL_LIMIT_MB] = prefs.thumbnailLimitMb
            data[KEY_FOLDER_VIEWS] = encodeFolderViews(prefs.folderViewPrefs)
            data[KEY_RETHINK_ENABLED] = prefs.rethinkEnabled
            data[KEY_RETHINK_WG_IDS] = prefs.rethinkWgIds
        }
    }

    suspend fun setRethinkEnabled(enabled: Boolean) {
        store.edit { prefs -> prefs[KEY_RETHINK_ENABLED] = enabled }
    }

    suspend fun setRethinkWgIds(ids: String) {
        store.edit { prefs -> prefs[KEY_RETHINK_WG_IDS] = ids.trim() }
    }

    suspend fun setRethinkActive(active: Boolean) {
        store.edit { prefs -> prefs[KEY_RETHINK_ACTIVE] = active }
    }

    suspend fun setFolderViewPrefs(shareId: String, folder: String, prefs: FolderViewPrefs) {
        writeMutex.withLock {
            val current = decodeFolderViews(store.data.first()[KEY_FOLDER_VIEWS]).toMutableMap()
            current["$shareId|$folder"] = prefs
            val encoded = encodeFolderViews(current)
            store.edit { data ->
                data[KEY_FOLDER_VIEWS] = encoded
            }
        }
    }

    private fun encodeFolderViews(views: Map<String, FolderViewPrefs>): String = JSONObject().apply {
        views.forEach { (key, value) ->
            put(
                key,
                JSONObject().apply {
                    put("sortOrder", value.sortOrder.name)
                    put("groupBy", value.groupBy.name)
                    put("gridColumns", value.gridColumns.name)
                    put("thumbnailShape", value.thumbnailShape.name)
                },
            )
        }
    }.toString()

    private fun decodeFolderViews(json: String?): Map<String, FolderViewPrefs> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(json)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = root.optJSONObject(key) ?: continue
                    put(
                        key,
                        FolderViewPrefs(
                            sortOrder = SortOrder.fromStorage(obj.optString("sortOrder")),
                            groupBy = GroupBy.fromStorage(obj.optString("groupBy")),
                            gridColumns = GridColumns.fromStorage(obj.optString("gridColumns")),
                            thumbnailShape = ThumbnailShape.fromStorage(obj.optString("thumbnailShape")),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun setThumbnailLimitMb(limitMb: Int) {
        store.edit { prefs ->
            prefs[KEY_THUMBNAIL_LIMIT_MB] = limitMb.coerceAtLeast(0)
        }
    }

    private fun encodeRecent(entries: List<RecentFolder>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("shareId", entry.shareId)
                    put("path", entry.path)
                    put("label", entry.label)
                    put("openedAt", entry.openedAt)
                },
            )
        }
        return array.toString()
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    private suspend fun writeProfiles(profiles: List<ShareProfile>) {
        val array = JSONArray()
        profiles.forEach { array.put(encodeProfile(it)) }
        store.edit { prefs ->
            prefs[KEY_PROFILES] = array.toString()
        }
    }

    private fun readProfiles(prefs: Preferences): List<ShareProfile> {
        val stored = prefs[KEY_PROFILES]
        return if (stored != null) {
            decodeProfiles(stored)
        } else {
            legacyProfile(prefs)?.let(::listOf).orEmpty()
        }
    }

    private fun encodeProfile(profile: ShareProfile): JSONObject = JSONObject().apply {
        put("id", profile.id)
        put("label", profile.label)
        put("host", profile.connection.host)
        put("share", profile.connection.share)
        put("username", profile.connection.username)
        put("domain", profile.connection.domain)
        put("guest", profile.connection.guest)
        if (!profile.connection.guest && profile.connection.password.isNotEmpty()) {
            put("password", CredentialCipher.encrypt(profile.connection.password))
        }
    }

    private fun decodeRecent(json: String?): List<RecentFolder> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val shareId = obj.optString("shareId")
                    val path = obj.optString("path")
                    if (shareId.isBlank() || path.isBlank()) continue
                    add(
                        RecentFolder(
                            shareId = shareId,
                            path = path,
                            label = obj.optString("label"),
                            openedAt = obj.optLong("openedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeProfiles(json: String): List<ShareProfile> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val host = obj.optString("host")
                val share = obj.optString("share")
                if (host.isBlank() || share.isBlank()) continue
                add(
                    ShareProfile(
                        id = id,
                        label = obj.optString("label"),
                        connection = SmbConnection(
                            host = host,
                            share = share,
                            username = obj.optString("username"),
                            domain = obj.optString("domain"),
                            guest = obj.optBoolean("guest", false),
                            password = obj.optString("password")
                                .takeIf { it.isNotEmpty() }
                                ?.let(::decryptOrEmpty)
                                .orEmpty(),
                        ),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    /** The pre-multi-share single connection, if the user configured one. */
    private fun legacyProfile(prefs: Preferences): ShareProfile? {
        val host = prefs[KEY_LEGACY_HOST]?.takeIf { it.isNotBlank() } ?: return null
        val share = prefs[KEY_LEGACY_SHARE]?.takeIf { it.isNotBlank() } ?: return null
        return ShareProfile(
            id = LEGACY_ID,
            label = share,
            connection = SmbConnection(
                host = host,
                share = share,
                username = prefs[KEY_LEGACY_USERNAME].orEmpty(),
                password = prefs[KEY_LEGACY_PASSWORD]?.let(::decryptOrEmpty).orEmpty(),
                domain = prefs[KEY_LEGACY_DOMAIN].orEmpty(),
                guest = prefs[KEY_LEGACY_GUEST] ?: false,
            ),
        )
    }

    private fun decryptOrEmpty(blob: String): String =
        runCatching { CredentialCipher.decrypt(blob) }.getOrDefault("")

    private companion object {
        const val LEGACY_ID = "legacy"
        const val MAX_RECENT = 8

        fun archiveKey(shareId: String, path: String): String = "$shareId|$path"

        val KEY_PROFILES = stringPreferencesKey("profiles")
        val KEY_SORT_ORDER = stringPreferencesKey("sortOrder")
        val KEY_GROUP_BY = stringPreferencesKey("groupBy")
        val KEY_PHOTO_FILTER = stringPreferencesKey("photoFilter")
        val KEY_GRID_COLUMNS = stringPreferencesKey("gridColumns")
        val KEY_THUMBNAIL_SHAPE = stringPreferencesKey("thumbnailShape")
        val KEY_ARCHIVED_FOLDERS = stringSetPreferencesKey("archivedFolders")
        val KEY_HIDE_ARCHIVED = booleanPreferencesKey("hideArchivedFolders")
        val KEY_THEME_MODE = stringPreferencesKey("themeMode")
        val KEY_ACCENT = stringPreferencesKey("accent")
        val KEY_RECENT_FOLDERS = stringPreferencesKey("recentFolders")
        val KEY_THUMBNAIL_LIMIT_MB = intPreferencesKey("thumbnailLimitMb")
        val KEY_FOLDER_VIEWS = stringPreferencesKey("folderViewPrefs")
        val KEY_RETHINK_ENABLED = booleanPreferencesKey("rethinkEnabled")
        val KEY_RETHINK_WG_IDS = stringPreferencesKey("rethinkWgIds")
        val KEY_RETHINK_ACTIVE = booleanPreferencesKey("rethinkActive")

        val KEY_LEGACY_HOST = stringPreferencesKey("host")
        val KEY_LEGACY_SHARE = stringPreferencesKey("share")
        val KEY_LEGACY_USERNAME = stringPreferencesKey("username")
        val KEY_LEGACY_DOMAIN = stringPreferencesKey("domain")
        val KEY_LEGACY_PASSWORD = stringPreferencesKey("password")
        val KEY_LEGACY_GUEST = booleanPreferencesKey("guest")
    }
}
