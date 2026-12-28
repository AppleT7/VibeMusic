'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const musicSrc = fs.readFileSync(path.join(ROOT, 'js', 'music.js'), 'utf8');
const viewsSrc = fs.readFileSync(path.join(ROOT, 'js', 'views.js'), 'utf8');
const appSrc = fs.readFileSync(path.join(ROOT, 'js', 'app.js'), 'utf8');
const themeStudioSrc = fs.readFileSync(path.join(ROOT, 'js', 'theme-studio.js'), 'utf8');
const { readSwVersion } = require('./helpers/sw-version.cjs');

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
