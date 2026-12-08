package net.winedownwednesday.web

/**
 * Kotlin/Wasm interop wrappers for window.wdwYoutubeBridge (youtube-bridge.js).
 *
 * Coordinates are CSS pixels (i.e. Compose px / LocalDensity.current.density).
 */

@JsFun(
    """(videoId, left, top, width, height, onReady) => {
    if (window.wdwYoutubeBridge) {
        window.wdwYoutubeBridge.showPlayer(videoId, left, top, width, height, onReady);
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
