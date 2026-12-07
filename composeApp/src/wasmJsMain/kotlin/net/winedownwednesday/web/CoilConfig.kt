package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.ktor.client.HttpClient

/**
 * Initialises the Coil 3 singleton [ImageLoader] with:
 * - A lightweight dedicated Ktor [HttpClient] without JSON ContentNegotiation
 *   so image GET requests never send `Accept: application/json` to CDNs
 * - A memory cache sized at 25 % of available memory
 * - Crossfade transitions enabled for smoother image loading
 *
 * Call this composable once, near the root of the composition tree,
 * **before** any [coil3.compose.AsyncImage] is rendered.
 */
@Composable
fun InitCoilImageLoader() {
    setSingletonImageLoaderFactory { context ->
        val imageHttpClient = HttpClient()
        ImageLoader.Builder(context)
            .components {
                add(
                    KtorNetworkFetcherFactory(
                        httpClient = { imageHttpClient },
                    )
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
