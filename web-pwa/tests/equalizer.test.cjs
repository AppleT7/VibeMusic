'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');

const root = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8');
const music = fs.readFileSync(path.join(root, 'js/music.js'), 'utf8');
const views = fs.readFileSync(path.join(root, 'js/views.js'), 'utf8');
const app = fs.readFileSync(path.join(root, 'js/app.js'), 'utf8');
const nativeEq = fs.readFileSync(path.resolve(root, '../ios/VibeMusic/VMAudioEqualizer.swift'), 'utf8');

test('PWA equalizer is isolated to the local-file audio element', () => {
  assert.match(html, /<audio id="audio"[^>]*><\/audio>/);
  assert.match(html, /<audio id="audio-local"[^>]*><\/audio>/);
  assert.match(music, /const EQ_FREQUENCIES = \[31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000\]/);
  assert.match(music, /function isLocalAudioUrl\(url\) \{ return String\(url \|\| ''\)\.startsWith\('blob:'\); \}/);
  assert.match(music, /isLocalAudioUrl\(url\)[\s\S]*?document\.getElementById\('audio-local'\)[\s\S]*?:[\s\S]*?document\.getElementById\('audio'\)/);
  assert.match(music, /createMediaElementSource\(localAudioEl\)/);
  assert.doesNotMatch(music, /createMediaElementSource\(audioEl\)/);
});

test('streaming sources cannot enable the PWA Web Audio equalizer', () => {
  assert.match(music, /enabled && !isLocalAudioUrl\(player\.current && player\.current\.streamUrl\)/);
  assert.match(views, /Потоковые источники не пропускаются через Web Audio из-за ограничений CORS/);
  assert.match(views, /data-eq-enabled/);
});
test('an existing local AudioContext resumes even when EQ is disabled', () => {
  assert.match(music, /if \(a === localAudioEl\) \{[\s\S]*?if \(eqContext && eqContext\.state === 'suspended'\)[\s\S]*?eqContext\.resume\(\)/);
  assert.doesNotMatch(music, /if \(a === localAudioEl && player\.eqEnabled\)/);
});
test('all local resume controls restore a suspended AudioContext and stale selections are ignored', () => {
  assert.match(music, /async function playActiveAudio\(\)[\s\S]*?eqContext\.resume\(\)[\s\S]*?VM\.getAudio\(\) !== a/);
  assert.match(music, /VM\.togglePlay = async \(\) => \{[\s\S]*?await playActiveAudio\(\)/);
  assert.match(music, /play: \(\) => \{ playActiveAudio\(\); \}/);
  assert.match(music, /player\.current !== track \|\| player\.selectionAttempt !== selectionAttempt \|\| VM\.getAudio\(\) !== a/);
});
test('resume controls cannot replay an older track while the selected track is loading', () => {
  assert.match(music, /let activeAudioTrack = null/);
  assert.match(music, /activeAudioTrack = track;[\s\S]*?a\.src = url/);
  assert.match(music, /const track = player\.current;[\s\S]*?activeAudioTrack !== track/);
  assert.match(music, /player\.current !== track \|\| activeAudioTrack !== track/);
});

test('repeat-one playback resumes a suspended local AudioContext', () => {
  assert.match(music, /if \(player\.repeat === 'one'\) \{[\s\S]*?a\.currentTime = 0;[\s\S]*?playActiveAudio\(\)/);
});

test('PWA equalizer presets match the native iOS preset curves', () => {
  const sharedPresetCurves = [
    "flat: { title: 'Ровный', gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] }",
    "bass: { title: 'Бас', gains: [5, 4, 3, 1, 0, 0, 0, 0, 1, 1] }",
    "bassCut: { title: 'Меньше баса', gains: [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0] }",
    "vocal: { title: 'Вокал', gains: [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2] }",
    "rock: { title: 'Рок', gains: [4, 3, -1, -3, -1, 2, 4, 4, 2, 2] }",
    "treble: { title: 'Высокие', gains: [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5] }",
  ];
  for (const curve of sharedPresetCurves) assert.ok(music.includes(curve), curve);
  const nativePresetCurves = [
    "case .flat: return Array(repeating: 0, count: 10)",
    "case .bass: return [5, 4, 3, 1, 0, 0, 0, 0, 1, 1]",
    "case .bassCut: return [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0]",
    "case .vocal: return [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2]",
    "case .rock: return [4, 3, -1, -3, -1, 2, 4, 4, 2, 2]",
    "case .treble: return [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5]",
  ];
  for (const curve of nativePresetCurves) assert.ok(nativeEq.includes(curve), curve);
  assert.match(music, /VM\.applyEqPreset = \(name\) =>/);
  assert.match(views, /data-action="player-eq-preset"/);
  assert.match(app, /case 'player-eq-preset'/);
});
