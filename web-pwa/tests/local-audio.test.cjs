const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '..', '..');
const read = (file) => fs.readFileSync(path.join(repoRoot, file), 'utf8');

const localMedia = read('web-pwa/js/local-media.js');
const app = read('web-pwa/js/app.js');
const collectionView = read('web-pwa/js/collection-view.js');
const music = read('web-pwa/js/music.js');
const html = read('web-pwa/index.html');
const serviceWorker = read('web-pwa/sw.js');

test('PWA local audio is stored as blobs in IndexedDB and restored as object URLs', () => {
  assert.match(localMedia, /indexedDB\.open\(DB_NAME, DB_VERSION\)/);
  assert.match(localMedia, /blob: file/);
  assert.match(localMedia, /URL\.createObjectURL\(record\.blob\)/);
  assert.match(localMedia, /async function loadAll\(\)/);
  assert.match(localMedia, /VM\.localMedia = \{[\s\S]*loadAll, importFiles, removeFile, removeAll, saveBlobTrack, getBlobById/);
});

test('local audio storage does not call cloud APIs or upload audio bytes', () => {
  assert.doesNotMatch(localMedia, /supabase|VM\.api|uploadObject|fetch\(/i);
  assert.match(collectionView, /localFilesContent/);
  assert.match(app, /VM\.localMedia\.loadAll\(\)/);
  assert.match(app, /VM\.localMedia\.importFiles\(files\)/);
  assert.match(app, /VM\.localMedia\.removeFile\(id\)/);
});

test('PWA local files can be played and deleted without leaving a stale audio source', () => {
  assert.match(collectionView, /data-action="local-audio-play"/);
  assert.match(collectionView, /data-action="local-audio-remove"/);
  assert.match(music, /VM\.removeLocalTrackFromPlayer =/);
  assert.match(music, /audio\.removeAttribute\('src'\)/);
});

test('local audio identity survives collection snapshots without persisting blob URLs', () => {
  const collectionSource = read('web-pwa/js/collection.js');
  assert.match(collectionSource, /localFileId:/);
  assert.match(collectionSource, /removeLocalTrackReferences/);
  assert.match(localMedia, /id: 'local-file:' \+ record\.id/);
  assert.match(localMedia, /localFileId: record\.id/);
  assert.match(collectionSource, /streamUrl: safeUrl\(track\.streamUrl, 4096\)/);
});

test('local audio collection references are restored from IndexedDB and never queued for cloud sync', () => {
  assert.match(app, /local\.localFileId === item\.localFileId/);
  assert.match(app, /VM\.collection\.removeLocalTrackReferences\(track\.id, id\)/);
  const sync = read('web-pwa/js/collection-sync.js');
  assert.match(sync, /mutation\.track\.localFileId/);
  assert.match(sync, /mutation\.item\.localFileId/);
  assert.match(sync, /mutation\.event\.localFileId/);
});

test('PWA loads local media module before the player and caches it offline', () => {
  const localScript = html.indexOf('./js/local-media.js');
  const playerScript = html.indexOf('./js/music.js');
  assert.ok(localScript > 0 && playerScript > localScript);
  const { readSwVersion } = require('./helpers/sw-version.cjs');
  assert.ok(serviceWorker.includes(readSwVersion()));
  assert.match(serviceWorker, /'\.\/js\/local-media\.js'/);
});
test('local audio IDs survive favorites and playlist snapshots without blob URLs', () => {
  const collectionSource = read('web-pwa/js/collection.js');
  const appSource = read('web-pwa/js/app.js');
  const syncSource = read('web-pwa/js/collection-sync.js');
  assert.match(collectionSource, /localFileId:/);
  assert.match(collectionSource, /removeLocalTrackReferences/);
  assert.match(collectionSource, /return changed \? persist\(\) : false/);
  assert.match(appSource, /local\.localFileId === item\.localFileId/);
  assert.match(appSource, /VM\.collection\.removeLocalTrackReferences\(track\.id, id\)/);
  assert.match(syncSource, /mutation\.track\.localFileId/);
  assert.match(syncSource, /mutation\.item\.localFileId/);
  assert.match(syncSource, /mutation\.event\.localFileId/);
});

test('localMedia formats storage summary, revokes URLs on removeAll, and validates blobs', async () => {
  const vm = require('node:vm');
  const records = new Map();
  const revoked = [];
  let urlSeq = 0;
  const fakeDb = {
    objectStoreNames: { contains: () => true },
    transaction(_name, _mode) {
      const tx = {
        oncomplete: null, onerror: null, onabort: null,
        objectStore() {
          return {
            getAll() {
              const req = { result: Array.from(records.values()) };
              queueMicrotask(() => tx.oncomplete && tx.oncomplete());
              return req;
            },
            get(key) {
              const req = { result: records.get(key) };
              queueMicrotask(() => tx.oncomplete && tx.oncomplete());
              return req;
            },
            put(rec) {
              records.set(rec.id, rec);
              queueMicrotask(() => tx.oncomplete && tx.oncomplete());
              return {};
            },
            delete(key) {
              records.delete(key);
              queueMicrotask(() => tx.oncomplete && tx.oncomplete());
              return {};
            },
            clear() {
              records.clear();
              queueMicrotask(() => tx.oncomplete && tx.oncomplete());
              return {};
            },
          };
        },
      };
      return tx;
    },
  };
  const context = {
    Blob, URL: {
      createObjectURL: () => 'blob:vm-' + (++urlSeq),
      revokeObjectURL: (u) => revoked.push(u),
    },
    indexedDB: {
      open() {
        const req = { result: fakeDb, onupgradeneeded: null, onsuccess: null, onerror: null, onblocked: null };
        queueMicrotask(() => req.onsuccess && req.onsuccess());
        return req;
      },
    },
    window: null,
    VM: {},
    Date, Math, Number, String, Boolean, Array, Object, Set, Map, Promise, Error, Uint8Array,
  };
  context.window = context;
  vm.createContext(context);
  vm.runInContext(localMedia, context, { filename: 'local-media.js' });

  const lm = context.VM.localMedia;
  assert.equal(lm.formatBytes(512), '512 Б');
  assert.equal(lm.formatBytes(2 * 1024 * 1024), '2.0 МБ');
  await assert.rejects(() => lm.saveBlobTrack({ id: 't1', title: 'Empty' }, new Blob([])), /Пустой аудиофайл/);

  const t1 = await lm.saveBlobTrack({ id: 'src:1', title: 'One', artist: 'A' }, new Blob(['aaaa']), 'mp3');
  const t2 = await lm.saveBlobTrack({ id: 'src:2', title: 'Two', artist: 'B' }, new Blob(['bbbbbbbb']), 'm4a');
  const summary = lm.getStorageSummary([t1, t2]);
  assert.equal(summary.count, 2);
  assert.equal(summary.totalBytes, 12);

  await lm.removeAll();
  assert.equal(records.size, 0);
  assert.equal(revoked.length, 2);
});

