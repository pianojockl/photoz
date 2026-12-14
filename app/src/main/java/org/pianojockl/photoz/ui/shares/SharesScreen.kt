@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.shares

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.WorkspaceEntity
import org.pianojockl.photoz.data.settings.ShareProfile
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.ui.theme.PhotozTheme

@Composable
fun SharesScreen(
    profiles: List<ShareProfile>,
    workspaces: List<WorkspaceEntity>,
    onOpen: (ShareProfile) -> Unit,
    onOpenWorkspace: (WorkspaceEntity) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ShareProfile) -> Unit,
    onDelete: (ShareProfile) -> Unit,
    onUnpin: (WorkspaceEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<ShareProfile?>(null) }
    val profilesById = remember(profiles) { profiles.associateBy { it.id } }
    val visibleWorkspaces = remember(workspaces, profilesById) {
        workspaces.filter { profilesById.containsKey(it.shareId) }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.shares_title)) })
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
                if (visibleWorkspaces.isNotEmpty()) {
                    item(key = "pinned-header") {
                        SectionHeader(stringResource(R.string.pinned_folders))
                    }
                    items(visibleWorkspaces, key = { "w:${it.shareId}:${it.path}" }) { workspace ->
                        WorkspaceRow(
                            workspace = workspace,
                            shareLabel = profilesById[workspace.shareId]?.displayLabel.orEmpty(),
                            onOpen = { onOpenWorkspace(workspace) },
                            onUnpin = { onUnpin(workspace) },
                        )
                    }
                }

                item(key = "shares-header") {
                    SectionHeader(stringResource(R.string.shares_title))
                }
                items(profiles, key = { it.id }) { profile ->
                    ShareRow(
                        profile = profile,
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

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun WorkspaceRow(
    workspace: WorkspaceEntity,
    shareLabel: String,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
) {
    ListItem(
        leadingContent = {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        supportingContent = {
            Text(
                text = if (shareLabel.isBlank()) workspace.path else "$shareLabel · ${workspace.path}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    ListItem(
        leadingContent = {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        supportingContent = {
            Text(
                text = profile.connection.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    PhotozTheme {
        SharesScreen(
            profiles = listOf(
                ShareProfile("1", "Pictures", SmbConnection("nas", "pictures")),
                ShareProfile("2", "Archive", SmbConnection("nas", "archive")),
            ),
            workspaces = listOf(
                WorkspaceEntity("1", "/261208", "261208", 0),
            ),
            onOpen = {},
            onOpenWorkspace = {},
            onAdd = {},
            onEdit = {},
            onDelete = {},
            onUnpin = {},
        )
    }
}
