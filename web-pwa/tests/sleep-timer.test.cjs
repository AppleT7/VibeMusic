const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const pwaRoot = path.resolve(__dirname, '..');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const views = fs.readFileSync(path.join(pwaRoot, 'js', 'views.js'), 'utf8');

function loadMusicForVolume() {
  const store = new Map();
  const fakeAudio = {
    volume: 0.8, muted: false, paused: false, currentTime: 90, duration: 180, playbackRate: 1,
    addEventListener() {}, removeAttribute() {}, load() {}, pause() { this.paused = true; },
    play() { this.paused = false; return Promise.resolve(); },
  };
  const context = {
    console, URL, URLSearchParams, Set, Map, Date, Math, JSON, Number, String, Boolean, Array, Object, RegExp, Error, Promise,
    setTimeout, clearTimeout, setInterval, clearInterval,
    Audio: function FakeAudio() { return fakeAudio; },
    localStorage: {
      getItem: (k) => (store.has(k) ? store.get(k) : null),
      setItem: (k, v) => store.set(k, String(v)),
      removeItem: (k) => store.delete(k),
    },
    document: { createElement: () => fakeAudio, getElementById: (id) => (id === 'audio' ? fakeAudio : null) },
    navigator: {},
    window: null,
  };
  context.window = context;
  context.VM = {
    clamp: (v, lo, hi) => Math.max(lo, Math.min(hi, v)),
    toast: () => {},
    state: { sleepMinutes: 0 },
  };
  vm.createContext(context);
  vm.runInContext(music, context);
  return { VM: context.VM, audio: fakeAudio };
}

test('crossfade timeupdate does not overwrite active sleep-timer fade volume', () => {
  const { VM, audio } = loadMusicForVolume();
  VM.player.volume = 0.8;
  VM.player.crossfadeSec = 4;
  audio.duration = 180;
  audio.currentTime = 90;

  VM.setSleepFadeFactor(0.25);
  assert.ok(Math.abs(audio.volume - 0.2) < 0.01, `expected ~0.2, got ${audio.volume}`);

  // Simulate timeupdate tick invoking applyCrossfadeEnvelope mid-track
  VM.applyCrossfadeEnvelope(audio);
  assert.ok(Math.abs(audio.volume - 0.2) < 0.01, `timeupdate must not reset volume during sleep fade, got ${audio.volume}`);

  // Simulate timeupdate near track end (crossfade + sleep fade multiply)
  audio.currentTime = 178;
  VM.applyCrossfadeEnvelope(audio);
  assert.ok(audio.volume < 0.15 && audio.volume > 0.05, `crossfade + sleep fade must combine cleanly, got ${audio.volume}`);

  // Cancelling/finishing restores full volume
  audio.currentTime = 90;
  VM.setSleepFadeFactor(1);
  assert.ok(Math.abs(audio.volume - 0.8) < 0.01, `expected restored volume 0.8, got ${audio.volume}`);
});

test('PWA sleep timer offers stop-at-end between timed presets and off', () => {
  assert.match(app, /const seq = \[0, 15, 30, 60, -1\]/);
  assert.match(app, /if \(next === -1\)/);
  assert.match(app, /Воспроизведение остановится в конце текущего трека/);
});

test('PWA stops only on natural track-ended event, before repeat and queue advance', () => {
  const endedAt = music.indexOf("a.addEventListener('ended'");
  assert.notEqual(endedAt, -1);
  const sleepAt = music.indexOf('if (VM.state.sleepMinutes === -1)', endedAt);
  const repeatAt = music.indexOf("if (player.repeat === 'one')", endedAt);
  assert.ok(sleepAt > endedAt && repeatAt > sleepAt);
  const stopBlock = music.slice(sleepAt, repeatAt);
  assert.match(stopBlock, /player\.playing = false/);
  assert.match(stopBlock, /Таймер сна: остановлено в конце трека/);
  assert.match(stopBlock, /return/);
});

test('manual Next does not consume stop-at-end mode', () => {
  const nextAt = music.indexOf('VM.next = () => {');
  const prevAt = music.indexOf('VM.prev = () => {', nextAt);
  assert.ok(nextAt !== -1 && prevAt > nextAt);
  assert.doesNotMatch(music.slice(nextAt, prevAt), /sleepMinutes/);
});

test('standard and custom HUD players both show the active end-of-track timer', () => {
  const count = (views.match(/VM\.state\.sleepMinutes === -1 \? 'До конца'/g) || []).length;
  assert.equal(count, 2);
});
