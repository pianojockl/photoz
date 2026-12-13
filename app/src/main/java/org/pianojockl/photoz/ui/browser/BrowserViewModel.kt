package org.pianojockl.photoz.ui.browser

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
import org.pianojockl.photoz.data.db.PhotoExifEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.settings.GroupBy
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.settings.SortOrder
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.toSmbFailure
import java.io.File

data class IndexState(
    val folder: String? = null,
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val error: String? = null,
) {
    val complete: Boolean get() = total > 0 && done >= total
}

data class BrowserState(
    val path: SmbPath = SmbPath.Root,
    val stack: List<SmbPath> = listOf(SmbPath.Root),
    val shareLabel: String = "",
    val loading: Boolean = true,
    val folders: List<SmbEntry> = emptyList(),
    val photos: List<SmbEntry> = emptyList(),
    val reviews: Map<String, PhotoState> = emptyMap(),
    val exif: Map<String, PhotoExifEntity> = emptyMap(),
    val groupBy: GroupBy = GroupBy.NONE,
    val index: IndexState = IndexState(),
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
    private val indexState = MutableStateFlow(IndexState())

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

    private var indexJob: Job? = null

    private val _viewerIndex = MutableStateFlow<Int?>(null)
    val viewerIndex: StateFlow<Int?> = _viewerIndex.asStateFlow()

    private val folderStates = stack.flatMapLatest { paths ->
        container.photos.observeFolder(shareId, paths.last().value)
    }

    private val exifStates = stack.flatMapLatest { paths ->
        container.exifIndex.observeFolder(shareId, paths.last().value)
    }

    // Network listings and local state are kept separate so rating, viewing or
    // indexing never triggers an SMB directory listing.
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

    val state: StateFlow<BrowserState> = combine(
        listing,
        folderStates,
        exifStates,
        settings.groupBy,
        indexState,
    ) { browser, reviews, exif, groupBy, index ->
        browser.copy(
            reviews = reviews,
            exif = exif,
            groupBy = groupBy,
            index = index,
        )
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

    fun setGroupBy(groupBy: GroupBy) {
        viewModelScope.launch {
            settings.setGroupBy(groupBy)
        }
        if (groupBy == GroupBy.NONE) return
        val browser = state.value
        if (browser.index.folder != browser.path.value || !browser.index.complete) {
            if (!browser.index.running) indexFolder()
        }
    }

    fun indexFolder() {
        val browser = state.value
        val photos = browser.photos
        val connection = profile?.connection ?: return
        if (photos.isEmpty()) return

        indexJob?.cancel()
        indexJob = viewModelScope.launch {
            val folder = browser.path.value
            indexState.value = IndexState(folder = folder, running = true, total = photos.size)
            try {
                val exifLoader = container.exif(connection)
                val existing = container.exifIndex.findFolder(shareId, folder)
                var done = 0
                val batch = ArrayList<PhotoExifEntity>(BATCH_SIZE)

                for (entry in photos) {
                    ensureActive()
                    val cached = existing[entry.path.value]
                    if (cached != null &&
                        cached.sizeBytes == entry.sizeBytes &&
                        cached.modifiedAt == entry.modifiedAt
                    ) {
                        done++
                        if (done % PROGRESS_STEP == 0) {
                            indexState.update { it.copy(done = done) }
                        }
                        continue
                    }

                    val exif = runCatching { exifLoader.load(entry) }.getOrNull()
                    batch += entry.toExifEntity(shareId, exif)
                    done++
                    if (batch.size >= BATCH_SIZE) {
                        container.exifIndex.upsert(batch.toList())
                        batch.clear()
                    }
                    if (done % PROGRESS_STEP == 0 || done == photos.size) {
                        indexState.update { it.copy(done = done) }
                    }
                }

                if (batch.isNotEmpty()) container.exifIndex.upsert(batch.toList())
                indexState.value = IndexState(
                    folder = folder,
                    running = false,
                    done = photos.size,
                    total = photos.size,
                )
            } catch (e: CancellationException) {
                indexState.update { it.copy(running = false) }
                throw e
            } catch (e: Exception) {
                indexState.update {
                    it.copy(running = false, error = e.message ?: "Indexing failed")
                }
            }
        }
    }

    fun cancelIndex() {
        indexJob?.cancel()
        indexState.update { it.copy(running = false) }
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
            val photos = sortEntries(entries.filter { it.isPhoto }, request.sortOrder)

            val indexed = container.exifIndex.countFolder(shareId, path.value)
            val current = indexState.value
            if (current.folder != path.value) {
                indexJob?.cancel()
                indexState.value = IndexState(
                    folder = path.value,
                    done = minOf(indexed, photos.size),
                    total = photos.size,
                )
            } else if (!current.running) {
                indexState.value = current.copy(
                    done = minOf(indexed, photos.size),
                    total = photos.size,
                )
            }

            BrowserState(
                path = path,
                stack = request.paths,
                shareLabel = currentProfile.displayLabel,
                loading = false,
                folders = sortEntries(entries.filter { it.isDirectory }, request.sortOrder),
                photos = photos,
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

    private fun SmbEntry.toExifEntity(shareId: String, exif: PhotoExif?): PhotoExifEntity =
        PhotoExifEntity(
            shareId = shareId,
            path = path.value,
            folder = path.parent()?.value ?: "/",
            sizeBytes = sizeBytes,
            modifiedAt = modifiedAt,
            iso = exif?.isoValue,
            aperture = exif?.apertureValue,
            shutter = exif?.shutterSeconds,
            focalLength = exif?.focalLengthMm,
            lens = exif?.lens?.takeIf { it.isNotBlank() },
            takenAt = exif?.takenAt,
            camera = exif?.model ?: exif?.make,
            afType = exif?.afType,
            gps = exif?.hasGps == true,
            indexedAt = System.currentTimeMillis(),
        )

    private data class Request(
        val profile: ShareProfile?,
        val sortOrder: SortOrder,
        val paths: List<SmbPath>,
    )

    private companion object {
        const val BATCH_SIZE = 8
        const val PROGRESS_STEP = 4
    }
}
