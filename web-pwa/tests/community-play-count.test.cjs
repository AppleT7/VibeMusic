const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');

test('each PWA selection is isolated from stale async stream resolutions', () => {
  assert.match(music, /selectionAttempt:\s*0/);
  assert.match(music, /const selectionAttempt = \+\+player\.selectionAttempt/);
  assert.match(music, /player\.selectionAttempt !== selectionAttempt/);
  assert.match(music, /const playAttempt = \+\+player\.playAttempt/);
  assert.match(music, /player\.activeTrackId = track\.id/);
});

test('community plays are sent only after the browser reports actual playback', () => {
  assert.match(music, /a\.addEventListener\('playing'/);
  assert.match(music, /player\.activeTrackId === player\.current\.id/);
  assert.match(app, /VM\.onTrackPlay = \(track\) =>/);
  assert.match(app, /track\.provider !== 'community'/);
  assert.match(app, /lastRecordedPlayAttempt/);
  assert.match(app, /attempt === lastRecordedPlayAttempt/);
  const attemptGate = app.indexOf("if (!track || attempt <= 0 || attempt === lastRecordedPlayAttempt) return;");
  const historyWrite = app.indexOf("VM.collection.recordPlay(track);", attemptGate);
  assert.ok(attemptGate >= 0 && historyWrite > attemptGate, 'play history must be deduplicated before it is written');
});

test('the public RPC receives only a validated provider UUID and never blocks playback', () => {
  assert.match(app, /track\.providerTrackId/);
  assert.match(app, /\^\[0-9a-f\]\{8\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{4\}-\[0-9a-f\]\{12\}\$/);
  assert.match(app, /\/rest\/v1\/rpc\/increment_community_track_play/);
  assert.match(app, /auth:\s*false/);
  assert.match(app, /\.catch\(\(\) => \{\s*\/\/ Public play analytics must never interrupt audio playback\./);
});
