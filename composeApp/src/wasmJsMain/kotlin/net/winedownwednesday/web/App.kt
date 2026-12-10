package net.winedownwednesday.web

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import net.winedownwednesday.web.composables.MainNavigation
import org.jetbrains.compose.resources.preloadFont
import org.jetbrains.compose.resources.preloadImageBitmap
import wdw_web.composeapp.generated.resources.CormorantGaramond_Bold
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo

@Composable
fun App() {
    WineDownWebApp()
}

@Composable
fun WineDownWebApp() {
    preloadFont(Res.font.CormorantGaramond_Bold, weight = FontWeight.Bold)
    preloadImageBitmap(Res.drawable.wdw_new_logo)
    InitCoilImageLoader()
    MainNavigation()
}