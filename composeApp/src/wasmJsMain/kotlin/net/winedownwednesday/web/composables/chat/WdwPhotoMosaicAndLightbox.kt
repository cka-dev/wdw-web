package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.size.Scale
import net.winedownwednesday.web.composables.RegisterTabScrollModalBlock
import net.winedownwednesday.web.composables.WdwModalCloseButton
import net.winedownwednesday.web.composables.WdwOrangeButton
import net.winedownwednesday.web.composables.WdwOverlayEscapeHandler
import net.winedownwednesday.web.composables.blockTabScrollPropagation
import net.winedownwednesday.web.composables.wdwImageRequest

@JsFun(
    """(url, filename) => {
    try {
        if (!url) return;
        const parsed = new URL(url);
        if (parsed.protocol !== 'https:' || parsed.username || parsed.password) return;
        const host = (parsed.hostname || '').toLowerCase();
        const cspConnectAllowed =
            /(?:^|\.)(stream-io-cdn\.com|stream-io-api\.com|tenor\.com|giphy\.com|imgix\.net|googleusercontent\.com)$/.test(host) ||
            host === 'storage.googleapis.com' ||
            host === 'firebasestorage.googleapis.com' ||
            host === 'winedown.app';
        if (!cspConnectAllowed) {
            window.open(url, '_blank', 'noopener,noreferrer');
            return;
        }
        fetch(url, { mode: 'cors' })
            .then(r => r.ok ? r.blob() : Promise.reject(new Error('HTTP ' + r.status)))
            .then(blob => {
                const objUrl = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = objUrl;
                a.download = filename || 'wdw-photo.jpg';
                document.body.appendChild(a);
                a.click();
                document.body.removeChild(a);
                setTimeout(() => { try { URL.revokeObjectURL(objUrl); } catch (_) {} }, 5000);
            })
            .catch(() => {
                window.open(url, '_blank', 'noopener,noreferrer');
            });
    } catch (_) {
        try { window.open(url, '_blank', 'noopener,noreferrer'); } catch (__) {}
    }
}"""
)
private external fun jsDownloadSafeImage(url: String, filename: String)

@JsFun(
    """(onPrev, onNext) => {
    const handler = (e) => {
        if (e.metaKey || e.ctrlKey || e.altKey || e.shiftKey || e.isComposing) return;
        const t = e.target;
        if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.isContentEditable)) return;
        if (e.key === 'ArrowLeft') {
            e.preventDefault();
            e.stopPropagation();
            onPrev();
        } else if (e.key === 'ArrowRight') {
            e.preventDefault();
            e.stopPropagation();
            onNext();
        }
    };
    window.addEventListener('keydown', handler, true);
    return { dispose: () => window.removeEventListener('keydown', handler, true) };
}"""
)
private external fun jsAttachLightboxArrowKeys(onPrev: () -> Unit, onNext: () -> Unit): JsAny?

@JsFun("(h) => { try { if (h && h.dispose) h.dispose(); } catch (_) {} }")
private external fun jsDisposeLightboxArrowKeys(handle: JsAny?)

/**
 * Multi-Photo Mosaic Grid matching mobile parity:
 * - 1 photo: crisp hero image (`maxWidth`, `GIF ▶` badge for GIFs)
 * - 2 photos: 2-column side-by-side (`1:1`)
 * - 3 photos: asymmetric split (1 large left + 2 stacked right)
 * - 4+ photos: `2×2` grid with `"+N"` overflow overlay on the 4th tile
 */
