package org.pianojockl.sift.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.pianojockl.sift.data.db.FolderCoverEntity
import org.pianojockl.sift.data.db.Rating
import org.pianojockl.sift.data.repo.CoverStore
import org.pianojockl.sift.data.repo.PhotoStore
import org.pianojockl.sift.data.repo.RatingRecord
import org.pianojockl.sift.data.settings.AppAccent
import org.pianojockl.sift.data.settings.AppThemeMode
import org.pianojockl.sift.data.settings.BackupPrefs
import org.pianojockl.sift.data.settings.FolderViewPrefs
import org.pianojockl.sift.data.settings.GridColumns
import org.pianojockl.sift.data.settings.GroupBy
import org.pianojockl.sift.data.settings.PhotoFilter
import org.pianojockl.sift.data.settings.RecentFolder
import org.pianojockl.sift.data.settings.SettingsRepository
import org.pianojockl.sift.data.settings.ShareProfile
import org.pianojockl.sift.data.settings.SortOrder
import org.pianojockl.sift.data.settings.ThumbnailShape
import org.pianojockl.sift.data.smb.SmbConnection
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Thrown when a backup uses encrypted share passwords but none/wrong passphrase was given. */
class BackupPassphraseException(message: String) : Exception(message)

/** Summary shown before restoring a backup. */
data class BackupInfo(
    val version: Int,
    val exportedAt: Long,
    val profiles: Int,
    val ratings: Int,
    val covers: Int,
    val hasEncryptedPasswords: Boolean,
)

/**
 * Exports and restores user configuration as a JSON file through SAF:
 * appearance/preferences, per-folder view memory, share profiles (passwords
 * optionally encrypted with a passphrase), ratings, folder covers and recent
 * folders. Offline files and cached previews are not part of the backup.
 */
