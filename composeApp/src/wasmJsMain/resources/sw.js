/**
 * Unified Root Service Worker for Wine Down Wednesday (wdw-web).
 *
 * Responsibilities:
 *  1. Imports gitignored `/firebase-messaging-sw.js` (wrapped in try/catch) so
 *     background FCM Web Push and notification click routing continue working
 *     on scope `/` with zero secrets in version control.
 *  2. Caches the app shell, content-hashed `.wasm` binaries, versioned JS/CSS
 *     bridges, bundled Compose resources/fonts, pinned Firebase 12.19.0 ESM
 *     SDKs, and bounded remote WDW images for instant repeat loads and
 *     offline-first resilience.
 *  3. Enforces strict status/redirect/MIME validation to prevent poison-caching
 *     Firebase Hosting's 200 text/html SPA fallback under static asset URLs.
 *  4. Coordinates activation via `{ type: 'SKIP_WAITING' }` messages from the
 *     page's "Refresh Now" banner so live tabs never lose cached assets mid-session.
 */

try {
  importScripts('/firebase-messaging-sw.js');
} catch (_err) {
  // FCM may be unavailable in non-PWA iOS Safari, Firefox Private, or dev
  // environments without firebase-messaging-sw.js; offline caching still works.
}

const APP_VERSION = '__APP_VERSION__';
const STATIC_CACHE = 'wdw-static-v' + APP_VERSION;
const IMAGE_CACHE = 'wdw-images-v1';
const FONT_CACHE = 'wdw-fonts-v1';
const MAX_IMAGE_ENTRIES = 180;
const MAX_FONT_ENTRIES = 40;
const NAV_TIMEOUT_MS = 3000;
const COMPOSE_APP_URL = '/composeApp.js?v=' + APP_VERSION;

const FIREBASE_SDK_ORIGIN = 'https://www.gstatic.com';
const FIREBASE_SDK_PREFIX = '/firebasejs/12.19.0/';
const FONT_FALLBACK_ORIGIN = 'https://fonts.gstatic.com';
const FONT_FALLBACK_PREFIX = '/s/';

const APP_SHELL_URLS = [
  '/',
  '/index.html',
  '/manifest.json',
  '/wdw_splash_logo.webp',
  '/wdw_new_logo.png',
  '/cache-bridge.js?v=' + APP_VERSION,
  '/firebase-bridge.js?v=' + APP_VERSION,
  '/webauthn-bridge.js?v=' + APP_VERSION,
  '/stream-bridge.js?v=' + APP_VERSION,
  '/ai-bridge.js?v=' + APP_VERSION,
  COMPOSE_APP_URL,
];

const WASM_URLS = [/* __WASM_URLS_START__ *//* __WASM_URLS_END__ */];

const FIREBASE_SDK_PRECACHE_URLS = [
  FIREBASE_SDK_ORIGIN + FIREBASE_SDK_PREFIX + 'firebase-app.js',
  FIREBASE_SDK_ORIGIN + FIREBASE_SDK_PREFIX + 'firebase-auth.js',
];

const MEDIA_ORIGINS = new Set([
  'https://storage.googleapis.com',
  'https://firebasestorage.googleapis.com',
  'https://i.ytimg.com',
]);

const OFFLINE_FALLBACK_HTML =
  '<!DOCTYPE html><html lang="en"><head><meta charset="UTF-8">' +
  '<meta name="viewport" content="width=device-width,initial-scale=1.0">' +
  '<title>Offline — Wine Down Wednesday</title>' +
  '<style>body{margin:0;min-height:100vh;display:flex;align-items:center;' +
  'justify-content:center;background:#0B0708;color:#F5EDD8;font-family:' +
  '-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;text-align:center;' +
  'padding:24px}main{max-width:420px}h1{color:#FF7F33;font-size:22px;margin:0 0 12px}' +
  'p{color:#D6CBB8;line-height:1.5;margin:0 0 20px}button{background:#FF7F33;color:#fff;' +
  'border:none;border-radius:8px;padding:10px 22px;font-size:15px;font-weight:600;cursor:pointer}' +
  '</style></head><body><main><h1>You\u2019re offline</h1>' +
  '<p>Connect to the internet to load Wine Down Wednesday for the first time.</p>' +
  '<button type="button" onclick="location.reload()">Try Again</button></main></body></html>';

