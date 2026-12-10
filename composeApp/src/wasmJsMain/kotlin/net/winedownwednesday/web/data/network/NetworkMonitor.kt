package net.winedownwednesday.web.data.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@JsFun("() => (typeof navigator !== 'undefined' && navigator.onLine === false) ? false : true")
private external fun jsIsNavigatorOnline(): Boolean

@JsFun(
    """(onOnline, onOffline, onVisible) => {
    try {
        if (window.__wdwNetListenersAttached) return;
        window.__wdwNetListenersAttached = true;
        window.addEventListener('online', () => { try { onOnline(); } catch (_) {} });
        window.addEventListener('offline', () => { try { onOffline(); } catch (_) {} });
        document.addEventListener('visibilitychange', () => {
            if (!document.hidden) {
                try { onVisible(); } catch (_) {}
            }
        });
    } catch (_) {}
}"""
)
private external fun jsAttachNetworkListeners(
    onOnline: () -> Unit,
    onOffline: () -> Unit,
    onVisible: () -> Unit,
)

/**
 * Browser connectivity & tab visibility observer.
 *
 * Exposes [isOnline] for UI banners and mutation guards, and notifies registered
 * listeners when the browser transitions offline → online or returns to foreground.
 */
object NetworkMonitor {
    private val _isOnline = MutableStateFlow(jsIsNavigatorOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _reconnectEpoch = MutableStateFlow(0)
    val reconnectEpoch: StateFlow<Int> = _reconnectEpoch.asStateFlow()

    private val reconnectCallbacks = mutableListOf<() -> Unit>()
    private val resumeCallbacks = mutableListOf<() -> Unit>()
    private var started = false

    internal fun shouldFireReconnectOnVisible(
        wasOnline: Boolean,
        isNowOnline: Boolean,
    ): Boolean = !wasOnline && isNowOnline

    fun start() {
        if (started) return
        started = true
        _isOnline.value = jsIsNavigatorOnline()
        jsAttachNetworkListeners(
            onOnline = {
                val wasOffline = !_isOnline.value
                _isOnline.value = true
                if (wasOffline) {
                    _reconnectEpoch.value += 1
                    reconnectCallbacks.toList().forEach { cb ->
                        try { cb() } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
                    }
                }
            },
            onOffline = {
                _isOnline.value = false
            },
            onVisible = {
                val isNowOnline = jsIsNavigatorOnline()
                val wasOnline = _isOnline.value
                _isOnline.value = isNowOnline
                if (isNowOnline) {
                    if (shouldFireReconnectOnVisible(wasOnline = wasOnline, isNowOnline = true)) {
                        _reconnectEpoch.value += 1
                        reconnectCallbacks.toList().forEach { cb ->
                            try { cb() } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
                        }
                    }
                    resumeCallbacks.toList().forEach { cb ->
                        try { cb() } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
                    }
                }
            },
        )
    }

    fun onReconnect(callback: () -> Unit): () -> Unit {
        reconnectCallbacks.add(callback)
        return { reconnectCallbacks.remove(callback) }
    }

    fun onTabVisible(callback: () -> Unit): () -> Unit {
        resumeCallbacks.add(callback)
        return { resumeCallbacks.remove(callback) }
    }
}
