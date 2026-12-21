/* VibeMusic PWA Service Worker — app shell offline cache + safe runtime caching. */
const VERSION = 'vibemusic-pwa-v1.3.22';
const SHELL_ASSETS = [
  './',
  './index.html',
  './styles.css',
  './config.js',
  './js/util.js',
  './js/home-layout.js',
  './js/theme-studio.js',
  './js/visualizer-studio.js',
  './js/collection.js',
  './js/collection-view.js',
  './js/supa.js',
  './js/oauth-bridge.js',
  './js/collection-sync.js',
  './js/local-media.js',
  './js/music.js',
  './js/wave-engine.js',
  './js/listening-tools.js',
  './js/views.js',
  './js/modals.js',
  './js/update-notice.js',
  './js/app.js',
  './manifest.webmanifest',
  './icons/favicon-32.png',
  './icons/apple-touch-icon.png',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './icons/icon-maskable-512.png'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(VERSION)
      .then((cache) => cache.addAll(SHELL_ASSETS.map((url) => new Request(url, { cache: 'reload' }))))
      // Do not swallow pre-cache errors: a partially downloaded worker must
      // fail installation so the previous active worker and offline shell stay usable.
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('message', (event) => {
  if (event.data === 'SKIP_WAITING') self.skipWaiting();
  if (event.data === 'CACHE_VERSION') event.source && event.source.postMessage({ version: VERSION });
  if (event.data === 'REFRESH_APP_CACHE') {
    event.waitUntil((async () => {
      // Download every shell asset into a temporary cache first. Do not touch
      // the currently working offline shell unless the complete refresh passes.
      const refreshCacheName = `${VERSION}-refresh-${Date.now()}`;
      try {
        const refreshCache = await caches.open(refreshCacheName);
        await refreshCache.addAll(
          SHELL_ASSETS.map((url) => new Request(url, { cache: 'reload' }))
        );

        const activeCache = await caches.open(VERSION);
        const requests = await refreshCache.keys();
        for (const request of requests) {
          const response = await refreshCache.match(request);
          if (response) await activeCache.put(request, response);
        }

        await caches.delete(refreshCacheName);
        event.ports && event.ports[0] && event.ports[0].postMessage({ ok: true });
      } catch (error) {
        await caches.delete(refreshCacheName).catch(() => {});
        console.warn('[SW] app shell refresh failed; keeping previous cache', error);
        event.ports && event.ports[0] && event.ports[0].postMessage({ ok: false });
      }
    })());
  }
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);

  // Never cache Supabase auth/API/storage responses.
  if (url.hostname.endsWith('.supabase.co')) return;

  // Navigation: network first with offline fallback to this worker's own shell.
  if (req.mode === 'navigate') {
    event.respondWith(
      fetch(req)
        .then((resp) => {
          const copy = resp.clone();
          caches.open(VERSION).then((cache) => cache.put('./index.html', copy)).catch(() => {});
          return resp;
        })
        .catch(async () => {
          const activeCache = await caches.open(VERSION);
          return (await activeCache.match('./index.html')) || activeCache.match('./');
        })
    );
    return;
  }

  const sameOrigin = url.origin === self.location.origin;

  // This tiny manifest is deliberately network-only: it lets an already
  // installed PWA detect a release even when its cached shell is still old.
  if (sameOrigin && url.pathname.endsWith('/version.json')) {
    event.respondWith(fetch(req, { cache: 'no-store' }));
    return;
  }

  // Supabase endpoint/key are deployment-time configuration. Prefer the live
  // value on every launch; use only this worker's last known config offline.
  if (sameOrigin && url.pathname.endsWith('/config.js')) {
    event.respondWith(
      fetch(req, { cache: 'no-store' })
        .then((resp) => {
          if (resp && resp.ok) {
            const copy = resp.clone();
            caches.open(VERSION).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return resp;
        })
        .catch(async () => {
          const activeCache = await caches.open(VERSION);
          return activeCache.match(req);
        })
    );
    return;
  }

  // App assets: cache first, update in background. Scope reads to VERSION:
  // a failed installation may leave a partial cache with another name, which
  // must never leak files into the currently active app.
  if (sameOrigin) {
    event.respondWith(
      caches.open(VERSION).then((activeCache) =>
        activeCache.match(req).then((cached) => {
          const network = fetch(req)
            .then((resp) => {
              if (resp && resp.ok) {
                const copy = resp.clone();
                activeCache.put(req, copy).catch(() => {});
              }
              return resp;
            })
            .catch(() => cached);
          return cached || network;
        })
      )
    );
    return;
  }

  // Remote images/audio: stale-while-revalidate for artwork, network for audio range requests.
  if (req.headers.has('range')) return;
  if (req.destination === 'image' || /mzstatic|itunes|apple/i.test(url.hostname)) {
    event.respondWith(
      caches.open(VERSION + '-media').then((mediaCache) =>
        mediaCache.match(req).then((cached) => {
          const network = fetch(req)
            .then((resp) => {
              if (resp && resp.ok && resp.type !== 'opaque') {
                const copy = resp.clone();
                mediaCache.put(req, copy).catch(() => {});
              }
              return resp;
            })
            .catch(() => cached);
          return cached || network;
        })
      )
    );
  }
});
