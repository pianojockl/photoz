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
import org.pianojockl.photoz.data.backup.BackupInfo
import org.pianojockl.photoz.data.backup.BackupPassphraseException
import org.pianojockl.photoz.data.settings.AppAccent
import org.pianojockl.photoz.data.settings.AppThemeMode

data class ImportPreview(
    val uri: Uri,
    val info: BackupInfo,
)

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

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    fun exportBackup(uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            _backupMessage.value = runCatching {
                container.backup.export(uri, passphrase)
            }.fold({ R.string.backup_exported }, { R.string.backup_failed })
        }
    }

    fun previewImport(uri: Uri) {
        viewModelScope.launch {
            runCatching { container.backup.inspect(uri) }
                .onSuccess { info -> _importPreview.value = ImportPreview(uri, info) }
                .onFailure { _backupMessage.value = R.string.backup_failed }
        }
    }

    fun confirmImport(passphrase: String?) {
        val preview = _importPreview.value ?: return
        _importPreview.value = null
        viewModelScope.launch {
            _backupMessage.value = try {
                container.backup.import(preview.uri, passphrase)
                R.string.backup_imported
            } catch (e: BackupPassphraseException) {
                R.string.backup_wrong_passphrase
            } catch (e: Exception) {
                R.string.backup_failed
            }
        }
    }

    fun dismissImport() {
        _importPreview.value = null
    }

    fun consumeBackupMessage() {
        _backupMessage.value = null
    }
}
