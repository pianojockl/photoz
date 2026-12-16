package org.pianojockl.photoz.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.settings.AppAccent
import org.pianojockl.photoz.data.settings.AppThemeMode

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = container.settings.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppThemeMode.SYSTEM,
    )

    val accent: StateFlow<AppAccent> = container.settings.accent.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppAccent.MAUVE,
    )

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { container.settings.setThemeMode(mode) }
    }

    fun setAccent(accent: AppAccent) {
        viewModelScope.launch { container.settings.setAccent(accent) }
    }
}
