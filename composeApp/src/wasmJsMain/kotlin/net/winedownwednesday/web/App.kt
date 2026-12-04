package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.winedownwednesday.web.composables.MainNavigation
import org.kodein.emoji.compose.EmojiService

@Composable
fun App() {
    WineDownWebApp()
}

@Composable
fun WineDownWebApp() {
    remember { EmojiService.initialize() }
    InitCoilImageLoader()
    MainNavigation()
}