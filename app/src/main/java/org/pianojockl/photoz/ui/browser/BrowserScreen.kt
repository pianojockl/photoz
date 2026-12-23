@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package org.pianojockl.photoz.ui.browser

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.db.PhotoExifEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.settings.GridColumns
import org.pianojockl.photoz.data.settings.GroupBy
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.data.settings.PhotoFilter
import org.pianojockl.photoz.data.settings.SortOrder
import org.pianojockl.photoz.data.settings.ThumbnailShape
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.ui.components.FolderCover
import org.pianojockl.photoz.ui.components.OfflineStatusChip
import org.pianojockl.photoz.ui.components.StatusChip
import org.pianojockl.photoz.ui.formatDate
import org.pianojockl.photoz.ui.formatSize
import org.pianojockl.photoz.ui.viewer.PhotoCompare
import org.pianojockl.photoz.ui.viewer.PhotoViewer
import org.pianojockl.photoz.ui.theme.SiftTheme
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val KeeperBadgeColor = Color(0xFFFFC857)
private val RejectBadgeColor = Color(0xFFFF7A7A)

private const val PREFETCH_AHEAD = 12
private const val PREFETCH_TRIGGER = 4

@Composable
fun BrowserScreen(
    state: BrowserState,
    viewerIndex: Int?,
    viewerPhotos: List<SmbEntry>,
    onOpen: (SmbPath) -> Unit,
    onUp: () -> Unit,
    onBackToShares: () -> Unit,
    onJump: (Int) -> Unit,
    onRefresh: () -> Unit,
    onSortChange: (SortOrder) -> Unit,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    loadExif: suspend (SmbEntry) -> PhotoExif?,
    onOpenViewer: (Int) -> Unit,
    onCloseViewer: () -> Unit,
    onViewerPageChange: (Int, SmbEntry) -> Unit,
    onRate: (SmbEntry, Rating) -> Unit,
    onRateAll: (List<SmbEntry>, Rating) -> Unit,
    onExport: (List<SmbEntry>, Uri) -> Unit,
    onShare: suspend (SmbEntry) -> File?,
    onSetCover: (SmbEntry) -> Unit,
    onClearCover: (SmbEntry) -> Unit,
    onGroupChange: (GroupBy) -> Unit,
    onIndexFolder: () -> Unit,
    onCancelIndex: () -> Unit,
    onFilterChange: (PhotoFilter) -> Unit,
    onColumnsChange: (GridColumns) -> Unit,
    onThumbnailShapeChange: (ThumbnailShape) -> Unit,
    onToggleSelect: (SmbEntry) -> Unit,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onTogglePin: () -> Unit,
    onOfflineStart: (OfflineMode, Boolean) -> Unit,
    onOfflineCancel: () -> Unit,
    onOfflineRemove: () -> Unit,
    onOfflineStartFor: (String, OfflineMode, Boolean) -> Unit,
    onOfflineCancelFor: (String) -> Unit,
    onOfflineRemoveFor: (String) -> Unit,
    onToggleFolderSelect: (SmbEntry) -> Unit,
    onToggleSelectAllFolders: () -> Unit,
    onClearFolderSelection: () -> Unit,
    onArchiveFolders: (List<SmbEntry>, Boolean) -> Unit,
    onUndoLast: () -> Unit,
    onClearFolderCover: (String) -> Unit,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
    onToggleHideArchived: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filterPhotos = remember(state.photos, state.reviews, state.filter) {
        state.visiblePhotos
    }
    var searchSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchLens by remember { mutableStateOf<String?>(null) }
    var searchIso by remember { mutableStateOf<Int?>(null) }
    var searchDate by remember { mutableStateOf<String?>(null) }
    val searchActive = searchQuery.isNotBlank() ||
        searchLens != null ||
        searchIso != null ||
        searchDate != null
    val visiblePhotos = remember(
        filterPhotos,
        state.exif,
        searchQuery,
        searchLens,
        searchIso,
        searchDate,
        searchActive,
    ) {
        if (!searchActive) {
            filterPhotos
        } else {
            filterPhotos.filter { entry ->
                val exif = state.exif[entry.path.value]
                (searchQuery.isBlank() ||
                    entry.name.contains(searchQuery.trim(), ignoreCase = true)) &&
                    (searchLens == null || exif?.lens == searchLens) &&
                    (searchIso == null || exif?.iso == searchIso) &&
                    (searchDate == null || exif?.takenAt?.take(10) == searchDate)
            }
        }
    }
    val clearSearch = {
        searchQuery = ""
        searchLens = null
        searchIso = null
        searchDate = null
    }
    LaunchedEffect(state.path.value) {
        clearSearch()
        searchSheet = false
    }
    LaunchedEffect(searchQuery, searchLens, searchIso, searchDate) {
        onClearSelection()
        onClearFolderSelection()
    }
    var summaryOpen by remember { mutableStateOf(false) }
    var offlineDialog by remember { mutableStateOf(false) }
    var organizeSheet by remember { mutableStateOf(false) }
    var offlineFolder by remember { mutableStateOf<SmbEntry?>(null) }
    var compareEntries by remember { mutableStateOf<List<SmbEntry>?>(null) }
    var coverPicker by remember { mutableStateOf(false) }
    val savedPositions = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val selection = state.selection
    val selecting = state.selecting
    val folderSelection = state.folderSelection
    val selectingFolders = state.selectingFolders

    val selectedPhotos = { visiblePhotos.filter { it.path.value in selection } }
    val selectedFolders = { state.folders.filter { it.path.value in folderSelection } }

    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    fun showUndo(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onUndoLast()
        }
    }

    BackHandler(enabled = compareEntries != null) { compareEntries = null }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            onExport(selectedPhotos(), uri)
            onClearSelection()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (selectingFolders) {
                SelectionTopBar(
                    count = folderSelection.size,
                    allSelected = state.folders.isNotEmpty() &&
                        state.folders.all { it.path.value in folderSelection },
                    onClose = onClearFolderSelection,
                    onToggleAll = onToggleSelectAllFolders,
                )
            } else if (selecting) {
                SelectionTopBar(
                    count = selection.size,
                    allSelected = visiblePhotos.isNotEmpty() &&
                        visiblePhotos.all { it.path.value in selection },
                    onClose = onClearSelection,
                    onToggleAll = onToggleSelectAll,
                )
            } else {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.path.isRoot) {
                            state.shareLabel.ifEmpty { stringResource(R.string.app_name) }
                        } else {
                            state.path.name
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (state.canGoUp) onUp() else onBackToShares() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(
                                if (state.canGoUp) R.string.action_back else R.string.browser_all_shares,
                            ),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { searchSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.search_action),
                            tint = if (searchActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    MoreMenu(
                        isPinned = state.isPinned,
                        hideArchived = state.hideArchived,
                        onRefresh = onRefresh,
                        onTogglePin = onTogglePin,
                        onToggleHideArchived = onToggleHideArchived,
                        onOrganize = { organizeSheet = true },
                        onOffline = { offlineDialog = true },
                        onChooseCover = if (state.photos.isNotEmpty()) ({ coverPicker = true }) else null,
                        onSummary = { summaryOpen = true },
                    )
                },
            )
            }
        },
        bottomBar = {
            if (selectingFolders) {
                FolderSelectionActions(
                    selectedCount = folderSelection.size,
                    onArchive = {
                        val folders = selectedFolders()
                        onArchiveFolders(folders, true)
                        showUndo(resources.getString(R.string.undo_folders_archived, folders.size))
                    },
                    onUnarchive = {
                        val folders = selectedFolders()
                        onArchiveFolders(folders, false)
                        showUndo(resources.getString(R.string.undo_folders_unarchived, folders.size))
                    },
                    onOffline = { selectedFolders().singleOrNull()?.let { offlineFolder = it } },
                )
            } else if (selecting) {
                SelectionActions(
                    onRate = { rating ->
                        val photos = selectedPhotos()
                        onRateAll(photos, rating)
                        onClearSelection()
                        showUndo(resources.getString(R.string.undo_ratings_updated, photos.size))
                    },
                    onExport = { exportLauncher.launch(null) },
                    compareEnabled = selection.size in 2..4,
                    onCompare = { compareEntries = selectedPhotos() },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                state.loading -> LoadingState()
                state.error != null -> ErrorState(
                    message = state.error,
                    onRetry = onRefresh,
                    onBack = onBackToShares,
                )
                state.photos.isNotEmpty() && visiblePhotos.isEmpty() && state.folders.isEmpty() -> {
                    if (searchActive) {
                        SearchEmptyState(onClear = clearSearch)
                    } else {
                        FilterEmptyState(onShowAll = { onFilterChange(PhotoFilter.ALL) })
                    }
                }
                else -> ContentGrid(
                    state = state,
                    photos = visiblePhotos,
                    onToggleSelect = onToggleSelect,
                    onOpen = onOpen,
                    onJump = onJump,
                    onOpenViewer = onOpenViewer,
                    onIndexFolder = onIndexFolder,
                    onCancelIndex = onCancelIndex,
                    onOfflineCancel = onOfflineCancel,
                    onFolderSelect = onToggleFolderSelect,
                    onFilterChange = onFilterChange,
                    onColumnsChange = onColumnsChange,
                    savedPositions = savedPositions,
                    scrollTarget = scrollTarget,
                    onScrollTargetConsumed = onScrollTargetConsumed,
                    searchActive = searchActive,
                    onOpenSearch = { searchSheet = true },
                    loadThumbnail = loadThumbnail,
                )
            }
        }
    }

    val index = viewerIndex
    if (index != null && viewerPhotos.isNotEmpty()) {
        PhotoViewer(
            photos = viewerPhotos,
            initialIndex = index,
            reviews = state.reviews,
            onClose = onCloseViewer,
            onPageChange = onViewerPageChange,
            onRate = onRate,
            onShare = onShare,
            onSetCover = onSetCover,
            onClearCover = onClearCover,
            exif = state.exif,
            loadExif = loadExif,
            loadThumbnail = loadThumbnail,
            loadFullImage = loadFullImage,
        )
    }

    if (offlineDialog) {
        OfflineDialog(
            offline = state.offline,
            indexed = state.indexedFolders.contains(state.path.value),
            onStart = { mode, recursive ->
                requestNotificationPermission()
                onOfflineStart(mode, recursive)
            },
            onCancel = onOfflineCancel,
            onRemove = onOfflineRemove,
            onDismiss = { offlineDialog = false },
        )
    }

    offlineFolder?.let { folder ->
        OfflineDialog(
            folderName = folder.name,
            offline = state.offlineFolders[folder.path.value],
            indexed = state.indexedFolders.contains(folder.path.value),
            onStart = { mode, recursive ->
                requestNotificationPermission()
                onOfflineStartFor(folder.path.value, mode, recursive)
                offlineFolder = null
            },
            onCancel = {
                onOfflineCancelFor(folder.path.value)
                offlineFolder = null
            },
            onRemove = {
                onOfflineRemoveFor(folder.path.value)
                offlineFolder = null
            },
            onDismiss = { offlineFolder = null },
        )
    }

    if (coverPicker) {
        CoverPickerSheet(
            photos = state.photos,
            hasCover = state.covers[state.path.value] != null,
            loadThumbnail = loadThumbnail,
            onPick = { entry ->
                onSetCover(entry)
                coverPicker = false
            },
            onClear = {
                onClearFolderCover(state.path.value)
                coverPicker = false
            },
            onDismiss = { coverPicker = false },
        )
    }

    if (searchSheet) {
        SearchSheet(
            query = searchQuery,
            onQuery = { searchQuery = it },
            lens = searchLens,
            onLens = { searchLens = it },
            iso = searchIso,
            onIso = { searchIso = it },
            date = searchDate,
            onDate = { searchDate = it },
            exif = state.exif,
            onIndexFolder = {
                searchSheet = false
                onIndexFolder()
            },
            onClear = clearSearch,
            onDismiss = { searchSheet = false },
        )
    }

    if (summaryOpen) {
        val keepers = state.photos.count { state.reviews[it.path.value]?.rating == Rating.KEEPER }
        val rejects = state.photos.count { state.reviews[it.path.value]?.rating == Rating.REJECT }
        val unrated = state.photos.count {
            (state.reviews[it.path.value]?.rating ?: Rating.NONE) == Rating.NONE
        }
        AlertDialog(
            onDismissRequest = { summaryOpen = false },
            title = { Text(stringResource(R.string.summary_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.summary_body,
                        state.photos.size,
                        keepers,
                        rejects,
                        unrated,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { summaryOpen = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    if (organizeSheet) {
        OrganizeSheet(
            sortOrder = state.sortOrder,
            groupBy = state.groupBy,
            columns = state.columns,
            shape = state.thumbnailShape,
            onSort = onSortChange,
            onGroup = onGroupChange,
            onColumns = onColumnsChange,
            onShape = onThumbnailShapeChange,
            onDismiss = { organizeSheet = false },
        )
    }

    compareEntries?.let { entries ->
        PhotoCompare(
            photos = entries,
            reviews = state.reviews,
            exif = state.exif,
            onClose = { compareEntries = null },
            onRate = onRate,
            loadFullImage = loadFullImage,
            loadThumbnail = loadThumbnail,
        )
    }
    }
}

@Composable
private fun FilterMenu(current: PhotoFilter, onSelect: (PhotoFilter) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = stringResource(R.string.filter_by),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PhotoFilter.entries.forEach { filter ->
                DropdownMenuItem(
                    text = { Text(stringResource(filter.labelRes())) },
                    leadingIcon = {
                        if (filter == current) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(filter)
                    },
                )
            }
        }
    }
}

private fun PhotoFilter.labelRes(): Int = when (this) {
    PhotoFilter.ALL -> R.string.filter_all
    PhotoFilter.KEEPERS -> R.string.filter_keepers
    PhotoFilter.REJECTS -> R.string.filter_rejects
}

@Composable
private fun MoreMenu(
    isPinned: Boolean,
    hideArchived: Boolean,
    onRefresh: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleHideArchived: () -> Unit,
    onOrganize: () -> Unit,
    onOffline: () -> Unit,
    onChooseCover: (() -> Unit)?,
    onSummary: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.more),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_refresh)) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                onClick = {
                    expanded = false
                    onRefresh()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (isPinned) R.string.unpin_folder else R.string.pin_folder))
                },
                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                onClick = {
                    expanded = false
                    onTogglePin()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (hideArchived) {
                                R.string.show_archived_folders
                            } else {
                                R.string.hide_archived_folders
                            },
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
                onClick = {
                    expanded = false
                    onToggleHideArchived()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.organize_view)) },
                leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOrganize()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.folder_summary)) },
                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                onClick = {
                    expanded = false
                    onSummary()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cover_choose_menu)) },
                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                enabled = onChooseCover != null,
                onClick = {
                    expanded = false
                    onChooseCover?.invoke()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.offline_title)) },
                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOffline()
                },
            )
        }
    }
}

