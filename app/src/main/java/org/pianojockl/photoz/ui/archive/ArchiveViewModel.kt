package org.pianojockl.photoz.ui.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.AppContainer
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.offline.OfflineState

data class ArchivedFolderItem(
    val shareId: String,
    val path: String,
    val folderLabel: String,
    val shareLabel: String,
    val offline: OfflineFolderEntity?,
    val cover: FolderCoverEntity?,
)

class ArchiveViewModel(private val container: AppContainer) : ViewModel() {

    val folders: StateFlow<List<ArchivedFolderItem>> = combine(
        container.settings.archivedFolders,
        container.settings.profiles,
        container.workspaces.observeOfflineAll(),
        container.covers.observeAll(),
    ) { keys, profiles, offlineList, covers ->
        val profilesById = profiles.associateBy { it.id }
        val offlineByKey = offlineList
            .filter { it.state != OfflineState.CANCELLED }
            .associateBy { "${it.shareId}|${it.path}" }
        val coversByKey = covers.associateBy { "${it.shareId}|${it.folder}" }
        keys.mapNotNull { key ->
            val separator = key.indexOf('|')
            if (separator <= 0) return@mapNotNull null
            val shareId = key.substring(0, separator)
            val path = key.substring(separator + 1)
            val profile = profilesById[shareId] ?: return@mapNotNull null
            ArchivedFolderItem(
                shareId = shareId,
                path = path,
                folderLabel = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" },
                shareLabel = profile.displayLabel,
                offline = offlineByKey[key],
                cover = coversByKey[key],
            )
        }.sortedWith(
            compareBy<ArchivedFolderItem> { it.shareLabel.lowercase() }.thenBy { it.path.lowercase() },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun unarchive(item: ArchivedFolderItem) {
        viewModelScope.launch {
            container.settings.setFoldersArchived(item.shareId, listOf(item.path), false)
        }
    }

    fun unarchiveAll() {
        val current = folders.value
        if (current.isEmpty()) return
        viewModelScope.launch {
            current.groupBy { it.shareId }.forEach { (shareId, items) ->
                container.settings.setFoldersArchived(shareId, items.map { it.path }, false)
            }
        }
    }
}
