package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import net.winedownwednesday.web.ui.icons.WdwIcons

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// JS Interop for QR code generation via self-hosted qr-code-styling bundle
// ---------------------------------------------------------------------------

/**
 * Generate a QR code as a data-URL (PNG) with the WDW logo embedded.
 * Uses the self-hosted qr-code-styling bundle under `/vendor/`.
 * The callback receives the data URL string.
 */
@JsFun("""
(url, onSuccess, onError) => {
    const SCRIPT_ID = 'wdw-qr-code-styling-script';
    const SCRIPT_URL = '/vendor/qr-code-styling-1.9.2.min.js';
    const LOGO_URL = '/wdw_new_logo.png';
    const RENDER_TIMEOUT_MS = 10000;

    function withTimeout(promise, ms, msg) {
        return new Promise((resolve, reject) => {
            const timer = setTimeout(() => reject(new Error(msg)), ms);
            Promise.resolve(promise).then(
                (val) => { clearTimeout(timer); resolve(val); },
                (err) => { clearTimeout(timer); reject(err); }
            );
        });
    }

    function ensureLibraryLoaded() {
        if (typeof window.QRCodeStyling === 'function') {
            return Promise.resolve();
        }
        if (window.__wdwQrCodeLoadPromise) {
            return window.__wdwQrCodeLoadPromise;
        }
        window.__wdwQrCodeLoadPromise = new Promise((resolve, reject) => {
            let existing = document.getElementById(SCRIPT_ID);
            if (existing && existing.parentNode) {
                existing.parentNode.removeChild(existing);
            }
            const script = document.createElement('script');
            script.id = SCRIPT_ID;
            script.src = SCRIPT_URL;
            let settled = false;
            const cleanupFailure = (msg) => {
                if (settled) return;
                settled = true;
                clearTimeout(timeoutId);
                window.__wdwQrCodeLoadPromise = null;
                if (script && script.parentNode) {
                    script.parentNode.removeChild(script);
                }
                reject(new Error(msg));
            };
            const handleLoad = () => {
                if (settled) return;
                if (typeof window.QRCodeStyling === 'function') {
                    settled = true;
                    clearTimeout(timeoutId);
                    window.__wdwQrCodeLoadPromise = null;
                    resolve();
                } else {
                    cleanupFailure('QRCodeStyling unavailable after load');
                }
            };
            const handleError = () => {
                cleanupFailure('Failed to load QR code library');
            };
            const timeoutId = setTimeout(() => {
                cleanupFailure('Timed out loading QR code library');
            }, 12000);
            script.addEventListener('load', handleLoad, { once: true });
            script.addEventListener('error', handleError, { once: true });
            document.head.appendChild(script);
        });
        return window.__wdwQrCodeLoadPromise;
    }

    // Pre-fetch the center logo once as a data URI (with 4s timeout) so
    // qr-code-styling never stalls indefinitely on an offline Image/XHR fetch.
    function loadLogoDataUrl() {
        if (typeof window.__wdwQrLogoDataUrl === 'string' && window.__wdwQrLogoDataUrl) {
            return Promise.resolve(window.__wdwQrLogoDataUrl);
        }
        const ctrl = typeof AbortController === 'function' ? new AbortController() : null;
        const timer = setTimeout(() => {
            try { if (ctrl) ctrl.abort(); } catch (_) {}
        }, 4000);
        return fetch(LOGO_URL, ctrl ? { signal: ctrl.signal } : undefined)
            .then((resp) => {
                if (!resp || !resp.ok) return null;
                return resp.blob();
            })
            .then((blob) => {
                if (!blob) return null;
                return new Promise((resolve) => {
                    const r = new FileReader();
                    r.onload = () => {
                        const dataUrl = typeof r.result === 'string' ? r.result : null;
                        if (dataUrl) window.__wdwQrLogoDataUrl = dataUrl;
                        resolve(dataUrl);
                    };
                    r.onerror = () => resolve(null);
                    r.readAsDataURL(blob);
                });
            })
            .catch(() => null)
            .finally(() => clearTimeout(timer));
    }

    Promise.all([ensureLibraryLoaded(), loadLogoDataUrl()])
        .then(([, logoDataUrl]) => {
            const opts = {
                width: 280,
                height: 280,
                type: 'canvas',
                data: url,
                dotsOptions: {
                    color: '#FF7F33',
                    type: 'rounded'
                },
                cornersSquareOptions: {
                    color: '#333333',
                    type: 'extra-rounded'
                },
                cornersDotOptions: {
                    color: '#FF7F33',
                    type: 'dot'
                },
                backgroundOptions: {
                    color: '#1A1A1A'
                },
                imageOptions: {
                    saveAsBlob: false,
                    crossOrigin: 'anonymous',
                    margin: 6,
                    imageSize: 0.35
                },
                qrOptions: {
                    errorCorrectionLevel: 'H'
                }
            };
            if (logoDataUrl) {
                opts.image = logoDataUrl;
            }
            const qr = new window.QRCodeStyling(opts);
            return withTimeout(
                qr.getRawData('png'),
                RENDER_TIMEOUT_MS,
                'Timed out rendering QR code'
            );
        })
        .then(blob => {
            if (!blob) {
                throw new Error('Failed to render QR image');
            }
            return withTimeout(
                new Promise((resolve, reject) => {
                    const reader = new FileReader();
                    reader.onload = () => resolve(String(reader.result || ''));
                    reader.onerror = () => reject(new Error('Failed to read QR image'));
                    reader.readAsDataURL(blob);
                }),
                5000,
                'Timed out reading QR image'
            );
        })
        .then((dataUrl) => onSuccess(dataUrl))
        .catch(err => {
            const msg = (err && err.message) ? err.message : 'Failed to generate QR code';
            try { console.warn('[QrCodeDialog]', msg); } catch (_) {}
            onError(msg);
        });
}
""")
private external fun generateQrCodeJs(
    url: JsString,
    onSuccess: (JsString) -> Unit,
    onError: (JsString) -> Unit
)

