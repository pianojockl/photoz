package org.pianojockl.photoz.ui.smart

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import java.io.File

/** Backs the home smart lists (keepers / rejects of one share). */
class SmartListViewModel(
    private val container: AppContainer,
    private val shareId: String,
    val rating: Rating,
) : ViewModel() {

    @Volatile
    private var profile: ShareProfile? = null
    @Volatile
    private var thumbnails: ThumbnailLoader? = null
    @Volatile
    private var fullImages: FullImageLoader? = null
    @Volatile
    private var exifLoader: ExifLoader? = null

    val entries: StateFlow<List<SmbEntry>> =
        container.photos.observeByRating(shareId, rating)
            .map { rows ->
                rows.map {
                    SmbEntry(
                        path = SmbPath.parse(it.path),
                        name = it.name,
                        isDirectory = false,
                        sizeBytes = it.sizeBytes,
                        modifiedAt = it.modifiedAt,
                    )
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    val reviews: StateFlow<Map<String, PhotoState>> =
        container.photos.observeByRating(shareId, rating)
            .map { rows ->
                rows.associate { it.path to PhotoState(it.status, it.rating) }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    val shareLabel: StateFlow<String> =
        container.settings.profiles
            .map { profiles -> profiles.firstOrNull { it.id == shareId }?.displayLabel.orEmpty() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = "",
            )

    init {
        viewModelScope.launch {
            val current = container.settings.profile(shareId) ?: return@launch
            profile = current
            thumbnails = container.thumbnails(shareId, current.connection)
            fullImages = container.fullImages(shareId, current.connection)
            exifLoader = container.exif(shareId, current.connection)
        }
    }

    suspend fun loadThumbnail(entry: SmbEntry): Bitmap? = thumbnails?.load(entry)

    suspend fun loadFullImage(entry: SmbEntry): Bitmap? = fullImages?.load(entry)

    suspend fun loadExif(entry: SmbEntry): PhotoExif? = exifLoader?.load(entry)

    suspend fun prepareShare(entry: SmbEntry): File? {
        val current = profile ?: return null
        return container.shares.prepare(current.connection, shareId, entry)
    }

    fun setRating(entry: SmbEntry, rating: Rating) {
        viewModelScope.launch { container.photos.setRating(shareId, entry, rating) }
    }

    fun setCover(entry: SmbEntry) {
        viewModelScope.launch { container.covers.set(shareId, entry) }
    }

    fun clearCover(entry: SmbEntry) {
        val folder = entry.path.parent()?.value ?: "/"
        viewModelScope.launch { container.covers.clear(shareId, folder) }
    }
}
