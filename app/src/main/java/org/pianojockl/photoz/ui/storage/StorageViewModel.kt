package org.pianojockl.photoz.ui.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.data.storage.StorageUsage

class StorageViewModel(private val container: AppContainer) : ViewModel() {

    private val _usage = MutableStateFlow(StorageUsage())
    val usage: StateFlow<StorageUsage> = _usage.asStateFlow()

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    val thumbnailLimitMb: StateFlow<Int> = container.settings.thumbnailLimitMb.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0,
    )

    val offlineFolders: StateFlow<List<OfflineFolderEntity>> =
        container.workspaces.observeOfflineAll()
            .map { folders -> folders.filter { it.state != OfflineState.CANCELLED } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    val covers: StateFlow<Map<String, FolderCoverEntity>> =
        container.covers.observeAll()
            .map { list -> list.associateBy { "${it.shareId}|${it.folder}" } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    val shareLabels: StateFlow<Map<String, String>> = container.settings.profiles
        .map { profiles -> profiles.associate { it.id to it.displayLabel } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _usage.value = container.cache.usage()
        }
    }

    fun clearThumbnails() = perform {
        container.cache.clearThumbnails()
        // Previews-only offline folders no longer have anything on disk.
        container.workspaces.markPreviewsCleared()
    }

    fun clearFullImages() = perform {
        container.cache.clearFullImages()
    }

    fun clearShares() = perform {
        container.cache.clearShares()
    }

    fun clearExifIndex() = perform {
        container.cache.clearExifIndex()
    }

    fun clearOfflineOriginals() = perform {
        val originals = container.workspaces.allOffline()
            .filter { it.mode == OfflineMode.ORIGINALS }
        originals.forEach { container.cancelOffline(it.shareId, it.path) }
        container.cache.clearOfflineOriginals()
        originals.forEach { container.workspaces.deleteOffline(it.shareId, it.path) }
    }

    fun setThumbnailLimit(limitMb: Int) {
        viewModelScope.launch {
            container.settings.setThumbnailLimitMb(limitMb)
            if (limitMb > 0) {
                container.cache.trimThumbnails(limitMb * 1024L * 1024L)
            }
            _usage.value = container.cache.usage()
        }
    }

    fun cancelOffline(folder: OfflineFolderEntity) {
        container.cancelOffline(folder.shareId, folder.path)
        viewModelScope.launch {
            container.workspaces.markCancelled(folder.shareId, folder.path)
        }
    }

    fun removeOffline(folder: OfflineFolderEntity) = perform {
        container.cancelOffline(folder.shareId, folder.path)
        container.offlineFiles.deleteFolder(folder.shareId, folder.path)
        container.workspaces.deleteOffline(folder.shareId, folder.path)
    }

    private fun perform(block: suspend () -> Unit) {
        if (_working.value) return
        viewModelScope.launch {
            _working.value = true
            try {
                block()
                _usage.value = container.cache.usage()
            } finally {
                _working.value = false
            }
        }
    }
}