function isPinnedFirebaseSdk(url) {
  return (
    url.origin === FIREBASE_SDK_ORIGIN &&
    url.pathname.startsWith(FIREBASE_SDK_PREFIX) &&
    url.pathname.endsWith('.js')
  );
}

function isGoogleFallbackFont(url) {
  return (
    url.origin === FONT_FALLBACK_ORIGIN &&
    url.pathname.startsWith(FONT_FALLBACK_PREFIX) &&
    /\.(ttf|otf|woff|woff2)$/i.test(url.pathname)
  );
}

function isValidHtmlResponse(response) {
  if (!response || response.status !== 200 || response.redirected || response.type === 'opaque') {
    return false;
  }
  const ct = (response.headers.get('content-type') || '').toLowerCase();
  return ct.includes('text/html');
}

function isValidStaticResponse(url, response) {
  if (!response || response.status !== 200 || response.redirected || response.type === 'opaque') {
    return false;
  }
  const ct = (response.headers.get('content-type') || '').toLowerCase();
  if (!ct || ct.includes('text/html')) {
    return false;
  }
  const path = url.pathname.toLowerCase();
  if (path.endsWith('.wasm')) {
    return ct.includes('application/wasm');
  }
  if (path.endsWith('.js') || path.endsWith('.mjs')) {
    return ct.includes('javascript') || ct.includes('ecmascript');
  }
  if (path.endsWith('.css')) {
    return ct.includes('text/css');
  }
  if (path.endsWith('.json')) {
    return ct.includes('application/json') || ct.includes('application/manifest+json');
  }
  if (/\.(webp|png|jpg|jpeg|gif|svg|ico|avif)$/.test(path)) {
    return ct.startsWith('image/');
  }
  if (/\.(ttf|otf|woff|woff2)$/.test(path)) {
    return (
      ct.startsWith('font/') ||
      ct.includes('application/font') ||
      ct.includes('application/x-font') ||
      ct.includes('application/octet-stream') ||
      ct.includes('application/vnd.ms-fontobject')
    );
  }
  return true;
}

const trimLocks = new Map();
const trimPending = new Set();

function trimCache(cacheName, maxEntries) {
  if (trimLocks.has(cacheName)) {
    trimPending.add(cacheName);
    return trimLocks.get(cacheName);
  }
  const run = (async () => {
    try {
      do {
        trimPending.delete(cacheName);
        const cache = await caches.open(cacheName);
        const keys = await cache.keys();
        if (keys.length > maxEntries) {
          const toDelete = keys.slice(0, keys.length - maxEntries);
          await Promise.all(toDelete.map((req) => cache.delete(req)));
        }
      } while (trimPending.has(cacheName));
    } catch (_) {
      // Non-critical quota housekeeping
    } finally {
      trimLocks.delete(cacheName);
    }
  })();
  trimLocks.set(cacheName, run);
  return run;
}

async function precacheUrl(cache, urlStr, isCorsExternal) {
  try {
    const existing = await cache.match(urlStr);
    if (existing) return;
    const parsedUrl = new URL(urlStr, self.location.origin);
    // Use default HTTP cache mode so Visit-1 window.load SW install reuses the
    // just-downloaded ?v= and content-hashed .wasm assets without re-fetching.
    const req = isCorsExternal
      ? new Request(urlStr, { mode: 'cors' })
      : new Request(urlStr);
    const resp = await fetch(req);
    const isHtmlShell = !isCorsExternal && (parsedUrl.pathname === '/' || parsedUrl.pathname === '/index.html');
    const valid = isHtmlShell
      ? isValidHtmlResponse(resp)
      : isValidStaticResponse(parsedUrl, resp);
    if (valid) {
      await cache.put(urlStr, resp);
    }
  } catch (_) {
    // Individual precache miss should not block SW installation
  }
}

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(STATIC_CACHE).then((cache) =>
      Promise.allSettled([
        ...APP_SHELL_URLS.map((url) => precacheUrl(cache, url, false)),
        ...WASM_URLS.map((url) => precacheUrl(cache, url, false)),
        ...FIREBASE_SDK_PRECACHE_URLS.map((url) => precacheUrl(cache, url, true)),
      ])
    )
  );
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    self.skipWaiting();
  }
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    (async () => {
      const keys = await caches.keys();
      await Promise.all(
        keys.map((key) => {
          if (key.startsWith('wdw-static-v') && key !== STATIC_CACHE) {
            return caches.delete(key);
          }
          return Promise.resolve();
        })
      );
      if (self.registration && self.registration.navigationPreload) {
        try {
          await self.registration.navigationPreload.enable();
        } catch (_) {
          // Navigation Preload may be unsupported or disallowed in this context
        }
      }
      await self.clients.claim();
    })()
  );
});

