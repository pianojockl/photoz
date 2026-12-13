package org.pianojockl.photoz.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.SmbSession
import org.pianojockl.photoz.data.smb.toSmbFailure

data class SettingsForm(
    val host: String = "",
    val share: String = "",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val guest: Boolean = false,
)

sealed interface SettingsMessage {
    data object MissingFields : SettingsMessage
    data class TestSucceeded(val folders: Int, val photos: Int) : SettingsMessage
    data class Failed(val reason: String) : SettingsMessage
}

data class SettingsUiState(
    val form: SettingsForm = SettingsForm(),
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val testing: Boolean = false,
    val finished: Boolean = false,
    val message: SettingsMessage? = null,
)

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val current = settings.connection.first()
            _state.update { state ->
                if (state.loaded) {
                    state
                } else {
                    state.copy(
                        loaded = true,
                        form = current?.toForm() ?: SettingsForm(),
                    )
                }
            }
        }
    }

    fun setForm(form: SettingsForm) {
        _state.update { it.copy(form = form, message = null) }
    }

    fun setGuest(guest: Boolean) {
        _state.update { it.copy(form = it.form.copy(guest = guest), message = null) }
    }

    fun save() {
        val connection = validate() ?: return
        viewModelScope.launch {
            _state.update { it.copy(saving = true, message = null) }
            runCatching { settings.save(connection) }
                .onSuccess { _state.update { it.copy(saving = false, finished = true) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            saving = false,
                            message = SettingsMessage.Failed(error.message ?: "Could not save settings"),
                        )
                    }
                }
        }
    }

    fun test() {
        val connection = validate() ?: return
        viewModelScope.launch {
            _state.update { it.copy(testing = true, message = null) }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    SmbSession(connection).use { it.list(SmbPath.Root) }
                }
            }
            _state.update {
                val message = result.fold(
                    onSuccess = { entries ->
                        SettingsMessage.TestSucceeded(
                            folders = entries.count { entry -> entry.isDirectory },
                            photos = entries.count { entry -> entry.isPhoto },
                        )
                    },
                    onFailure = { error -> SettingsMessage.Failed(error.toSmbFailure().message.orEmpty()) },
                )
                it.copy(testing = false, message = message)
            }
        }
    }

    private fun validate(): SmbConnection? {
        val form = _state.value.form
        val host = SmbConnection.normalizeHost(form.host)
        val share = SmbConnection.normalizeShare(form.share)
        if (host.isEmpty() || share.isEmpty()) {
            _state.update { it.copy(message = SettingsMessage.MissingFields) }
            return null
        }
        return SmbConnection(
            host = host,
            share = share,
            username = if (form.guest) "" else form.username.trim(),
            password = if (form.guest) "" else form.password,
            domain = if (form.guest) "" else form.domain.trim(),
            guest = form.guest,
        )
    }

    private fun SmbConnection.toForm(): SettingsForm = SettingsForm(
        host = host,
        share = share,
        username = username,
        password = password,
        domain = domain,
        guest = guest,
    )
}
