package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import net.winedownwednesday.web.composables.MainNavigation
import org.jetbrains.compose.resources.preloadFont
import org.jetbrains.compose.resources.preloadImageBitmap
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo

@Composable
fun App(onFirstFrameReady: (() -> Unit)? = null) {
    WineDownWebApp(onFirstFrameReady = onFirstFrameReady)
}

@Composable
fun WineDownWebApp(onFirstFrameReady: (() -> Unit)? = null) {
    val displayFontState = preloadFont(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    val logoBitmapState = preloadImageBitmap(Res.drawable.wdw_new_logo)
    if (onFirstFrameReady != null) {
        LaunchedEffect(Unit) {
            // Wait briefly for the preloaded display font + top-bar logo to finish
            // decoding (typically ~2 ms from HTTP preload cache) and commit a painted
            // frame before dismissing the HTML splash so the user never sees a font
            // swap, missing logo, or layout shift.
            withTimeoutOrNull(1200L) {
                snapshotFlow { displayFontState.value != null && logoBitmapState.value != null }
                    .first { it }
            }
            withFrameNanos { }
            onFirstFrameReady()
        }
    }
    InitCoilImageLoader()
    MainNavigation()
}