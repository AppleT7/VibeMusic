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

test('PWA checks for a newer service worker and announces an activated update', () => {
  assert.match(notice, /registration\.update\(\)/);
  assert.match(notice, /controllerchange/);
  assert.match(notice, /Вышло обновление VibeMusic/);
  assert.match(notice, /window\.location\.reload\(\)/);
  assert.match(app, /VM\.attachUpdateNotice\(registration\)/);
});

test('the update notice module is loaded and precached with the app shell', () => {
  assert.match(html, /\.\/js\/update-notice\.js/);
  assert.match(serviceWorker, /'\.\/js\/update-notice\.js'/);
  assert.match(css, /\.vm-update-notice/);
});
