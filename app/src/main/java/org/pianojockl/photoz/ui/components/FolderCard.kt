package org.pianojockl.photoz.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.data.db.FolderCoverEntity

/** Cover card used for Continue, Recent, Offline and Pinned folders on home. */
@Composable
fun FolderCard(
    title: String,
    cover: FolderCoverEntity?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    coverHeight: Dp = 96.dp,
    coverIconSize: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(2.dp),
    ) {
        Box {
            FolderCover(
                cover = cover,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight),
                iconSize = coverIconSize,
            )
            if (badge != null) {
                Box(modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                    badge()
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
