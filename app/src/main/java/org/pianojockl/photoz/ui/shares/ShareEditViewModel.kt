package org.pianojockl.photoz.ui.shares

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.SmbSession
import org.pianojockl.photoz.data.smb.toSmbFailure
import java.util.UUID

data class ShareForm(
    val label: String = "",
    val host: String = "",
    val share: String = "",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val guest: Boolean = false,
)

sealed interface EditMessage {
    data object MissingFields : EditMessage
    data class TestSucceeded(val folders: Int, val photos: Int) : EditMessage
    data class Failed(val reason: String) : EditMessage
}

data class ShareEditUiState(
    val form: ShareForm = ShareForm(),
    val existingId: String? = null,
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val testing: Boolean = false,
    val finished: Boolean = false,
    val message: EditMessage? = null,
)

class ShareEditViewModel(
    private val settings: SettingsRepository,
    private val profileId: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(ShareEditUiState())
    val state: StateFlow<ShareEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = profileId?.let { settings.profile(it) }
            _state.update { state ->
                if (state.loaded) {
                    state
                } else {
                    state.copy(
                        loaded = true,
                        existingId = profile?.id,
                        form = profile?.toForm() ?: ShareForm(),
                    )
                }
            }
        }
    }

    fun setForm(form: ShareForm) {
        _state.update { it.copy(form = form, message = null) }
    }

    fun setGuest(guest: Boolean) {
        _state.update { it.copy(form = it.form.copy(guest = guest), message = null) }
    }

    fun save() {
        val connection = validate() ?: return
        val form = _state.value.form
        val id = _state.value.existingId ?: UUID.randomUUID().toString()
        val label = form.label.trim().ifEmpty { connection.share }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, message = null) }
            runCatching { settings.saveProfile(ShareProfile(id, label, connection)) }
                .onSuccess {
                    _state.update { it.copy(saving = false, finished = true) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            saving = false,
                            message = EditMessage.Failed(error.message ?: "Could not save the share"),
                        )
                    }
                }
        }
    }

    fun delete() {
        val id = _state.value.existingId ?: return
        viewModelScope.launch {
            runCatching { settings.deleteProfile(id) }
                .onSuccess { _state.update { it.copy(finished = true) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(message = EditMessage.Failed(error.message ?: "Could not delete the share"))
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
            _state.update { state ->
                val message = result.fold(
                    onSuccess = { entries ->
                        EditMessage.TestSucceeded(
                            folders = entries.count { it.isDirectory },
                            photos = entries.count { it.isPhoto },
                        )
                    },
                    onFailure = { error -> EditMessage.Failed(error.toSmbFailure().message.orEmpty()) },
                )
                state.copy(testing = false, message = message)
            }
        }
    }

    private fun validate(): SmbConnection? {
        val form = _state.value.form
        val host = SmbConnection.normalizeHost(form.host)
        val share = SmbConnection.normalizeShare(form.share)
        if (host.isEmpty() || share.isEmpty()) {
            _state.update { it.copy(message = EditMessage.MissingFields) }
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

    private fun ShareProfile.toForm(): ShareForm = ShareForm(
        label = label,
        host = connection.host,
        share = connection.share,
        username = connection.username,
        password = connection.password,
        domain = connection.domain,
        guest = connection.guest,
    )
}
