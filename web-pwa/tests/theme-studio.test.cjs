'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const studioSource = fs.readFileSync(path.resolve(__dirname, '../js/theme-studio.js'), 'utf8');
const utilSource = fs.readFileSync(path.resolve(__dirname, '../js/util.js'), 'utf8');
const stylesSource = fs.readFileSync(path.resolve(__dirname, '../styles.css'), 'utf8');

function createStudio(initial) {
  const store = new Map(initial ? [['vm.themePresets', JSON.stringify(initial)]] : []);
  let nextId = 0;
  const window = { VM: {
    lsGet(key, fallback) { const raw = store.get(key); if (raw == null) return fallback; try { return JSON.parse(raw); } catch (_) { return fallback; } },
    lsSet(key, value) { try { store.set(key, JSON.stringify(value)); return true; } catch (_) { return false; } },
    uuid() { nextId += 1; return 'preset-' + nextId; },
  } };
  vm.runInNewContext(studioSource, { window, Date, JSON, Object, Array, String, Number });
  return { studio: window.VM.themeStudio, store };
}
function createThemeVm() {
  const styleValues = {};
  const root = { style: { setProperty(key, value) { styleValues[key] = value; } }, dataset: {} };
  const meta = { setAttribute(key, value) { this[key] = value; } };
  const document = { documentElement: root, querySelector() { return meta; } };
  const window = { VM: {} };
  vm.runInNewContext(utilSource, { window, document, Date, JSON, Object, Array, String, Number, Math, isFinite, TextEncoder });
  return { VM: window.VM, root, styleValues };
}

test('all six built-in styles configure the entire appearance and SoundCloud uses its exact orange', () => {
  const { VM, root, styleValues } = createThemeVm();
  const names = ['VIBEMUSIC', 'SPOTIFY', 'APPLE', 'YANDEX', 'DEEZER', 'SOUNDCLOUD'];
  for (const name of names) {
    const theme = VM.themeFromPreset(name);
    assert.equal(theme.preset, name);
    assert.ok(theme.accent && theme.bg && theme.surface && theme.card);
    assert.ok(theme.fontFamily && theme.accentContrast);
    assert.ok(theme.radius > 0 && theme.cardRadius > 0);
    assert.ok(theme.playerLayout && theme.visualizer && theme.seekbar);
  }
  const soundcloud = VM.themeFromPreset('SOUNDCLOUD');
  assert.equal(soundcloud.accent, 0xFFFF5500);
  assert.equal(soundcloud.visualizer, 'WAVE');
  assert.equal(soundcloud.seekbar, 'WAVEFORM');
  VM.applyTheme(soundcloud);
  assert.equal(root.dataset.themePreset, 'SOUNDCLOUD');
  assert.equal(styleValues['--accent'], '#ff5500');
  assert.equal(styleValues['--font-family'], VM.THEME_FONTS.SOUNDCLOUD);
});

test('each preset has whole-shell CSS treatment for cards, navigation, mini-player and player', () => {
  const names = ['VIBEMUSIC', 'SPOTIFY', 'APPLE', 'YANDEX', 'DEEZER', 'SOUNDCLOUD'];
  for (const name of names) assert.ok(stylesSource.includes(':root[data-theme-preset="' + name + '"]'), name);
  assert.ok(stylesSource.includes('--mini-background'));
  assert.ok(stylesSource.includes('--nav-background'));
  assert.ok(stylesSource.includes('--player-background'));
  assert.ok(stylesSource.includes('--card-shadow'));
  assert.ok(stylesSource.includes(':root[data-theme-preset="SOUNDCLOUD"] .mini-progress'));
});

