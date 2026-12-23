@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.storage

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.data.storage.CacheUsage
import org.pianojockl.photoz.data.storage.StorageUsage
import org.pianojockl.photoz.ui.components.FolderCover
import org.pianojockl.photoz.ui.formatSize
import org.pianojockl.photoz.ui.theme.SiftTheme

private enum class ClearTarget { THUMBNAILS, FULL, SHARES, EXIF, OFFLINE }

@Composable
fun StorageScreen(
    usage: StorageUsage,
    offlineFolders: List<OfflineFolderEntity>,
    shareLabels: Map<String, String>,
    covers: Map<String, FolderCoverEntity>,
    thumbnailLimitMb: Int,
    working: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClearThumbnails: () -> Unit,
    onClearFullImages: () -> Unit,
    onClearShares: () -> Unit,
    onThumbnailLimit: (Int) -> Unit,
    onClearExif: () -> Unit,
    onClearOfflineOriginals: () -> Unit,
    onCancelOffline: (OfflineFolderEntity) -> Unit,
    onRemoveOffline: (OfflineFolderEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<ClearTarget?>(null) }
    var pendingFolder by remember { mutableStateOf<OfflineFolderEntity?>(null) }
    val totalBytes = usage.cacheBytes + usage.databaseBytes
    val totalLabel = formatSize(totalBytes).ifEmpty { "0 B" }
    val hasOriginals = offlineFolders.any { it.mode == OfflineMode.ORIGINALS }
    val cacheTotal = usage.cacheBytes.coerceAtLeast(1L)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.storage_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "summary") {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.storage_used, totalLabel),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.storage_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (working) {
                item(key = "working") {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            item(key = "caches-header") { SectionHeader(stringResource(R.string.storage_caches)) }

            item(key = "thumbnails") {
                CacheRow(
                    title = stringResource(R.string.storage_thumbnails),
                    icon = Icons.Default.Image,
                    usage = usage.thumbnails,
                    fraction = usage.thumbnails.bytes.toFloat() / cacheTotal,
                    enabled = !working,
                    onDelete = { pending = ClearTarget.THUMBNAILS },
                )
            }
            item(key = "full") {
                CacheRow(
                    title = stringResource(R.string.storage_full),
                    icon = Icons.Default.Download,
                    usage = usage.fullImages,
                    fraction = usage.fullImages.bytes.toFloat() / cacheTotal,
                    enabled = !working,
                    onDelete = { pending = ClearTarget.FULL },
                )
            }
            item(key = "shares") {
                CacheRow(
                    title = stringResource(R.string.storage_shares),
                    icon = Icons.Default.Share,
                    usage = usage.shares,
                    fraction = usage.shares.bytes.toFloat() / cacheTotal,
                    enabled = !working,
                    onDelete = { pending = ClearTarget.SHARES },
                )
            }

            item(key = "limit") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.storage_limit_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.storage_limit_label),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0, 512, 1024, 2048, 4096).forEach { option ->
                            FilterChip(
                                selected = thumbnailLimitMb == option,
                                onClick = { onThumbnailLimit(option) },
                                label = {
                                    Text(
                                        when {
                                            option == 0 -> stringResource(R.string.storage_limit_unlimited)
                                            option >= 1024 -> stringResource(
                                                R.string.storage_limit_gb,
                                                option / 1024,
                                            )
                                            else -> stringResource(R.string.storage_limit_mb, option)
                                        },
                                    )
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.storage_limit_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "exif") {
                ListItem(
                    leadingContent = { Icon(Icons.Default.Refresh, contentDescription = null) },
                    supportingContent = {
                        Text(
                            stringResource(
                                R.string.storage_exif_detail,
                                usage.exifPhotos,
                                usage.exifFolders,
                            ),
                        )
                    },
                    trailingContent = {
                        TextButton(
                            onClick = { pending = ClearTarget.EXIF },
                            enabled = !working && usage.exifPhotos > 0,
                        ) {
                            Text(stringResource(R.string.action_delete))
                        }
                    },
                ) {
                    Text(stringResource(R.string.storage_exif))
                }
            }

            item(key = "database") {
                ListItem(
                    leadingContent = { Icon(Icons.Default.Storage, contentDescription = null) },
                    supportingContent = {
                        Text(
                            if (usage.databaseBytes > 0) {
                                formatSize(usage.databaseBytes)
                            } else {
                                stringResource(R.string.storage_empty)
                            },
                        )
                    },
                ) {
                    Text(stringResource(R.string.storage_database))
                }
            }

            item(key = "offline-header") {
                SectionHeader(stringResource(R.string.storage_offline_folders))
            }

            if (offlineFolders.isEmpty()) {
                item(key = "offline-empty") {
                    Text(
                        text = stringResource(R.string.storage_no_offline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                items(offlineFolders, key = { "${it.shareId}|${it.path}" }) { folder ->
                    OfflineRow(
                        folder = folder,
                        shareLabel = shareLabels[folder.shareId].orEmpty(),
                        cover = covers["${folder.shareId}|${folder.path}"],
                        onCancel = { onCancelOffline(folder) },
                        onDelete = { pendingFolder = folder },
                    )
                }

                item(key = "offline-clear") {
                    if (hasOriginals) {
                        TextButton(
                            onClick = { pending = ClearTarget.OFFLINE },
                            enabled = !working,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Text(stringResource(R.string.storage_clear_originals_all))
                        }
                    }
                }
            }

            item(key = "hint") {
                Text(
                    text = stringResource(R.string.storage_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    pending?.let { target ->
        val (title, text) = when (target) {
            ClearTarget.THUMBNAILS ->
                R.string.storage_clear_thumbnails_title to R.string.storage_clear_thumbnails_text
            ClearTarget.FULL ->
                R.string.storage_clear_full_title to R.string.storage_clear_full_text
            ClearTarget.SHARES ->
                R.string.storage_clear_shares_title to R.string.storage_clear_shares_text
            ClearTarget.EXIF ->
                R.string.storage_clear_exif_title to R.string.storage_clear_exif_text
            ClearTarget.OFFLINE ->
                R.string.storage_clear_offline_title to R.string.storage_clear_offline_text
        }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (target) {
                            ClearTarget.THUMBNAILS -> onClearThumbnails()
                            ClearTarget.FULL -> onClearFullImages()
                            ClearTarget.SHARES -> onClearShares()
                            ClearTarget.EXIF -> onClearExif()
                            ClearTarget.OFFLINE -> onClearOfflineOriginals()
                        }
                        pending = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingFolder = null },
            title = { Text(stringResource(R.string.storage_remove_folder_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.storage_remove_folder_text,
                        folderLabel(folder.path),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveOffline(folder)
                        pendingFolder = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFolder = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Column {
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun CacheRow(
    title: String,
    icon: ImageVector,
    usage: CacheUsage,
    fraction: Float,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        supportingContent = {
            Column {
                Text(
                    text = if (usage.isEmpty) {
                        stringResource(R.string.storage_empty)
                    } else {
                        stringResource(
                            R.string.storage_usage,
                            formatSize(usage.bytes),
                            usage.files,
                        )
                    },
                )
                if (!usage.isEmpty) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        trailingContent = {
            TextButton(onClick = onDelete, enabled = enabled && !usage.isEmpty) {
                Text(stringResource(R.string.action_delete))
            }
        },
    ) {
        Text(title)
    }
}

@Composable
private fun OfflineRow(
    folder: OfflineFolderEntity,
    shareLabel: String,
    cover: FolderCoverEntity?,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val modeLabel = stringResource(
        if (folder.mode == OfflineMode.ORIGINALS) {
            R.string.storage_mode_originals
        } else {
            R.string.storage_mode_previews
        },
    )
    val status = when {
        folder.state == OfflineState.DONE && folder.bytes > 0 -> formatSize(folder.bytes)
        folder.state == OfflineState.RUNNING || folder.state == OfflineState.QUEUED ->
            stringResource(R.string.folder_offline_downloading, folder.done, folder.total)
        folder.state == OfflineState.FAILED -> stringResource(R.string.folder_offline_failed)
        else -> null
    }
    val recursiveLabel = if (folder.recursive) {
        stringResource(R.string.offline_recursive_note)
    } else {
        null
    }
    val detail = listOfNotNull(
        modeLabel,
        recursiveLabel,
        status,
        shareLabel.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    ListItem(
        leadingContent = {
            FolderCover(
                cover = cover,
                modifier = Modifier.size(40.dp),
                iconicTint = MaterialTheme.colorScheme.primary,
            )
        },
        supportingContent = {
            Column {
                Text(text = detail, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if ((folder.state == OfflineState.RUNNING || folder.state == OfflineState.QUEUED) &&
                    folder.total > 0
                ) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { folder.done.toFloat() / folder.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (folder.state == OfflineState.RUNNING || folder.state == OfflineState.QUEUED) {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.offline_cancel),
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.storage_remove_folder_title),
                    )
                }
            }
        },
    ) {
        Text(
            text = folderLabel(folder.path),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun folderLabel(path: String): String {
    val trimmed = path.trimEnd('/')
    return trimmed.substringAfterLast('/').ifEmpty { "/" }
}

@Preview(showBackground = true)
@Composable
private fun StorageScreenPreview() {
    SiftTheme {
        StorageScreen(
            usage = StorageUsage(
                thumbnails = CacheUsage(120_000_000, 420),
                fullImages = CacheUsage(48_000_000, 12),
                shares = CacheUsage(9_000_000, 2),
                offlineOriginals = CacheUsage(1_200_000_000, 130),
                exifPhotos = 1460,
                exifFolders = 8,
                databaseBytes = 2_400_000,
            ),
            offlineFolders = listOf(
                OfflineFolderEntity(
                    shareId = "1",
                    path = "/261208",
                    mode = OfflineMode.ORIGINALS,
                    state = OfflineState.DONE,
                    total = 130,
                    done = 130,
                    bytes = 1_200_000_000,
                ),
            ),
            shareLabels = mapOf("1" to "Pictures"),
            covers = emptyMap(),
            thumbnailLimitMb = 0,
            working = false,
            onBack = {},
            onRefresh = {},
            onClearThumbnails = {},
            onClearFullImages = {},
            onClearShares = {},
            onThumbnailLimit = {},
            onClearExif = {},
            onClearOfflineOriginals = {},
            onCancelOffline = {},
            onRemoveOffline = {},
        )
    }
}