@Composable
private fun OfflineBanner(offline: OfflineFolderEntity, onCancel: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.offline_progress, offline.done, offline.total),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = {
                    if (offline.total > 0) offline.done.toFloat() / offline.total else 0f
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.offline_cancel))
            }
        }
    }
}

@Composable
private fun OfflineDialog(
    offline: OfflineFolderEntity?,
    onStart: (OfflineMode, Boolean) -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    folderName: String? = null,
    indexed: Boolean = false,
) {
    val state = offline?.state
    val done = offline?.done ?: 0
    val total = offline?.total ?: 0
    val mode = offline?.mode ?: OfflineMode.PREVIEWS
    val bytes = offline?.bytes ?: 0L
    val error = offline?.error
    var recursive by remember(folderName, offline?.state, offline?.recursive) {
        mutableStateOf(offline?.recursive ?: false)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (folderName != null) {
                    stringResource(R.string.offline_title_folder, folderName)
                } else {
                    stringResource(R.string.offline_title)
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    OfflineState.QUEUED, OfflineState.RUNNING -> {
                        Text(
                            text = stringResource(R.string.offline_progress, done, total),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        LinearProgressIndicator(
                            progress = { if (total > 0) done.toFloat() / total else 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (offline?.recursive == true) {
                            Text(
                                text = stringResource(R.string.offline_recursive_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onCancel) {
                            Text(stringResource(R.string.offline_cancel))
                        }
                    }

                    OfflineState.DONE -> {
                        Text(
                            text = if (mode == OfflineMode.ORIGINALS) {
                                stringResource(R.string.offline_done_originals, done, formatSize(bytes))
                            } else {
                                stringResource(R.string.offline_done_previews, done)
                            },
                        )
                        if (offline?.recursive == true) {
                            Text(
                                text = stringResource(R.string.offline_recursive_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onStart(mode, offline?.recursive == true) }) {
                                Text(stringResource(R.string.offline_update))
                            }
                            TextButton(onClick = onRemove) {
                                Text(stringResource(R.string.offline_remove))
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = if (state == OfflineState.CANCELLED) {
                                stringResource(R.string.offline_cancelled)
                            } else {
                                stringResource(R.string.offline_intro)
                            },
                        )
                        if (state == OfflineState.FAILED) {
                            Text(
                                text = error ?: stringResource(R.string.offline_failed),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.offline_recursive_label),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = recursive,
                                onCheckedChange = { recursive = it },
                            )
                        }
                        Button(
                            onClick = { onStart(OfflineMode.PREVIEWS, recursive) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.offline_previews))
                        }
                        OutlinedButton(
                            onClick = { onStart(OfflineMode.ORIGINALS, recursive) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.offline_originals))
                        }
                        Text(
                            text = stringResource(R.string.offline_originals_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (indexed) {
                    Text(
                        text = stringResource(R.string.offline_indexed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

@Composable
private fun SearchEmptyState(onClear: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.search_empty),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onClear) {
            Text(stringResource(R.string.search_clear))
        }
    }
}

@Composable
private fun SearchSheet(
    query: String,
    onQuery: (String) -> Unit,
    lens: String?,
    onLens: (String?) -> Unit,
    iso: Int?,
    onIso: (Int?) -> Unit,
    date: String?,
    onDate: (String?) -> Unit,
    exif: Map<String, PhotoExifEntity>,
    onIndexFolder: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lenses = remember(exif) {
        exif.values.mapNotNull { it.lens?.takeIf { value -> value.isNotBlank() } }.distinct().sorted()
    }
    val isos = remember(exif) {
        exif.values.mapNotNull { it.iso }.distinct().sorted()
    }
    val dates = remember(exif) {
        exif.values.mapNotNull { it.takenAt?.take(10)?.takeIf { value -> value.isNotBlank() } }
            .distinct()
            .sortedDescending()
    }
    val indexed = exif.isNotEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.search_title),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                label = { Text(stringResource(R.string.search_filename)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (lenses.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_lens),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = lens == null,
                        onClick = { onLens(null) },
                        label = { Text(stringResource(R.string.search_any)) },
                    )
                    lenses.forEach { option ->
                        FilterChip(
                            selected = lens == option,
                            onClick = { onLens(if (lens == option) null else option) },
                            label = { Text(option, maxLines = 1) },
                        )
                    }
                }
            }
            if (isos.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_iso),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = iso == null,
                        onClick = { onIso(null) },
                        label = { Text(stringResource(R.string.search_any)) },
                    )
                    isos.forEach { option ->
                        FilterChip(
                            selected = iso == option,
                            onClick = { onIso(if (iso == option) null else option) },
                            label = { Text(option.toString()) },
                        )
                    }
                }
            }
            if (dates.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_date),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = date == null,
                        onClick = { onDate(null) },
                        label = { Text(stringResource(R.string.search_any)) },
                    )
                    dates.forEach { option ->
                        FilterChip(
                            selected = date == option,
                            onClick = { onDate(if (date == option) null else option) },
                            label = { Text(option.replace(':', '-')) },
                        )
                    }
                }
            }
            if (!indexed) {
                Text(
                    text = stringResource(R.string.search_index_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onIndexFolder) {
                    Text(stringResource(R.string.index_action))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onClear) {
                    Text(stringResource(R.string.search_clear))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.search_done))
                }
            }
        }
    }
}

