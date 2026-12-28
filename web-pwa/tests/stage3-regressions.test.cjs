'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const jsRoot = path.resolve(__dirname, '../js');
const load = (file) => fs.readFileSync(path.join(jsRoot, file), 'utf8');

function makeBrowserContext(extra = {}) {
  const ctx = {
    console,
    Date,
    Math,
    JSON,
    Number,
    String,
    Array,
    Object,
    Set,
    Map,
    RegExp,
    Error,
    Promise,
    Uint8Array,
    TextEncoder,
    TextDecoder,
    btoa: (s) => Buffer.from(s, 'binary').toString('base64'),
    atob: (s) => Buffer.from(s, 'base64').toString('binary'),
    setTimeout,
    clearTimeout,
    document: {
      body: { appendChild() {} },
      getElementById: () => null,
      createElement: () => ({
        className: '',
        textContent: '',
        dataset: {},
        style: {},
        setAttribute() {},
        append() {},
        addEventListener() {},
        remove() {},
      }),
      addEventListener() {},
    },
    navigator: { onLine: true },
    location: { reload() {} },
    addEventListener() {},
    localStorage: {
      getItem: () => null,
      setItem() {},
      removeItem() {},
    },
    ...extra,
  };
  ctx.window = ctx;
  ctx.globalThis = ctx;
  ctx.VM = {};
  return vm.createContext(ctx);
}

test('VM.exportVm2 / importVm2 round-trips all 8 visualizer modes and maps legacy WAVE', () => {
  const ctx = makeBrowserContext();
  vm.runInContext(load('util.js'), ctx);
  const modes = ['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS'];
  for (const mode of modes) {
    const base = ctx.VM.themeFromPreset('VIBEMUSIC');
    base.visualizer = mode;
    base.visualizerPlacement = 'AROUND_COVER';
    base.visualizerHeightDp = 150;
    base.visualizerGlowIntensity = 0.88;
    base.visualizerSymmetric = true;
    const code = ctx.VM.exportVm2(base);
    const parsed = ctx.VM.importVm2(code);
    assert.equal(parsed.visualizer, mode, `Mode ${mode} must survive VM2 round-trip`);
    assert.equal(parsed.visualizerPlacement, 'AROUND_COVER');
    assert.equal(parsed.visualizerHeightDp, 150);
    assert.equal(parsed.visualizerSymmetric, true);
  }
  const legacy = 'VM2:' + Buffer.from(JSON.stringify({ stylePreset: 'VIBEMUSIC', vis: 'WAVE' }), 'utf8').toString('base64');
  assert.equal(ctx.VM.importVm2(legacy).visualizer, 'SOUNDCLOUD_WAVE');
});

test('update-notice exposes isNewerVersion and keeps same-version dismissal', async () => {
  let latest = '1.3.10';
  const appended = [];
  const listeners = new Map();
  const ctx = makeBrowserContext({
    fetch: async () => ({ ok: true, json: async () => ({ version: latest }) }),
    document: {
      body: { appendChild: (el) => appended.push(el) },
      getElementById: () => null,
      createElement: (tag) => {
        const el = {
          tag,
          className: '',
          textContent: '',
          dataset: {},
          style: {},
          setAttribute() {},
          append() {},
          addEventListener: (ev, fn) => { listeners.set(`${tag}:${el.className}:${ev}`, fn); },
          remove() {},
        };
        return el;
      },
      addEventListener() {},
    },
  });
  ctx.VM.APP_VERSION = '1.3.9';
  vm.runInContext(load('update-notice.js'), ctx);

  assert.equal(ctx.VM.isNewerVersion('1.3.10', '1.3.9'), true);
  assert.equal(ctx.VM.isNewerVersion('1.3.9', '1.3.9'), false);
  assert.equal(ctx.VM.isNewerVersion('bad', '1.3.9'), false);

  await ctx.VM.checkForAppUpdate();
  assert.equal(appended.length, 1);
  // Click "Позже"
  listeners.get('button:vm-update-notice__later:click')();
  // Same version re-check must stay dismissed
  await ctx.VM.checkForAppUpdate();
  assert.equal(appended.length, 1);
  // Newer version must reappear
  latest = '1.3.11';
  await ctx.VM.checkForAppUpdate();
  assert.equal(appended.length, 2);
});

test('local-media safeBlobFilename guards whitespace-only metadata and leading dots', () => {
  const ctx = makeBrowserContext();
  vm.runInContext(load('local-media.js'), ctx);
  assert.equal(ctx.VM.localMedia.safeBlobFilename('', '   ', 'm4a'), 'track.m4a');
  assert.equal(ctx.VM.localMedia.safeBlobFilename('...', '', 'mp3'), 'track.mp3');
  assert.equal(ctx.VM.localMedia.safeBlobFilename('5opka', 'Алмазы', 'flac'), '5opka - Алмазы.flac');
});

test('collection recordPlay does not evict newer history when given older playedAt', () => {
  const ctx = makeBrowserContext();
  vm.runInContext(load('collection.js'), ctx);
  const store = ctx.VM.createCollectionStore({ storage: ctx.localStorage });
  const track = { id: 'yt:AAAAAAAAAAA', title: 'Song', artist: 'Artist', provider: 'youtube', providerTrackId: 'AAAAAAAAAAA' };
  assert.equal(store.recordPlay(track, 120000), true);
  assert.equal(store.recordPlay(track, 100000), true);
  const history = store.getHistory();
  assert.equal(history.length, 2);
  assert.ok(history.some((e) => e.playedAt === 120000), 'Newer history entry must be preserved');
  assert.ok(history.some((e) => e.playedAt === 100000));
});

test('listening-tools normalizes artist aliases and Topic/VEVO suffixes in Wrapped', () => {
  const tools = require('../js/listening-tools.js');
  const now = Date.now();
  const history = [
    { id: '1', title: 'T1', artist: '5opka - Topic', playedAt: now - 1000, durationMs: 60000 },
    { id: '2', title: 'T2', artist: 'Пятёрка', playedAt: now - 2000, durationMs: 60000 },
    { id: '3', title: 'T3', artist: '5orka', playedAt: now - 3000, durationMs: 60000 },
  ];
  const wrapped = tools.buildVibeWrapped(history, { version: 1, events: [] }, 30, now);
  assert.equal(wrapped.topArtists.length, 1);
  assert.equal(wrapped.topArtists[0].plays, 3);
});

test('wave-engine renders more than 12 seeds and keeps checkboxes enabled past 5 selections', () => {
  const wave = require('../js/wave-engine.js');
  const tracks = Array.from({ length: 16 }, (_, i) => ({
    id: `t${i + 1}`,
    title: `Track ${i + 1}`,
    artist: `Artist ${i + 1}`,
  }));
  const engine = wave.createWaveEngine({
    getLibrary: () => tracks,
    getHistory: () => [],
    getFavorites: () => [],
    getLocalTracks: () => [],
  });
  engine.setSeedTracks(tracks.slice(0, 7).map((t) => t.id));
  const html = engine.homeHtml((s) => String(s));
  assert.ok(html.includes('data-wave-seed="t16"'), 'Seed picker must render beyond first 12 tracks');
  assert.ok(!html.includes(' disabled'), 'Seed checkboxes must remain enabled after >5 selections');
});