test('saved appearance keeps colors, geometry, typography and player style together', () => {
  const { studio } = createStudio();
  const theme = {
    preset: 'SOUNDCLOUD', accent: 0xFFFF5500, bg: 0xFF0B0B0D, surface: 0xFF151515,
    card: 0xFF222222, text: 0xFFFFFFFF, radius: 18, cardRadius: 24, fontScale: 1.05,
    buttonScale: 1.1, fontFamily: 'SOUNDCLOUD', accentContrast: '#FFFFFF',
    playerLayout: 'CLASSIC', visualizer: 'WAVE', seekbar: 'WAVEFORM',
    dockActions: ['LYRICS', 'EQUALIZER'], hudLayouts: { ARTWORK: { x: 0.5, y: 0.3 } },
  };
  const saved = studio.save('Оранжевая волна', theme);
  assert.equal(saved.ok, true);
  assert.equal(saved.preset.theme.accent, 0xFFFF5500);
  assert.equal(saved.preset.theme.visualizer, 'WAVE');
  assert.equal(saved.preset.theme.seekbar, 'WAVEFORM');
  assert.equal(saved.preset.theme.fontFamily, 'SOUNDCLOUD');
  assert.equal(saved.preset.theme.accentContrast, '#FFFFFF');
  assert.equal(saved.preset.theme.cardRadius, 24);
});

test('named presets save independent snapshots and survive a reload', () => {
  const { studio, store } = createStudio();
  const theme = { preset: 'SOUNDCLOUD', accent: 0xFFFF5500, fontFamily: 'SOUNDCLOUD', hudLayouts: { ARTWORK: { x: 0.5 } } };
  const saved = studio.save('  Ночной   микс  ', theme);
  assert.equal(saved.ok, true);
  assert.equal(saved.preset.name, 'Ночной микс');
  theme.accent = 0;
  assert.equal(studio.get(saved.preset.id).theme.accent, 0xFFFF5500);
  assert.equal(JSON.parse(store.get('vm.themePresets')).length, 1);
  const reloaded = createStudio(JSON.parse(store.get('vm.themePresets'))).studio;
  assert.equal(reloaded.get(saved.preset.id).theme.fontFamily, 'SOUNDCLOUD');
});

test('rename, duplicate and delete keep names unique and changes local', () => {
  const { studio } = createStudio();
  const first = studio.save('Мой звук', { preset: 'VIBEMUSIC', accent: 123 });
  assert.equal(first.ok, true);
  assert.equal(studio.rename(first.preset.id, 'Новый звук').ok, true);
  assert.equal(studio.rename(first.preset.id, '   ').reason, 'name');
  const copy = studio.duplicate(first.preset.id);
  assert.equal(copy.ok, true);
  assert.equal(copy.preset.name, 'Новый звук (копия)');
  assert.notEqual(copy.preset.id, first.preset.id);
  assert.deepEqual(copy.preset.theme, first.preset.theme);
  assert.equal(studio.save('новый звук', {}).reason, 'duplicate');
  assert.equal(studio.remove(first.preset.id), true);
  assert.equal(studio.get(first.preset.id), null);
  assert.equal(studio.remove('missing'), false);
  assert.equal(studio.list().length, 1);
});

test('invalid local data is ignored and preset count is bounded', () => {
  const { studio } = createStudio([{ id: 'bad', name: 'Broken', theme: null }]);
  assert.deepEqual(studio.list(), []);
  const { studio: bounded } = createStudio();
  for (let i = 0; i < bounded.maxPresets; i += 1) assert.equal(bounded.save('Preset ' + i, { preset: 'VIBEMUSIC' }).ok, true);
  assert.equal(bounded.save('Too many', { preset: 'VIBEMUSIC' }).reason, 'limit');
});

test('duplicating a 48-char preset preserves the (копия) marker within the 48-char limit', () => {
  const { studio } = createStudio();
  const longName = 'А'.repeat(48);
  const first = studio.save(longName, { preset: 'VIBEMUSIC' });
  assert.equal(first.ok, true);
  const dup1 = studio.duplicate(first.preset.id);
  assert.equal(dup1.ok, true);
  assert.ok(dup1.preset.name.length <= 48);
  assert.ok(dup1.preset.name.endsWith(' (копия)'), `got: ${dup1.preset.name}`);
  const dup2 = studio.duplicate(first.preset.id);
  assert.equal(dup2.ok, true);
  assert.ok(dup2.preset.name.length <= 48);
  assert.ok(dup2.preset.name.endsWith(' (копия 2)'), `got: ${dup2.preset.name}`);
});