async function hasOfflineBootAssets(cache) {
  const requiredUrls = [COMPOSE_APP_URL, ...WASM_URLS];
  const matches = await Promise.all(requiredUrls.map((u) => cache.match(u)));
  return matches.every(Boolean);
}

async function fetchNavigationWithTimeout(event, request) {
  const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
  let timerId = null;

  const timeoutPromise = new Promise((_, reject) => {
    timerId = setTimeout(() => {
      if (controller) {
        try {
          controller.abort();
        } catch (_) {}
      }
      reject(new Error('Navigation timeout'));
    }, NAV_TIMEOUT_MS);
  });

  const networkPromise = (async () => {
    if (event.preloadResponse) {
      try {
        const preloaded = await event.preloadResponse;
        if (preloaded) {
          return preloaded;
        }
      } catch (_) {
        // Fall through to normal fetch unless we already timed out
      }
    }
    if (controller && controller.signal.aborted) {
      throw new Error('Navigation timeout');
    }
    return controller
      ? fetch(request, { signal: controller.signal })
      : fetch(request);
  })();

  // Prevent unhandled rejection if timeoutPromise settles before networkPromise
  networkPromise.catch(() => {});

  try {
    return await Promise.race([networkPromise, timeoutPromise]);
  } finally {
    if (timerId !== null) {
      clearTimeout(timerId);
    }
  }
}

function isStaticAppAsset(url) {
  const path = url.pathname;
  if (path === '/version.json' || path === '/sw.js' || path === '/firebase-messaging-sw.js') {
    return false;
  }
  if (path.startsWith('/api/') || path.startsWith('/share/')) {
    return false;
  }
  if (path.endsWith('.wasm')) return true;
  if (path.startsWith('/vendor/') && /\.(js|mjs)$/i.test(path)) return true;
  if (path.startsWith('/composeResources/')) return true;
  if (/\.(ttf|otf|woff|woff2|webp|png|jpg|jpeg|svg|ico)$/i.test(path)) return true;
  if (/\.(js|mjs|css)$/i.test(path) && url.searchParams.has('v')) return true;
  return false;
}

