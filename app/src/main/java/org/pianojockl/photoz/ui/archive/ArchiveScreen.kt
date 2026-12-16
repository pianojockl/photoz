@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.ui.components.FolderCover
import org.pianojockl.photoz.ui.formatSize
import org.pianojockl.photoz.ui.theme.SiftTheme

@Composable
fun ArchiveScreen(
    folders: List<ArchivedFolderItem>,
    onBack: () -> Unit,
    onOpenFolder: (ArchivedFolderItem) -> Unit,
    onUnarchive: (ArchivedFolderItem) -> Unit,
    onUnarchiveAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.archive_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (folders.isNotEmpty()) {
                        TextButton(onClick = onUnarchiveAll) {
                            Text(stringResource(R.string.archive_unarchive_all))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (folders.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
            ) {
                Text(
                    text = stringResource(R.string.archive_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(folders, key = { "${it.shareId}|${it.path}" }) { item ->
                    ArchiveRow(
                        folder = item,
                        onOpen = { onOpenFolder(item) },
                        onUnarchive = { onUnarchive(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchiveRow(
    folder: ArchivedFolderItem,
    onOpen: () -> Unit,
    onUnarchive: () -> Unit,
) {
    val offlineText = offlineSummary(folder.offline)
    val detail = listOfNotNull(
        folder.shareLabel.takeIf { it.isNotBlank() },
        folder.path,
        offlineText,
    ).joinToString(" · ")
    ListItem(
        leadingContent = {
            FolderCover(cover = folder.cover, modifier = Modifier.size(44.dp))
        },
        supportingContent = {
            Text(text = detail, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            IconButton(onClick = onUnarchive) {
                Icon(
                    imageVector = Icons.Default.Unarchive,
                    contentDescription = stringResource(R.string.archive_unarchive),
                )
            }
        },
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        Text(
            text = folder.folderLabel,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun offlineSummary(offline: OfflineFolderEntity?): String? {
    if (offline == null) return null
    return when (offline.state) {
        OfflineState.QUEUED, OfflineState.RUNNING ->
            stringResource(R.string.home_chip_offline_downloading, offline.done, offline.total)

        OfflineState.DONE -> if (offline.mode == OfflineMode.ORIGINALS && offline.bytes > 0) {
            stringResource(R.string.home_chip_offline_originals, formatSize(offline.bytes))
        } else {
            stringResource(R.string.home_chip_offline_previews, offline.done)
        }

        OfflineState.FAILED -> stringResource(R.string.home_chip_offline_failed)
        OfflineState.CANCELLED -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun ArchiveScreenPreview() {
    SiftTheme {
        ArchiveScreen(
            folders = listOf(
                ArchivedFolderItem(
                    shareId = "1",
                    path = "/2023/old",
                    folderLabel = "old",
                    shareLabel = "Pictures",
                    offline = null,
                    cover = null,
                ),
            ),
            onBack = {},
            onOpenFolder = {},
            onUnarchive = {},
            onUnarchiveAll = {},
        )
    }
}
