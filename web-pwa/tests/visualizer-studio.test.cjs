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
test('Canvas studio exposes the complete Android mode set', () => {
  assert.deepEqual(Array.from(load().modes), ['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS']);
});
test('visualizer color modes and custom palette are available', () => {
  const studio = load();
  assert.equal(studio.colorFor({ visualizerColorMode: 'WHITE' }, 0), '#ffffff');
  assert.equal(studio.colorFor({ visualizerColorMode: 'CUSTOM', visualizerCustomColor: '#ff5500' }, 0), '#ff5500');
  assert.equal(studio.colorFor({ visualizerColorMode: 'ACCENT', accent: 1 }, 0), '#1ed760');
  assert.equal(studio.palette.length, 12);
});
test('player and theme settings render Canvas mode and color controls', () => {
  assert.match(views, /vm-visualizer-canvas/);
  for (const mode of ['MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'GLOW_PULSE', 'DOTS']) assert.ok(views.includes(mode));
  assert.match(views, /visualizerColorMode/);
  assert.match(views, /data-viz-color/);
  assert.match(views, /data-viz-custom-color/);
  assert.match(app, /vizCustomColor/);
  assert.match(sw, /visualizer-studio\.js/);
});
test('saved theme snapshots preserve visualizer customization', () => {
  assert.match(themeStudio, /visualizerColorMode/);
  assert.match(themeStudio, /visualizerCustomColor/);
  assert.match(themeStudio, /visualizerPalette/);
});
