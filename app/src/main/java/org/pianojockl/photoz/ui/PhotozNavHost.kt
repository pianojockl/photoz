package org.pianojockl.photoz.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.ui.browser.BrowserScreen
import org.pianojockl.photoz.ui.browser.BrowserViewModel
import org.pianojockl.photoz.ui.shares.ShareEditScreen
import org.pianojockl.photoz.ui.shares.ShareEditViewModel
import org.pianojockl.photoz.ui.shares.SharesScreen
import org.pianojockl.photoz.ui.shares.SharesViewModel

@Composable
fun PhotozNavHost(container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_SHARES,
        modifier = modifier,
    ) {
        composable(ROUTE_SHARES) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { SharesViewModel(container.settings) }
                }
            }
            val viewModel: SharesViewModel = viewModel(factory = factory)
            val profiles by viewModel.profiles.collectAsStateWithLifecycle()

            SharesScreen(
                profiles = profiles,
                onOpen = { profile -> navController.navigate("browse/${profile.id}") },
                onAdd = { navController.navigate(ROUTE_EDIT) },
                onEdit = { profile -> navController.navigate("edit/${profile.id}") },
                onDelete = { profile -> viewModel.delete(profile.id) },
            )
        }

        composable(
            route = ROUTE_BROWSE,
            arguments = listOf(navArgument(ARG_SHARE_ID) { type = NavType.StringType }),
        ) { entry ->
            val shareId = entry.arguments?.getString(ARG_SHARE_ID).orEmpty()
            val factory = remember(container, shareId) {
                viewModelFactory {
                    initializer {
                        BrowserViewModel(container = container, shareId = shareId)
                    }
                }
            }
            val viewModel: BrowserViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()
            val viewerIndex by viewModel.viewerIndex.collectAsStateWithLifecycle()

            BackHandler(enabled = viewerIndex != null || state.canGoUp) {
                if (viewerIndex != null) viewModel.closeViewer() else viewModel.up()
            }

            BrowserScreen(
                state = state,
                viewerIndex = viewerIndex,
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
                onShare = viewModel::prepareShare,
                onShared = viewModel::markShared,
                onGroupChange = viewModel::setGroupBy,
                onIndexFolder = viewModel::indexFolder,
                onCancelIndex = viewModel::cancelIndex,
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

private const val ARG_SHARE_ID = "shareId"
private const val ARG_PROFILE_ID = "profileId"

private const val ROUTE_SHARES = "shares"
private const val ROUTE_BROWSE = "browse/{$ARG_SHARE_ID}"
private const val ROUTE_EDIT = "edit"
private const val ROUTE_EDIT_EXISTING = "edit/{$ARG_PROFILE_ID}"
