package net.winedownwednesday.web.composables

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect as SkiaRect
import kotlin.math.max
import kotlin.math.min

private const val CROP_VIEW_SIZE = 300
private const val OUTPUT_SIZE = 512

/**
 * Dialog that lets the user pan and pinch-zoom a loaded image behind a circular mask.
 * On "Crop" it produces a 512×512 Bitmap of the visible circle region.
 */
@Composable
fun ImageCropperDialog(
    sourceBitmap: Bitmap,
    onCropped: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val fallbackCropViewSizePx = with(density) { CROP_VIEW_SIZE.dp.toPx() }
    var measuredCropSizePx by remember { mutableFloatStateOf(0f) }
    val cropViewSizePx = if (measuredCropSizePx > 0f) measuredCropSizePx else fallbackCropViewSizePx
    val srcWidth = sourceBitmap.width.coerceAtLeast(1).toFloat()
    val srcHeight = sourceBitmap.height.coerceAtLeast(1).toFloat()

    // fillScale = image just covers the entire circle (no gaps) in physical canvas px
    val fillScale = max(
        cropViewSizePx / srcWidth,
        cropViewSizePx / srcHeight
    )
    // fitScale = entire image visible inside the view in physical canvas px
    val fitScale = min(
        cropViewSizePx / srcWidth,
        cropViewSizePx / srcHeight
    )
    val minZoomMultiplier = (fitScale / fillScale) * 0.5f   // Allow zooming out well past fit
    val maxZoomMultiplier = 5f

    // Store normalized crop state as saveable floats in source-bitmap coordinates keyed on
    // sourceBitmap so browser zoom / DPR changes / tab switches preserve the exact crop region.
    var zoomMultiplier by rememberSaveable(sourceBitmap) { mutableFloatStateOf(1f) }
    var srcCenterX by rememberSaveable(sourceBitmap) { mutableFloatStateOf(srcWidth / 2f) }
    var srcCenterY by rememberSaveable(sourceBitmap) { mutableFloatStateOf(srcHeight / 2f) }
    var cropError by remember(sourceBitmap) { mutableStateOf<String?>(null) }

    fun clampSrcCenter(center: Offset, zoomMult: Float): Offset {
        val sc = fillScale * zoomMult
        val imgW = srcWidth * sc
        val imgH = srcHeight * sc
        val halfViewSrc = cropViewSizePx / (2f * sc)
        return Offset(
            x = if (imgW <= cropViewSizePx) srcWidth / 2f
                else center.x.coerceIn(halfViewSrc, srcWidth - halfViewSrc),
            y = if (imgH <= cropViewSizePx) srcHeight / 2f
                else center.y.coerceIn(halfViewSrc, srcHeight - halfViewSrc)
        )
    }

    val srcCenter = Offset(srcCenterX, srcCenterY)
    val scale = fillScale * zoomMultiplier
    val clampedCenter = clampSrcCenter(srcCenter, zoomMultiplier)
    val offset = Offset(
        x = cropViewSizePx / 2f - clampedCenter.x * scale,
        y = cropViewSizePx / 2f - clampedCenter.y * scale
    )

    fun applyZoomMultiplier(
        newZoomMult: Float,
        focalPoint: Offset = Offset(cropViewSizePx / 2f, cropViewSizePx / 2f)
    ) {
        val clampedZoom = newZoomMult.coerceIn(minZoomMultiplier, maxZoomMultiplier)
        val oldScale = fillScale * zoomMultiplier
        val newScale = fillScale * clampedZoom
        val viewCenter = Offset(cropViewSizePx / 2f, cropViewSizePx / 2f)
        val focalDelta = focalPoint - viewCenter
        val currentCenter = clampSrcCenter(Offset(srcCenterX, srcCenterY), zoomMultiplier)
        val srcFocal = currentCenter + Offset(focalDelta.x / oldScale, focalDelta.y / oldScale)
        val newCenter = srcFocal - Offset(focalDelta.x / newScale, focalDelta.y / newScale)
        val clamped = clampSrcCenter(newCenter, clampedZoom)
        zoomMultiplier = clampedZoom
        srcCenterX = clamped.x
        srcCenterY = clamped.y
    }

    fun applyPanDelta(pan: Offset) {
        val currentScale = fillScale * zoomMultiplier
        val currentCenter = clampSrcCenter(Offset(srcCenterX, srcCenterY), zoomMultiplier)
        val nextCenter = Offset(
            currentCenter.x - pan.x / currentScale,
            currentCenter.y - pan.y / currentScale
        )
        val clamped = clampSrcCenter(nextCenter, zoomMultiplier)
        srcCenterX = clamped.x
        srcCenterY = clamped.y
    }

    val latestApplyZoom by rememberUpdatedState<(Float) -> Unit> { factor ->
        applyZoomMultiplier(zoomMultiplier * factor)
    }
    val latestApplyPan by rememberUpdatedState<(Offset) -> Unit> { pan ->
        applyPanDelta(pan)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(12.dp),
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 380.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Crop Photo",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    "Drag to reposition. Pinch or scroll to zoom.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Crop canvas — responsive square capped at CROP_VIEW_SIZE.dp so narrow phones
                // match preview and output crop geometry 1:1.
                Box(
                    modifier = Modifier
                        .widthIn(max = CROP_VIEW_SIZE.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .onSizeChanged { size ->
                            val side = min(size.width, size.height).toFloat()
                            if (side > 0f) {
                                measuredCropSizePx = side
                            }
                        }
                        .background(Color.Black, RoundedCornerShape(8.dp))
                        .pointerInput(sourceBitmap) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (zoom != 1f) {
                                    latestApplyZoom(zoom)
                                }
                                if (pan != Offset.Zero) {
                                    latestApplyPan(pan)
                                }
                            }
                        }
                        .wheelZoom { zoomFactor ->
                            latestApplyZoom(zoomFactor)
                        }
                ) {
                    val composeBitmap = remember(sourceBitmap) {
                        sourceBitmap.asComposeImageBitmap()
                    }

                    // Draw image
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawImage(
                            image = composeBitmap,
                            dstOffset = androidx.compose.ui.unit.IntOffset(
                                offset.x.toInt(), offset.y.toInt()
                            ),
                            dstSize = androidx.compose.ui.unit.IntSize(
                                (sourceBitmap.width * scale).toInt(),
                                (sourceBitmap.height * scale).toInt()
                            )
                        )
                    }

                    // Overlay with circle cutout — needs its own compositing layer
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                    ) {
                        drawCircleMask(size)
                    }
                }

                // Zoom controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = { applyZoomMultiplier(zoomMultiplier * 0.8f) },
                        modifier = Modifier
                            .size(32.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    ) {
                        Text("−", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                    }

                    Text(
                        "Zoom: ${(zoomMultiplier * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    IconButton(
                        onClick = { applyZoomMultiplier(zoomMultiplier * 1.25f) },
                        modifier = Modifier
                            .size(32.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    ) {
                        Text("+", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                    }
                }

                cropError?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Button(
                        onClick = {
                            cropError = null
                            try {
                                val cropped = performCrop(
                                    sourceBitmap, offset, scale, cropViewSizePx
                                )
                                onCropped(cropped)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                cropError = "Failed to crop photo. Please try again."
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = wdwPrimaryButtonColors()
                    ) {
                        Text("Crop")
                    }
                }
            }
        }
    }
}

