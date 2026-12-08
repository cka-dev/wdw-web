package net.winedownwednesday.web

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import net.winedownwednesday.web.di.appModule
import org.koin.core.context.GlobalContext.startKoin

private fun jsDismissSplash(): Unit = js("{ if (window.__wdwDismissSplash) { window.__wdwDismissSplash(); } }")

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    startKoin {
        modules(appModule)
    }
    val mountApp = {
        val container = document.getElementById("wdw-app") ?: document.body
        if (container != null) {
            ComposeViewport(
                viewportContainer = container,
                configure = {
                    enableBrowserWindowInsets = true
                }
            ) {
                LaunchedEffect(Unit) {
                    jsDismissSplash()
                }
                App()
            }
        }
    }
    if (document.body != null) {
        mountApp()
    } else {
        document.addEventListener("DOMContentLoaded", { _ ->
            mountApp()
        })
    }
}