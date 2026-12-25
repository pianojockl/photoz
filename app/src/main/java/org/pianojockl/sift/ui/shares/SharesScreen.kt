@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.sift.ui.shares

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.sift.R
import org.pianojockl.sift.data.db.FolderCoverEntity
import org.pianojockl.sift.data.db.OfflineFolderEntity
import org.pianojockl.sift.data.db.Rating
import org.pianojockl.sift.data.db.WorkspaceEntity
import org.pianojockl.sift.data.offline.OfflineState
import org.pianojockl.sift.data.settings.RecentFolder
import org.pianojockl.sift.data.settings.ShareProfile
import org.pianojockl.sift.data.smb.SmbConnection
import org.pianojockl.sift.data.vpn.RethinkVpn
import org.pianojockl.sift.data.vpn.messageRes
import org.pianojockl.sift.ui.components.FolderCard
import org.pianojockl.sift.ui.components.FolderCover
import org.pianojockl.sift.ui.components.OfflineStatusChip
import org.pianojockl.sift.ui.components.StatusChip
import org.pianojockl.sift.ui.formatDate
import org.pianojockl.sift.ui.theme.SiftSemanticColors
import org.pianojockl.sift.ui.theme.SiftTheme
import kotlinx.coroutines.launch

@Composable
fun SharesScreen(
    profiles: List<ShareProfile>,
    workspaces: List<WorkspaceEntity>,
    recent: List<RecentFolder>,
    offline: Map<String, OfflineFolderEntity>,
    covers: Map<String, FolderCoverEntity>,
    ratingCounts: Map<String, Map<Rating, Int>>,
    rethinkEnabled: Boolean,
    rethinkWgIds: String,
    rethinkActive: Boolean,
    onRethinkActiveChange: (Boolean) -> Unit,
    onOpen: (ShareProfile) -> Unit,
    onOpenWorkspace: (WorkspaceEntity) -> Unit,
    onOpenRecent: (RecentFolder) -> Unit,
    onOpenOffline: (OfflineFolderEntity) -> Unit,
    onOpenSmartList: (String, Rating) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ShareProfile) -> Unit,
    onDelete: (ShareProfile) -> Unit,
    onUnpin: (WorkspaceEntity) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val rethinkInstalled = remember(context) { RethinkVpn.isInstalled(context) }
    var pendingDelete by remember { mutableStateOf<ShareProfile?>(null) }
    val profilesById = remember(profiles) { profiles.associateBy { it.id } }
    val visibleWorkspaces = remember(workspaces, profilesById) {
        workspaces.filter { profilesById.containsKey(it.shareId) }
    }
    val visibleRecent = remember(recent, profilesById) {
        recent.filter { profilesById.containsKey(it.shareId) }
    }
    val offlineCounts = remember(offline) {
        offline.values.groupingBy { it.shareId }.eachCount()
    }
    val offlineShelf = remember(offline, profilesById) {
        offline.values
            .filter { it.state != OfflineState.CANCELLED && profilesById.containsKey(it.shareId) }
            .sortedWith(
                compareBy(
                    { if (it.state == OfflineState.DONE) 0 else 1 },
                    { profilesById[it.shareId]?.displayLabel.orEmpty().lowercase() },
                    { it.path.lowercase() },
                ),
            )
    }
    val continueFolder = visibleRecent.firstOrNull()
    val moreRecent = visibleRecent.drop(1)
    val smartItems = remember(profiles, ratingCounts) {
        profiles.flatMap { profile ->
            val counts = ratingCounts[profile.id].orEmpty()
            buildList {
                counts[Rating.KEEPER]?.takeIf { it > 0 }?.let {
                    add(SmartItem(profile.id, profile.displayLabel, Rating.KEEPER, it))
                }
                counts[Rating.REJECT]?.takeIf { it > 0 }?.let {
                    add(SmartItem(profile.id, profile.displayLabel, Rating.REJECT, it))
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (rethinkEnabled && rethinkInstalled) {
                        IconButton(
                            onClick = {
                                val nextActive = !rethinkActive
                                val result = RethinkVpn.toggle(context, rethinkActive, rethinkWgIds)
                                Toast.makeText(
                                    context,
                                    result.messageRes(),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                val expected = if (nextActive) {
                                    org.pianojockl.sift.data.vpn.RethinkAction.STARTED
                                } else {
                                    org.pianojockl.sift.data.vpn.RethinkAction.STOPPED
                                }
                                if (result == expected) {
                                    onRethinkActiveChange(nextActive)
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = stringResource(
                                    if (rethinkActive) {
                                        R.string.rethink_toggle_active
                                    } else {
                                        R.string.rethink_toggle_inactive
                                    },
                                ),
                                tint = if (rethinkActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    IconButton(onClick = onOpenStorage) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = stringResource(R.string.storage_open),
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.settings_open),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.shares_add)) },
            )
        },
    ) { innerPadding ->
        if (profiles.isEmpty()) {
            NoSharesState(
                onAdd = onAdd,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                continueFolder?.let { folder ->
                    item(key = "continue-header") {
                        SectionHeader(stringResource(R.string.home_continue))
                    }
                    item(key = "continue-card") {
                        val shareLabel = profilesById[folder.shareId]?.displayLabel.orEmpty()
                        val offlineRecord = offline["${folder.shareId}|${folder.path}"]
                        FolderCard(
                            title = folder.label.ifBlank { folder.path },
                            subtitle = listOfNotNull(
                                shareLabel.takeIf { it.isNotBlank() },
                                formatDate(folder.openedAt).takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            cover = covers["${folder.shareId}|${folder.path}"],
                            coverHeight = 148.dp,
                            coverIconSize = 40.dp,
                            badge = if (offlineRecord != null) {
                                { OfflineStatusChip(offlineRecord) }
                            } else {
                                null
                            },
                            onClick = { onOpenRecent(folder) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }

                if (smartItems.isNotEmpty()) {
                    item(key = "smart-header") {
                        SectionHeader(stringResource(R.string.smart_lists))
                    }
                    item(key = "smart-row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = smartItems,
                                key = { "${it.shareId}|${it.rating}" },
                            ) { item ->
                                SmartListCard(
                                    item = item,
                                    onClick = { onOpenSmartList(item.shareId, item.rating) },
                                )
                            }
                        }
                    }
                }

                if (offlineShelf.isNotEmpty()) {
                    item(key = "offline-shelf-header") {
                        SectionHeader(stringResource(R.string.home_offline_shelf))
                    }
                    item(key = "offline-shelf-row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = offlineShelf,
                                key = { "${it.shareId}|${it.path}" },
                            ) { folder ->
                                val shareLabel = profilesById[folder.shareId]?.displayLabel.orEmpty()
                                val title = folder.path.trimEnd('/').substringAfterLast('/')
                                    .ifEmpty { shareLabel.ifBlank { "/" } }
                                FolderCard(
                                    title = title,
                                    subtitle = folder.path.trimEnd('/').substringAfterLast('/').let { name ->
                                        if (name.isBlank()) shareLabel else folder.path
                                    },
                                    cover = covers["${folder.shareId}|${folder.path}"],
                                    coverHeight = 96.dp,
                                    badge = { OfflineStatusChip(folder) },
                                    onClick = if (folder.state == OfflineState.DONE) {
                                        { onOpenOffline(folder) }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.width(156.dp),
                                )
                            }
                        }
                    }
                }

                if (moreRecent.isNotEmpty()) {
                    item(key = "recent-header") {
                        SectionHeader(stringResource(R.string.home_recent))
                    }
                    item(key = "recent-row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = moreRecent,
                                key = { "${it.shareId}|${it.path}" },
                            ) { folder ->
                                val shareLabel = profilesById[folder.shareId]?.displayLabel.orEmpty()
                                val offlineRecord = offline["${folder.shareId}|${folder.path}"]
                                FolderCard(
                                    title = folder.label.ifBlank { folder.path },
                                    subtitle = shareLabel,
                                    cover = covers["${folder.shareId}|${folder.path}"],
                                    coverHeight = 96.dp,
                                    badge = if (offlineRecord != null) {
                                        { OfflineStatusChip(offlineRecord) }
                                    } else {
                                        null
                                    },
                                    onClick = { onOpenRecent(folder) },
                                    modifier = Modifier.width(156.dp),
                                )
                            }
                        }
                    }
                }

                if (visibleWorkspaces.isNotEmpty()) {
                    item(key = "pinned-header") {
                        SectionHeader(stringResource(R.string.home_pinned))
                    }
                    items(visibleWorkspaces, key = { "w:${it.shareId}:${it.path}" }) { workspace ->
                        WorkspaceRow(
                            workspace = workspace,
                            shareLabel = profilesById[workspace.shareId]?.displayLabel.orEmpty(),
                            offline = offline["${workspace.shareId}|${workspace.path}"],
                            cover = covers["${workspace.shareId}|${workspace.path}"],
                            onOpen = { onOpenWorkspace(workspace) },
                            onUnpin = { onUnpin(workspace) },
                        )
                    }
                }

                item(key = "shares-header") {
                    SectionHeader(stringResource(R.string.shares_section))
                }
                items(profiles, key = { it.id }) { profile ->
                    ShareRow(
                        profile = profile,
                        offlineCount = offlineCounts[profile.id] ?: 0,
                        cover = covers["${profile.id}|/"],
                        onOpen = { onOpen(profile) },
                        onEdit = { onEdit(profile) },
                        onDelete = { pendingDelete = profile },
                    )
                }
            }
        }
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.shares_delete_title)) },
            text = { Text(stringResource(R.string.shares_delete_text, profile.displayLabel)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(profile)
                        pendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private data class SmartItem(
    val shareId: String,
    val shareLabel: String,
    val rating: Rating,
    val count: Int,
)

@Composable
private fun SmartListCard(item: SmartItem, onClick: () -> Unit) {
    val tint = if (item.rating == Rating.KEEPER) {
        SiftSemanticColors.keeper
    } else {
        SiftSemanticColors.reject
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .width(168.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (item.rating == Rating.KEEPER) {
                    Icons.Default.Star
                } else {
                    Icons.Default.Block
                },
                contentDescription = null,
                tint = tint,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (item.rating == Rating.KEEPER) {
                            R.string.smart_keepers_count
                        } else {
                            R.string.smart_rejects_count
                        },
                        item.count,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Text(
                    text = item.shareLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun WorkspaceRow(
    workspace: WorkspaceEntity,
    shareLabel: String,
    offline: OfflineFolderEntity?,
    cover: FolderCoverEntity?,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
) {
    val lastSegment = workspace.path.trimEnd('/').substringAfterLast('/')
    val location = when {
        shareLabel.isBlank() -> workspace.path
        workspace.label == lastSegment -> shareLabel
        else -> "$shareLabel · ${workspace.path}"
    }
    ListItem(
        leadingContent = {
            FolderCover(cover = cover, modifier = Modifier.size(48.dp))
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = location,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OfflineStatusChip(offline)
            }
        },
        trailingContent = {
            IconButton(onClick = onUnpin) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.unpin_folder),
                )
            }
        },
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        Text(
            text = workspace.label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShareRow(
    profile: ShareProfile,
    offlineCount: Int,
    cover: FolderCoverEntity?,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    ListItem(
        leadingContent = {
            FolderCover(cover = cover, modifier = Modifier.size(48.dp))
        },
        supportingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = profile.connection.displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (offlineCount > 0) {
                    StatusChip(stringResource(R.string.shares_offline_count, offlineCount))
                }
            }
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.shares_menu),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        },
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        Text(
            text = profile.displayLabel,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoSharesState(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.shares_empty_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.shares_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAdd) {
            Text(stringResource(R.string.shares_add))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SharesScreenPreview() {
    SiftTheme {
        SharesScreen(
            profiles = listOf(
                ShareProfile("1", "Pictures", SmbConnection("nas", "pictures")),
                ShareProfile("2", "Archive", SmbConnection("nas", "archive")),
            ),
            workspaces = listOf(
                WorkspaceEntity("1", "/261208", "261208", 0),
            ),
            recent = listOf(
                RecentFolder("1", "/261208", "261208", 0L),
            ),
            offline = emptyMap(),
            covers = emptyMap(),
            ratingCounts = emptyMap(),
            rethinkEnabled = false,
            rethinkWgIds = "",
            rethinkActive = false,
            onRethinkActiveChange = {},
            onOpen = {},
            onOpenWorkspace = {},
            onOpenRecent = {},
            onOpenOffline = {},
            onOpenSmartList = { _, _ -> },
            onAdd = {},
            onEdit = {},
            onDelete = {},
            onUnpin = {},
            onOpenStorage = {},
            onOpenSettings = {},
        )
    }
}
