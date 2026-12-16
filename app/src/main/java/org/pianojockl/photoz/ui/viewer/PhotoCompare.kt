package org.pianojockl.photoz.ui.viewer

import android.graphics.Bitmap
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.smb.SmbEntry

/**
 * Side-by-side comparison for 2–4 selected photos with per-photo ratings.
 * Pinch, pan and double-tap zoom are shared across every pane so the same
 * detail can be inspected in each photo at once.
 */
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
    var scale by remember { mutableFloatStateOf(1f) }
    val offsets = remember(photos) { mutableStateMapOf<String, Offset>() }
    var animation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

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
                    modifier = Modifier.weight(1f),
                )
                if (scale > 1.01f) {
                    Text(
                        text = String.format(Locale.US, "%.1f×", scale),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                }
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
                                scale = scale,
                                offset = offsets[entry.path.value] ?: Offset.Zero,
                                onGestureStart = { animation?.cancel() },
                                onTransform = { newScale, newOffset ->
                                    scale = newScale
                                    if (newScale <= 1f) {
                                        offsets.clear()
                                    } else {
                                        offsets[entry.path.value] = newOffset
                                    }
                                },
                                onDoubleTap = { tap, viewSize ->
                                    val targetScale = if (scale > 1.01f) 1f else DOUBLE_TAP_SCALE
                                    val center = Offset(viewSize.width / 2f, viewSize.height / 2f)
                                    val targetOffset = if (targetScale == 1f) {
                                        Offset.Zero
                                    } else {
                                        clampCompareOffset(
                                            offset = (tap - center) * (1f - targetScale),
                                            scale = targetScale,
                                            size = viewSize,
                                        )
                                    }
                                    val startScale = scale
                                    val startOffsets = offsets.toMap()
                                    val path = entry.path.value
                                    val startTapOffset = startOffsets[path] ?: Offset.Zero
                                    animation?.cancel()
                                    animation = scope.launch {
                                        animate(
                                            initialValue = 0f,
                                            targetValue = 1f,
                                            animationSpec = tween(220),
                                        ) { fraction, _ ->
                                            scale = startScale + (targetScale - startScale) * fraction
                                            if (targetScale <= 1f) {
                                                startOffsets.forEach { (key, from) ->
                                                    offsets[key] = Offset(
                                                        from.x * (1f - fraction),
                                                        from.y * (1f - fraction),
                                                    )
                                                }
                                            } else {
                                                offsets[path] = Offset(
                                                    startTapOffset.x +
                                                        (targetOffset.x - startTapOffset.x) * fraction,
                                                    startTapOffset.y +
                                                        (targetOffset.y - startTapOffset.y) * fraction,
                                                )
                                            }
                                        }
                                        if (targetScale <= 1f) {
                                            offsets.clear()
                                        }
                                    }
                                },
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
    scale: Float,
    offset: Offset,
    onGestureStart: () -> Unit,
    onTransform: (Float, Offset) -> Unit,
    onDoubleTap: (Offset, IntSize) -> Unit,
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
    val latestScale by rememberUpdatedState(scale)
    val latestOffset by rememberUpdatedState(offset)
    Column(modifier = modifier.padding(4.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(entry.path.value) {
                    detectTapGestures(
                        onDoubleTap = { tap -> onDoubleTap(tap, size) },
                    )
                }
                .pointerInput(entry.path.value) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        onGestureStart()
                        var panning = false
                        var travelled = Offset.Zero
                        var event: PointerEvent
                        do {
                            event = awaitPointerEvent()
                            val oldScale = latestScale
                            val multiTouch = event.changes.size >= 2
                            val zoom = if (multiTouch) event.calculateZoom() else 1f
                            val pan = event.calculatePan()
                            if (multiTouch) {
                                panning = true
                                val newScale = (oldScale * zoom).coerceIn(1f, MAX_COMPARE_SCALE)
                                val ratio = newScale / oldScale
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val anchored = latestOffset * ratio + (centroid - center) * (1f - ratio)
                                val moved = if (newScale <= 1f) Offset.Zero else anchored + pan
                                onTransform(newScale, clampCompareOffset(moved, newScale, size))
                                event.changes.forEach { it.consume() }
                            } else if (oldScale > 1f) {
                                if (!panning) {
                                    travelled += pan
                                    if (travelled.getDistance() > viewConfiguration.touchSlop) {
                                        panning = true
                                    }
                                }
                                if (panning) {
                                    onTransform(
                                        oldScale,
                                        clampCompareOffset(latestOffset + pan, oldScale, size),
                                    )
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = entry.name,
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

private fun clampCompareOffset(offset: Offset, scale: Float, size: IntSize): Offset {
    val maxX = (scale - 1f) * size.width / 2f
    val maxY = (scale - 1f) * size.height / 2f
    return Offset(
        offset.x.coerceIn(-maxX, maxX),
        offset.y.coerceIn(-maxY, maxY),
    )
}

private const val MAX_COMPARE_SCALE = 6f
private const val DOUBLE_TAP_SCALE = 2.5f
