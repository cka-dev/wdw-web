package net.winedownwednesday.web.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.browser.window
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// JS Interop — native Web Share API (mobile browsers) + .ics download
// ---------------------------------------------------------------------------

@JsFun("""
() => typeof navigator.share === 'function'
    && ('ontouchstart' in window || navigator.maxTouchPoints > 0)
    && window.innerWidth < 1024
"""
)
external fun navigatorCanShare(): Boolean

@JsFun("""
(url, title, text) => {
    navigator.share({ url: url, title: title, text: text })
        .catch(() => {});
}
""")
external fun navigatorShare(url: JsString, title: JsString, text: JsString)

/**
 * Remembers a clipboard copy callback backed by Compose Multiplatform's
 * [LocalClipboard] and [ClipEntry.withPlainText] (async W3C Clipboard API
 * with built-in browser fallback).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun rememberCopyToClipboard(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text ->
            scope.launch {
                try {
                    clipboard.setClipEntry(ClipEntry.withPlainText(text))
                } catch (_: Throwable) {
                    // Clipboard write may fail if document lost focus
                }
            }
        }
    }
}

/**
 * Remembers a share-or-copy callback that uses the native share sheet on
 * mobile browsers and falls back to [LocalClipboard] copy on desktop.
 *
 * @return lambda returning `true` when native share was used, `false` when copied.
 */
@Composable
fun rememberShareOrCopy(): (url: String, title: String, text: String) -> Boolean {
    val copy = rememberCopyToClipboard()
    return remember(copy) {
        { url, title, text ->
            if (navigatorCanShare()) {
                navigatorShare(
                    url.toJsString(),
                    title.toJsString(),
                    text.toJsString()
                )
                true
            } else {
                copy(url)
                false
            }
        }
    }
}

/**
 * Build a shareable URL for a given content type and ID.
 * Uses path-based format (/share/event/123) so the
 * serveOgPreview Cloud Function can serve dynamic OG
 * meta tags to social media crawlers. Real browsers
 * are redirected to the SPA hash deep link.
 */
fun buildShareUrl(contentType: String, id: String): String {
    val origin = window.location.origin
    return "$origin/share/$contentType/$id"
}

/**
 * Build the SPA deep-link hash URL (used internally, not for sharing).
 */
fun buildDeepLinkHash(contentType: String, id: String): String {
    return when (contentType) {
        "event" -> "#events?eventId=$id"
        "wine" -> "#wines?wineId=$id"
        "member" -> "#members?memberId=$id"
        "blog" -> "#blog?postId=$id"
        "podcast" -> "#podcasts?podcastId=$id"
        else -> "#${contentType}s?id=$id"
    }
}

/**
 * Trigger a browser download of an .ics calendar file.
 */
@JsFun("""
(content, filename) => {
    const blob = new Blob([content], { type: 'text/calendar' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.style.display = 'none';
    document.body.appendChild(a);
    a.click();
    if (a.parentNode) a.parentNode.removeChild(a);
    setTimeout(() => {
        try { URL.revokeObjectURL(url); } catch (_) {}
    }, 1500);
}
""")
external fun downloadIcsFile(
    content: JsString,
    filename: JsString
)
