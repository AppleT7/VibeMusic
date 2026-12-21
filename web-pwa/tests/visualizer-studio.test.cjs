'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '..');
const source = fs.readFileSync(path.join(root, 'js/visualizer-studio.js'), 'utf8');
const themeStudio = fs.readFileSync(path.join(root, 'js/theme-studio.js'), 'utf8');
const views = fs.readFileSync(path.join(root, 'js/views.js'), 'utf8');
const app = fs.readFileSync(path.join(root, 'js/app.js'), 'utf8');
const sw = fs.readFileSync(path.join(root, 'sw.js'), 'utf8');

function load() {
  const window = { VM: { state: { theme: { visualizer: 'BARS', visualizerColorMode: 'CUSTOM', visualizerCustomColor: '#ff5500', accent: 0xff1ed760 } }, argbToCss: () => '#1ed760' } };
  const document = { readyState: 'loading', addEventListener() {} };
  vm.runInNewContext(source, { window, document, Object, Array, Math, String, Number, requestAnimationFrame() { return 1; } });
  return window.VM.visualizerStudio;
}
test('Canvas studio exposes Android visualizer modes, color modes and placements', () => {
  const studio = load();
  assert.deepEqual(Array.from(studio.modes), ['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS']);
  assert.deepEqual(Array.from(studio.colorModes), ['ACCENT', 'COVER', 'GRADIENT', 'WHITE', 'CUSTOM', 'RAINBOW']);
  assert.deepEqual(Array.from(studio.placements), ['BELOW_COVER', 'BEHIND_COVER', 'FULL_BACKGROUND', 'AROUND_COVER']);
});
test('visualizer config clamps new Studio 2.0 fields and keeps legacy defaults', () => {
  const studio = load();
  const oldConfig = studio.normalizeConfig({ mode: 'BARS', visualizerColorMode: 'CUSTOM' });
  assert.equal(oldConfig.mode, 'BARS');
  assert.equal(oldConfig.placement, 'BELOW_COVER');
  assert.equal(oldConfig.heightDp, 84);
  assert.equal(oldConfig.glowIntensity, 0.65);
  assert.equal(oldConfig.barGapDp, 2.4);
  assert.equal(oldConfig.mirrorReflection, true);
  assert.equal(oldConfig.peakCaps, true);
  assert.equal(oldConfig.autoGain, true);
  const configured = studio.normalizeConfig({ placement: 'AROUND_COVER', heightDp: 999, glowIntensity: 1.6, barGapDp: -2, symmetric: true, mirrorReflection: false, peakCaps: false, autoGain: false });
  assert.equal(configured.placement, 'AROUND_COVER');
  assert.equal(configured.heightDp, 220);
  assert.equal(configured.glowIntensity, 1);
  assert.equal(configured.barGapDp, 0);
  assert.equal(configured.symmetric, true);
  assert.equal(configured.mirrorReflection, false);
  assert.equal(configured.peakCaps, false);
  assert.equal(configured.autoGain, false);
  assert.equal(studio.normalizeConfig({ placement: 'UNKNOWN' }).placement, 'BELOW_COVER');
});
test('visualizer color modes and custom palette are available', () => {
  const studio = load();
  assert.equal(studio.colorFor({ visualizerColorMode: 'WHITE' }, 0), '#ffffff');
  assert.equal(studio.colorFor({ visualizerColorMode: 'CUSTOM', visualizerCustomColor: '#ff5500' }, 0), '#ff5500');
  assert.equal(studio.colorFor({ visualizerColorMode: 'ACCENT', accent: 1 }, 0), '#1ed760');
  assert.match(studio.colorFor({ visualizerColorMode: 'RAINBOW' }, 3, null, 1), /^hsl\(/);
  assert.equal(studio.palette.length, 12);
});
test('platform presets include the Club / Background preset', () => {
  const studio = load();
  assert.deepEqual(Array.from(studio.presets, (preset) => preset.name), ['VibeMusic', 'SoundCloud', 'Spotify', 'Яндекс Музыка', 'Apple Music', 'Deezer', 'Клуб / Фон']);
  const club = studio.presets.find((preset) => preset.id === 'club-background');
  assert.equal(club.config.placement, 'FULL_BACKGROUND');
  assert.equal(club.config.colorMode, 'RAINBOW');
});
test('player and theme settings render Canvas mode and color controls', () => {
  assert.match(views, /vm-visualizer-canvas/);
  for (const mode of ['MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'GLOW_PULSE', 'DOTS']) assert.ok(views.includes(mode));
  assert.match(views, /visualizerColorMode/);
  assert.match(views, /RAINBOW/);
  assert.match(views, /data-viz-color/);
  assert.match(views, /data-viz-custom-color/);
  assert.match(app, /vizCustomColor/);
  assert.match(app, /'RAINBOW'/);
  assert.match(source, /VM\.getVisualizerSpectrum/);
  assert.match(source, /rawHasSignal/);
  assert.match(views, /data-theme-toggle/);
  assert.match(views, /data-visualizer-preset/);
  assert.match(app, /visualizerPreset/);
  for (const control of ['visualizerPlacement', 'visualizerHeightDp', 'visualizerGlowIntensity', 'visualizerBarGapDp', 'visualizerMirrorReflection', 'visualizerSymmetric', 'visualizerPeakCaps', 'visualizerAutoGain']) {
    assert.ok(views.includes(control), control + ' should have an editor control');
  }
  assert.match(sw, /visualizer-studio\.js/);
});
test('saved theme snapshots preserve Studio 2.0 customization', () => {
  for (const field of ['visualizerColorMode', 'visualizerCustomColor', 'visualizerPlacement', 'visualizerHeightDp', 'visualizerGlowIntensity', 'visualizerBarGapDp', 'visualizerMirrorReflection', 'visualizerSymmetric', 'visualizerPeakCaps', 'visualizerAutoGain']) {
    assert.ok(themeStudio.includes(field), field + ' should be persisted in saved themes');
  }
});
