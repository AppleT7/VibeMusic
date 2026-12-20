const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');

test('each new PWA queue selection gets its own playback attempt', () => {
  assert.match(music, /playAttempt:\s*0/);
  assert.match(music, /const playAttempt = \+\+player\.playAttempt/);
  assert.match(music, /player\.playAttempt !== playAttempt/);
});

test('community plays are sent only after an actual audio play event', () => {
  assert.match(music, /a\.addEventListener\('play'/);
  assert.match(app, /VM\.onTrackPlay = \(track\) =>/);
  assert.match(app, /track\.provider !== 'community'/);
  assert.match(app, /lastCommunityCountedPlayAttempt/);
  assert.match(app, /attempt === lastCommunityCountedPlayAttempt/);
});

test('the public RPC receives only a validated provider UUID and never blocks playback', () => {
  assert.match(app, /track\.providerTrackId/);
  assert.match(app, /\^\[0-9a-f\]\{8\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{12\}\$/);
  assert.match(app, /\/rest\/v1\/rpc\/increment_community_track_play/);
  assert.match(app, /auth:\s*false/);
  assert.match(app, /\.catch\(\(\) => \{\s*\/\/ Public play analytics must never interrupt audio playback\./);
});