function isBypassedNavPath(pathname) {
  return (
    pathname.startsWith('/share/') ||
    pathname === '/privacy' ||
    pathname.startsWith('/privacy/') ||
    pathname === '/delete-account' ||
    pathname.startsWith('/delete-account/') ||
    pathname === '/terms' ||
    pathname.startsWith('/terms/') ||
    pathname.startsWith('/legal/')
  );
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET') return;

  // Never cache authenticated requests
  if (request.headers && request.headers.has('Authorization')) return;

  let url;
  try {
    url = new URL(request.url);
  } catch (_) {
    return;
  }

  // 1. HTML Navigations: NetworkFirst (Navigation Preload + 3s lie-fi timeout) with gated offline shell fallback
  if (request.mode === 'navigate' && url.origin === self.location.origin) {
    if (isBypassedNavPath(url.pathname)) return;
    event.respondWith(
      (async () => {
        try {
          const networkResp = await fetchNavigationWithTimeout(event, request);
          if (isValidHtmlResponse(networkResp)) {
            const respToInspect = networkResp.clone();
            const respToCache = networkResp.clone();
            event.waitUntil(
              (async () => {
                try {
                  // Only cache HTML that matches this SW's own APP_VERSION so an older SW
                  // never overwrites its cached /index.html with a newer release whose .wasm
                  // hashes are not present in this SW's STATIC_CACHE.
                  const htmlText = await respToInspect.text();
                  if (!htmlText.includes(COMPOSE_APP_URL)) return;
                  const cache = await caches.open(STATIC_CACHE);
                  await cache.put('/index.html', respToCache);
                } catch (_) {}
              })()
            );
          }
          return networkResp;
        } catch (_) {
          try {
            const cache = await caches.open(STATIC_CACHE);
            if (await hasOfflineBootAssets(cache)) {
              const shell = (await cache.match('/index.html')) || (await cache.match('/'));
              if (shell) return shell;
            }
          } catch (_) {
            // Fall through to 503 offline fallback page
          }
          return new Response(OFFLINE_FALLBACK_HTML, {
            status: 503,
            headers: { 'Content-Type': 'text/html; charset=utf-8' },
          });
        }
      })()
    );
    return;
  }

  // 2. Same-origin versioned / content-hashed static assets: CacheFirst with strict MIME validation
  if (url.origin === self.location.origin && isStaticAppAsset(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(STATIC_CACHE);
        // Normalize /vendor/* cache key to pathname so ?retry=N module-map
        // cache-busting on Safari/WebKit offline recovery shares one entry.
        const cacheKey = url.pathname.startsWith('/vendor/') ? url.pathname : request;
        const cached = await cache.match(cacheKey);
        if (cached) return cached;
        const networkResp = await fetch(request);
        if (isValidStaticResponse(url, networkResp)) {
          const respToCache = networkResp.clone();
          event.waitUntil(cache.put(cacheKey, respToCache).catch(() => {}));
        }
        return networkResp;
      })()
    );
    return;
  }

  // 3. Pinned Firebase 12.19.0 ESM SDKs (gstatic): CacheFirst in STATIC_CACHE for offline cold boot
  if (isPinnedFirebaseSdk(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(STATIC_CACHE);
        const cached = await cache.match(request);
        if (cached) return cached;
        const networkResp = await fetch(request);
        if (isValidStaticResponse(url, networkResp)) {
          const respToCache = networkResp.clone();
          event.waitUntil(cache.put(request, respToCache).catch(() => {}));
        }
        return networkResp;
      })()
    );
    return;
  }

  // 3b. CMP 1.12+ automatic Noto Color Emoji & international fallback fonts: CacheFirst + bounded trim
  if (isGoogleFallbackFont(url)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(FONT_CACHE);
        const cached = await cache.match(request);
        if (cached) return cached;
        const networkResp = await fetch(request);
        if (isValidStaticResponse(url, networkResp)) {
          const respToCache = networkResp.clone();
          event.waitUntil(
            cache.put(request, respToCache)
              .then(() => trimCache(FONT_CACHE, MAX_FONT_ENTRIES))
              .catch(() => {})
          );
        }
        return networkResp;
      })()
    );
    return;
  }

  // 4. Remote WDW media (Firebase Storage / GCS / YouTube posters): CacheFirst + serialized bounded trim
  if (MEDIA_ORIGINS.has(url.origin)) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(IMAGE_CACHE);
        const cached = await cache.match(request);
        if (cached) return cached;
        let networkResp;
        try {
          networkResp = await fetch(request);
        } catch (_err) {
          // Retry once bypassing HTTP disk cache in case a stale pre-CORS
          // immutable response is cached locally after a bucket CORS update.
          networkResp = await fetch(
            new Request(request.url, { mode: 'cors', cache: 'reload' })
          );
        }
        // Only cache CORS-readable non-redirected 200 image responses
        if (
          networkResp &&
          networkResp.status === 200 &&
          !networkResp.redirected &&
          networkResp.type !== 'opaque'
        ) {
          const ct = (networkResp.headers.get('content-type') || '').toLowerCase();
          if (ct.startsWith('image/')) {
            const respToCache = networkResp.clone();
            event.waitUntil(
              cache.put(request, respToCache)
                .then(() => trimCache(IMAGE_CACHE, MAX_IMAGE_ENTRIES))
                .catch(() => {})
            );
          }
        }
        return networkResp;
      })()
    );
  }
});
