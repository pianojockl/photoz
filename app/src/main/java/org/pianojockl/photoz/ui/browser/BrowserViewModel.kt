package org.pianojockl.photoz.ui.browser

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.settings.SortOrder
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.toSmbFailure
import java.io.File

data class BrowserState(
    val path: SmbPath = SmbPath.Root,
    val stack: List<SmbPath> = listOf(SmbPath.Root),
    val shareLabel: String = "",
    val loading: Boolean = true,
    val folders: List<SmbEntry> = emptyList(),
    val photos: List<SmbEntry> = emptyList(),
    val reviews: Map<String, PhotoState> = emptyMap(),
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val error: String? = null,
) {
    val canGoUp: Boolean get() = stack.size > 1
}

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(
    private val container: AppContainer,
    private val shareId: String,
) : ViewModel() {

    private val settings = container.settings
    private val clients = container.smbClients

    private val stack = MutableStateFlow(listOf(SmbPath.Root))
    private val refreshTick = MutableStateFlow(0)

    @Volatile
    private var profile: ShareProfile? = null

    @Volatile
    private var loader: ThumbnailLoader? = null

    @Volatile
    private var fullLoader: FullImageLoader? = null

    @Volatile
    private var exifLoader: ExifLoader? = null

    @Volatile
    private var loaderConnection: SmbConnection? = null

    private val _viewerIndex = MutableStateFlow<Int?>(null)
    val viewerIndex: StateFlow<Int?> = _viewerIndex.asStateFlow()

    private val folderStates = stack.flatMapLatest { paths ->
        container.photos.observeFolder(shareId, paths.last().value)
    }

    // Network listings and review updates are kept separate so rating or
    // viewing a photo does not re-list the directory.
    private val listing: Flow<BrowserState> = combine(
        settings.profiles,
        settings.sortOrder,
        stack,
        refreshTick,
    ) { profiles, sortOrder, paths, _ ->
        Request(
            profile = profiles.firstOrNull { it.id == shareId },
            sortOrder = sortOrder,
            paths = paths,
        )
    }.flatMapLatest { request ->
        flow { emit(load(request)) }
    }

    val state: StateFlow<BrowserState> = combine(listing, folderStates) { browser, reviews ->
        browser.copy(reviews = reviews)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserState(),
    )

    /** Loads (or reuses) the cached preview for one photo. */
    suspend fun thumbnail(entry: SmbEntry): Bitmap? = loader?.load(entry)

    /** Loads the (downscaled) full-resolution image for one photo. */
    suspend fun fullImage(entry: SmbEntry): Bitmap? = fullLoader?.load(entry)

    suspend fun exif(entry: SmbEntry): PhotoExif? = exifLoader?.load(entry)

    /** Copies the original bytes to the cache for sharing. */
    suspend fun prepareShare(entry: SmbEntry): File? {
        val current = profile ?: return null
        return container.shares.prepare(current.connection, shareId, entry)
    }

    fun markShared(entry: SmbEntry) {
        viewModelScope.launch {
            container.photos.markShared(shareId, entry)
        }
    }

    fun setRating(entry: SmbEntry, rating: Rating) {
        viewModelScope.launch {
            container.photos.setRating(shareId, entry, rating)
        }
    }

    fun openViewer(index: Int) {
        _viewerIndex.value = index
    }

    fun closeViewer() {
        _viewerIndex.value = null
    }

    fun setViewerPage(index: Int) {
        _viewerIndex.value = index
        val entry = state.value.photos.getOrNull(index) ?: return
        viewModelScope.launch {
            container.photos.markViewed(shareId, entry)
        }
    }

    fun open(path: SmbPath) {
        if (path == stack.value.last()) return
        stack.update { it + path }
    }

    fun up() {
        stack.update { if (it.size > 1) it.dropLast(1) else it }
    }

    fun jumpTo(index: Int) {
        stack.update { it.take((index + 1).coerceIn(1, it.size)) }
    }

    fun refresh() {
        refreshTick.update { it + 1 }
    }

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch {
            settings.setSortOrder(order)
        }
    }

    private suspend fun load(request: Request): BrowserState {
        val path = request.paths.last()
        val currentProfile = request.profile
            ?: return BrowserState(
                path = path,
                stack = request.paths,
                loading = false,
                sortOrder = request.sortOrder,
                error = "This share no longer exists.",
            )

        profile = currentProfile
        return try {
            val entries = withContext(Dispatchers.IO) {
                loaderFor(currentProfile.connection)
                clients.session(currentProfile.connection).list(path)
            }
            BrowserState(
                path = path,
                stack = request.paths,
                shareLabel = currentProfile.displayLabel,
                loading = false,
                folders = sortEntries(entries.filter { it.isDirectory }, request.sortOrder),
                photos = sortEntries(entries.filter { it.isPhoto }, request.sortOrder),
                sortOrder = request.sortOrder,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BrowserState(
                path = path,
                stack = request.paths,
                shareLabel = currentProfile.displayLabel,
                loading = false,
                sortOrder = request.sortOrder,
                error = e.toSmbFailure().message,
            )
        }
    }

    @Synchronized
    private fun loaderFor(connection: SmbConnection): ThumbnailLoader {
        val existing = loader
        if (existing != null && loaderConnection == connection) return existing
        return container.thumbnails(shareId, connection).also {
            loader = it
            fullLoader = container.fullImages(shareId, connection)
            exifLoader = container.exif(connection)
            loaderConnection = connection
        }
    }

    private fun sortEntries(entries: List<SmbEntry>, order: SortOrder): List<SmbEntry> {
        val byName = Comparator<SmbEntry> { a, b ->
            String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name)
        }
        val comparator: Comparator<SmbEntry> = when (order) {
            SortOrder.NAME_ASC -> byName
            SortOrder.NAME_DESC -> byName.reversed()
            SortOrder.DATE_NEWEST -> compareByDescending<SmbEntry> { it.modifiedAt }.then(byName)
            SortOrder.DATE_OLDEST -> compareBy<SmbEntry> { it.modifiedAt }.then(byName)
        }
        return entries.sortedWith(comparator)
    }

    private data class Request(
        val profile: ShareProfile?,
        val sortOrder: SortOrder,
        val paths: List<SmbPath>,
    )
}
