package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import net.winedownwednesday.web.composables.MainNavigation
import org.jetbrains.compose.resources.preloadFont
import org.jetbrains.compose.resources.preloadImageBitmap
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo
import wdw_web.composeapp.generated.resources.wdw_web_carousel_1

@Composable
fun App() {
    WineDownWebApp()
}

@Composable
fun WineDownWebApp() {
    preloadFont(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    preloadImageBitmap(Res.drawable.wdw_new_logo)
    preloadImageBitmap(Res.drawable.wdw_web_carousel_1)
    InitCoilImageLoader()
    MainNavigation()
}