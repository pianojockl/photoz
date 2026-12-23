package org.pianojockl.photoz.ui.viewer

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.db.PhotoExifEntity
import org.pianojockl.photoz.data.db.PhotoState
import org.pianojockl.photoz.data.db.Rating
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.smb.SmbEntry
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val KeeperColor = Color(0xFFFFC857)
private val RejectColor = Color(0xFFFF7A7A)

/** Full-screen photo viewer with paging, zoom, review actions and sharing. */
@Composable
fun PhotoViewer(
    photos: List<SmbEntry>,
    initialIndex: Int,
    reviews: Map<String, PhotoState>,
    exif: Map<String, PhotoExifEntity>,
    onClose: () -> Unit,
    onPageChange: (Int, SmbEntry) -> Unit,
    onRate: (SmbEntry, Rating) -> Unit,
    onShare: suspend (SmbEntry) -> File?,
    onSetCover: (SmbEntry) -> Unit,
    onClearCover: (SmbEntry) -> Unit,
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
    var chromeVisible by remember { mutableStateOf(true) }
    var filmstripVisible by remember(photos) { mutableStateOf(photos.size > 2) }
    var sharing by remember { mutableStateOf(false) }
    var infoEntry by remember { mutableStateOf<SmbEntry?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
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
                    .onFailure {
                        Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
                    }
            }
            sharing = false
        }
    }

    val currentEntry = photos.getOrNull(pagerState.currentPage)
    val review = currentEntry?.let { reviews[it.path.value] } ?: PhotoState()

    val entrance = remember { Animatable(0.94f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, tween(220))
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = entrance.value
                scaleY = entrance.value
                alpha = ((entrance.value - 0.94f) / 0.06f).coerceIn(0f, 1f)
            },
        color = Color.Black,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !zoomed,
            ) { page ->
                ViewerPage(
                    entry = photos[page],
                    loadThumbnail = loadThumbnail,
                    loadFullImage = loadFullImage,
                    onZoomChanged = { zoomed = it },
                    onTap = { chromeVisible = !chromeVisible },
                )
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding(),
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
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clickable(enabled = photos.size > 1) {
                                    filmstripVisible = !filmstripVisible
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.viewer_more),
                                    tint = Color.White,
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cover_set_action)) },
                                    onClick = {
                                        menuOpen = false
                                        currentEntry?.let { entry ->
                                            onSetCover(entry)
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            Toast.makeText(
                                                context,
                                                R.string.cover_set,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cover_clear_action)) },
                                    onClick = {
                                        menuOpen = false
                                        currentEntry?.let { onClearCover(it) }
                                    },
                                )
                            }
                        }
                    }
                    ExifStrip(entry = currentEntry, exif = currentEntry?.let { exif[it.path.value] })
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                            ),
                        ),
                ) {
                    if (filmstripVisible && photos.size > 1) {
                        ViewerFilmstrip(
                            photos = photos,
                            currentPage = pagerState.currentPage,
                            loadThumbnail = loadThumbnail,
                            onSelect = { page ->
                                scope.launch { pagerState.animateScrollToPage(page) }
                            },
                        )
                    }
                    ViewerActions(
                        review = review,
                        sharing = sharing,
                        onKeeper = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentEntry?.let {
                                onRate(it, if (review.rating == Rating.KEEPER) Rating.NONE else Rating.KEEPER)
                            }
                        },
                        onReject = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentEntry?.let {
                                onRate(it, if (review.rating == Rating.REJECT) Rating.NONE else Rating.REJECT)
                            }
                        },
                        onInfo = { infoEntry = currentEntry },
                        onShare = { currentEntry?.let { share(it) } },
                    )
                }
            }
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
private fun ViewerFilmstrip(
    photos: List<SmbEntry>,
    currentPage: Int,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    onSelect: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(currentPage) {
        listState.animateScrollToItem((currentPage - 2).coerceIn(0, photos.lastIndex))
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(photos, key = { _, entry -> entry.path.value }) { index, entry ->
            val thumb by produceState<Bitmap?>(
                initialValue = null,
                key1 = entry.path.value,
                key2 = entry.sizeBytes,
                key3 = entry.modifiedAt,
            ) {
                value = runCatching { loadThumbnail(entry) }.getOrNull()
            }
            val shape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (index == currentPage) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                val image = thumb
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExifStrip(entry: SmbEntry?, exif: PhotoExifEntity?) {
    if (entry == null || exif == null) return
    val parts = buildList {
        exif.iso?.let { add("ISO $it") }
        exif.aperture?.let { add("f/" + formatAperture(it)) }
        exif.shutter?.let { add(formatShutter(it)) }
        exif.focalLength?.let { add(String.format(Locale.US, "%.0f mm", it)) }
    }
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString("  ·  "),
        color = Color.White.copy(alpha = 0.82f),
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
    )
}

private fun formatAperture(value: Double): String =
    if (value % 1.0 == 0.0) value.roundToInt().toString() else String.format(Locale.US, "%.1f", value)

private fun formatShutter(seconds: Double): String =
    if (seconds >= 1.0) {
        String.format(Locale.US, "%.1f s", seconds)
    } else {
        "1/${(1.0 / seconds).roundToInt()} s"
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
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewerActionButton(
            icon = if (keeper) Icons.Default.Star else Icons.Default.StarBorder,
            label = stringResource(R.string.selection_keeper),
            tint = if (keeper) KeeperColor else Color.White,
            onClick = onKeeper,
        )
        ViewerActionButton(
            icon = Icons.Default.Block,
            label = stringResource(R.string.selection_reject),
            tint = if (reject) RejectColor else Color.White,
            onClick = onReject,
        )
        ViewerActionButton(
            icon = Icons.Default.Info,
            label = stringResource(R.string.viewer_info_short),
            tint = Color.White,
            onClick = onInfo,
        )
        ViewerActionButton(
            icon = Icons.Default.Share,
            label = stringResource(R.string.action_share),
            tint = Color.White,
            onClick = onShare,
            loading = sharing,
        )
    }
}

@Composable
private fun ViewerActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    loading: Boolean = false,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !loading, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ViewerPage(
    entry: SmbEntry,
    loadThumbnail: suspend (SmbEntry) -> Bitmap?,
    loadFullImage: suspend (SmbEntry) -> Bitmap?,
    onZoomChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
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
        val preview = placeholder
        if (image != null) {
            ZoomableImage(
                bitmap = image,
                onZoomChanged = onZoomChanged,
                onTap = onTap,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (fullImageFailed && preview != null) {
            // Previews-only offline folder: let the cached preview fill the screen.
            ZoomableImage(
                bitmap = preview,
                onZoomChanged = onZoomChanged,
                onTap = onTap,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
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
        if (fullImageFailed && preview != null) {
            Text(
                text = stringResource(R.string.viewer_offline_preview),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .background(
                        Color.Black.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ZoomableImage(
    bitmap: Bitmap,
    onZoomChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var animation by remember(bitmap) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.01f)
    }

    Box(
        modifier = modifier
            .pointerInput(bitmap) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