/**
 * Draws a semi-transparent overlay with a circular hole in the center.
 * Must be drawn on an Offscreen compositing layer for BlendMode.Clear to work.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCircleMask(canvasSize: Size) {
    val radius = min(canvasSize.width, canvasSize.height) / 2f
    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)

    // Semi-transparent overlay
    drawRect(
        color = Color.Black.copy(alpha = 0.55f),
        size = canvasSize
    )
    // Punch out the circle
    drawCircle(
        color = Color.Transparent,
        radius = radius - 2f,
        center = center,
        blendMode = BlendMode.Clear
    )
    // Circle border
    drawCircle(
        color = Color.White.copy(alpha = 0.6f),
        radius = radius - 1f,
        center = center,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
    )
}

/**
 * Produce a OUTPUT_SIZE × OUTPUT_SIZE bitmap from the visible circle region.
 */
private fun performCrop(
    source: Bitmap,
    offset: Offset,
    scale: Float,
    cropViewSizePx: Float
): Bitmap {
    val circleRadius = cropViewSizePx / 2f

    // Convert visible square from canvas coords to source coords without distorting aspect ratio
    val srcCenterX = (circleRadius - offset.x) / scale
    val srcCenterY = (circleRadius - offset.y) / scale
    val srcRadius = circleRadius / scale
    val viewLeft = srcCenterX - srcRadius
    val viewTop = srcCenterY - srcRadius
    val viewSide = srcRadius * 2f

    val output = Bitmap().apply {
        allocPixels(ImageInfo.makeN32Premul(OUTPUT_SIZE, OUTPUT_SIZE))
    }
    var canvas: SkiaCanvas? = null
    var sourceImage: Image? = null
    var paint: Paint? = null
    try {
        canvas = SkiaCanvas(output)
        canvas.clear(0xFF000000.toInt())

        val srcLeft = viewLeft.coerceIn(0f, source.width.toFloat())
        val srcTop = viewTop.coerceIn(0f, source.height.toFloat())
        val srcRight = (viewLeft + viewSide).coerceIn(0f, source.width.toFloat())
        val srcBottom = (viewTop + viewSide).coerceIn(0f, source.height.toFloat())

        if (srcRight > srcLeft && srcBottom > srcTop && viewSide > 0f) {
            val ratio = OUTPUT_SIZE.toFloat() / viewSide
            sourceImage = Image.makeFromBitmap(source)
            paint = Paint()
            val srcRect = SkiaRect.makeLTRB(srcLeft, srcTop, srcRight, srcBottom)
            val dstRect = SkiaRect.makeLTRB(
                (srcLeft - viewLeft) * ratio,
                (srcTop - viewTop) * ratio,
                (srcRight - viewLeft) * ratio,
                (srcBottom - viewTop) * ratio,
            )
            canvas.drawImageRect(sourceImage, srcRect, dstRect, paint)
        }
        return output
    } catch (t: Throwable) {
        try { output.close() } catch (_: Throwable) {}
        throw t
    } finally {
        try { paint?.close() } catch (_: Throwable) {}
        try { sourceImage?.close() } catch (_: Throwable) {}
        try { canvas?.close() } catch (_: Throwable) {}
    }
}

/**
 * Mouse-wheel scroll modifier for zooming without restarting pointerInput on every tick.
 */
@Composable
private fun Modifier.wheelZoom(
    onZoomFactor: (Float) -> Unit
): Modifier {
    val latestOnZoomFactor by rememberUpdatedState(onZoomFactor)
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val scrollDelta = event.changes.firstOrNull()
                    ?.scrollDelta?.y ?: 0f
                if (scrollDelta != 0f) {
                    val zoomFactor = if (scrollDelta > 0) 0.9f else 1.1f
                    latestOnZoomFactor(zoomFactor)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}
