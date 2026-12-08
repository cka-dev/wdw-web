package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import net.winedownwednesday.web.composables.MainNavigation
import org.jetbrains.compose.resources.preloadFont
import org.jetbrains.compose.resources.preloadImageBitmap
import org.kodein.emoji.compose.EmojiService
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo
import wdw_web.composeapp.generated.resources.wdw_web_carousel_1

private var emojiServiceInitialized = false

/**
 * Idempotently initializes Kodein EmojiService. Called after Frame 1 on app start
 * and synchronously before any screen that renders [TextWithNotoImageEmoji].
 */
fun ensureEmojiServiceInitialized() {
    if (!emojiServiceInitialized) {
        emojiServiceInitialized = true
        EmojiService.initialize()
    }
}

@Composable
fun App() {
    WineDownWebApp()
}

@Composable
fun WineDownWebApp() {
    LaunchedEffect(Unit) {
        delay(200)
        ensureEmojiServiceInitialized()
    }
    preloadFont(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    preloadImageBitmap(Res.drawable.wdw_new_logo)
    preloadImageBitmap(Res.drawable.wdw_web_carousel_1)
    InitCoilImageLoader()
    MainNavigation()
}