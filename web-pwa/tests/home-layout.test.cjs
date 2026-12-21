'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const HomeLayout = require('../js/home-layout.js');

const PRESET_NAMES = ['VIBEMUSIC', 'SPOTIFY', 'SOUNDCLOUD', 'YANDEX', 'APPLE', 'DEEZER'];
const SECTION_IDS = ['WAVE', 'SHORTCUTS', 'MIXES', 'RECENT', 'DOWNLOADED', 'ADDED', 'RECOMMENDATIONS', 'CHARTS'];

test('all six platform presets define eight unique sections and matching styles', () => {
  assert.deepEqual(Object.keys(HomeLayout.PRESETS).sort(), PRESET_NAMES.slice().sort());
  for (const preset of PRESET_NAMES) {
    const config = HomeLayout.defaultConfig(preset);
    assert.equal(config.sectionOrder.length, 8);
    assert.deepEqual(config.sectionOrder.slice().sort(), SECTION_IDS.slice().sort());
    assert.deepEqual(config.hiddenSections, []);
    for (const key of ['headerStyle', 'waveStyle', 'shortcutsStyle', 'cardsStyle']) {
      assert.ok(HomeLayout.VALID[key].includes(config[key]), preset + ' ' + key);
    }
  }
});

test('normalization removes duplicates and invalid IDs while restoring omitted sections', () => {
  const value = HomeLayout.normalizeConfig({
    headerStyle: 'INVALID',
    sectionOrder: ['CHARTS', 'WAVE', 'WAVE', 'UNKNOWN'],
    hiddenSections: ['CHARTS', 'INVALID', 'CHARTS']
  }, 'SPOTIFY');
  assert.equal(value.headerStyle, 'SPOTIFY_PILLS');
  assert.equal(value.sectionOrder.length, 8);
  assert.equal(value.sectionOrder[0], 'CHARTS');
  assert.equal(value.sectionOrder[1], 'WAVE');
  assert.equal(new Set(value.sectionOrder).size, 8);
  assert.deepEqual(value.hiddenSections, ['CHARTS']);
});

test('sections move up and down and respect list boundaries', () => {
  const initial = HomeLayout.defaultConfig('VIBEMUSIC');
  const movedUp = HomeLayout.moveSection(initial, 'CHARTS', -1, 'VIBEMUSIC');
  assert.equal(movedUp.sectionOrder[6], 'CHARTS');
  assert.equal(movedUp.sectionOrder[7], 'RECOMMENDATIONS');
  const movedDown = HomeLayout.moveSection(movedUp, 'CHARTS', 1, 'VIBEMUSIC');
  assert.deepEqual(movedDown.sectionOrder, initial.sectionOrder);
  assert.deepEqual(HomeLayout.moveSection(initial, 'WAVE', -1, 'VIBEMUSIC'), initial);
  assert.deepEqual(HomeLayout.moveSection(initial, 'CHARTS', 1, 'VIBEMUSIC'), initial);
});

test('visibility and visual variants are independently configurable', () => {
  const initial = HomeLayout.defaultConfig('VIBEMUSIC');
  const hidden = HomeLayout.setSectionVisible(initial, 'CHARTS', false, 'VIBEMUSIC');
  assert.deepEqual(hidden.hiddenSections, ['CHARTS']);
  assert.deepEqual(HomeLayout.setSectionVisible(hidden, 'CHARTS', true, 'VIBEMUSIC').hiddenSections, []);
  const custom = HomeLayout.setVariant(initial, 'cardsStyle', 'APPLE_SHOWCASE', 'VIBEMUSIC');
  assert.equal(custom.cardsStyle, 'APPLE_SHOWCASE');
  assert.equal(HomeLayout.setVariant(custom, 'unknown', 'x', 'VIBEMUSIC').cardsStyle, 'APPLE_SHOWCASE');
});

test('hl1 codec round-trips the Android-compatible layout fields', () => {
  const initial = HomeLayout.setSectionVisible(
    HomeLayout.moveSection(HomeLayout.defaultConfig('SOUNDCLOUD'), 'CHARTS', -1, 'SOUNDCLOUD'),
    'ADDED',
    false,
    'SOUNDCLOUD'
  );
  const decoded = HomeLayout.decodeConfig(HomeLayout.encodeConfig(initial, 'SOUNDCLOUD'), 'SOUNDCLOUD');
  assert.deepEqual(decoded, initial);
  assert.equal(HomeLayout.decodeConfig('broken', 'APPLE').headerStyle, 'APPLE_EDITORIAL');
});

test('changes persist per preset and survive creating another store instance', () => {
  const values = new Map();
  const storage = {
    getItem(key) { return values.has(key) ? values.get(key) : null; },
    setItem(key, value) { values.set(key, value); }
  };
  const first = HomeLayout.createStore(storage);
  first.move('SPOTIFY', 'CHARTS', -1);
  first.setVisible('SPOTIFY', 'ADDED', false);
  first.setStyle('SPOTIFY', 'cardsStyle', 'APPLE_SHOWCASE');
  const second = HomeLayout.createStore(storage);
  const saved = second.getConfig('SPOTIFY');
  assert.equal(saved.sectionOrder[6], 'CHARTS');
  assert.ok(saved.hiddenSections.includes('ADDED'));
  assert.equal(saved.cardsStyle, 'APPLE_SHOWCASE');
  assert.equal(second.getConfig('APPLE').headerStyle, 'APPLE_EDITORIAL');
  second.applyPreset('APPLE');
  assert.equal(second.getConfig('APPLE').headerStyle, 'APPLE_EDITORIAL');
  assert.deepEqual(second.getConfig('APPLE').hiddenSections, []);
});
