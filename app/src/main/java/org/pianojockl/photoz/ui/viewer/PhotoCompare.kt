package org.pianojockl.photoz.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.smb.SmbEntry

/** Side-by-side comparison for 2–4 selected photos with per-photo ratings. */
@Composable
fun PhotoCompare(
    photos: List<SmbEntry>,
    reviews: Map<String, PhotoState>,
    onClose: () -> Unit,
    onRate: (SmbEntry, Rating) -> Unit,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = Color.Black) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White,
                    )
                }
                Text(
                    text = stringResource(R.string.compare_title, photos.size),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                photos.chunked(2).forEach { rowPhotos ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowPhotos.forEach { entry ->
                            CompareTile(
                                entry = entry,
                                review = reviews[entry.path.value],
                                onRate = onRate,
                                loadFullImage = loadFullImage,
                                loadThumbnail = loadThumbnail,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        if (rowPhotos.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareTile(
    entry: SmbEntry,
    review: PhotoState?,
    onRate: (SmbEntry, Rating) -> Unit,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        val full = loadFullImage(entry)
        value = full ?: loadThumbnail(entry)
    }
    val rating = review?.rating ?: Rating.NONE
    Column(modifier = modifier.padding(4.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entry.name,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    onRate(entry, if (rating == Rating.KEEPER) Rating.NONE else Rating.KEEPER)
                },
            ) {
                Icon(
                    imageVector = if (rating == Rating.KEEPER) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = stringResource(R.string.rate_keeper),
                    tint = if (rating == Rating.KEEPER) Color(0xFFFFC857) else Color.White,
                )
            }
            IconButton(
                onClick = {
                    onRate(entry, if (rating == Rating.REJECT) Rating.NONE else Rating.REJECT)
                },
            ) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = stringResource(R.string.rate_reject),
                    tint = if (rating == Rating.REJECT) Color(0xFFFF7A7A) else Color.White,
                )
            }
        }
    }
}
