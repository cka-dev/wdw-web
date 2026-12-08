package net.winedownwednesday.web

/**
 * Kotlin/Wasm interop wrappers for window.wdwYoutubeBridge (youtube-bridge.js).
 *
 * Coordinates are CSS pixels (i.e. Compose px / LocalDensity.current.density).
 */

@JsFun(
    """(videoId, left, top, width, height, onReady) => {
    window.__wdwYoutubePendingId = (window.__wdwYoutubePendingId || 0) + 1;
    const reqId = window.__wdwYoutubePendingId;
    if (window.wdwYoutubeBridge) {
        window.wdwYoutubeBridge.showPlayer(videoId, left, top, width, height, onReady);
    } else if (typeof window.__wdwLoadBridge === "function") {
        window.__wdwLoadBridge("youtube").then(() => {
            if (window.__wdwYoutubePendingId !== reqId) return;
            if (window.wdwYoutubeBridge) {
                window.wdwYoutubeBridge.showPlayer(videoId, left, top, width, height, onReady);
            } else if (typeof onReady === "function") {
                try { onReady(); } catch (_) {}
            }
        });
    } else {
        console.error("YoutubeBridge: wdwYoutubeBridge not found on window");
        if (typeof onReady === "function") {
            try { onReady(); } catch (_) {}
        }
    }
}"""
)
private external fun jsShowYouTubePlayer(
    videoId: String,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    onReady: () -> Unit,
)

/** Creates/replaces the YouTube iframe at the given viewport coordinates. */
fun showYouTubePlayer(
    videoId: String,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    onReady: () -> Unit = {},
) {
    jsShowYouTubePlayer(videoId, left, top, width, height, onReady)
}

/** Removes the YouTube iframe from the DOM. */
fun hideYouTubePlayer(): Unit = js("""
    {
        window.__wdwYoutubePendingId = (window.__wdwYoutubePendingId || 0) + 1;
        if (window.wdwYoutubeBridge) {
            window.wdwYoutubeBridge.hidePlayer();
        }
    }
""")

/**
 * Repositions an already-visible player without recreating the iframe.
 * Called on every layout change (e.g., window resize).
 */
fun updateYouTubePlayerPosition(
    left: Float,
    top: Float,
    width: Float,
    height: Float
): Unit = js("""
    {
        if (window.wdwYoutubeBridge) {
            window.wdwYoutubeBridge.updatePosition(left, top, width, height);
        }
    }
""")
