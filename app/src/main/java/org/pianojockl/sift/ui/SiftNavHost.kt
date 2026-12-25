package org.pianojockl.sift.ui

import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.pianojockl.sift.AppContainer
import org.pianojockl.sift.R
import org.pianojockl.sift.data.db.Rating
import org.pianojockl.sift.data.smb.SmbPath
import org.pianojockl.sift.ui.browser.BrowserEvent
import org.pianojockl.sift.ui.browser.BrowserScreen
import org.pianojockl.sift.ui.browser.BrowserViewModel
import org.pianojockl.sift.ui.shares.ShareEditScreen
import org.pianojockl.sift.ui.shares.ShareEditViewModel
import org.pianojockl.sift.ui.archive.ArchiveScreen
import org.pianojockl.sift.ui.archive.ArchiveViewModel
import org.pianojockl.sift.ui.shares.SharesScreen
import org.pianojockl.sift.ui.shares.SharesViewModel
import org.pianojockl.sift.ui.settings.SettingsScreen
import org.pianojockl.sift.ui.settings.SettingsViewModel
import org.pianojockl.sift.ui.smart.SmartListScreen
import org.pianojockl.sift.ui.smart.SmartListViewModel
import org.pianojockl.sift.ui.storage.StorageScreen
import org.pianojockl.sift.ui.storage.StorageViewModel