@Composable
private fun FilterEmptyState(onShowAll: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.FilterList,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.filter_empty),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onShowAll) {
            Text(stringResource(R.string.filter_show_all))
        }
    }
}

@Composable
private fun SelectionTopBar(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit,
) {
    TopAppBar(
        title = { Text(stringResource(R.string.selection_count, count)) },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                )
            }
        },
        actions = {
            IconButton(onClick = onToggleAll) {
                Icon(
                    imageVector = if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                    contentDescription = stringResource(
                        if (allSelected) R.string.deselect_all else R.string.select_all,
                    ),
                )
            }
        },
    )
}

@Composable
private fun SelectionActions(
    onRate: (Rating) -> Unit,
    onExport: () -> Unit,
    compareEnabled: Boolean,
    onCompare: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionAction(
                icon = Icons.Default.Star,
                label = stringResource(R.string.selection_keeper),
                tint = KeeperBadgeColor,
                onClick = { onRate(Rating.KEEPER) },
            )
            SelectionAction(
                icon = Icons.Default.Block,
                label = stringResource(R.string.selection_reject),
                tint = RejectBadgeColor,
                onClick = { onRate(Rating.REJECT) },
            )
            SelectionAction(
                icon = Icons.Default.Download,
                label = stringResource(R.string.selection_export),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onExport,
            )
            SelectionAction(
                icon = Icons.Default.Compare,
                label = stringResource(R.string.selection_compare),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onCompare,
                enabled = compareEnabled,
            )
        }
    }
}

