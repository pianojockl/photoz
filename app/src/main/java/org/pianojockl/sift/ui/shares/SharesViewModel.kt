package org.pianojockl.sift.ui.shares

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.sift.AppContainer
import org.pianojockl.sift.data.db.FolderCoverEntity
import org.pianojockl.sift.data.db.OfflineFolderEntity
import org.pianojockl.sift.data.db.Rating
import org.pianojockl.sift.data.db.WorkspaceEntity
import org.pianojockl.sift.data.offline.OfflineState
import org.pianojockl.sift.data.settings.RecentFolder
import org.pianojockl.sift.data.settings.ShareProfile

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

    val recentFolders: StateFlow<List<RecentFolder>> = container.settings.recentFolders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    /** User-chosen folder covers keyed by "shareId|folder". */
    val covers: StateFlow<Map<String, FolderCoverEntity>> =
        container.covers.observeAll()
            .map { list -> list.associateBy { "${it.shareId}|${it.folder}" } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    /** Offline records keyed by "shareId|path". */
    val offline: StateFlow<Map<String, OfflineFolderEntity>> =
        container.workspaces.observeOfflineAll()
            .map { folders ->
                folders
                    .filter { it.state != OfflineState.CANCELLED }
                    .associateBy { "${it.shareId}|${it.path}" }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    /** Keeper/reject counts per share, for the home smart lists. */
    val ratingCounts: StateFlow<Map<String, Map<Rating, Int>>> =
        container.photos.observeRatingCounts()
            .map { list ->
                list.groupBy { it.shareId }.mapValues { (_, rows) ->
                    rows.associate { it.rating to it.count }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    val rethinkEnabled: StateFlow<Boolean> = container.settings.rethinkEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val rethinkWgIds: StateFlow<String> = container.settings.rethinkWgIds.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val rethinkActive: StateFlow<Boolean> = container.settings.rethinkActive.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setRethinkActive(active: Boolean) {
        viewModelScope.launch { container.settings.setRethinkActive(active) }
    }

    fun deleteShare(id: String) {
        viewModelScope.launch {
            container.settings.deleteProfile(id)
            container.covers.clearShare(id)
        }
    }

    fun unpin(shareId: String, path: String) {
        viewModelScope.launch {
            container.workspaces.unpin(shareId, path)
        }
    }
}
