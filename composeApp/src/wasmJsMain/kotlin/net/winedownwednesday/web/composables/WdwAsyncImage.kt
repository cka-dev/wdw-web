package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import coil3.size.Size
import net.winedownwednesday.web.data.network.NetworkMonitor

/**
 * Builds a size-capped, cache-key-normalized Coil 3 [ImageRequest] so Wasm/Skia
 * never decodes oversized intrinsic bitmaps (`Size.ORIGINAL`) and identical
 * display sizes across screens share one memory-cache entry.
 */
fun wdwImageRequest(
    context: PlatformContext,
    url: String,
    decodeWidthPx: Int,
    decodeHeightPx: Int,
    scale: Scale = Scale.FILL,
    cacheTag: String = "${decodeWidthPx}x${decodeHeightPx}",
    crossfade: Boolean = true,
): ImageRequest {
    return ImageRequest.Builder(context)
        .data(url)
        .size(Size(decodeWidthPx, decodeHeightPx))
        .scale(scale)
        .memoryCacheKey("$url#$cacheTag")
        .crossfade(crossfade)
        .build()
}

/**
 * Zero-CLS remote image composable with explicit Coil decode sizing, normalized
 * memory cache keys, subtle surface/shimmer placeholder while loading, and
 * clean fallback when [url] is blank or fails to load.
 */
@Composable
fun WdwAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    decodeWidthPx: Int = 800,
    decodeHeightPx: Int = 600,
    scale: Scale = Scale.FILL,
    cacheTag: String = "${decodeWidthPx}x${decodeHeightPx}",
    contentScale: ContentScale = ContentScale.Crop,
    placeholderColor: Color = Color.Unspecified,
    showShimmerWhileLoading: Boolean = true,
    crossfade: Boolean = true,
    fallback: (@Composable () -> Unit)? = null,
) {
    val cleanUrl = url?.trim().orEmpty()
    val context = LocalPlatformContext.current
    val resolvedBg = if (placeholderColor == Color.Unspecified) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        placeholderColor
    }

    val request = remember(
        cleanUrl,
        decodeWidthPx,
        decodeHeightPx,
        scale,
        cacheTag,
        crossfade,
        context,
    ) {
        if (cleanUrl.isEmpty()) {
            null
        } else {
            wdwImageRequest(
                context = context,
                url = cleanUrl,
                decodeWidthPx = decodeWidthPx,
                decodeHeightPx = decodeHeightPx,
                scale = scale,
                cacheTag = cacheTag,
                crossfade = crossfade,
            )
        }
    }

    var isLoaded by remember(request) {
        val inMemory = request != null &&
            SingletonImageLoader.get(context).memoryCache?.get(
                MemoryCache.Key("$cleanUrl#$cacheTag")
            ) != null
        mutableStateOf(inMemory)
    }
    var hasError by remember(request) { mutableStateOf(false) }
    var retryNonce by remember(request) { mutableIntStateOf(0) }
    val reconnectEpoch by NetworkMonitor.reconnectEpoch.collectAsStateWithLifecycle()

    LaunchedEffect(reconnectEpoch) {
        if (hasError) {
            hasError = false
            isLoaded = false
            retryNonce++
        }
    }

    Box(modifier = modifier.background(resolvedBg)) {
        if (request != null && !hasError) {
            key(retryNonce) {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onSuccess = { isLoaded = true },
                    onError = { hasError = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!isLoaded && showShimmerWhileLoading) {
                SkeletonBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                )
            }
        } else if (fallback != null) {
            fallback()
        }
    }
}
