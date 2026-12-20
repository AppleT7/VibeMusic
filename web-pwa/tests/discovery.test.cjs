'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..', '..');
const music = fs.readFileSync(path.join(root, 'web-pwa/js/music.js'), 'utf8');
const app = fs.readFileSync(path.join(root, 'web-pwa/js/app.js'), 'utf8');
const views = fs.readFileSync(path.join(root, 'web-pwa/js/views.js'), 'utf8');
const edge = fs.readFileSync(path.join(root, 'supabase/functions/music-discovery/index.ts'), 'utf8');
const serviceWorker = fs.readFileSync(path.join(root, 'web-pwa/sw.js'), 'utf8');

test('PWA search uses the shared multi-source discovery endpoint', () => {
  assert.match(music, /\/functions\/v1\/music-discovery/);
  assert.match(music, /action: 'search'/);
  for (const provider of ['youtube_music', 'youtube', 'soundcloud', 'itunes']) {
    assert.ok(edge.includes(provider), 'missing discovery provider: ' + provider);
  }
  assert.match(app, /VM\.searchOnline\(q, state\.search\.provider/);
  assert.match(views, /data-action="search-provider"/);
});

test('PWA charts expose source and region selection and use the shared endpoint', () => {
  assert.match(music, /action: 'charts'/);
  for (const provider of ['yandex', 'apple', 'spotify', 'deezer']) {
    assert.ok(edge.includes(provider), 'missing chart provider: ' + provider);
  }
  assert.match(app, /case 'chart-platform'/);
  assert.match(views, /data-action="chart-platform"/);
  assert.match(views, /data-action="chart-region"/);
});

test('PWA exposes external source links and only displays permitted download actions', () => {
  assert.match(views, /t\.canDownload === true && t\.downloadUrl/);
  assert.match(app, /item\.canDownload !== true/);
  assert.match(edge, /item\?\.downloadable === true/);
  assert.match(edge, /canDownload: downloadable/);
  assert.match(edge, /cf-connecting-ip/);
  assert.match(edge, /recent\.length >= 60/);
  assert.match(app, /open-search-source/);
});

test('PWA shell cache changes when discovery client code changes', () => {
  const match = serviceWorker.match(/const VERSION = '([^']+)'/);
  assert.ok(match);
  assert.equal(match[1], 'vibemusic-pwa-v1.3.16');
});

test('PWA resolves SoundCloud tracks on demand and never substitutes unrelated iTunes previews', () => {
  assert.match(music, /action: 'resolve', provider: 'soundcloud'/);
  assert.equal(music.includes('searchItunes(track.title'), false);
  assert.doesNotMatch(app, /Мульти-поиск временно недоступен; показан резервный каталог iTunes/);
  assert.match(edge, /resolveSoundCloudTrack/);
  assert.match(edge, /displayTitle/);
});

test('PWA bulk playback includes unresolved SoundCloud results for lazy resolution', () => {
  assert.match(app, /state\.search\.items\.filter\(\(item\) => item\.streamUrl \|\| item\.provider === 'soundcloud'\)/);
});

test('SoundCloud resolver exposes only progressive streams to the HTML audio player', () => {
  const resolver = edge.match(/async function resolveSoundCloudTrack[\\s\\S]*?\\n}\\n/);
  assert.ok(resolver, 'SoundCloud resolver function should exist');
  assert.match(resolver[0], /t\\?\\.format\\?\\.protocol === "progressive"/);
  assert.doesNotMatch(resolver[0], /candidates = transcodings\\.filter\\([\\s\\S]{0,180}\\.sort\\(/);
});
