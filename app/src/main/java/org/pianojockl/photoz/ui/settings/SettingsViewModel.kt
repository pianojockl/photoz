package org.pianojockl.photoz.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.R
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

    private val _backupMessage = MutableStateFlow<Int?>(null)
    val backupMessage: StateFlow<Int?> = _backupMessage.asStateFlow()

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _backupMessage.value = runCatching { container.backup.export(uri) }
                .fold({ R.string.backup_exported }, { R.string.backup_failed })
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            _backupMessage.value = runCatching { container.backup.import(uri) }
                .fold({ R.string.backup_imported }, { R.string.backup_failed })
        }
    }

    fun consumeBackupMessage() {
        _backupMessage.value = null
    }
}
