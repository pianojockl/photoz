package org.pianojockl.photoz.ui.browser

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.PhotoExifEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.ExifLoader
import org.pianojockl.photoz.data.media.FullImageLoader
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.data.repo.toExifEntity
import org.pianojockl.photoz.data.settings.FolderViewPrefs
import org.pianojockl.photoz.data.settings.GridColumns
import org.pianojockl.photoz.data.settings.GroupBy
import org.pianojockl.photoz.data.settings.PhotoFilter
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.settings.SortOrder
import org.pianojockl.photoz.data.settings.ThumbnailShape
import org.pianojockl.photoz.data.settings.matches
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

sealed interface BrowserEvent {
    data object PinLimitReached : BrowserEvent

    data class Exported(val exported: Int, val failed: Int) : BrowserEvent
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
    val filter: PhotoFilter = PhotoFilter.ALL,
    val columns: GridColumns = GridColumns.AUTO,
    val thumbnailShape: ThumbnailShape = ThumbnailShape.SQUARE,
    val index: IndexState = IndexState(),
    val offline: OfflineFolderEntity? = null,
    val offlineFolders: Map<String, OfflineFolderEntity> = emptyMap(),
    val indexedFolders: Set<String> = emptySet(),
    val covers: Map<String, FolderCoverEntity> = emptyMap(),
    val archivedPaths: Set<String> = emptySet(),
    val hideArchived: Boolean = false,
    val pinnedPaths: Set<String> = emptySet(),
    val selection: Set<String> = emptySet(),
    val folderSelection: Set<String> = emptySet(),
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val error: String? = null,
) {
    val canGoUp: Boolean get() = stack.size > 1
    val isPinned: Boolean get() = path.value in pinnedPaths
    val selecting: Boolean get() = selection.isNotEmpty()
    val selectingFolders: Boolean get() = folderSelection.isNotEmpty()

    /** Photos remaining after applying the current review filter. */
    val visiblePhotos: List<SmbEntry>
        get() = if (filter == PhotoFilter.ALL) {
            photos
        } else {
            photos.filter { filter.matches(reviews[it.path.value]) }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(
    private val container: AppContainer,
    private val shareId: String,
    initialPath: SmbPath = SmbPath.Root,
    private val forceOffline: Boolean = false,
) : ViewModel() {

    private val settings = container.settings
    private val clients = container.smbClients

    private val initialStack = if (forceOffline) {
        listOf(initialPath)
    } else {
        initialPath.walk().toList().asReversed()
    }
    private val stack = MutableStateFlow(initialStack)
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
    private val listingCache = mutableMapOf<String, List<SmbEntry>>()

    private val _viewerIndex = MutableStateFlow<Int?>(null)
    val viewerIndex: StateFlow<Int?> = _viewerIndex.asStateFlow()

    /**
     * The photo list the viewer is paging through. Frozen when the viewer
     * opens so rating or filtering cannot shift the pager under your finger.
     */
    private val _viewerPhotos = MutableStateFlow<List<SmbEntry>>(emptyList())
    val viewerPhotos: StateFlow<List<SmbEntry>> = _viewerPhotos.asStateFlow()

    /** Photo the grid should scroll to after the viewer closes. */
    private val _scrollTarget = MutableStateFlow<String?>(null)
    val scrollTarget: StateFlow<String?> = _scrollTarget.asStateFlow()
    private var lastViewedPath: String? = null

    /** Photo paths currently selected in the grid (multi-select mode). */
    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    /** Folder paths currently selected in the grid (multi-select mode). */
    private val _folderSelection = MutableStateFlow<Set<String>>(emptySet())
    val folderSelection: StateFlow<Set<String>> = _folderSelection.asStateFlow()

    private val _events = MutableSharedFlow<BrowserEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<BrowserEvent> = _events

    private sealed interface UndoAction {
        data class Ratings(val entries: List<SmbEntry>, val previous: Map<String, Rating>) : UndoAction
        data class Folders(val previous: Map<String, Boolean>) : UndoAction
    }

    private var lastUndo: UndoAction? = null

    private val folderStates = stack.flatMapLatest { paths ->
        container.photos.observeFolder(shareId, paths.last().value)
    }

    private val exifStates = stack.flatMapLatest { paths ->
        container.exifIndex.observeFolder(shareId, paths.last().value)
    }

    private val offlineState = stack.flatMapLatest { paths ->
        container.workspaces.observeOffline(shareId, paths.last().value)
    }

    private val pinnedPaths = container.workspaces.observePinned().map { pinned ->
        pinned.filter { it.shareId == shareId }.mapTo(HashSet()) { it.path }
    }

    /** Offline records for every folder of this share, keyed by folder path. */
    private val offlineFolders = container.workspaces.observeOfflineAll().map { folders ->
        folders.filter { it.shareId == shareId }.associateBy { it.path }
    }

    /** Paths of this share's folders that currently have an EXIF index. */
    private val indexedFolders = container.exifIndex.observeFolderCounts(shareId).map { counts ->
        counts.filterValues { it > 0 }.keys
    }

    /** User-chosen folder covers keyed by folder path. */
    private val covers = container.covers.observeShare(shareId)

    @Volatile
    private var lastRecordedPath: String? = null

    /** Per-folder view choices override the global defaults when present. */
    private val currentFolderPrefs: Flow<FolderViewPrefs?> = stack.flatMapLatest { paths ->
        val key = "$shareId|${paths.last().value}"
        settings.folderViewPrefs.map { it[key] }
    }

    // Network listings and local state are kept separate so rating, viewing,
    // filtering or indexing never triggers an SMB directory listing.
    private val listing: Flow<BrowserState> = combine(
        settings.profiles,
        settings.sortOrder,
        stack,
        refreshTick,
        currentFolderPrefs,
    ) { profiles, sortOrder, paths, _, folderPrefs ->
        Request(
            profile = profiles.firstOrNull { it.id == shareId },
            sortOrder = folderPrefs?.sortOrder ?: sortOrder,
            paths = paths,
        )
    }.flatMapLatest { request ->
        flow { emit(load(request)) }
    }

    private data class ViewPrefs(
        val groupBy: GroupBy,
        val filter: PhotoFilter,
        val columns: GridColumns,
        val thumbnailShape: ThumbnailShape,
        val archived: Set<String>,
        val hideArchived: Boolean,
    )

    /** Archived folder paths for this share, decoded from "shareId|path". */
    private val archivedPaths: Flow<Set<String>> = settings.archivedFolders.map { keys ->
        keys.mapNotNullTo(HashSet()) { key ->
            val separator = key.indexOf('|')
            if (separator <= 0 || key.substring(0, separator) != shareId) return@mapNotNullTo null
            key.substring(separator + 1)
        }
    }

    private val viewPrefs: Flow<ViewPrefs> = combine(
        settings.groupBy,
        settings.photoFilter,
        settings.gridColumns,
        settings.thumbnailShape,
        combine(archivedPaths, settings.hideArchivedFolders, currentFolderPrefs) { archived, hide, folder ->
            Triple(archived, hide, folder)
        },
    ) { groupBy, filter, columns, shape, extra ->
        val folder = extra.third
        ViewPrefs(
            groupBy = folder?.groupBy ?: groupBy,
            filter = filter,
            columns = folder?.gridColumns ?: columns,
            thumbnailShape = folder?.thumbnailShape ?: shape,
            archived = extra.first,
            hideArchived = extra.second,
        )
    }

    private val base: Flow<BrowserState> = combine(
        listing,
        folderStates,
        exifStates,
        viewPrefs,
        covers,
    ) { browser, reviews, exif, prefs, coversMap ->
        browser.copy(
            reviews = reviews,
            exif = exif,
            groupBy = prefs.groupBy,
            filter = prefs.filter,
            columns = prefs.columns,
            thumbnailShape = prefs.thumbnailShape,
            archivedPaths = prefs.archived,
            hideArchived = prefs.hideArchived,
            covers = coversMap,
            folders = orderFolders(browser.folders, prefs.archived, prefs.hideArchived),
        )
    }

    private data class LocalState(
        val offline: OfflineFolderEntity? = null,
        val offlineFolders: Map<String, OfflineFolderEntity> = emptyMap(),
        val indexedFolders: Set<String> = emptySet(),
        val pinned: Set<String> = emptySet(),
        val selection: Set<String> = emptySet(),
        val folderSelection: Set<String> = emptySet(),
    )

    private val localState: Flow<LocalState> = combine(
        offlineState,
        offlineFolders,
        indexedFolders,
        pinnedPaths,
        combine(_selection, _folderSelection) { photos, folders -> photos to folders },
    ) { offline, folders, indexed, pinned, selections ->
        LocalState(
            offline = offline,
            offlineFolders = folders,
            indexedFolders = indexed,
            pinned = pinned,
            selection = selections.first,
            folderSelection = selections.second,
        )
    }

    val state: StateFlow<BrowserState> = combine(
        base,
        indexState,
        localState,
    ) { browser, index, local ->
        browser.copy(
            index = index,
            offline = local.offline,
            offlineFolders = local.offlineFolders,
            indexedFolders = local.indexedFolders,
            pinnedPaths = local.pinned,
            selection = local.selection,
            folderSelection = local.folderSelection,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserState(path = initialPath, stack = initialStack),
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

    fun setRating(entry: SmbEntry, rating: Rating) {
        viewModelScope.launch {
            container.photos.setRating(shareId, entry, rating)
        }
    }

    fun setFilter(filter: PhotoFilter) {
        clearSelection()
        clearFolderSelection()
        viewModelScope.launch {
            settings.setPhotoFilter(filter)
        }
    }

    private fun rememberFolderView(update: (FolderViewPrefs) -> FolderViewPrefs) {
        val browser = state.value
        val current = FolderViewPrefs(
            sortOrder = browser.sortOrder,
            groupBy = browser.groupBy,
            gridColumns = browser.columns,
            thumbnailShape = browser.thumbnailShape,
        )
        val folder = browser.path.value
        viewModelScope.launch {
            settings.setFolderViewPrefs(shareId, folder, update(current))
        }
    }

    fun setColumns(columns: GridColumns) {
        rememberFolderView { it.copy(gridColumns = columns) }
        viewModelScope.launch {
            settings.setGridColumns(columns)
        }
    }

    fun setThumbnailShape(shape: ThumbnailShape) {
        rememberFolderView { it.copy(thumbnailShape = shape) }
        viewModelScope.launch {
            settings.setThumbnailShape(shape)
        }
        if (shape != ThumbnailShape.MIXED) return
        val browser = state.value
        if (browser.index.folder != browser.path.value || !browser.index.complete) {
            if (!browser.index.running) indexFolder()
        }
    }

    fun toggleSelection(entry: SmbEntry) {
        _folderSelection.value = emptySet()
        val key = entry.path.value
        _selection.update { selected ->
            if (key in selected) selected - key else selected + key
        }
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun toggleSelectAll() {
        _folderSelection.value = emptySet()
        val visible = state.value.visiblePhotos
        _selection.value = if (visible.isNotEmpty() &&
            visible.all { it.path.value in _selection.value }
        ) {
            emptySet()
        } else {
            visible.mapTo(HashSet()) { it.path.value }
        }
    }

    fun toggleFolderSelection(entry: SmbEntry) {
        _selection.value = emptySet()
        val key = entry.path.value
        _folderSelection.update { selected ->
            if (key in selected) selected - key else selected + key
        }
    }

    fun clearFolderSelection() {
        _folderSelection.value = emptySet()
    }

    fun toggleSelectAllFolders() {
        _selection.value = emptySet()
        val folders = state.value.folders
        _folderSelection.value = if (folders.isNotEmpty() &&
            folders.all { it.path.value in _folderSelection.value }
        ) {
            emptySet()
        } else {
            folders.mapTo(HashSet()) { it.path.value }
        }
    }

    /** Archives or unarchives several folders in one preferences write. */
    fun archiveFolders(entries: List<SmbEntry>, archived: Boolean) {
        if (entries.isEmpty()) return
        val previous = entries.associate { entry ->
            entry.path.value to (entry.path.value in state.value.archivedPaths)
        }
        lastUndo = UndoAction.Folders(previous)
        clearFolderSelection()
        viewModelScope.launch {
            settings.setFoldersArchived(shareId, entries.map { it.path.value }, archived)
        }
    }

    /** Reverts the most recent bulk rating or archive action. */
    fun undoLast() {
        val action = lastUndo ?: return
        lastUndo = null
        viewModelScope.launch(Dispatchers.IO) {
            when (action) {
                is UndoAction.Ratings -> action.entries.forEach { entry ->
                    val previous = action.previous[entry.path.value] ?: Rating.NONE
                    container.photos.setRating(shareId, entry, previous)
                }

                is UndoAction.Folders -> {
                    val toArchive = action.previous.filterValues { it }.keys
                    val toUnarchive = action.previous.filterValues { !it }.keys
                    if (toArchive.isNotEmpty()) {
                        settings.setFoldersArchived(shareId, toArchive, true)
                    }
                    if (toUnarchive.isNotEmpty()) {
                        settings.setFoldersArchived(shareId, toUnarchive, false)
                    }
                }
            }
        }
    }

    fun setCover(entry: SmbEntry) {
        viewModelScope.launch {
            container.covers.set(shareId, entry)
        }
    }

    fun clearCover(entry: SmbEntry) {
        val folder = entry.path.parent()?.value ?: "/"
        clearFolderCover(folder)
    }

    fun clearFolderCover(folder: String) {
        viewModelScope.launch {
            container.covers.clear(shareId, folder)
        }
    }

    /** Applies one rating to every selected photo, remembering how to undo it. */
    fun rateAll(entries: List<SmbEntry>, rating: Rating) {
        if (entries.isEmpty()) return
        val previous = entries.associate { entry ->
            entry.path.value to (state.value.reviews[entry.path.value]?.rating ?: Rating.NONE)
        }
        lastUndo = UndoAction.Ratings(entries, previous)
        viewModelScope.launch(Dispatchers.IO) {
            entries.forEach { entry ->
                container.photos.setRating(shareId, entry, rating)
            }
        }
    }

    /** Copies the selected originals into a user-chosen SAF folder. */
    fun export(entries: List<SmbEntry>, treeUri: Uri) {
        val current = profile ?: return
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val result = container.exporter.export(current.connection, shareId, treeUri, entries)
            _events.emit(BrowserEvent.Exported(result.exported, result.failed))
        }
    }

    fun togglePin() {
        val browser = state.value
        val path = browser.path
        viewModelScope.launch {
            if (browser.isPinned) {
                container.workspaces.unpin(shareId, path.value)
            } else if (container.workspaces.pinnedCount() >= MAX_PINNED) {
                _events.tryEmit(BrowserEvent.PinLimitReached)
            } else {
                val label = path.name.ifEmpty { profile?.displayLabel ?: "Folder" }
                container.workspaces.pin(shareId, path.value, label)
            }
        }
    }

    fun startOffline(mode: OfflineMode, recursive: Boolean) {
        startOfflineFor(state.value.path.value, mode, recursive)
    }

    /** Queues an offline copy for any folder, not just the open one. */
    fun startOfflineFor(folder: String, mode: OfflineMode, recursive: Boolean) {
        viewModelScope.launch {
            container.workspaces.markOffline(
                shareId = shareId,
                path = folder,
                mode = mode,
                state = OfflineState.QUEUED,
                recursive = recursive,
            )
        }
        container.enqueueOffline(shareId, folder, mode, recursive)
    }

    fun cancelOffline() {
        cancelOfflineFor(state.value.path.value)
    }

    fun cancelOfflineFor(folder: String) {
        container.cancelOffline(shareId, folder)
        viewModelScope.launch {
            container.workspaces.markCancelled(shareId, folder)
        }
    }

    fun removeOffline() {
        removeOfflineFor(state.value.path.value)
    }

    fun removeOfflineFor(folder: String) {
        container.cancelOffline(shareId, folder)
        viewModelScope.launch {
            container.offlineFiles.deleteFolder(shareId, folder)
            container.workspaces.deleteOffline(shareId, folder)
        }
    }

    fun setGroupBy(groupBy: GroupBy) {
        clearSelection()
        clearFolderSelection()
        rememberFolderView { it.copy(groupBy = groupBy) }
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
                val currentExifLoader = container.exif(shareId, connection)
                val existing = container.exifIndex.findFolder(shareId, folder)
                var done = 0
                val batch = ArrayList<PhotoExifEntity>(BATCH_SIZE)

                for (entry in photos) {
                    ensureActive()
                    val cached = existing[entry.path.value]
                    if (cached != null &&
                        cached.sizeBytes == entry.sizeBytes &&
                        cached.modifiedAt == entry.modifiedAt &&
                        cached.width != null &&
                        cached.height != null
                    ) {
                        done++
                        if (done % PROGRESS_STEP == 0) {
                            indexState.update { it.copy(done = done) }
                        }
                        continue
                    }

                    val exif = runCatching { currentExifLoader.load(entry) }.getOrNull()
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
        clearFolderSelection()
        val visible = state.value.visiblePhotos
        if (visible.isEmpty()) return
        _viewerPhotos.value = visible
        _viewerIndex.value = index.coerceIn(0, visible.lastIndex)
    }

    fun closeViewer() {
        _viewerIndex.value = null
        _scrollTarget.value = lastViewedPath
    }

    fun consumeScrollTarget() {
        _scrollTarget.value = null
    }

    fun setViewerPage(index: Int, entry: SmbEntry) {
        _viewerIndex.value = index
        lastViewedPath = entry.path.value
    }

    fun open(path: SmbPath) {
        if (path == stack.value.last()) return
        clearSelection()
        clearFolderSelection()
        stack.update { it + path }
    }

    fun up() {
        clearSelection()
        clearFolderSelection()
        stack.update { if (it.size > 1) it.dropLast(1) else it }
    }

    fun jumpTo(index: Int) {
        clearSelection()
        clearFolderSelection()
        stack.update { it.take((index + 1).coerceIn(1, it.size)) }
    }

    fun refresh() {
        synchronized(listingCache) { listingCache.clear() }
        refreshTick.update { it + 1 }
    }

    fun setSortOrder(order: SortOrder) {
        clearSelection()
        clearFolderSelection()
        rememberFolderView { it.copy(sortOrder = order) }
        viewModelScope.launch {
            settings.setSortOrder(order)
        }
    }

    fun setArchived(entry: SmbEntry, archived: Boolean) {
        viewModelScope.launch {
            settings.setFolderArchived(shareId, entry.path.value, archived)
        }
    }

    fun toggleHideArchived() {
        val hide = !state.value.hideArchived
        viewModelScope.launch {
            settings.setHideArchivedFolders(hide)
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
            loaderFor(currentProfile.connection)
            val entries = withContext(Dispatchers.IO) {
                if (forceOffline) {
                    offlineEntries(path.value)
                        ?: throw IllegalStateException("This folder is not available offline.")
                } else {
                    val cached = synchronized(listingCache) { listingCache[path.value] }
                    if (cached != null) {
                        cached
                    } else {
                        try {
                            val listed = clients.session(currentProfile.connection).list(path)
                            synchronized(listingCache) {
                                if (listingCache.size >= 64) listingCache.clear()
                                listingCache[path.value] = listed
                            }
                            listed
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            offlineEntries(path.value) ?: throw e
                        }
                    }
                }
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

            if (lastRecordedPath != path.value) {
                lastRecordedPath = path.value
                runCatching {
                    container.settings.recordRecent(
                        shareId = shareId,
                        path = path.value,
                        label = path.name.ifEmpty { currentProfile.displayLabel },
                    )
                }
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

    /** Lists an offline folder from its local manifest, or legacy EXIF index. */
    private suspend fun offlineEntries(folder: String): List<SmbEntry>? {
        val record = container.workspaces.coveringOffline(shareId, folder) ?: return null
        val manifest = container.workspaces.offlineEntries(shareId, folder)
        if (manifest.isNotEmpty()) return manifest
        // Downloads made before manifests existed can be rebuilt from EXIF index.
        val indexed = container.exifIndex.findFolder(shareId, folder)
        if (indexed.isEmpty()) return null
        return indexed.values.map { entity ->
            SmbEntry(
                path = SmbPath.parse(entity.path),
                name = entity.path.substringAfterLast('/'),
                isDirectory = false,
                sizeBytes = entity.sizeBytes,
                modifiedAt = entity.modifiedAt,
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
            exifLoader = container.exif(shareId, connection)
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

    private companion object {
        const val BATCH_SIZE = 8
        const val PROGRESS_STEP = 4
        const val MAX_PINNED = 5
    }
}

/**
 * Archived folders are pushed below the active ones (order inside each group is
 * preserved so the chosen sort still applies) or removed entirely.
 */
private fun orderFolders(
    folders: List<SmbEntry>,
    archived: Set<String>,
    hide: Boolean,
): List<SmbEntry> {
    if (archived.isEmpty()) return folders
    val (active, archivedFolders) = folders.partition { it.path.value !in archived }
    return if (hide) active else active + archivedFolders
}
