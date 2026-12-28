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
  assert.match(localMedia, /VM\.localMedia = \{ loadAll, importFiles, removeFile, saveBlobTrack, getBlobById/);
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

