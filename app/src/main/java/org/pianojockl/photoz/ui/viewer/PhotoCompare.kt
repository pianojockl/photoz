package org.pianojockl.photoz.ui.viewer

import android.graphics.Bitmap
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
import org.pianojockl.photoz.data.db.PhotoExifEntity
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
    exif: Map<String, PhotoExifEntity>,
    onClose: () -> Unit,
    onRate: (SmbEntry, Rating) -> Unit,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    val offsets = remember(photos) { mutableStateMapOf<String, Offset>() }
    var animation by remember { mutableStateOf<Job?>(null) }
    var linkedPan by remember { mutableStateOf(false) }
    var blinkMode by remember { mutableStateOf(false) }
    var blinkIndex by remember { mutableStateOf(0) }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (photos.size == 2) {
                    CompareToggle(
                        label = stringResource(
                            if (blinkMode) R.string.compare_split else R.string.compare_blink,
                        ),
                        active = blinkMode,
                        onClick = {
                            blinkMode = !blinkMode
                            blinkIndex = 0
                            animation?.cancel()
                        },
                    )
                }
                CompareToggle(
                    label = stringResource(
                        if (linkedPan) R.string.compare_unlink_pan else R.string.compare_link_pan,
                    ),
                    active = linkedPan,
                    onClick = {
                        linkedPan = !linkedPan
                        if (linkedPan) {
                            val anchor = offsets.values.firstOrNull() ?: Offset.Zero
                            photos.forEach { offsets[it.path.value] = anchor }
                        }
                    },
                )
                if (blinkMode) {
                    Text(
                        text = stringResource(R.string.compare_blink_hint),
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            if (blinkMode && photos.size == 2) {
                val entry = photos[blinkIndex.coerceIn(0, 1)]
                CompareTile(
                    entry = entry,
                    review = reviews[entry.path.value],
                    exif = exif[entry.path.value],
                    overlayLabel = if (blinkIndex == 0) "A" else "B",
                    onTap = { blinkIndex = 1 - blinkIndex },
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
                        } else if (linkedPan) {
                            photos.forEach { offsets[it.path.value] = newOffset }
                        } else {
                            offsets[entry.path.value] = newOffset
                        }
                    },
                    onDoubleTap = { tap, viewSize ->
                        compareDoubleTap(
                            tap = tap,
                            viewSize = viewSize,
                            path = entry.path.value,
                            paths = photos.map { it.path.value },
                            linked = linkedPan,
                            scope = scope,
                            scale = scale,
                            setScale = { scale = it },
                            offsets = offsets,
                            cancelAnimation = { animation?.cancel() },
                            setAnimation = { animation = it },
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            } else {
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
                                    exif = exif[entry.path.value],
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
                                        } else if (linkedPan) {
                                            photos.forEach { offsets[it.path.value] = newOffset }
                                        } else {
                                            offsets[entry.path.value] = newOffset
                                        }
                                    },
                                    onDoubleTap = { tap, viewSize ->
                                        compareDoubleTap(
                                            tap = tap,
                                            viewSize = viewSize,
                                            path = entry.path.value,
                                            paths = photos.map { it.path.value },
                                            linked = linkedPan,
                                            scope = scope,
                                            scale = scale,
                                            setScale = { scale = it },
                                            offsets = offsets,
                                            cancelAnimation = { animation?.cancel() },
                                            setAnimation = { animation = it },
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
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
    exif: PhotoExifEntity?,
    overlayLabel: String? = null,
    onTap: (() -> Unit)? = null,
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
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnTap by rememberUpdatedState(onTap)
    Column(modifier = modifier.padding(4.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(entry.path.value) {
                    detectTapGestures(
                        onTap = { latestOnTap?.invoke() },
                        onDoubleTap = { tap -> latestOnDoubleTap(tap, size) },
                    )
                }
                .pointerInput(entry.path.value) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        latestOnGestureStart()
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
                                latestOnTransform(newScale, clampCompareOffset(moved, newScale, size))
                                event.changes.forEach { it.consume() }
                            } else if (oldScale > 1f) {
                                if (!panning) {
                                    travelled += pan
                                    if (travelled.getDistance() > viewConfiguration.touchSlop) {
                                        panning = true
                                    }
                                }
                                if (panning) {
                                    latestOnTransform(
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
            if (overlayLabel != null) {
                Text(
                    text = overlayLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (exif != null) {
            val exifLine = compareExifLine(exif)
            if (exifLine.isNotEmpty()) {
                Text(
                    text = exifLine,
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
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

@Composable
private fun CompareToggle(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private fun compareExifLine(exif: PhotoExifEntity): String = buildList {
    exif.iso?.let { add("ISO $it") }
    exif.aperture?.let {
        add("f/" + if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.1f", it))
    }
    exif.shutter?.let {
        add(if (it >= 1.0) String.format(Locale.US, "%.1fs", it) else "1/${(1.0 / it).toInt()}")
    }
    exif.focalLength?.let { add(String.format(Locale.US, "%.0fmm", it)) }
}.joinToString(" · ")

private fun compareDoubleTap(
    tap: Offset,
    viewSize: IntSize,
    path: String,
    paths: List<String>,
    linked: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    scale: Float,
    setScale: (Float) -> Unit,
    offsets: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Offset>,
    cancelAnimation: () -> Unit,
    setAnimation: (Job?) -> Unit,
) {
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
    val affected = if (linked) paths else listOf(path)
    cancelAnimation()
    setAnimation(
        scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(220),
            ) { fraction, _ ->
                setScale(startScale + (targetScale - startScale) * fraction)
                if (targetScale <= 1f) {
                    startOffsets.forEach { (key, from) ->
                        offsets[key] = Offset(
                            from.x * (1f - fraction),
                            from.y * (1f - fraction),
                        )
                    }
                } else {
                    affected.forEach { key ->
                        val from = startOffsets[key] ?: Offset.Zero
                        offsets[key] = Offset(
                            from.x + (targetOffset.x - from.x) * fraction,
                            from.y + (targetOffset.y - from.y) * fraction,
                        )
                    }
                }
            }
            if (targetScale <= 1f) {
                offsets.clear()
            }
        },
    )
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
