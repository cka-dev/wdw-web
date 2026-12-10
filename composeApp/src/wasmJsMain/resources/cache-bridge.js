/**
 * Offline-First Persistent Cache Bridge (IndexedDB with localStorage fallback)
 * for Kotlin/Wasm (`LocalCacheStore.kt`).
 *
 * Stores serialized JSON payloads alongside optional HTTP ETag and timestamp
 * metadata so returning visitors hydrate content in ~0ms on boot and remain
 * functional offline.
 *
 * Hardened for iOS Safari WebKit IDB eviction/background connection close:
 *  - Clears `dbPromise` on `db.onclose`, `db.onversionchange`, and `req.onblocked`
 *  - Handles `tx.onabort` alongside `tx.onerror`
 *  - Retries once after reopening DB on `InvalidStateError`
 *  - Falls back to `localStorage` on IDB miss/failure and clears stale LS copy on IDB success
 *  - Mirrors `wdw_initial_data_etag` ONLY AFTER payload persistence succeeds (deletes on failure)
 */
(function () {
  const DB_NAME = 'wdw_offline_cache_v1';
  const STORE_NAME = 'kv';
  const LS_PREFIX = 'wdw_kv_';
  const ETAG_MIRROR_KEY = 'wdw_initial_data_etag';
  const INITIAL_DATA_KEY = 'initial_data_v1';
  const HAS_IDB_SEEDED_KEY = 'wdw_idb_seeded_v1';

  let dbPromise = null;

  /**
   * Fast synchronous check for whether this browser may already hold persisted
   * cache data (either from a prior visit or an earlier write in this session).
   * Allows brand-new cold visits to skip opening/creating IndexedDB on Frame 1,
   * while returning visitors, signed-in users, and restricted-storage browsers
   * always check IndexedDB normally.
   */
  function mayHavePersistedCache() {
    if (dbPromise) return true;
    try {
      if (
        localStorage.getItem(HAS_IDB_SEEDED_KEY) === '1' ||
        localStorage.getItem(ETAG_MIRROR_KEY) !== null ||
        localStorage.getItem('wdw_has_session') === '1'
      ) {
        return true;
      }
      for (let i = 0; i < localStorage.length; i++) {
        const k = localStorage.key(i);
        if (k && (k.startsWith(LS_PREFIX) || k.startsWith('firebase:authUser:'))) {
          return true;
        }
      }
      return false;
    } catch (_) {
      return true;
    }
  }

  function markCacheSeeded() {
    try {
      localStorage.setItem(HAS_IDB_SEEDED_KEY, '1');
    } catch (_) {}
  }

  function isInvalidStateError(err) {
    if (!err) return false;
    if (err.name === 'InvalidStateError') return true;
    try {
      return String(err).indexOf('InvalidStateError') !== -1;
    } catch (_) {
      return false;
    }
  }

  function resetDb(db, expectedPromise) {
    if (!expectedPromise || dbPromise === expectedPromise) {
      dbPromise = null;
    }
    if (db) {
      try { db.close(); } catch (_) {}
    }
  }

  function openDb() {
    if (dbPromise) return dbPromise;
    if (typeof indexedDB === 'undefined') {
      return Promise.resolve(null);
    }
    let p;
    p = new Promise((resolve) => {
      try {
        const req = indexedDB.open(DB_NAME, 1);
        req.onupgradeneeded = () => {
          const db = req.result;
          if (!db.objectStoreNames.contains(STORE_NAME)) {
            db.createObjectStore(STORE_NAME, { keyPath: 'key' });
          }
        };
        req.onblocked = () => {
          if (dbPromise === p) dbPromise = null;
          resolve(null);
        };
        req.onsuccess = () => {
          const db = req.result;
          db.onclose = () => {
            if (dbPromise === p) dbPromise = null;
          };
          db.onversionchange = () => {
            resetDb(db, p);
          };
          resolve(db);
        };
        req.onerror = () => {
          if (dbPromise === p) dbPromise = null;
          resolve(null);
        };
      } catch (_) {
        if (dbPromise === p) dbPromise = null;
        resolve(null);
      }
    });
    dbPromise = p;
    return p;
  }

  async function runDbWithRetry(fn) {
    const currentPromise = openDb();
    let db = await currentPromise;
    if (!db) return { ok: false, noDb: true, value: undefined };
    try {
      return await fn(db);
    } catch (err) {
      if (isInvalidStateError(err)) {
        resetDb(db, currentPromise);
        db = await openDb();
        if (!db) return { ok: false, noDb: true, value: undefined };
        try {
          return await fn(db);
        } catch (_) {
          return { ok: false, noDb: false, value: undefined };
        }
      }
      return { ok: false, noDb: false, value: undefined };
    }
  }

  function lsGet(key) {
    try {
      const raw = localStorage.getItem(LS_PREFIX + key);
      return raw ? JSON.parse(raw) : null;
    } catch (_) {
      return null;
    }
  }

  function lsSet(key, record) {
    try {
      localStorage.setItem(LS_PREFIX + key, JSON.stringify(record));
      return true;
    } catch (_) {
      // Storage quota full or private browsing
      return false;
    }
  }

  function lsRemove(key) {
    try {
      localStorage.removeItem(LS_PREFIX + key);
    } catch (_) {}
  }

  function setEtagMirror(etag) {
    try {
      if (etag) {
        localStorage.setItem(ETAG_MIRROR_KEY, etag);
      } else {
        localStorage.removeItem(ETAG_MIRROR_KEY);
      }
    } catch (_) {}
  }

  function clearEtagMirror() {
    try {
      localStorage.removeItem(ETAG_MIRROR_KEY);
    } catch (_) {}
  }

  window.wdwCacheBridge = {
    get: async function (key) {
      if (!mayHavePersistedCache()) {
        return '';
      }
      const res = await runDbWithRetry((db) => new Promise((resolve, reject) => {
        let settled = false;
        const done = (outcome) => {
          if (settled) return;
          settled = true;
          resolve(outcome);
        };
        const fail = (err) => {
          if (settled) return;
          settled = true;
          if (isInvalidStateError(err)) {
            reject(err);
          } else {
            resolve({ ok: false, value: undefined });
          }
        };
        try {
          const tx = db.transaction(STORE_NAME, 'readonly');
          const store = tx.objectStore(STORE_NAME);
          const req = store.get(key);
          req.onsuccess = () => done({ ok: true, value: req.result });
          req.onerror = () => fail(req.error);
          tx.onerror = () => fail(tx.error);
          tx.onabort = () => fail(tx.error);
        } catch (err) {
          fail(err);
        }
      }));

      const idbRec = (res.ok && res.value !== undefined && res.value !== null)
        ? res.value
        : null;
      const lsRec = lsGet(key);
      let chosen = null;
      if (idbRec && lsRec) {
        const idbAt = typeof idbRec.savedAt === 'number' ? idbRec.savedAt : 0;
        const lsAt = typeof lsRec.savedAt === 'number' ? lsRec.savedAt : 0;
        chosen = lsAt > idbAt ? lsRec : idbRec;
      } else {
        chosen = idbRec || lsRec;
      }
      if (chosen) {
        try {
          return JSON.stringify(chosen);
        } catch (_) {
          if (chosen === idbRec && lsRec) {
            try { return JSON.stringify(lsRec); } catch (_) {}
          }
        }
      }
      return '';
    },

    set: async function (key, value, etag, savedAt) {
      const record = {
        key: key,
        value: value,
        etag: etag || '',
        savedAt: typeof savedAt === 'number' ? savedAt : Date.now(),
      };

      const res = await runDbWithRetry((db) => new Promise((resolve, reject) => {
        let settled = false;
        const done = (outcome) => {
          if (settled) return;
          settled = true;
          resolve(outcome);
        };
        const fail = (err) => {
          if (settled) return;
          settled = true;
          if (isInvalidStateError(err)) {
            reject(err);
          } else {
            resolve({ ok: false });
          }
        };
        try {
          const tx = db.transaction(STORE_NAME, 'readwrite');
          tx.objectStore(STORE_NAME).put(record);
          tx.oncomplete = () => done({ ok: true });
          tx.onerror = () => fail(tx.error);
          tx.onabort = () => fail(tx.error);
        } catch (err) {
          fail(err);
        }
      }));

      let persisted = false;
      if (res.ok) {
        persisted = true;
        markCacheSeeded();
        // Clear any stale localStorage fallback copy so IDB & LS never split-brain
        lsRemove(key);
      } else {
        persisted = lsSet(key, record);
        if (persisted) markCacheSeeded();
        if (persisted && !res.noDb) {
          // Best-effort delete any older IDB record so future reads never see stale IDB data
          await runDbWithRetry((db) => new Promise((resolve, reject) => {
            let settled = false;
            const done = (outcome) => {
              if (settled) return;
              settled = true;
              resolve(outcome);
            };
            const fail = (err) => {
              if (settled) return;
              settled = true;
              if (isInvalidStateError(err)) {
                reject(err);
              } else {
                resolve({ ok: false });
              }
            };
            try {
              const tx = db.transaction(STORE_NAME, 'readwrite');
              tx.objectStore(STORE_NAME).delete(key);
              tx.oncomplete = () => done({ ok: true });
              tx.onerror = () => fail(tx.error);
              tx.onabort = () => fail(tx.error);
            } catch (err) {
              fail(err);
            }
          })).catch(() => {});
        }
      }

      // Mirror initial_data etag ONLY AFTER payload persistence succeeds;
      // delete it on failure so index.html can never send an orphaned If-None-Match.
      if (key === INITIAL_DATA_KEY) {
        if (persisted && etag) {
          setEtagMirror(etag);
        } else {
          clearEtagMirror();
        }
      }

      return persisted;
    },

    remove: async function (key) {
      if (key === INITIAL_DATA_KEY) {
        clearEtagMirror();
      }
      lsRemove(key);
      if (!mayHavePersistedCache()) {
        return true;
      }
      const res = await runDbWithRetry((db) => new Promise((resolve, reject) => {
        let settled = false;
        const done = (outcome) => {
          if (settled) return;
          settled = true;
          resolve(outcome);
        };
        const fail = (err) => {
          if (settled) return;
          settled = true;
          if (isInvalidStateError(err)) {
            reject(err);
          } else {
            resolve({ ok: false });
          }
        };
        try {
          const tx = db.transaction(STORE_NAME, 'readwrite');
          tx.objectStore(STORE_NAME).delete(key);
          tx.oncomplete = () => done({ ok: true });
          tx.onerror = () => fail(tx.error);
          tx.onabort = () => fail(tx.error);
        } catch (err) {
          fail(err);
        }
      }));
      return res.noDb ? true : !!res.ok;
    },

    removeByPrefix: async function (prefix) {
      if (typeof prefix === 'string' && INITIAL_DATA_KEY.startsWith(prefix)) {
        clearEtagMirror();
      }
      try {
        for (let i = localStorage.length - 1; i >= 0; i--) {
          const k = localStorage.key(i);
          if (k && k.startsWith(LS_PREFIX + prefix)) {
            localStorage.removeItem(k);
          }
        }
      } catch (_) {}

      if (!mayHavePersistedCache()) {
        return true;
      }

      const res = await runDbWithRetry((db) => new Promise((resolve, reject) => {
        let settled = false;
        const done = (outcome) => {
          if (settled) return;
          settled = true;
          resolve(outcome);
        };
        const fail = (err) => {
          if (settled) return;
          settled = true;
          if (isInvalidStateError(err)) {
            reject(err);
          } else {
            resolve({ ok: false });
          }
        };
        try {
          const tx = db.transaction(STORE_NAME, 'readwrite');
          const store = tx.objectStore(STORE_NAME);
          const req = store.openCursor();
          req.onsuccess = (event) => {
            const cursor = event.target.result;
            if (cursor) {
              if (typeof cursor.key === 'string' && cursor.key.startsWith(prefix)) {
                cursor.delete();
              }
              cursor.continue();
            }
          };
          req.onerror = () => fail(req.error);
          tx.oncomplete = () => done({ ok: true });
          tx.onerror = () => fail(tx.error);
          tx.onabort = () => fail(tx.error);
        } catch (err) {
          fail(err);
        }
      }));
      return res.noDb ? true : !!res.ok;
    },
  };
})();