@Composable
private fun FolderSelectionActions(
    selectedCount: Int,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit,
    onOffline: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionAction(
                icon = Icons.Default.Archive,
                label = stringResource(R.string.selection_archive),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onArchive,
            )
            SelectionAction(
                icon = Icons.Default.Unarchive,
                label = stringResource(R.string.selection_unarchive),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onUnarchive,
            )
            SelectionAction(
                icon = Icons.Default.Download,
                label = stringResource(R.string.selection_offline),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onOffline,
                enabled = selectedCount == 1,
            )
        }
    }
}

@Composable
private fun SelectionAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = contentAlpha),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
        )
    }
}

@Composable
private fun OrganizeSheet(
    sortOrder: SortOrder,
    groupBy: GroupBy,
    columns: GridColumns,
    shape: ThumbnailShape,
    onSort: (SortOrder) -> Unit,
    onGroup: (GroupBy) -> Unit,
    onColumns: (GridColumns) -> Unit,
    onShape: (ThumbnailShape) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.organize_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))
            OrganizeSection(
                title = R.string.action_sort,
                options = SortOrder.entries,
                selected = sortOrder,
                label = { it.labelRes() },
                onSelect = onSort,
            )
            OrganizeSection(
                title = R.string.group_by,
                options = GroupBy.entries,
                selected = groupBy,
                label = { it.labelRes() },
                onSelect = onGroup,
            )
            OrganizeSection(
                title = R.string.grid_columns,
                options = GridColumns.entries,
                selected = columns,
                label = { it.labelRes() },
                onSelect = onColumns,
            )
            OrganizeSection(
                title = R.string.thumb_shape,
                options = ThumbnailShape.entries,
                selected = shape,
                label = { it.labelRes() },
                onSelect = onShape,
            )
            Text(
                text = stringResource(R.string.thumb_shape_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun <T> OrganizeSection(
    title: Int,
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
    )
    options.forEach { option ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelect(option) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = option == selected,
                onClick = { onSelect(option) },
            )
            Text(stringResource(label(option)))
        }
    }
}

