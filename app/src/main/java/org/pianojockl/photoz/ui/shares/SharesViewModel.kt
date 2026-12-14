package org.pianojockl.photoz.ui.shares

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.WorkspaceEntity
import org.pianojockl.photoz.data.settings.ShareProfile

class SharesViewModel(private val container: AppContainer) : ViewModel() {

    val profiles: StateFlow<List<ShareProfile>> = container.settings.profiles.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val workspaces: StateFlow<List<WorkspaceEntity>> = container.workspaces.observePinned().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun deleteShare(id: String) {
        viewModelScope.launch {
            container.settings.deleteProfile(id)
        }
    }

    fun unpin(shareId: String, path: String) {
        viewModelScope.launch {
            container.workspaces.unpin(shareId, path)
        }
    }
}
