'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const ROOT = path.resolve(__dirname, '..');
const musicSrc = fs.readFileSync(path.join(ROOT, 'js', 'music.js'), 'utf8');
const viewsSrc = fs.readFileSync(path.join(ROOT, 'js', 'views.js'), 'utf8');
const appSrc = fs.readFileSync(path.join(ROOT, 'js', 'app.js'), 'utf8');
const themeStudioSrc = fs.readFileSync(path.join(ROOT, 'js', 'theme-studio.js'), 'utf8');
const { readSwVersion } = require('./helpers/sw-version.cjs');

function loadMusicHarness() {
  const store = new Map();
  const fakeAudio = {
    volume: 0.95, muted: false, paused: true, currentTime: 0, duration: 180, playbackRate: 1,
    addEventListener() {}, removeAttribute() {}, load() {}, pause() { this.paused = true; },
    play() { this.paused = false; return Promise.resolve(); },
  };
  const context = {
    console, URL, URLSearchParams, Set, Map, Date, Math, JSON, Number, String, Boolean, Array, Object, RegExp, Error, Promise,
    setTimeout, clearTimeout, setInterval, clearInterval,
    Audio: function FakeAudio() { return { ...fakeAudio }; },
    localStorage: {
      getItem: (k) => (store.has(k) ? store.get(k) : null),
      setItem: (k, v) => store.set(k, String(v)),
      removeItem: (k) => store.delete(k),
    },
    document: { createElement: () => ({ ...fakeAudio }), getElementById: () => null },
    navigator: {},
    window: null,
  };
  context.window = context;
  context.VM = {
    clamp: (v, lo, hi) => Math.max(lo, Math.min(hi, v)),
    toast: () => {},
    state: { sleepMinutes: 0 },
    equalizer: null,
  };
  vm.createContext(context);
  vm.runInContext(musicSrc, context);
  return { VM: context.VM, store };
}

test('web-pwa queue snapshot excludes local/blob tracks and remaps current index accurately', () => {
  const { VM, store } = loadMusicHarness();
  VM.player.queue = [
    { id: 'local-file:abc', title: 'Offline Local', artist: 'Local', provider: '', localFileId: 'abc', streamUrl: 'blob:http://localhost/1' },
    { id: 'blob-only', title: 'Blob Only', artist: 'Local', provider: '', streamUrl: 'blob:http://localhost/2' },
    { id: 'yt:aaa', title: 'Cloud One', artist: 'Artist A', provider: 'youtube', providerTrackId: 'aaa', streamUrl: 'https://cdn.example/1.mp3' },
    { id: 'yt:bbb', title: 'Cloud Two', artist: 'Artist B', provider: 'youtube', providerTrackId: 'bbb', streamUrl: 'https://cdn.example/2.mp3' },
  ];
  VM.player.index = 3; // Cloud Two
  VM.player.shuffle = true;
  VM.player.repeat = 'one';

  assert.equal(VM.saveQueueSnapshot(), true);
  const raw = JSON.parse(store.get('vm_queue_snapshot_v1'));
  assert.equal(raw.queue.length, 2);
  assert.equal(raw.index, 1, 'Index must remap from 3 to 1 after removing 2 local tracks');
  assert.ok(raw.queue.every((t) => !String(t.streamUrl).startsWith('blob:') && !t.localFileId));

  // Clear state and restore
  VM.player.queue = [];
  VM.player.index = -1;
  VM.player.current = null;
  assert.equal(VM.restoreQueueSnapshot(), true);
  assert.equal(VM.player.queue.length, 2);
  assert.equal(VM.player.index, 1);
  assert.equal(VM.player.current.id, 'yt:bbb');
  assert.equal(VM.player.shuffle, true);
  assert.equal(VM.player.repeat, 'one');
});

test('web-pwa queue snapshot preserves active track when queue exceeds 80 items', () => {
  const { VM } = loadMusicHarness();
  const many = Array.from({ length: 100 }, (_, i) => ({
    id: 'sc:' + i, title: 'Track ' + i, artist: 'Art', provider: 'soundcloud', providerTrackId: String(i), streamUrl: 'https://cdn.example/' + i + '.mp3',
  }));
  VM.player.queue = many;
  VM.player.index = 92;
  assert.equal(VM.saveQueueSnapshot(), true);
  VM.player.queue = [];
  VM.player.index = -1;
  VM.player.current = null;
  assert.equal(VM.restoreQueueSnapshot(), true);
  assert.equal(VM.player.queue.length, 80);
  assert.equal(VM.player.current.id, 'sc:92');
});

test('web-pwa recent search chips container updates immediately from saveRecentSearch', () => {
  assert.match(viewsSrc, /views\.recentSearchChips\s*=/);
  assert.match(viewsSrc, /id="recent-search-chips"/);
  assert.match(appSrc, /function updateRecentSearchDom\(\)/);
  assert.match(appSrc, /saveRecentSearch[\s\S]*?updateRecentSearchDom\(\)/);
});

test('web-pwa queue panel actions and helpers are wired', () => {
  assert.match(musicSrc, /queueOpen:\s*false/);
  assert.match(musicSrc, /VM\.toggleQueue\s*=/);
  assert.match(musicSrc, /VM\.playQueueIndex\s*=/);
  assert.match(musicSrc, /VM\.removeQueueIndex\s*=/);
  assert.match(musicSrc, /VM\.moveQueueIndex\s*=/);
  assert.match(musicSrc, /VM\.clearQueue\s*=/);

  assert.match(viewsSrc, /data-action="player-queue"/);
  assert.match(viewsSrc, /data-action="player-queue-play"/);
  assert.match(viewsSrc, /data-action="player-queue-move"/);
  assert.match(viewsSrc, /data-action="player-queue-remove"/);
  assert.match(viewsSrc, /data-action="player-queue-clear"/);
  assert.match(viewsSrc, /data-action="player-queue-save"/);

  assert.match(appSrc, /case 'player-queue':/);
  assert.match(appSrc, /case 'player-queue-save':/);
  assert.match(appSrc, /case 'player-queue-clear':/);
});

test('web-pwa theme presets save and restore homeLayout', () => {
  assert.match(themeStudioSrc, /'homeLayout'/);
  assert.match(appSrc, /themeToSave\.homeLayout\s*=\s*VM\.homeLayout\.getConfig\(state\.theme\.preset\)/);
  assert.match(appSrc, /VM\.homeLayout\.update\(state\.theme\.preset,\s*saved\.theme\.homeLayout\)/);
});

test('service worker cache version matches v1.4.1 release', () => {
  assert.equal(readSwVersion(), 'vibemusic-pwa-v1.4.1');
});