@Composable
private fun CoverPickerSheet(
    photos: List<SmbEntry>,
    hasCover: Boolean,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    onPick: (SmbEntry) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.cover_choose_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (hasCover) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.cover_clear_action))
                    }
                }
            }
            if (photos.isEmpty()) {
                Text(
                    text = stringResource(R.string.cover_choose_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    gridItems(photos, key = { it.path.value }) { entry ->
                        val thumb by produceState<Bitmap?>(
                            initialValue = null,
                            key1 = entry.path.value,
                            key2 = entry.sizeBytes,
                            key3 = entry.modifiedAt,
                        ) {
                            value = loadThumbnail(entry)
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onPick(entry) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val image = thumb
                            if (image != null) {
                                Image(
                                    bitmap = image.asImageBitmap(),
                                    contentDescription = entry.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun GridColumns.labelRes(): Int = when (this) {
    GridColumns.AUTO -> R.string.columns_auto
    GridColumns.TWO -> R.string.columns_two
    GridColumns.THREE -> R.string.columns_three
    GridColumns.FOUR -> R.string.columns_four
    GridColumns.FIVE -> R.string.columns_five
}

private fun ThumbnailShape.labelRes(): Int = when (this) {
    ThumbnailShape.SQUARE -> R.string.thumb_square
    ThumbnailShape.PHOTO -> R.string.thumb_photo
    ThumbnailShape.FIT -> R.string.thumb_fit
    ThumbnailShape.MIXED -> R.string.thumb_mixed
}

@Composable
private fun SortMenu(current: SortOrder, onSelect: (SortOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.action_sort),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortOrder.entries.forEach { order ->
                DropdownMenuItem(
                    text = { Text(stringResource(order.labelRes())) },
                    leadingIcon = {
                        if (order == current) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                            )
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(order)
                    },
                )
            }
        }
    }
}

private fun SortOrder.labelRes(): Int = when (this) {
    SortOrder.NAME_ASC -> R.string.sort_name_asc
    SortOrder.NAME_DESC -> R.string.sort_name_desc
    SortOrder.DATE_NEWEST -> R.string.sort_date_newest
    SortOrder.DATE_OLDEST -> R.string.sort_date_oldest
}

@Composable
private fun ContentGrid(
    state: BrowserState,
    photos: List<SmbEntry>,
    onToggleSelect: (SmbEntry) -> Unit,
    onOpen: (SmbPath) -> Unit,
    onJump: (Int) -> Unit,
    onOpenViewer: (Int) -> Unit,
    onIndexFolder: () -> Unit,
    onCancelIndex: () -> Unit,
    onOfflineCancel: () -> Unit,
    onFolderSelect: (SmbEntry) -> Unit,
    onFilterChange: (PhotoFilter) -> Unit,
    onColumnsChange: (GridColumns) -> Unit,
    savedPositions: MutableMap<String, Pair<Int, Int>>,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
    searchActive: Boolean,
    onOpenSearch: () -> Unit,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
) {
    val gridState = key(state.path.value) {
        val saved = savedPositions[state.path.value]
        rememberLazyStaggeredGridState(
            initialFirstVisibleItemIndex = saved?.first ?: 0,
            initialFirstVisibleItemScrollOffset = saved?.second ?: 0,
        )
    }
    val scope = rememberCoroutineScope()
    var groupSheet by remember { mutableStateOf(false) }
    val prefetchedThrough = remember(state.path.value) { intArrayOf(-1) }
    val selection = state.selection
    val selecting = state.selecting
    val wantsIndex = state.groupBy != GroupBy.NONE ||
        state.thumbnailShape == ThumbnailShape.MIXED
    val offline = state.offline
    val showOfflineBanner = offline != null &&
        (offline.state == OfflineState.QUEUED || offline.state == OfflineState.RUNNING)
    val showIndexBanner = state.index.folder == state.path.value &&
        (state.index.running || (wantsIndex && !state.index.complete))

    // Mixed layout needs dimensions/orientation before tiles are laid out, so
    // build the EXIF index automatically the first time a folder is shown.
    LaunchedEffect(state.path.value, state.thumbnailShape) {
        val needsIndex = state.index.folder != state.path.value || !state.index.complete
        if (state.thumbnailShape == ThumbnailShape.MIXED &&
            photos.isNotEmpty() &&
            needsIndex &&
            !state.index.running
        ) {
            onIndexFolder()
        }
    }

    // Prefetch thumbnails for the rows just below the viewport.
    LaunchedEffect(state.path.value, photos) {
        if (photos.isEmpty()) return@LaunchedEffect
        val photoStart = 2 + state.folders.size +
            (if (showOfflineBanner) 1 else 0) +
            (if (showIndexBanner) 1 else 0)
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { lastVisible ->
                val lastPhoto = lastVisible - photoStart
                if (lastPhoto < 0) return@collect
                if (lastPhoto + PREFETCH_TRIGGER <= prefetchedThrough[0]) return@collect
                val through = minOf(lastPhoto + PREFETCH_AHEAD, photos.lastIndex)
                prefetchedThrough[0] = through
                for (position in (lastPhoto + 1)..through) {
                    launch { runCatching { loadThumbnail(photos[position]) } }
                }
            }
    }

    // Remember where we were before leaving a folder, so returning to the
    // parent lands on the folder we just came out of.
    val rememberPosition = {
        savedPositions[state.path.value] =
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
    }
    val openFolder: (SmbPath) -> Unit = { path ->
        rememberPosition()
        onOpen(path)
    }
    val jumpTo: (Int) -> Unit = { index ->
        rememberPosition()
        onJump(index)
    }

    val indexed = state.index.complete && state.index.folder == state.path.value
    // Mixed tiles only take their real shape once the index is complete, so
    // the grid reflows exactly once instead of on every indexed photo.
    val mixedReady = state.thumbnailShape == ThumbnailShape.MIXED && indexed
    val grouped = state.groupBy != GroupBy.NONE && indexed
    val unknownLabel = stringResource(R.string.group_unknown)
    val groups = remember(photos, state.exif, state.groupBy, unknownLabel) {
        groupPhotos(photos, state.exif, state.groupBy, unknownLabel)
    }
    val indexByPath = remember(photos) {
        photos.withIndex().associate { it.value.path.value to it.index }
    }
    val activeFolders = remember(state.folders, state.archivedPaths) {
        state.folders.filter { it.path.value !in state.archivedPaths }
    }
    val archivedFolders = remember(state.folders, state.archivedPaths) {
        state.folders.filter { it.path.value in state.archivedPaths }
    }
    val layoutIndex = run {
        val sectionList = mutableListOf<Pair<Int, String>>()
        val photoMap = mutableMapOf<String, Int>()
        var idx = 2 + activeFolders.size +
            (if (activeFolders.isNotEmpty() && archivedFolders.isNotEmpty()) 1 else 0) +
            archivedFolders.size
        if (photos.isNotEmpty()) {
            if (offline != null && showOfflineBanner) idx++
            if (showIndexBanner) idx++
            idx++ // photos header
            if (grouped) {
                groups.forEach { group ->
                    sectionList += idx to group.label
                    idx++ // group header
                    group.photos.forEachIndexed { offset, photo ->
                        photoMap[photo.path.value] = idx + offset
                    }
                    idx += group.photos.size
                }
            } else {
                photos.forEachIndexed { offset, photo ->
                    photoMap[photo.path.value] = idx + offset
                }
            }
        }
        sectionList to photoMap
    }
    val sections = layoutIndex.first
    val photoItemIndex = layoutIndex.second
    val groupJumps = if (grouped) sections else emptyList()

    LaunchedEffect(scrollTarget) {
        val targetPath = scrollTarget ?: return@LaunchedEffect
        val targetIndex = photoItemIndex[targetPath]
        if (targetIndex != null) {
            gridState.scrollToItem(targetIndex)
        }
        onScrollTargetConsumed()
    }

    val stepColumns: (Int) -> Unit = { direction ->
        val ordered = listOf(GridColumns.TWO, GridColumns.THREE, GridColumns.FOUR, GridColumns.FIVE)
        val target = when (state.columns) {
            GridColumns.AUTO -> if (direction < 0) GridColumns.TWO else GridColumns.THREE
            else -> {
                val index = ordered.indexOf(state.columns).coerceAtLeast(0)
                ordered[(index + direction).coerceIn(0, ordered.lastIndex)]
            }
        }
        onColumnsChange(target)
    }

    Box(modifier = Modifier.fillMaxSize().pinchColumns(stepColumns)) {
    LazyVerticalStaggeredGrid(
        state = gridState,
        columns = when (state.columns) {
            GridColumns.AUTO -> StaggeredGridCells.Adaptive(minSize = 104.dp)
            GridColumns.TWO -> StaggeredGridCells.Fixed(2)
            GridColumns.THREE -> StaggeredGridCells.Fixed(3)
            GridColumns.FOUR -> StaggeredGridCells.Fixed(4)
            GridColumns.FIVE -> StaggeredGridCells.Fixed(5)
        },
        // Compose's staggered-grid prefetch window crashes with
        // "Negative lanes are not supported" on tall, fast-scrolled lists
        // (see logs: LazyStaggeredGridCacheWindowLogic). Our own thumbnail
        // prefetch covers the same ground, so the window is disabled.
        cacheWindow = LazyLayoutCacheWindow(
            aheadFraction = 0f,
            behindFraction = 0f,
            isNonScrollCachingEnabled = false,
        ),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 24.dp),
        verticalItemSpacing = 4.dp,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "breadcrumbs", span = StaggeredGridItemSpan.FullLine) {
            Breadcrumbs(state = state, onJump = jumpTo)
        }

        item(key = "filter-chips", span = StaggeredGridItemSpan.FullLine) {
            FilterChipsRow(
                current = state.filter,
                onSelect = onFilterChange,
                onJumpToGroup = if (grouped) ({ groupSheet = true }) else null,
                searchActive = searchActive,
                onSearchClick = onOpenSearch,
            )
        }

        items(
            items = activeFolders,
            key = { "folder:${it.path.value}" },
            span = { StaggeredGridItemSpan.FullLine },
        ) { folder ->
            FolderRow(
                folder = folder,
                offline = state.offlineFolders[folder.path.value],
                indexed = folder.path.value in state.indexedFolders,
                cover = state.covers[folder.path.value],
                archived = false,
                selected = folder.path.value in state.folderSelection,
                selectingFolders = state.selectingFolders,
                onClick = {
                    if (state.selectingFolders) onFolderSelect(folder) else openFolder(folder.path)
                },
                onLongClick = { onFolderSelect(folder) },
            )
        }

        if (activeFolders.isNotEmpty() && archivedFolders.isNotEmpty()) {
            item(key = "archive-divider", span = StaggeredGridItemSpan.FullLine) {
                ArchiveDivider()
            }
        }

        items(
            items = archivedFolders,
            key = { "folder:${it.path.value}" },
            span = { StaggeredGridItemSpan.FullLine },
        ) { folder ->
            FolderRow(
                folder = folder,
                offline = state.offlineFolders[folder.path.value],
                indexed = folder.path.value in state.indexedFolders,
                cover = state.covers[folder.path.value],
                archived = true,
                selected = folder.path.value in state.folderSelection,
                selectingFolders = state.selectingFolders,
                onClick = {
                    if (state.selectingFolders) onFolderSelect(folder) else openFolder(folder.path)
                },
                onLongClick = { onFolderSelect(folder) },
            )
        }

        if (photos.isNotEmpty()) {
            if (offline != null && showOfflineBanner) {
                item(key = "offline-banner", span = StaggeredGridItemSpan.FullLine) {
                    OfflineBanner(offline = offline, onCancel = onOfflineCancel)
                }
            }

            if (showIndexBanner) {
                item(key = "index-banner", span = StaggeredGridItemSpan.FullLine) {
                    IndexBanner(
                        index = state.index,
                        onStart = onIndexFolder,
                        onCancel = onCancelIndex,
                    )
                }
            }

            item(key = "photos-header", span = StaggeredGridItemSpan.FullLine) {
                Text(
                    text = if (state.filter != PhotoFilter.ALL) {
                        stringResource(R.string.filter_showing, photos.size, state.photos.size)
                    } else {
                        pluralStringResource(R.plurals.browser_photos, photos.size, photos.size)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                )
            }

            if (grouped) {
                groups.forEach { group ->
                    item(key = "group:${group.label}", span = StaggeredGridItemSpan.FullLine) {
                        GroupHeader(group)
                    }
                    itemsIndexed(
                        items = group.photos,
                        key = { _, photo -> "photo:${photo.path.value}" },
                    ) { _, photo ->
                        val index = indexByPath[photo.path.value] ?: 0
                        PhotoCell(
                            entry = photo,
                            review = state.reviews[photo.path.value],
                            selected = photo.path.value in selection,
                            selecting = selecting,
                            shape = state.thumbnailShape,
                            aspect = aspectFor(
                                state.thumbnailShape,
                                state.exif[photo.path.value],
                                mixedReady,
                            ),
                            onClick = {
                                if (selecting) onToggleSelect(photo) else onOpenViewer(index)
                            },
                            onLongClick = { onToggleSelect(photo) },
                            loadThumbnail = loadThumbnail,
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = photos,
                    key = { _, photo -> "photo:${photo.path.value}" },
                ) { index, photo ->
                    PhotoCell(
                        entry = photo,
                        review = state.reviews[photo.path.value],
                        selected = photo.path.value in selection,
                        selecting = selecting,
                        shape = state.thumbnailShape,
                        aspect = aspectFor(
                            state.thumbnailShape,
                            state.exif[photo.path.value],
                            mixedReady,
                        ),
                        onClick = {
                            if (selecting) onToggleSelect(photo) else onOpenViewer(index)
                        },
                        onLongClick = { onToggleSelect(photo) },
                        loadThumbnail = loadThumbnail,
                    )
                }
            }
        }

        if (state.folders.isEmpty() && photos.isEmpty()) {
            item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                EmptyFolder()
            }
        }
    }

    }

    if (groupSheet) {
        ModalBottomSheet(onDismissRequest = { groupSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
            ) {
                Text(
                    text = stringResource(R.string.jump_group_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(8.dp))
                groupJumps.forEach { (index, label) ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                groupSheet = false
                                scope.launch { gridState.scrollToItem(index) }
                            }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.pinchColumns(onStep: (Int) -> Unit): Modifier {
    val currentOnStep by rememberUpdatedState(onStep)
    val haptics = LocalHapticFeedback.current
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var accumulated = 1f
            var fired = false
            var event: PointerEvent
            do {
                event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    accumulated *= event.calculateZoom()
                    event.changes.forEach { it.consume() }
                    if (!fired && accumulated >= 1.35f) {
                        fired = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnStep(-1)
                    } else if (!fired && accumulated <= 0.75f) {
                        fired = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnStep(1)
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

private fun aspectFor(
    shape: ThumbnailShape,
    exif: PhotoExifEntity?,
    mixedReady: Boolean,
): Float = when (shape) {
    ThumbnailShape.SQUARE, ThumbnailShape.FIT -> 1f
    ThumbnailShape.PHOTO -> 3f / 2f
    ThumbnailShape.MIXED -> if (mixedReady) exif.displayAspect() else 3f / 2f
}

/** Displayed width/height ratio, taking the EXIF quarter-turn into account. */
private fun PhotoExifEntity?.displayAspect(): Float {
    val width = this?.width
    val height = this?.height
    if (width == null || height == null || width <= 0 || height <= 0) return 3f / 2f
    val quarterTurn = (orientation ?: 1) in 5..8
    val ratio = if (quarterTurn) height.toFloat() / width else width.toFloat() / height
    return ratio.coerceIn(0.5f, 2.2f)
}

@Composable
private fun Breadcrumbs(state: BrowserState, onJump: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.stack.forEachIndexed { index, path ->
            if (index > 0) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            val label = if (index == 0) {
                state.shareLabel.ifEmpty { stringResource(R.string.browser_breadcrumb_root) }
            } else {
                path.name
            }
            val isCurrent = index == state.stack.lastIndex
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .then(
                        if (isCurrent) Modifier else Modifier.clickable { onJump(index) },
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun FolderRow(
    folder: SmbEntry,
    offline: OfflineFolderEntity?,
    indexed: Boolean,
    cover: FolderCoverEntity?,
    archived: Boolean,
    selected: Boolean,
    selectingFolders: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.Transparent
            },
        ),
        supportingContent = {
            val date = formatDate(folder.modifiedAt)
            val hasChips = archived ||
                (offline != null && offline.state != OfflineState.CANCELLED) ||
                (offline == null && indexed)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (hasChips) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (archived) {
                            StatusChip(
                                text = stringResource(R.string.folder_archived),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OfflineStatusChip(offline)
                        if (offline == null && indexed) {
                            StatusChip(text = stringResource(R.string.folder_indexed))
                        }
                    }
                }
                Text(
                    text = if (date.isEmpty()) {
                        stringResource(R.string.browser_folder)
                    } else {
                        "${stringResource(R.string.browser_folder)} · $date"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectingFolders) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                CircleShape,
                            )
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                FolderCover(
                    cover = cover,
                    modifier = Modifier.size(40.dp),
                    iconicTint = if (archived) {
                        MaterialTheme.colorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        },
        trailingContent = {
            if (offline?.state == OfflineState.DONE) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.folder_offline_available),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Text(
            text = folder.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (archived) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun ArchiveDivider() {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.archive_divider),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun FilterChipsRow(
    current: PhotoFilter,
    onSelect: (PhotoFilter) -> Unit,
    onJumpToGroup: (() -> Unit)?,
    searchActive: Boolean,
    onSearchClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhotoFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == current,
                onClick = { onSelect(filter) },
                label = { Text(stringResource(filter.labelRes())) },
            )
        }
        if (onJumpToGroup != null) {
            FilterChip(
                selected = false,
                onClick = onJumpToGroup,
                label = { Text(stringResource(R.string.jump_to_group)) },
            )
        }
        if (searchActive) {
            FilterChip(
                selected = true,
                onClick = onSearchClick,
                label = { Text(stringResource(R.string.search_active_chip)) },
            )
        }
    }
}

/** One-line offline status shown under a folder name. */
@Composable
private fun offlineSummary(offline: OfflineFolderEntity?): String? {
    if (offline == null) return null
    return when (offline.state) {
        OfflineState.QUEUED, OfflineState.RUNNING ->
            stringResource(R.string.folder_offline_downloading, offline.done, offline.total)

        OfflineState.DONE -> if (offline.mode == OfflineMode.ORIGINALS && offline.bytes > 0) {
            stringResource(R.string.folder_offline_originals, formatSize(offline.bytes))
        } else {
            stringResource(R.string.folder_offline_previews, offline.done)
        }

        OfflineState.FAILED -> stringResource(R.string.folder_offline_failed)
        OfflineState.CANCELLED -> null
    }
}

@Composable
private fun PhotoCell(
    entry: SmbEntry,
    review: PhotoState?,
    selected: Boolean,
    selecting: Boolean,
    shape: ThumbnailShape,
    aspect: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
) {
    val thumbnail by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        value = loadThumbnail(entry)
    }

    val cellShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .aspectRatio(aspect)
            .clip(cellShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = thumbnail
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = entry.name,
                contentScale = if (shape == ThumbnailShape.FIT) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            )
        }

        when (review?.rating) {
            Rating.KEEPER -> RatingBadge(Icons.Default.Star, KeeperBadgeColor)
            Rating.REJECT -> RatingBadge(Icons.Default.Block, RejectBadgeColor)
            else -> Unit
        }

        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(22.dp)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Black.copy(alpha = 0.35f)
                        },
                        CircleShape,
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.RatingBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp)
            .size(22.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun LoadingState() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        userScrollEnabled = false,
    ) {
        gridItems((0 until 18).toList(), key = { it }) { _ ->
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .graphicsLayer { this.alpha = alpha }
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

@Composable
private fun EmptyFolder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.browser_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack) {
                Text(stringResource(R.string.browser_all_shares))
            }
            Button(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

@Composable
private fun GroupMenu(current: GroupBy, onSelect: (GroupBy) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Default.Category,
                contentDescription = stringResource(R.string.group_by),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GroupBy.entries.forEach { group ->
                DropdownMenuItem(
                    text = { Text(stringResource(group.labelRes())) },
                    leadingIcon = {
                        if (group == current) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(group)
                    },
                )
            }
        }
    }
}

private fun GroupBy.labelRes(): Int = when (this) {
    GroupBy.NONE -> R.string.group_none
    GroupBy.ISO -> R.string.group_iso
    GroupBy.APERTURE -> R.string.group_aperture
    GroupBy.SHUTTER -> R.string.group_shutter
    GroupBy.FOCAL_LENGTH -> R.string.group_focal_length
    GroupBy.LENS -> R.string.group_lens
    GroupBy.DATE -> R.string.group_date
}

@Composable
private fun IndexBanner(index: IndexState, onStart: () -> Unit, onCancel: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (index.running) {
                Text(
                    text = stringResource(R.string.index_running, index.done, index.total),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = {
                        if (index.total > 0) index.done.toFloat() / index.total else 0f
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.index_cancel))
                }
            } else {
                Text(
                    text = index.error?.let { stringResource(R.string.index_failed, it) }
                        ?: stringResource(R.string.index_incomplete),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (index.error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                TextButton(onClick = onStart) {
                    Text(stringResource(R.string.index_action))
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(group: PhotoGroup) {
    Text(
        text = pluralStringResource(
            R.plurals.group_header,
            group.photos.size,
            group.label,
            group.photos.size,
        ),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
    )
}

private data class PhotoGroup(
    val label: String,
    val sortKey: Double,
    val photos: List<SmbEntry>,
)

private fun groupPhotos(
    photos: List<SmbEntry>,
    exif: Map<String, PhotoExifEntity>,
    groupBy: GroupBy,
    unknownLabel: String,
): List<PhotoGroup> {
    if (groupBy == GroupBy.NONE) return emptyList()

    val buckets = LinkedHashMap<String, MutableList<SmbEntry>>()
    val sortKeys = HashMap<String, Double>()

    for (photo in photos) {
        val entry = exif[photo.path.value]
        val label: String
        val sortKey: Double
        when (groupBy) {
            GroupBy.ISO -> {
                val value = entry?.iso
                label = if (value != null) "ISO $value" else unknownLabel
                sortKey = value?.toDouble() ?: Double.MAX_VALUE
            }

            GroupBy.APERTURE -> {
                val value = entry?.aperture
                label = if (value != null) "f/${formatAperture(value)}" else unknownLabel
                sortKey = value ?: Double.MAX_VALUE
            }

            GroupBy.SHUTTER -> {
                val value = entry?.shutter
                label = if (value != null) formatShutter(value) else unknownLabel
                sortKey = value ?: Double.MAX_VALUE
            }

            GroupBy.FOCAL_LENGTH -> {
                val value = entry?.focalLength
                label = if (value != null) "${value.roundToInt()} mm" else unknownLabel
                sortKey = value ?: Double.MAX_VALUE
            }

            GroupBy.LENS -> {
                val value = entry?.lens
                label = value ?: unknownLabel
                sortKey = if (value == null) Double.MAX_VALUE else 0.0
            }

            GroupBy.DATE -> {
                val value = formatTakenDate(entry?.takenAt)
                label = value ?: unknownLabel
                sortKey = if (value == null) Double.MAX_VALUE else 0.0
            }

            GroupBy.NONE -> return emptyList()
        }
        buckets.getOrPut(label) { mutableListOf() } += photo
        sortKeys[label] = sortKey
    }

    return buckets.map { (label, groupPhotos) ->
        PhotoGroup(label, sortKeys[label] ?: Double.MAX_VALUE, groupPhotos)
    }.sortedWith(
        compareBy<PhotoGroup> { it.sortKey }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
    )
}

private fun formatAperture(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }

private fun formatShutter(seconds: Double): String =
    if (seconds >= 1.0) {
        String.format(Locale.US, "%.1f s", seconds)
    } else {
        "1/${(1.0 / seconds).roundToInt()} s"
    }

private fun formatTakenDate(takenAt: String?): String? =
    takenAt?.takeIf { it.length >= 10 }?.substring(0, 10)?.replace(':', '-')

@Preview(showBackground = true)
@Composable
private fun BrowserScreenPreview() {
    SiftTheme {
        BrowserScreen(
            state = BrowserState(
                shareLabel = "pictures",
                loading = false,
                folders = listOf(
                    SmbEntry(SmbPath.parse("/261208"), "261208", true, 0, 0),
                ),
                photos = listOf(
                    SmbEntry(SmbPath.parse("/a.jpg"), "a.jpg", false, 1000, 0),
                ),
            ),
            onOpen = {},
            onUp = {},
            onBackToShares = {},
            viewerIndex = null,
            viewerPhotos = emptyList(),
            onJump = {},
            onRefresh = {},
            onSortChange = {},
            loadThumbnail = { null },
            loadFullImage = { null },
            loadExif = { null },
            onOpenViewer = {},
            onCloseViewer = {},
            onViewerPageChange = { _, _ -> },
            onRate = { _, _ -> },
            onRateAll = { _, _ -> },
            onExport = { _, _ -> },
            onShare = { null },
            onSetCover = {},
            onClearCover = {},
            onGroupChange = {},
            onIndexFolder = {},
            onCancelIndex = {},
            onFilterChange = {},
            onColumnsChange = {},
            onThumbnailShapeChange = {},
            onToggleSelect = {},
            onToggleSelectAll = {},
            onClearSelection = {},
            onTogglePin = {},
            onOfflineStart = { _, _ -> },
            onOfflineCancel = {},
            onOfflineRemove = {},
            onOfflineStartFor = { _, _, _ -> },
            onOfflineCancelFor = {},
            onOfflineRemoveFor = {},
            onToggleFolderSelect = {},
            onToggleSelectAllFolders = {},
            onClearFolderSelection = {},
            onArchiveFolders = { _, _ -> },
            onUndoLast = {},
            onClearFolderCover = {},
            scrollTarget = null,
            onScrollTargetConsumed = {},
            onToggleHideArchived = {},
        )
    }
}