@Composable
fun SiftNavHost(container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_SHARES,
        modifier = modifier,
    ) {
        composable(ROUTE_SHARES) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { SharesViewModel(container) }
                }
            }
            val viewModel: SharesViewModel = viewModel(factory = factory)
            val profiles by viewModel.profiles.collectAsStateWithLifecycle()
            val workspaces by viewModel.workspaces.collectAsStateWithLifecycle()
            val recent by viewModel.recentFolders.collectAsStateWithLifecycle()
            val offline by viewModel.offline.collectAsStateWithLifecycle()
            val covers by viewModel.covers.collectAsStateWithLifecycle()
            val ratingCounts by viewModel.ratingCounts.collectAsStateWithLifecycle()
            val rethinkEnabled by viewModel.rethinkEnabled.collectAsStateWithLifecycle()
            val rethinkWgIds by viewModel.rethinkWgIds.collectAsStateWithLifecycle()
            val rethinkActive by viewModel.rethinkActive.collectAsStateWithLifecycle()

            SharesScreen(
                profiles = profiles,
                workspaces = workspaces,
                recent = recent,
                offline = offline,
                covers = covers,
                ratingCounts = ratingCounts,
                rethinkEnabled = rethinkEnabled,
                rethinkWgIds = rethinkWgIds,
                rethinkActive = rethinkActive,
                onRethinkActiveChange = viewModel::setRethinkActive,
                onOpen = { profile -> navController.navigate("browse/${profile.id}") },
                onOpenWorkspace = { workspace ->
                    navController.navigate(
                        "browse/${workspace.shareId}?$ARG_PATH=${encodePath(workspace.path)}",
                    )
                },
                onOpenRecent = { folder ->
                    navController.navigate(
                        "browse/${folder.shareId}?$ARG_PATH=${encodePath(folder.path)}",
                    )
                },
                onOpenOffline = { folder ->
                    navController.navigate(
                        "browse/${folder.shareId}?$ARG_PATH=${encodePath(folder.path)}" +
                            "&$ARG_OFFLINE=true",
                    )
                },
                onOpenSmartList = { shareId, rating ->
                    navController.navigate("smart/$shareId/${rating.name}")
                },
                onAdd = { navController.navigate(ROUTE_EDIT) },
                onEdit = { profile -> navController.navigate("edit/${profile.id}") },
                onDelete = { profile -> viewModel.deleteShare(profile.id) },
                onUnpin = { workspace -> viewModel.unpin(workspace.shareId, workspace.path) },
                onOpenStorage = { navController.navigate(ROUTE_STORAGE) },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
            )
        }

        composable(ROUTE_SETTINGS) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { SettingsViewModel(container) }
                }
            }
            val viewModel: SettingsViewModel = viewModel(factory = factory)
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accent by viewModel.accent.collectAsStateWithLifecycle()
            val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
            val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
            val rethinkEnabled by viewModel.rethinkEnabled.collectAsStateWithLifecycle()
            val rethinkWgIds by viewModel.rethinkWgIds.collectAsStateWithLifecycle()
            val rethinkActive by viewModel.rethinkActive.collectAsStateWithLifecycle()

            SettingsScreen(
                themeMode = themeMode,
                accent = accent,
                onBack = { navController.popBackStack() },
                onThemeMode = viewModel::setThemeMode,
                onAccent = viewModel::setAccent,
                onOpenStorage = { navController.navigate(ROUTE_STORAGE) },
                onOpenArchive = { navController.navigate(ROUTE_ARCHIVE) },
                rethinkEnabled = rethinkEnabled,
                rethinkWgIds = rethinkWgIds,
                rethinkActive = rethinkActive,
                onRethinkEnabled = viewModel::setRethinkEnabled,
                onRethinkWgIds = viewModel::setRethinkWgIds,
                onRethinkActiveChange = viewModel::setRethinkActive,
                onExportBackup = viewModel::exportBackup,
                onPreviewImport = viewModel::previewImport,
                importPreview = importPreview,
                onConfirmImport = viewModel::confirmImport,
                onDismissImport = viewModel::dismissImport,
                backupMessage = backupMessage,
                onBackupMessageShown = viewModel::consumeBackupMessage,
            )
        }

        composable(
            route = ROUTE_SMART,
            arguments = listOf(
                navArgument(ARG_SHARE_ID) { type = NavType.StringType },
                navArgument(ARG_SMART_RATING) { type = NavType.StringType },
            ),
        ) { entry ->
            val shareId = entry.arguments?.getString(ARG_SHARE_ID).orEmpty()
            val ratingArg = entry.arguments?.getString(ARG_SMART_RATING).orEmpty()
            val rating = runCatching { Rating.valueOf(ratingArg) }.getOrDefault(Rating.KEEPER)
            val factory = remember(container, shareId, rating) {
                viewModelFactory {
                    initializer { SmartListViewModel(container, shareId, rating) }
                }
            }
            val viewModel: SmartListViewModel = viewModel(factory = factory)

            SmartListScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_ARCHIVE) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { ArchiveViewModel(container) }
                }
            }
            val viewModel: ArchiveViewModel = viewModel(factory = factory)
            val folders by viewModel.folders.collectAsStateWithLifecycle()

            ArchiveScreen(
                folders = folders,
                onBack = { navController.popBackStack() },
                onOpenFolder = { item ->
                    navController.navigate(
                        "browse/${item.shareId}?$ARG_PATH=${encodePath(item.path)}",
                    )
                },
                onUnarchive = viewModel::unarchive,
                onUnarchiveAll = viewModel::unarchiveAll,
            )
        }

        composable(ROUTE_STORAGE) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { StorageViewModel(container) }
                }
            }
            val viewModel: StorageViewModel = viewModel(factory = factory)
            val usage by viewModel.usage.collectAsStateWithLifecycle()
            val offlineFolders by viewModel.offlineFolders.collectAsStateWithLifecycle()
            val shareLabels by viewModel.shareLabels.collectAsStateWithLifecycle()
            val covers by viewModel.covers.collectAsStateWithLifecycle()
            val thumbnailLimitMb by viewModel.thumbnailLimitMb.collectAsStateWithLifecycle()
            val working by viewModel.working.collectAsStateWithLifecycle()

            StorageScreen(
                usage = usage,
                offlineFolders = offlineFolders,
                shareLabels = shareLabels,
                covers = covers,
                thumbnailLimitMb = thumbnailLimitMb,
                working = working,
                onBack = { navController.popBackStack() },
                onRefresh = viewModel::refresh,
                onClearThumbnails = viewModel::clearThumbnails,
                onClearFullImages = viewModel::clearFullImages,
                onClearShares = viewModel::clearShares,
                onThumbnailLimit = viewModel::setThumbnailLimit,
                onClearExif = viewModel::clearExifIndex,
                onClearOfflineOriginals = viewModel::clearOfflineOriginals,
                onCancelOffline = viewModel::cancelOffline,
                onRemoveOffline = viewModel::removeOffline,
            )
        }

        composable(
            route = ROUTE_BROWSE,
            arguments = listOf(
                navArgument(ARG_SHARE_ID) { type = NavType.StringType },
                navArgument(ARG_PATH) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(ARG_OFFLINE) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            val shareId = entry.arguments?.getString(ARG_SHARE_ID).orEmpty()
            val initialPath = decodePath(entry.arguments?.getString(ARG_PATH))
            val forceOffline = entry.arguments?.getBoolean(ARG_OFFLINE) ?: false
            val factory = remember(container, shareId, initialPath, forceOffline) {
                viewModelFactory {
                    initializer {
                        BrowserViewModel(
                            container = container,
                            shareId = shareId,
                            initialPath = initialPath,
                            forceOffline = forceOffline,
                        )
                    }
                }
            }
            val viewModel: BrowserViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()
            val viewerIndex by viewModel.viewerIndex.collectAsStateWithLifecycle()
            val viewerPhotos by viewModel.viewerPhotos.collectAsStateWithLifecycle()
            val scrollTarget by viewModel.scrollTarget.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val resources = LocalResources.current

            LaunchedEffect(viewModel) {
                viewModel.events.collect { event ->
                    when (event) {
                        BrowserEvent.PinLimitReached -> Toast.makeText(
                            context,
                            R.string.pin_limit,
                            Toast.LENGTH_SHORT,
                        ).show()

                        is BrowserEvent.Exported -> {
                            val message = when {
                                event.failed == 0 && event.exported > 0 ->
                                    resources.getString(R.string.export_done, event.exported)
                                event.exported > 0 ->
                                    resources.getString(
                                        R.string.export_partial,
                                        event.exported,
                                        event.failed,
                                    )
                                else -> resources.getString(R.string.export_failed)
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            BackHandler(
                enabled = viewerIndex != null ||
                    state.selecting ||
                    state.selectingFolders ||
                    state.canGoUp,
            ) {
                when {
                    viewerIndex != null -> viewModel.closeViewer()
                    state.selectingFolders -> viewModel.clearFolderSelection()
                    state.selecting -> viewModel.clearSelection()
                    else -> viewModel.up()
                }
            }

            BrowserScreen(
                state = state,
                viewerIndex = viewerIndex,
                viewerPhotos = viewerPhotos,
                onOpen = viewModel::open,
                onUp = viewModel::up,
                onBackToShares = { navController.popBackStack() },
                onJump = viewModel::jumpTo,
                onRefresh = viewModel::refresh,
                onSortChange = viewModel::setSortOrder,
                loadThumbnail = viewModel::thumbnail,
                loadFullImage = viewModel::fullImage,
                loadExif = viewModel::exif,
                onOpenViewer = viewModel::openViewer,
                onCloseViewer = viewModel::closeViewer,
                onViewerPageChange = viewModel::setViewerPage,
                onRate = viewModel::setRating,
                onRateAll = viewModel::rateAll,
                onExport = viewModel::export,
                onShare = viewModel::prepareShare,
                onSetCover = viewModel::setCover,
                onClearCover = viewModel::clearCover,
                onGroupChange = viewModel::setGroupBy,
                onIndexFolder = viewModel::indexFolder,
                onCancelIndex = viewModel::cancelIndex,
                onFilterChange = viewModel::setFilter,
                onColumnsChange = viewModel::setColumns,
                onThumbnailShapeChange = viewModel::setThumbnailShape,
                onToggleSelect = viewModel::toggleSelection,
                onToggleSelectAll = viewModel::toggleSelectAll,
                onClearSelection = viewModel::clearSelection,
                onTogglePin = viewModel::togglePin,
                onOfflineStart = viewModel::startOffline,
                onOfflineCancel = viewModel::cancelOffline,
                onOfflineRemove = viewModel::removeOffline,
                onOfflineStartFor = viewModel::startOfflineFor,
                onOfflineCancelFor = viewModel::cancelOfflineFor,
                onOfflineRemoveFor = viewModel::removeOfflineFor,
                onToggleFolderSelect = viewModel::toggleFolderSelection,
                onToggleSelectAllFolders = viewModel::toggleSelectAllFolders,
                onClearFolderSelection = viewModel::clearFolderSelection,
                onArchiveFolders = viewModel::archiveFolders,
                onUndoLast = viewModel::undoLast,
                onClearFolderCover = viewModel::clearFolderCover,
                scrollTarget = scrollTarget,
                onScrollTargetConsumed = viewModel::consumeScrollTarget,
                onToggleHideArchived = viewModel::toggleHideArchived,
            )
        }

        composable(ROUTE_EDIT) {
            ShareEditRoute(
                container = container,
                profileId = null,
                onDone = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_EDIT_EXISTING,
            arguments = listOf(navArgument(ARG_PROFILE_ID) { type = NavType.StringType }),
        ) { entry ->
            ShareEditRoute(
                container = container,
                profileId = entry.arguments?.getString(ARG_PROFILE_ID),
                onDone = { navController.popBackStack() },
            )
        }
    }
}

@Composable
private fun ShareEditRoute(
    container: AppContainer,
    profileId: String?,
    onDone: () -> Unit,
) {
    val factory = remember(container, profileId) {
        viewModelFactory {
            initializer { ShareEditViewModel(container.settings, profileId) }
        }
    }
    val viewModel: ShareEditViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.finished) {
        if (state.finished) onDone()
    }

    ShareEditScreen(
        state = state,
        onBack = onDone,
        onFormChange = viewModel::setForm,
        onGuestChange = viewModel::setGuest,
        onTest = viewModel::test,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
    )
}

private fun encodePath(path: String): String = Base64.encodeToString(
    path.toByteArray(Charsets.UTF_8),
    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
)

private fun decodePath(token: String?): SmbPath {
    if (token.isNullOrBlank()) return SmbPath.Root
    return runCatching {
        val bytes = Base64.decode(
            token,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        SmbPath.parse(String(bytes, Charsets.UTF_8))
    }.getOrDefault(SmbPath.Root)
}

private const val ARG_SHARE_ID = "shareId"
private const val ARG_PROFILE_ID = "profileId"
private const val ARG_PATH = "path"
private const val ARG_OFFLINE = "offline"
private const val ARG_SMART_RATING = "rating"

private const val ROUTE_SHARES = "shares"
private const val ROUTE_STORAGE = "storage"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ARCHIVE = "archive"
private const val ROUTE_SMART = "smart/{$ARG_SHARE_ID}/{$ARG_SMART_RATING}"
private const val ROUTE_BROWSE = "browse/{$ARG_SHARE_ID}?$ARG_PATH={$ARG_PATH}&$ARG_OFFLINE={$ARG_OFFLINE}"
private const val ROUTE_EDIT = "edit"
private const val ROUTE_EDIT_EXISTING = "edit/{$ARG_PROFILE_ID}"