private const val MAX_QR_CACHE_ENTRIES = 24
private val qrCodeDataUrlCache = LinkedHashMap<String, String>()

/**
 * Kotlin-friendly wrapper that generates a QR code data URL
 * via suspendCancellableCoroutine and caches results in-memory by URL
 * so reopening any share QR dialog renders instantaneously.
 */
suspend fun generateQrCode(url: String): String? {
    qrCodeDataUrlCache[url]?.let { return it }
    val generated = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
        kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
            generateQrCodeJs(
                url.toJsString(),
                onSuccess = { dataUrl ->
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(dataUrl.toString().takeIf { it.isNotEmpty() }))
                    }
                },
                onError = { _ ->
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(null))
                    }
                }
            )
        }
    }
    if (generated != null) {
        if (qrCodeDataUrlCache.size >= MAX_QR_CACHE_ENTRIES) {
            val oldest = qrCodeDataUrlCache.keys.firstOrNull()
            if (oldest != null) qrCodeDataUrlCache.remove(oldest)
        }
        qrCodeDataUrlCache[url] = generated
    }
    return generated
}

// ---------------------------------------------------------------------------
// QR Code Dialog Composable
// ---------------------------------------------------------------------------


@Composable
fun QrCodeDialog(
    url: String,
    title: String,
    onDismiss: () -> Unit
) {
    var qrDataUrl by remember(url) { mutableStateOf(qrCodeDataUrlCache[url]) }
    var qrFailed by remember(url) { mutableStateOf(false) }
    var retryTrigger by remember(url) { mutableIntStateOf(0) }
    var showCopied by remember(url) { mutableStateOf(false) }
    var copyTrigger by remember(url) { mutableIntStateOf(0) }
    val platformContext = LocalPlatformContext.current

    LaunchedEffect(url, retryTrigger) {
        if (qrDataUrl != null) return@LaunchedEffect
        qrFailed = false
        val result = generateQrCode(url)
        qrDataUrl = result
        qrFailed = result == null
    }

    val qrImageRequest = remember(qrDataUrl, url, platformContext) {
        qrDataUrl?.let { dataUrl ->
            ImageRequest.Builder(platformContext)
                .data(dataUrl)
                .memoryCacheKey("qr:$url")
                .build()
        }
    }

    val accent = wdwAccentColor()

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 380.dp,
        showCrest = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Scan to View",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                WdwModalCloseButton(onClick = onDismiss)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // QR code image
            Box(
                modifier = Modifier
                    .size(264.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (qrImageRequest != null) {
                    AsyncImage(
                        model = qrImageRequest,
                        contentDescription = "QR code for $title",
                        onError = {
                            qrCodeDataUrlCache.remove(url)
                            qrDataUrl = null
                            qrFailed = true
                        },
                        modifier = Modifier.size(264.dp)
                    )
                } else if (qrFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Unable to generate QR code.\nUse Copy Link below.",
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = {
                                qrCodeDataUrlCache.remove(url)
                                qrDataUrl = null
                                qrFailed = false
                                retryTrigger++
                            }
                        ) {
                            Text(
                                text = "Retry",
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Generating...",
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Title
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Copy link button
            val copyToClipboard = rememberCopyToClipboard()
            TextButton(
                onClick = {
                    copyToClipboard(url)
                    showCopied = true
                    copyTrigger++
                }
            ) {
                Icon(
                    imageVector = WdwIcons.ContentCopy,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showCopied) "Copied!" else "Copy Link",
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            LaunchedEffect(url, copyTrigger) {
                if (copyTrigger > 0) {
                    delay(2000)
                    showCopied = false
                }
            }
        }
    }
}