@Composable
fun WdwPhotoMosaicGrid(
    photos: List<LightboxPhotoItem>,
    isMediaOnlyMessage: Boolean,
    onOpenLightbox: (List<LightboxPhotoItem>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (photos.isEmpty()) return
    val tileShape = RoundedCornerShape(10.dp)
    val gap = 4.dp

    when (photos.size) {
        1 -> {
            val item = photos[0]
            val preview = item.thumbUrl.ifEmpty { item.url }
            val ctx = LocalPlatformContext.current
            val req = remember(preview, item.isGif, ctx) {
                if (item.isGif) wdwImageRequest(ctx, preview, 480, 480, Scale.FIT, "chatGif480")
                else wdwImageRequest(ctx, preview, 600, 600, Scale.FIT, "chatImg600")
            }
            Box(
                modifier = modifier
                    .clip(tileShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (item.isGif) "Open GIF in lightbox" else "Open photo in lightbox"
                    }
                    .clickable { onOpenLightbox(photos, 0) },
            ) {
                AsyncImage(
                    model = req,
                    contentDescription = if (item.isGif) "GIF" else "Attached image",
                    modifier = Modifier
                        .then(
                            if (isMediaOnlyMessage) Modifier.widthIn(max = 220.dp).heightIn(max = 180.dp)
                            else Modifier.widthIn(max = 260.dp).heightIn(max = 240.dp)
                        )
                        .clip(tileShape),
                    contentScale = ContentScale.Fit,
                )
                if (item.isGif) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = "GIF \u25B6",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        2 -> {
            Row(
                modifier = modifier.widthIn(min = 210.dp, max = 260.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                for (i in 0..1) {
                    MosaicTile(
                        item = photos[i],
                        onClick = { onOpenLightbox(photos, i) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                }
            }
        }

        3 -> {
            Row(
                modifier = modifier
                    .widthIn(min = 220.dp, max = 270.dp)
                    .height(176.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                MosaicTile(
                    item = photos[0],
                    onClick = { onOpenLightbox(photos, 0) },
                    modifier = Modifier.weight(1.35f).fillMaxHeight(),
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    MosaicTile(
                        item = photos[1],
                        onClick = { onOpenLightbox(photos, 1) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                    MosaicTile(
                        item = photos[2],
                        onClick = { onOpenLightbox(photos, 2) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }

        else -> {
            val overflowCount = photos.size - 4
            Column(
                modifier = modifier.widthIn(min = 220.dp, max = 270.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    MosaicTile(
                        item = photos[0],
                        onClick = { onOpenLightbox(photos, 0) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                    MosaicTile(
                        item = photos[1],
                        onClick = { onOpenLightbox(photos, 1) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    MosaicTile(
                        item = photos[2],
                        onClick = { onOpenLightbox(photos, 2) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                    Box(modifier = Modifier.weight(1f).aspectRatio(1f)) {
                        MosaicTile(
                            item = photos[3],
                            onClick = { onOpenLightbox(photos, 3) },
                            clickableEnabled = overflowCount <= 0,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (overflowCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Open photo 4 and $overflowCount more photos"
                                    }
                                    .clickable { onOpenLightbox(photos, 3) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+$overflowCount",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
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
private fun MosaicTile(
    item: LightboxPhotoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    clickableEnabled: Boolean = true,
) {
    val ctx = LocalPlatformContext.current
    val preview = item.thumbUrl.ifEmpty { item.url }
    val req = remember(preview, ctx) {
        wdwImageRequest(ctx, preview, 400, 400, Scale.FILL, "mosaic400")
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (clickableEnabled) {
                    Modifier
                        .semantics {
                            role = Role.Button
                            contentDescription = if (item.isGif) "Open GIF in lightbox" else "Open photo in lightbox"
                        }
                        .clickable(onClick = onClick)
                } else Modifier
            ),
    ) {
        AsyncImage(
            model = req,
            contentDescription = if (item.isGif) "GIF" else "Shared photo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (item.isGif) {
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            ) {
                Text(
                    "GIF",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/**
 * Full-screen Multi-Photo Lightbox integrated with LIFO `Escape`, TabScrollModalBlock,
 * `←`/`→` keyboard navigation, `"2 / 4"` counter, pinch/double-tap zoom + pan,
 * per-photo sender name & timestamp, and Save/Download action.
 */
@Composable
fun WdwMultiPhotoLightboxModal(
    photos: List<LightboxPhotoItem>,
    initialIndex: Int,
    formatTimestamp: (String) -> String,
    onDismiss: () -> Unit,
) {
    if (photos.isEmpty()) return
    WdwOverlayEscapeHandler(enabled = true, priority = 50, onDismiss = onDismiss)
    RegisterTabScrollModalBlock(enabled = true)

    var currentIndex by remember(photos, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, photos.lastIndex))
    }
    var zoomScale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var panOffset by remember(currentIndex) { mutableFloatStateOf(0f) }
    var panOffsetY by remember(currentIndex) { mutableFloatStateOf(0f) }

    val goPrev = {
        if (photos.size > 1) {
            currentIndex = if (currentIndex > 0) currentIndex - 1 else photos.lastIndex
        }
    }
    val goNext = {
        if (photos.size > 1) {
            currentIndex = if (currentIndex < photos.lastIndex) currentIndex + 1 else 0
        }
    }
    val latestGoPrev by rememberUpdatedState(goPrev)
    val latestGoNext by rememberUpdatedState(goNext)

    DisposableEffect(photos.size) {
        if (photos.size <= 1) {
            onDispose {}
        } else {
            val handle = jsAttachLightboxArrowKeys(
                onPrev = { latestGoPrev() },
                onNext = { latestGoNext() },
            )
            onDispose { jsDisposeLightboxArrowKeys(handle) }
        }
    }

    LaunchedEffect(currentIndex) {
        zoomScale = 1f
        panOffset = 0f
        panOffsetY = 0f
    }

    val currentItem = photos[currentIndex.coerceIn(0, photos.lastIndex)]
    val formattedTime = remember(currentItem.createdAt) {
        if (currentItem.createdAt.isNotBlank()) formatTimestamp(currentItem.createdAt) else ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0607).copy(alpha = 0.94f))
            .blockTabScrollPropagation()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        val horizontalImagePadding = if (maxWidth < 520.dp) 16.dp else 56.dp
        // Main zoomable image
        val ctx = LocalPlatformContext.current
        val lightboxReq = remember(currentItem.url, ctx) {
            wdwImageRequest(ctx, currentItem.url, 1600, 1600, Scale.FIT, "chatLightbox1600")
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalImagePadding, vertical = 68.dp),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = lightboxReq,
                contentDescription = "Photo ${currentIndex + 1} of ${photos.size}",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset
                        translationY = panOffsetY
                    }
                    .pointerInput(currentIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.1f) {
                                    zoomScale = 1f
                                    panOffset = 0f
                                    panOffsetY = 0f
                                } else {
                                    zoomScale = 2.2f
                                }
                            },
                            onTap = { /* consume tap so image doesn't dismiss backdrop */ },
                        )
                    }
                    .pointerInput(currentIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                            zoomScale = nextScale
                            if (nextScale > 1f) {
                                val maxPan = (360f * (nextScale - 1f)).coerceAtLeast(0f)
                                panOffset = (panOffset + pan.x).coerceIn(-maxPan, maxPan)
                                panOffsetY = (panOffsetY + pan.y).coerceIn(-maxPan, maxPan)
                            } else {
                                panOffset = 0f
                                panOffsetY = 0f
                            }
                        }
                    },
                contentScale = ContentScale.Fit,
            )
        }

        // Top metadata & action bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (currentItem.senderName.isNotBlank()) {
                    Text(
                        text = currentItem.senderName,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (formattedTime.isNotBlank()) {
                    Text(
                        text = formattedTime,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (photos.size > 1) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = "${currentIndex + 1} / ${photos.size}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                // Zoom toggle pill
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = if (zoomScale > 1.1f) "Reset zoom" else "Zoom in"
                        }
                        .clickable {
                            if (zoomScale > 1.1f) {
                                zoomScale = 1f
                                panOffset = 0f
                                panOffsetY = 0f
                            } else {
                                zoomScale = 2.0f
                            }
                        },
                ) {
                    Text(
                        text = if (zoomScale > 1.1f) "1\u00D7" else "Zoom",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                // Download / Save Image button
                Surface(
                    color = WdwOrangeButton,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Download image"
                        }
                        .clickable {
                            if (isSafeChatHttpsUrl(currentItem.url)) {
                                val ext = if (currentItem.isGif) "gif" else "jpg"
                                jsDownloadSafeImage(currentItem.url, "wdw-chat-photo-${currentIndex + 1}.$ext")
                            }
                        },
                ) {
                    Text(
                        text = "\u2B07 Save",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                WdwModalCloseButton(
                    onClick = onDismiss,
                    overMedia = true,
                    contentDescription = "Close lightbox",
                )
            }
        }

        // Left / Right navigation arrows for multi-photo sets
        if (photos.size > 1) {
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Previous photo"
                    }
                    .clickable(onClick = goPrev),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Next photo"
                    }
                    .clickable(onClick = goNext),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
    }
}
