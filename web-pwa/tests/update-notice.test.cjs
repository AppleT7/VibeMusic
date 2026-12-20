'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const notice = read('js/update-notice.js');
const app = read('js/app.js');
const html = read('index.html');
const serviceWorker = read('sw.js');
const css = read('styles.css');
const pagesWorkflow = fs.readFileSync(path.resolve(root, '../.github/workflows/pages.yml'), 'utf8');

test('PWA checks the public release version even when the service worker script is unchanged', () => {
  assert.ok(notice.includes("fetch('./version.json'"));
  assert.ok(notice.includes("cache: 'no-store'"));
  assert.ok(notice.includes('isNewerVersion(latestVersion, installedVersion)'));
  assert.ok(notice.includes('window.addEventListener(\'focus\', checkForUpdate)'));
  assert.ok(notice.includes('document.addEventListener(\'visibilitychange\', checkForUpdate)'));
  assert.ok(pagesWorkflow.includes('version.json'));
  assert.ok(pagesWorkflow.includes('release-version.txt'));
  assert.ok(app.includes('VM.attachUpdateNotice(registration)'));
});

test('the update button stages a full app-shell download before replacing the offline cache', () => {
  assert.ok(notice.includes("controller.postMessage('REFRESH_APP_CACHE'"));
  assert.ok(notice.includes('channel.port1.onmessage'));
  assert.ok(serviceWorker.includes("event.data === 'REFRESH_APP_CACHE'"));
  assert.ok(serviceWorker.includes('refreshCache.addAll'));
  assert.ok(serviceWorker.includes("url.pathname.endsWith('/version.json')"));
  assert.ok(serviceWorker.includes("fetch(req, { cache: 'no-store' })"));
});

test('the update notice module is loaded and precached with the app shell', () => {
  assert.ok(html.includes('./js/update-notice.js'));
  assert.ok(serviceWorker.includes("'./js/update-notice.js'"));
  assert.ok(css.includes('.vm-update-notice'));
});
