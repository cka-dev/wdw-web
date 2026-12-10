package net.winedownwednesday.web

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import net.winedownwednesday.web.di.appModule
import org.koin.core.context.GlobalContext.startKoin

private fun jsDismissSplash(): Unit =
    js("{ if (window.__wdwDismissSplash) { window.__wdwDismissSplash(); } }")

@JsFun(
    """(cb) => {
    if (typeof scheduler !== 'undefined' && typeof scheduler.yield === 'function') {
        scheduler.yield().then(cb);
    } else {
        setTimeout(cb, 0);
    }
}"""
)
private external fun jsYieldBeforeMount(cb: () -> Unit)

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
                    // Wait for Compose Frame 1 to finish layout & draw before
                    // dismissing the HTML app-shell splash (zero blank flash).
                    withFrameNanos { }
                    jsDismissSplash()
                }
                App()
            }
        }
    }
    if (document.body != null) {
        // Yield a macrotask between Wasm instantiate + Koin setup and
        // ComposeViewport + WebGL context initialization to break up cold-boot TBT.
        jsYieldBeforeMount(mountApp)
    } else {
        document.addEventListener("DOMContentLoaded", { _ ->
            jsYieldBeforeMount(mountApp)
        })
    }
}