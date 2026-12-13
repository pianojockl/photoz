package org.pianojockl.photoz.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.ui.browser.BrowserScreen
import org.pianojockl.photoz.ui.browser.BrowserViewModel
import org.pianojockl.photoz.ui.settings.SettingsScreen
import org.pianojockl.photoz.ui.settings.SettingsViewModel

@Composable
fun PhotozNavHost(container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_BROWSE,
        modifier = modifier,
    ) {
        composable(ROUTE_BROWSE) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { BrowserViewModel(container.settings, container.smbClients) }
                }
            }
            val viewModel: BrowserViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()

            BackHandler(enabled = state.canGoUp) { viewModel.up() }

            BrowserScreen(
                state = state,
                onOpen = viewModel::open,
                onUp = viewModel::up,
                onJump = viewModel::jumpTo,
                onRefresh = viewModel::refresh,
                onSortChange = viewModel::setSortOrder,
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
            )
        }

        composable(ROUTE_SETTINGS) {
            val factory = remember(container) {
                viewModelFactory {
                    initializer { SettingsViewModel(container.settings) }
                }
            }
            val viewModel: SettingsViewModel = viewModel(factory = factory)
            val state by viewModel.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.finished) {
                if (state.finished) navController.popBackStack()
            }

            SettingsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onFormChange = viewModel::setForm,
                onGuestChange = viewModel::setGuest,
                onTest = viewModel::test,
                onSave = viewModel::save,
            )
        }
    }
}

private const val ROUTE_BROWSE = "browse"
private const val ROUTE_SETTINGS = "settings"
