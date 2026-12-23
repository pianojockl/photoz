@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.smart

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.ui.theme.SiftSemanticColors
import org.pianojockl.photoz.ui.viewer.PhotoViewer

@Composable
fun SmartListScreen(
    viewModel: SmartListViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val shareLabel by viewModel.shareLabel.collectAsStateWithLifecycle()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var viewerPhotos by remember { mutableStateOf<List<SmbEntry>>(emptyList()) }
    val rating = viewModel.rating

    BackHandler(enabled = viewerIndex != null) {
        viewerIndex = null
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(
                                if (rating == Rating.KEEPER) {
                                    R.string.smart_keepers_title
                                } else {
                                    R.string.smart_rejects_title
                                },
                                shareLabel,
                            ),
                            maxLines = 1,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.smart_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(entries, key = { _, entry -> entry.path.value }) { index, entry ->
                        SmartCell(
                            entry = entry,
                            rating = rating,
                            loadThumbnail = viewModel::loadThumbnail,
                            onClick = {
                                viewerPhotos = entries
                                viewerIndex = index
                            },
                        )
                    }
                }
            }
        }

        val openIndex = viewerIndex
        if (openIndex != null && viewerPhotos.isNotEmpty()) {
            PhotoViewer(
                photos = viewerPhotos,
                initialIndex = openIndex.coerceIn(0, viewerPhotos.lastIndex),
                reviews = reviews,
                exif = emptyMap(),
                onClose = { viewerIndex = null },
                onPageChange = { _, _ -> },
                onRate = viewModel::setRating,
                onShare = viewModel::prepareShare,
                onSetCover = viewModel::setCover,
                onClearCover = viewModel::clearCover,
                loadExif = viewModel::loadExif,
                loadThumbnail = viewModel::loadThumbnail,
                loadFullImage = viewModel::loadFullImage,
            )
        }
    }
}

@Composable
private fun SmartCell(
    entry: SmbEntry,
    rating: Rating,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    onClick: () -> Unit,
) {
    val thumb by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        value = loadThumbnail(entry)
    }
    val cellShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(cellShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = thumb
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = entry.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        val badgeColor = if (rating == Rating.KEEPER) SiftSemanticColors.keeper else SiftSemanticColors.reject
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (rating == Rating.KEEPER) Icons.Default.Star else Icons.Default.Block,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
