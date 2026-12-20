const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const views = fs.readFileSync(path.join(pwaRoot, 'js', 'views.js'), 'utf8');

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
