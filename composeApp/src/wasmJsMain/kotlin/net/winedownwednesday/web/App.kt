package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import net.winedownwednesday.web.composables.MainNavigation
import org.jetbrains.compose.resources.preloadFont
import org.kodein.emoji.compose.EmojiService
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.CormorantGaramond_Regular
import wdw_web.composeapp.generated.resources.Res

@Composable
fun App() {
    WineDownWebApp()
}

@Composable
fun WineDownWebApp() {
    remember { EmojiService.initialize() }
    preloadFont(Res.font.CormorantGaramond_Regular, weight = FontWeight.Normal)
    preloadFont(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    InitCoilImageLoader()
    MainNavigation()
}