package org.pianojockl.photoz.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.data.db.FolderCoverEntity
import org.pianojockl.photoz.data.media.ThumbnailLoader
import org.pianojockl.photoz.data.repo.asEntry

/**
 * Small square tile for a folder: the user's chosen cover photo when its
 * preview is cached, otherwise a tinted folder glyph.
 */
@Composable
fun FolderCover(
    cover: FolderCoverEntity?,
    modifier: Modifier = Modifier,
    iconicTint: Color = MaterialTheme.colorScheme.primary,
    iconSize: Dp = 24.dp,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = cover?.shareId,
        key2 = cover?.photoPath,
        key3 = cover?.modifiedAt,
    ) {
        value = cover?.let {
            runCatching {
                ThumbnailLoader.cachedThumbnail(context, it.shareId, it.asEntry())
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = iconicTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