class ConfigBackup(
    private val context: Context,
    private val settings: SettingsRepository,
    private val photos: PhotoStore,
    private val covers: CoverStore,
) {

    suspend fun export(uri: Uri, passphrase: String? = null) = withContext(Dispatchers.IO) {
        val prefs = settings.exportPrefs()
        val profiles = settings.profiles.first()
        val ratings = photos.allRatings()
        val coverList = covers.all()

        val payload = JSONObject().apply {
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

        if (!passphrase.isNullOrEmpty()) {
            val credentials = JSONObject()
            profiles.forEach { profile ->
                if (!profile.connection.guest && profile.connection.password.isNotEmpty()) {
                    credentials.put(profile.id, profile.connection.password)
                }
            }
            if (credentials.length() > 0) {
                val encrypted = encryptCredentials(credentials.toString(), passphrase)
                payload.put("passwordsEncrypted", true)
                payload.put("iterations", ITERATIONS)
                payload.put("salt", encrypted.first)
                payload.put("credentials", encrypted.second)
            }
        }

        val payloadString = payload.toString()
        val root = JSONObject().apply {
            put("app", "sift")
            put("version", 2)
            put("exportedAt", System.currentTimeMillis())
            put("checksum", sha256(payloadString))
            put("payload", payload)
        }

        val resolver = context.contentResolver
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Could not open backup file for writing")
    }

    suspend fun inspect(uri: Uri): BackupInfo = withContext(Dispatchers.IO) {
        val (root, payload) = readBackup(uri)
        BackupInfo(
            version = root.optInt("version", 1),
            exportedAt = root.optLong("exportedAt", 0L),
            profiles = payload.optJSONArray("profiles")?.length() ?: 0,
            ratings = payload.optJSONArray("ratings")?.length() ?: 0,
            covers = payload.optJSONArray("covers")?.length() ?: 0,
            hasEncryptedPasswords = payload.optBoolean("passwordsEncrypted", false),
        )
    }

    suspend fun import(uri: Uri, passphrase: String? = null) = withContext(Dispatchers.IO) {
        val (_, payload) = readBackup(uri)

        val credentials: JSONObject? = if (payload.optBoolean("passwordsEncrypted", false)) {
            val password = passphrase?.takeIf { it.isNotEmpty() }
                ?: throw BackupPassphraseException("Passphrase required")
            val salt = Base64.decode(payload.optString("salt"), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.optString("credentials"), Base64.NO_WRAP)
            val iterations = payload.optInt("iterations", ITERATIONS)
            runCatching { JSONObject(decryptCredentials(cipherBytes, salt, iterations, password)) }
                .getOrElse { throw BackupPassphraseException("Wrong passphrase") }
        } else {
            null
        }

        payload.optJSONObject("prefs")?.let { settings.importPrefs(decodePrefs(it)) }

        val existing = settings.profiles.first().associateBy { it.id }
        payload.optJSONArray("profiles")?.let { array ->
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val host = obj.optString("host")
                val share = obj.optString("share")
                if (host.isBlank() || share.isBlank()) continue
                val password = credentials
                    ?.takeIf { it.has(id) && !obj.optBoolean("guest", false) }
                    ?.optString(id)
                    ?.takeIf { it.isNotEmpty() }
                    ?: existing[id]?.connection?.password.orEmpty()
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
        payload.optJSONArray("ratings")?.let { array ->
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
        payload.optJSONArray("covers")?.let { array ->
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

    /** Returns (root, payload), supporting v1 files where data lived at root level. */
    private fun readBackup(uri: Uri): Pair<JSONObject, JSONObject> {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().decodeToString()
        } ?: error("Could not open backup file")
        val root = JSONObject(text)
        require(root.optString("app") == "sift") { "Not a Sift backup file" }
        val version = root.optInt("version", 1)
        require(version <= 2) { "Unsupported backup version" }
        val payload = root.optJSONObject("payload")
        if (payload != null) {
            val checksum = root.optString("checksum")
            if (checksum.isNotEmpty() && sha256(payload.toString()) != checksum) {
                error("Backup checksum mismatch")
            }
            return root to payload
        }
        return root to root
    }

    private fun encryptCredentials(plaintext: String, passphrase: String): Pair<String, String> {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(salt, Base64.NO_WRAP) to
            Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
    }

    private fun decryptCredentials(
        cipherBytes: ByteArray,
        salt: ByteArray,
        iterations: Int,
        passphrase: String,
    ): String {
        require(cipherBytes.size > 12) { "Invalid encrypted payload" }
        val iv = cipherBytes.copyOfRange(0, 12)
        val data = cipherBytes.copyOfRange(12, cipherBytes.size)
        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val decrypted = cipher.doFinal(data)
        return decrypted.toString(Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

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
        put("rethinkEnabled", prefs.rethinkEnabled)
        put("rethinkWgIds", prefs.rethinkWgIds)
        put("folderViewPrefs", JSONObject().apply {
            prefs.folderViewPrefs.forEach { (key, value) ->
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
        })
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
            folderViewPrefs = decodeFolderViews(obj.optJSONObject("folderViewPrefs")),
            rethinkEnabled = obj.optBoolean("rethinkEnabled", false),
            rethinkWgIds = obj.optString("rethinkWgIds"),
        )
    }

    private fun decodeFolderViews(obj: JSONObject?): Map<String, FolderViewPrefs> {
        if (obj == null) return emptyMap()
        val result = mutableMapOf<String, FolderViewPrefs>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = obj.optJSONObject(key) ?: continue
            result[key] = FolderViewPrefs(
                sortOrder = SortOrder.fromStorage(item.optString("sortOrder")),
                groupBy = GroupBy.fromStorage(item.optString("groupBy")),
                gridColumns = GridColumns.fromStorage(item.optString("gridColumns")),
                thumbnailShape = ThumbnailShape.fromStorage(item.optString("thumbnailShape")),
            )
        }
        return result
    }

    private companion object {
        const val ITERATIONS = 120_000
    }
}
