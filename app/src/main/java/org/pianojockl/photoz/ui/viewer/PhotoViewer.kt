package org.pianojockl.photoz.ui.viewer

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.File

private val KeeperColor = Color(0xFFFFC857)
private val RejectColor = Color(0xFFFF7A7A)

/** Full-screen photo viewer with paging, zoom, review actions and sharing. */
@Composable
fun PhotoViewer(
    photos: List<SmbEntry>,
    initialIndex: Int,
    reviews: Map<String, PhotoState>,
    onClose: () -> Unit,
    onPageChange: (Int, SmbEntry) -> Unit,
    onRate: (SmbEntry, Rating) -> Unit,
    onShare: suspend (SmbEntry) -> File?,
    onShared: (SmbEntry) -> Unit,
    loadExif: suspend (SmbEntry) -> PhotoExif?,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    if (photos.isEmpty()) return

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, photos.lastIndex),
        pageCount = { photos.size },
    )
    var zoomed by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var infoEntry by remember { mutableStateOf<SmbEntry?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        zoomed = false
        photos.getOrNull(pagerState.currentPage)?.let { entry ->
            onPageChange(pagerState.currentPage, entry)
        }
    }

    // Warm the images next to the current one so swiping feels immediate.
    LaunchedEffect(pagerState.currentPage, photos) {
        val current = pagerState.currentPage
        for (offset in listOf(-1, 1)) {
            val neighbor = photos.getOrNull(current + offset) ?: continue
            launch { runCatching { loadFullImage(neighbor) } }
        }
    }

    fun share(entry: SmbEntry) {
        if (sharing) return
        sharing = true
        scope.launch {
            val file = runCatching { onShare(entry) }.getOrNull()
            if (file == null) {
                Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
            } else {
                runCatching { launchShare(context, file) }
                    .onSuccess { onShared(entry) }
                    .onFailure {
                        Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
                    }
            }
            sharing = false
        }
    }

    val currentEntry = photos.getOrNull(pagerState.currentPage)
    val review = currentEntry?.let { reviews[it.path.value] } ?: PhotoState()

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
                    text = currentEntry?.name.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${pagerState.currentPage + 1} / ${photos.size}",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 16.dp),
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                userScrollEnabled = !zoomed,
            ) { page ->
                ViewerPage(
                    entry = photos[page],
                    loadThumbnail = loadThumbnail,
                    loadFullImage = loadFullImage,
                    onZoomChanged = { zoomed = it },
                )
            }

            ViewerActions(
                review = review,
                sharing = sharing,
                onKeeper = {
                    currentEntry?.let {
                        onRate(it, if (review.rating == Rating.KEEPER) Rating.NONE else Rating.KEEPER)
                    }
                },
                onReject = {
                    currentEntry?.let {
                        onRate(it, if (review.rating == Rating.REJECT) Rating.NONE else Rating.REJECT)
                    }
                },
                onInfo = { infoEntry = currentEntry },
                onShare = { currentEntry?.let { share(it) } },
            )
        }
    }

    infoEntry?.let { entry ->
        ExifSheet(
            entry = entry,
            loadExif = loadExif,
            onDismiss = { infoEntry = null },
        )
    }
}

@Composable
private fun ViewerActions(
    review: PhotoState,
    sharing: Boolean,
    onKeeper: () -> Unit,
    onReject: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
) {
    val keeper = review.rating == Rating.KEEPER
    val reject = review.rating == Rating.REJECT

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onKeeper) {
            Icon(
                imageVector = if (keeper) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = stringResource(R.string.rate_keeper),
                tint = if (keeper) KeeperColor else Color.White,
            )
        }
        IconButton(onClick = onReject) {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = stringResource(R.string.rate_reject),
                tint = if (reject) RejectColor else Color.White,
            )
        }
        IconButton(onClick = onInfo) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = stringResource(R.string.action_info),
                tint = Color.White,
            )
        }
        IconButton(onClick = onShare, enabled = !sharing) {
            if (sharing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.action_share),
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ViewerPage(
    entry: SmbEntry,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    onZoomChanged: (Boolean) -> Unit,
) {
    var fullImageFailed by remember(entry.path.value) { mutableStateOf(false) }
    val full by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        val result = loadFullImage(entry)
        if (result == null) fullImageFailed = true
        value = result
    }
    val placeholder by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        value = loadThumbnail(entry)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = full
        if (image != null) {
            ZoomableImage(
                bitmap = image,
                onZoomChanged = onZoomChanged,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val preview = placeholder
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.5f,
                )
            }
            if (!fullImageFailed) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    bitmap: Bitmap,
    onZoomChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var animation by remember(bitmap) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.01f)
    }

    Box(
        modifier = modifier
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val targetScale = if (scale > 1.01f) 1f else DOUBLE_TAP_SCALE
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val targetOffset = if (targetScale == 1f) {
                            Offset.Zero
                        } else {
                            // Keep the tapped point under the finger while zooming.
                            clampOffset(
                                offset = (tap - center) * (1f - targetScale),
                                scale = targetScale,
                                size = size,
                            )
                        }
                        val startScale = scale
                        val startOffset = offset
                        animation?.cancel()
                        animation = scope.launch {
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = tween(DOUBLE_TAP_MILLIS),
                            ) { fraction, _ ->
                                scale = startScale + (targetScale - startScale) * fraction
                                offset = Offset(
                                    startOffset.x + (targetOffset.x - startOffset.x) * fraction,
                                    startOffset.y + (targetOffset.y - startOffset.y) * fraction,
                                )
                            }
                        }
                    },
                )
            }
            .pointerInput(bitmap) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    animation?.cancel()
                    var panning = false
                    var travelled = Offset.Zero
                    var event: PointerEvent
                    do {
                        event = awaitPointerEvent()
                        val oldScale = scale
                        val multiTouch = event.changes.size >= 2
                        val zoom = if (multiTouch) event.calculateZoom() else 1f
                        val pan = event.calculatePan()
                        if (multiTouch) {
                            panning = true
                            val newScale = (oldScale * zoom).coerceIn(1f, MAX_SCALE)
                            val ratio = newScale / oldScale
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val anchored = offset * ratio + (centroid - center) * (1f - ratio)
                            val moved = if (newScale <= 1f) Offset.Zero else anchored + pan
                            scale = newScale
                            offset = clampOffset(moved, newScale, size)
                            event.changes.forEach { it.consume() }
                        } else if (oldScale > 1f) {
                            // Do not consume taps: double-tap has to see them to
                            // reset the zoom. Only treat it as a drag after the
                            // finger has moved beyond touch slop.
                            if (!panning) {
                                travelled += pan
                                if (travelled.getDistance() > viewConfiguration.touchSlop) {
                                    panning = true
                                }
                            }
                            if (panning) {
                                offset = clampOffset(offset + pan, oldScale, size)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

private fun clampOffset(offset: Offset, scale: Float, size: IntSize): Offset {
    val maxX = (scale - 1f) * size.width / 2f
    val maxY = (scale - 1f) * size.height / 2f
    return Offset(
        offset.x.coerceIn(-maxX, maxX),
        offset.y.coerceIn(-maxY, maxY),
    )
}

private const val MAX_SCALE = 6f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val DOUBLE_TAP_MILLIS = 220

private fun launchShare(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser_title)))
}
