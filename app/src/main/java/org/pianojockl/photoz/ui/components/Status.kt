package org.pianojockl.photoz.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.OfflineFolderEntity
import org.pianojockl.photoz.data.offline.OfflineMode
import org.pianojockl.photoz.data.offline.OfflineState
import org.pianojockl.photoz.ui.formatSize

/** Small pill used for offline state, archive state and other folder metadata. */
@Composable
fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Surface(
        modifier = modifier,
        color = tint.copy(alpha = 0.16f),
        contentColor = tint,
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun OfflineStatusChip(
    offline: OfflineFolderEntity?,
    modifier: Modifier = Modifier,
) {
    if (offline == null) return
    when (offline.state) {
        OfflineState.DONE -> {
            val originals = offline.mode == OfflineMode.ORIGINALS && offline.bytes > 0
            StatusChip(
                text = if (originals) {
                    stringResource(R.string.home_chip_offline_originals, formatSize(offline.bytes))
                } else {
                    stringResource(R.string.home_chip_offline_previews, offline.done)
                },
                modifier = modifier,
                icon = Icons.Default.Download,
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        OfflineState.QUEUED, OfflineState.RUNNING -> StatusChip(
            text = stringResource(
                R.string.home_chip_offline_downloading,
                offline.done,
                offline.total,
            ),
            modifier = modifier,
            tint = MaterialTheme.colorScheme.tertiary,
        )

        OfflineState.FAILED -> StatusChip(
            text = stringResource(R.string.home_chip_offline_failed),
            modifier = modifier,
            tint = MaterialTheme.colorScheme.error,
        )

        OfflineState.CANCELLED -> Unit
    }
}
