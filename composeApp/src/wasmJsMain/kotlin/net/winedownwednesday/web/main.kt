package net.winedownwednesday.web

import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import net.winedownwednesday.web.composables.jsInstallGlobalShortcutCaptureListener
import net.winedownwednesday.web.composables.jsIsCoarseTouchOnlyDevice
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

@OptIn(ExperimentalFoundationApi::class)
fun main() {
    // Activate Compose Multiplatform 1.13's unified text context menu pipeline
    // on fine-pointer/desktop devices so right-click menus use WDW branding
    // while keeping mobile touch-only text selection on the stable default path.
    ComposeFoundationFlags.isNewContextMenuEnabled = !jsIsCoarseTouchOnlyDevice()
    // Register global `/` and `?` capture listener BEFORE ComposeViewport mounts
    // so stopImmediatePropagation() fires ahead of Compose's window keydown listener.
    jsInstallGlobalShortcutCaptureListener()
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
                App(onFirstFrameReady = ::jsDismissSplash)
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