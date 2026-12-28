'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '..');
const musicSrc = fs.readFileSync(path.join(ROOT, 'js', 'music.js'), 'utf8');
const viewsSrc = fs.readFileSync(path.join(ROOT, 'js', 'views.js'), 'utf8');
const appSrc = fs.readFileSync(path.join(ROOT, 'js', 'app.js'), 'utf8');

test('web-pwa Audio FX studio, Play Next/Add to Queue, Track Radio, and Quote Card are wired', () => {
  assert.match(musicSrc, /VM\.AUDIO_FX_MODES\s*=/);
  assert.match(musicSrc, /id:\s*'slowed'/);
  assert.match(musicSrc, /id:\s*'nightcore'/);
  assert.match(musicSrc, /preservesPitch/);
  assert.match(musicSrc, /VM\.applyAudioFxMode\s*=/);
  assert.match(musicSrc, /VM\.playNext\s*=/);
  assert.match(musicSrc, /VM\.addToQueue\s*=/);
  assert.match(musicSrc, /VM\.cycleCrossfade\s*=/);
  assert.match(musicSrc, /VM\.QUOTE_CARD_THEMES\s*=/);
  assert.match(musicSrc, /VM\.saveQueueSnapshot\s*=/);
  assert.match(musicSrc, /VM\.restoreQueueSnapshot\s*=/);
  assert.match(musicSrc, /VM\.exportLyricsQuoteCard\s*=/);

  assert.match(viewsSrc, /data-action="player-audio-fx"/);
  assert.match(viewsSrc, /data-action="player-track-radio"/);
  assert.match(viewsSrc, /data-action="player-quote-card"/);
  assert.match(viewsSrc, /data-action="player-crossfade"/);
  assert.match(viewsSrc, /data-action="search-history-pick"/);
  assert.match(viewsSrc, /queueAction:\s*'queue-chart'/);
  assert.match(viewsSrc, /queueAction:\s*'queue-search'/);

  assert.match(appSrc, /case 'player-audio-fx':/);
  assert.match(appSrc, /case 'player-track-radio':/);
  assert.match(appSrc, /case 'player-quote-card':/);
  assert.match(appSrc, /case 'player-crossfade':/);
  assert.match(appSrc, /case 'search-history-pick':/);
  assert.match(appSrc, /case 'search-history-clear':/);
  assert.match(appSrc, /case 'queue-chart':/);
  assert.match(appSrc, /case 'queue-search':/);
});
